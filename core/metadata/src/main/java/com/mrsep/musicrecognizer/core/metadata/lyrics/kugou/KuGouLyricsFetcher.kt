package com.mrsep.musicrecognizer.core.metadata.lyrics.kugou

import com.mrsep.musicrecognizer.core.common.di.IoDispatcher
import com.mrsep.musicrecognizer.core.domain.recognition.model.NetworkError
import com.mrsep.musicrecognizer.core.domain.recognition.model.NetworkResult
import com.mrsep.musicrecognizer.core.domain.track.model.Lyrics
import com.mrsep.musicrecognizer.core.domain.track.model.LyricsSource
import com.mrsep.musicrecognizer.core.domain.track.model.PlainLyrics
import com.mrsep.musicrecognizer.core.domain.track.model.SyncedLyrics
import com.mrsep.musicrecognizer.core.domain.track.model.Track
import com.mrsep.musicrecognizer.core.metadata.getJson
import com.mrsep.musicrecognizer.core.metadata.lyrics.LyricsConverter
import com.mrsep.musicrecognizer.core.metadata.lyrics.LyricsFetcher
import com.mrsep.musicrecognizer.core.metadata.map
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.io.encoding.Base64
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class KuGouLyricsFetcher @Inject constructor(
    private val httpClientLazy: dagger.Lazy<HttpClient>,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : LyricsFetcher {

    override val source = LyricsSource.KuGou

    override suspend fun fetch(track: Track): NetworkResult<Lyrics?> = withContext(ioDispatcher) {
        val cleanTitle = cleanTitle(track.title)
        val cleanArtist = cleanArtist(track.artist)
        if (cleanTitle.isBlank() || cleanArtist.isBlank()) return@withContext NetworkResult.Success(null)

        for (keyword in searchKeywords(cleanArtist, cleanTitle)) {
            val candidates = when (val result = search(keyword, track.duration)) {
                is NetworkResult.Success -> result.data
                is NetworkError -> return@withContext result
            }
            val match = candidates.bestMatch(track.duration) ?: continue
            return@withContext download(match)
        }
        NetworkResult.Success(null)
    }

    private suspend fun search(
        keyword: String,
        duration: Duration?,
    ): NetworkResult<List<KuGouCandidateJson>> {
        val client = httpClientLazy.get()
        return client.getJson<KuGouSearchResponseJson>(SEARCH_URL) {
            parameter("ver", 1)
            parameter("man", "yes")
            parameter("client", "pc")
            parameter("keyword", keyword)
            duration?.inWholeMilliseconds?.takeIf { it > 0 }?.let { durationMs ->
                parameter("duration", durationMs)
            }
        }.map { it.candidates }
    }

    private suspend fun download(match: CandidateMatch): NetworkResult<Lyrics?> {
        val client = httpClientLazy.get()
        return client.getJson<KuGouDownloadResponseJson>(DOWNLOAD_URL) {
            parameter("ver", 1)
            parameter("client", "pc")
            parameter("fmt", "lrc")
            parameter("charset", "utf8")
            parameter("id", match.id)
            parameter("accesskey", match.accessKey)
        }.map { response ->
            if (response.status != JSON_STATUS_OK) return@map null
            response.content?.decodeLrc()?.toLyrics()
        }
    }

    // Artist-title first. Title-artist only if that misses. KuGou indexes some songs the other way.
    private fun searchKeywords(artist: String, title: String): List<String> {
        val artists = artistQueries(artist)
        return (artists.map { "$it - $title" } + artists.map { "$title - $it" }).distinct()
    }

    // "A feat. B" finds collabs. The primary artist is the fallback when KuGou has a solo credit.
    private fun artistQueries(artist: String): List<String> {
        val primary = artist.substringBefore('、').trim()
        if (primary.isEmpty() || primary == artist) return listOf(artist)
        return listOf(artist, primary)
    }

    private fun cleanTitle(title: String): String {
        val cleaned = title
            .replace(BRACKETED_NOISE, " ")
            .replace(FEATURED_IN_TITLE, " ")
            .replace(CJK_WRAPPERS, "")
            .replace(WHITESPACE, " ")
            .trim()
        return cleaned.ifBlank { title.trim() }
    }

    private fun cleanArtist(artist: String): String {
        val cleaned = artist
            .replace(FEATURED_SEPARATOR, "、")
            .replace(COMMA_SEPARATOR, "、")
            .replace(AMPERSAND_SEPARATOR, "、")
            .replace("和", "、")
            .replace(IDEOGRAPHIC_COMMA_SPACING, "、")
            .replace(REPEATED_IDEOGRAPHIC_COMMA, "、")
            .trim('、', ' ')
        return cleaned.ifBlank { artist.trim() }
    }

    private fun List<KuGouCandidateJson>.bestMatch(expected: Duration?): CandidateMatch? {
        val matches = mapNotNull { it.toMatch(expected) }
        if (matches.isEmpty()) return null
        if (expected == null || !expected.isPositive()) return matches.dropShortClips().first()
        return matches.firstOrNull { match ->
            val duration = match.duration ?: return@firstOrNull false
            (duration - expected).absoluteValue <= DURATION_TOLERANCE
        }
    }

    // KuGou puts short clips first when the track duration is unknown.
    private fun List<CandidateMatch>.dropShortClips(): List<CandidateMatch> {
        val longest = maxOfOrNull { it.duration ?: Duration.ZERO }?.takeIf { it.isPositive() }
            ?: return this
        val twoThirds = longest / 3 * 2
        return filter { (it.duration ?: Duration.ZERO) >= twoThirds }
    }

    private fun KuGouCandidateJson.toMatch(expected: Duration?): CandidateMatch? {
        val id = id?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val accessKey = accessKey?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val songDuration = duration?.takeIf { it > 0 }?.toSongDuration(expected)
        return CandidateMatch(id, accessKey, songDuration)
    }

    // KuGou reports duration either in milliseconds or in seconds.
    private fun Long.toSongDuration(expected: Duration?): Duration {
        val asMillis = milliseconds
        val asSeconds = seconds
        if (expected == null || !expected.isPositive()) {
            return if (this >= MILLIS_THRESHOLD) asMillis else asSeconds
        }
        val millisDiff = (asMillis - expected).absoluteValue
        val secondsDiff = (asSeconds - expected).absoluteValue
        return if (secondsDiff < millisDiff) asSeconds else asMillis
    }

    private fun String.decodeLrc(): String? {
        val encoded = filterNot(Char::isWhitespace)
        if (encoded.isEmpty()) return null
        val bytes = runCatching { Base64.decode(encoded) }.getOrNull() ?: return null
        return bytes.decodeToString()
            .trimStart('\uFEFF')
            .trim()
            .takeIf { it.contains('[') }
    }

    private fun String.toLyrics(): Lyrics? {
        val source = withoutCreditLines()
        return source.toSyncedLyrics() ?: source.toPlainLyrics()
    }

    private fun String.withoutCreditLines(): String =
        lineSequence()
            .filterNot { line ->
                CREDIT_LINE.containsMatchIn(line.replace(LINE_TIME_TAG, "").trim())
            }
            .joinToString("\n")

    private fun String.toSyncedLyrics(): SyncedLyrics? {
        return LyricsConverter().parseFromString(this, parseMetadata = true)
            ?.run { copyAndShiftByOffset(offset) }
            ?.lines
            ?.let(::SyncedLyrics)
    }

    private fun String.toPlainLyrics(): PlainLyrics? {
        val plain = lineSequence()
            .map { it.replace(LINE_TIME_TAG, "").trim() }
            .filter { it.isNotEmpty() && !it.startsWith('[') }
            .joinToString("\n")
            .trim()
        return plain.takeIf { it.isNotEmpty() }?.let(::PlainLyrics)
    }

    private companion object {
        const val SEARCH_URL = "https://lyrics.kugou.com/search"
        const val DOWNLOAD_URL = "https://lyrics.kugou.com/download"
        const val JSON_STATUS_OK = 200
        const val MILLIS_THRESHOLD = 1_000L
        val DURATION_TOLERANCE = 8.seconds

        val LINE_TIME_TAG = Regex("""\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]""")
        val WHITESPACE = Regex("""\s+""")
        val CJK_WRAPPERS = Regex("""[《》「」『』〈〉＜＞【】]""")
        val FEATURED_SEPARATOR = Regex(
            """(?i)\s+(?:featuring|feat\.?|ft\.?)\s+"""
        )
        val FEATURED_IN_TITLE = Regex(
            """(?i)(?:\s*[(\[]\s*(?:feat\.?|ft\.?|featuring)\s+[^)\]]*[)\]]|\s+(?:feat\.?|ft\.?|featuring)\s+.*?(?=\s*[(\[]|$))"""
        )
        val BRACKETED_NOISE = Regex(
            """(?i)\s*(?:\([^)]*(?:official|video|audio|lyric|visualizer)[^)]*\)|\[[^]]*(?:official|video|audio|lyric|visualizer)[^]]*])"""
        )
        val COMMA_SEPARATOR = Regex("""\s*,\s*""")
        val AMPERSAND_SEPARATOR = Regex("""\s*&\s*""")
        val IDEOGRAPHIC_COMMA_SPACING = Regex("""\s*、\s*""")
        val REPEATED_IDEOGRAPHIC_COMMA = Regex("""、{2,}""")
        val CREDIT_LINE = Regex(
            """^(?:作词|作曲|编曲|制作人|词曲|填词|混音|录音|监制|词|曲|Lyrics|Composer|Composed by|Written by|Arranger|Producer)\s*[:：]""",
            RegexOption.IGNORE_CASE,
        )
    }
}

private data class CandidateMatch(
    val id: String,
    val accessKey: String,
    val duration: Duration?,
)
