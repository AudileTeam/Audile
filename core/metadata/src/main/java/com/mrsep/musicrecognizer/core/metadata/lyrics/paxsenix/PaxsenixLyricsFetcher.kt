package com.mrsep.musicrecognizer.core.metadata.lyrics.paxsenix

import com.mrsep.musicrecognizer.core.common.di.IoDispatcher
import com.mrsep.musicrecognizer.core.domain.recognition.model.NetworkError
import com.mrsep.musicrecognizer.core.domain.recognition.model.NetworkResult
import com.mrsep.musicrecognizer.core.domain.track.model.Lyrics
import com.mrsep.musicrecognizer.core.domain.track.model.LyricsSource
import com.mrsep.musicrecognizer.core.domain.track.model.MusicService
import com.mrsep.musicrecognizer.core.domain.track.model.PlainLyrics
import com.mrsep.musicrecognizer.core.domain.track.model.SyncedLyrics
import com.mrsep.musicrecognizer.core.domain.track.model.Track
import com.mrsep.musicrecognizer.core.metadata.MusicServiceUtils
import com.mrsep.musicrecognizer.core.metadata.getJson
import com.mrsep.musicrecognizer.core.metadata.lyrics.LyricsConverter
import com.mrsep.musicrecognizer.core.metadata.lyrics.LyricsFetcher
import com.mrsep.musicrecognizer.core.metadata.map
import com.mrsep.musicrecognizer.core.metadata.tracklink.TrackCandidate
import com.mrsep.musicrecognizer.core.metadata.tracklink.TrackMatcher
import com.mrsep.musicrecognizer.core.metadata.tracklink.TrackMatcherOptions
import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

// Apple Music lyrics catalog.
class PaxsenixLyricsFetcher @Inject constructor(
    private val httpClientLazy: dagger.Lazy<HttpClient>,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : LyricsFetcher {

    override val source = LyricsSource.Paxsenix

    override suspend fun fetch(track: Track): NetworkResult<Lyrics?> = withContext(ioDispatcher) {
        appleMusicSongId(track)?.let { songId ->
            return@withContext fetchLyrics(songId)
        }

        val cleanTitle = cleanTitle(track.title)
        val cleanArtist = cleanArtist(track.artist)
        if (cleanTitle.isBlank() || cleanArtist.isBlank()) return@withContext NetworkResult.Success(null)

        val songs = when (val result = search("$cleanTitle $cleanArtist")) {
            is NetworkResult.Success -> result.data
            is NetworkError -> return@withContext result
        }

        val best = TrackMatcher(
            track = track.copy(title = cleanTitle, artist = cleanArtist),
            options = TrackMatcherOptions(
                considerDuration = track.duration != null,
                durationTolerance = DURATION_TOLERANCE,
            ),
        ).firstDesiredOrBestAcceptableOf(
            candidates = songs.asSequence().map { it.candidate },
            minAcceptScore = MIN_ACCEPTED_TRACK_SCORE,
            desiredAcceptScore = DESIRED_ACCEPT_TRACK_SCORE,
        ) ?: return@withContext NetworkResult.Success(null)
        val song = songs.first { it.candidate == best.candidate }
        fetchLyrics(song.id)
    }

    private fun appleMusicSongId(track: Track): Long? {
        val url = track.trackLinks[MusicService.AppleMusic] ?: return null
        return MusicServiceUtils.parseTrackId(url, MusicService.AppleMusic)?.toLongOrNull()
    }

    private suspend fun search(query: String): NetworkResult<List<AppleSong>> {
        val client = httpClientLazy.get()
        return client.getJson<ITunesSearchResponseJson>(ITUNES_SEARCH_URL) {
            parameter("term", query)
            parameter("entity", "song")
            parameter("media", "music")
            parameter("limit", SEARCH_LIMIT)
            parameter("country", DEFAULT_STOREFRONT)
        }.map { response -> response.results.mapNotNull { it.toSong() } }
    }

    private suspend fun fetchLyrics(songId: Long): NetworkResult<Lyrics?> {
        val client = httpClientLazy.get()
        return client.getJson<PaxsenixLyricsResponseJson>(PAXSENIX_LYRICS_URL) {
            parameter("id", songId)
        }.map { response -> response.toLyrics() }
    }

    private fun cleanTitle(title: String): String {
        val cleaned = title
            .replace(BRACKETED_NOISE, " ")
            .replace(FEATURED, " ")
            .replace(WHITESPACE, " ")
            .trim()
        return cleaned.ifBlank { title.trim() }
    }

    private fun cleanArtist(artist: String): String {
        val cleaned = artist.replace(FEATURED, "").trim()
        return cleaned.ifBlank { artist.trim() }
    }

    private fun ITunesSongJson.toSong(): AppleSong? {
        val id = trackId ?: return null
        val titleValue = trackName?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return AppleSong(
            id = id,
            candidate = TrackCandidate(
                title = titleValue,
                artist = artistName?.trim()?.takeIf { it.isNotBlank() },
                album = collectionName?.trim()?.takeIf { it.isNotBlank() },
                duration = trackTimeMillis?.takeIf { it > 0 }?.milliseconds,
                artworkThumbUrl = null,
                artworkUrl = null,
                service = MusicService.AppleMusic,
                trackUrl = "https://music.apple.com/song/$id",
            ),
        )
    }

    private fun PaxsenixLyricsResponseJson.toLyrics(): Lyrics? {
        if (type.equals("None", ignoreCase = true)) return plain.toPlainLyrics()
        val lines = content.ifEmpty { lyrics }
        // Enhanced lrc splits syllables ("Mon" + "day" -> "Mon day"), so only line-level lrc.
        return lines.toLyricsOrNull()
            ?: lrc?.takeIf { it.isNotBlank() }?.toSyncedLyrics()
            ?: plain.toPlainLyrics()
    }

    private fun List<PaxsenixLyricsLineJson>.toLyricsOrNull(): Lyrics? {
        val parsed = mapNotNull { line ->
            val text = line.displayText()
            if (text.isBlank()) null
            else SyncedLyrics.Line(timestamp = line.timestamp.milliseconds, content = text)
        }
        if (parsed.isEmpty()) return null

        val merged = parsed
            .groupBy { it.timestamp }
            .map { (timestamp, group) ->
                SyncedLyrics.Line(
                    timestamp = timestamp,
                    content = group.joinToString(" ") { it.content }.trim(),
                )
            }
            .sortedBy { it.timestamp }
            .filter { it.content.isNotBlank() }
        if (merged.isEmpty()) return null
        if (merged.none { it.timestamp > Duration.ZERO }) {
            return PlainLyrics(merged.joinToString("\n") { it.content })
        }
        return SyncedLyrics(merged)
    }

    private fun PaxsenixLyricsLineJson.displayText(): String {
        val main = text.toLineText()
        val background = backgroundText.toLineText()
        return when {
            main.isBlank() -> background
            background.isBlank() -> main
            else -> "$main ($background)"
        }
    }

    // `part` is set on a leading syllable, the next token continues the word ("Wai" + "ting").
    private fun List<PaxsenixLyricWordJson>.toLineText(): String {
        val builder = StringBuilder()
        for ((raw, part) in this) {
            if (raw.isEmpty()) continue
            builder.append(raw)
            if (!part && !raw.endsWith(' ')) builder.append(' ')
        }
        return builder.toString().trim()
    }

    private fun String.toSyncedLyrics(): SyncedLyrics? {
        val parsed = LyricsConverter().parseFromString(this, parseMetadata = true) ?: return null
        return parsed.copyAndShiftByOffset(parsed.offset)?.lines?.let(::SyncedLyrics)
    }

    private fun String?.toPlainLyrics(): PlainLyrics? =
        this?.trim()?.takeIf { it.isNotBlank() }?.let(::PlainLyrics)

    private companion object {
        const val ITUNES_SEARCH_URL = "https://itunes.apple.com/search"
        const val PAXSENIX_LYRICS_URL = "https://lyrics.paxsenix.org/apple-music/lyrics"
        const val DEFAULT_STOREFRONT = "us"
        const val SEARCH_LIMIT = 25
        const val MIN_ACCEPTED_TRACK_SCORE = 0.75
        const val DESIRED_ACCEPT_TRACK_SCORE = 0.95
        val DURATION_TOLERANCE = 10.seconds

        val BRACKETED_NOISE = Regex(
            """(?i)\s*(?:\([^)]*(?:official|video|audio|lyric|visualizer)[^)]*\)|\[[^]]*(?:official|video|audio|lyric|visualizer)[^]]*])"""
        )
        val FEATURED = Regex(
            """(?i)(?:\s*[(\[]\s*(?:feat\.?|ft\.?|featuring)\s+[^)\]]*[)\]]|\s+(?:feat\.?|ft\.?|featuring)\s+.*?(?=\s*[(\[]|$))"""
        )
        val WHITESPACE = Regex("""\s+""")
    }
}

private data class AppleSong(
    val id: Long,
    val candidate: TrackCandidate,
)