package com.mrsep.musicrecognizer.core.recognition.shazam

import com.github.f4b6a3.uuid.UuidCreator
import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionProvider
import com.mrsep.musicrecognizer.core.domain.recognition.model.RemoteRecognitionResult
import com.mrsep.musicrecognizer.core.domain.track.model.MusicService
import com.mrsep.musicrecognizer.core.domain.track.model.PlainLyrics
import com.mrsep.musicrecognizer.core.domain.track.model.Track
import com.mrsep.musicrecognizer.core.recognition.audd.json.normalizedIsrcOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal fun ShazamResponseJson.toRecognitionResult(
    sampleStartTimestamp: Instant,
    sampleDuration: Duration,
): RemoteRecognitionResult {
    if (track == null ||
        track.title.isNullOrBlank() ||
        track.subtitle.isNullOrBlank()
    ) return RemoteRecognitionResult.NoMatches
    require(track.key?.isNotEmpty() == true)
    return RemoteRecognitionResult.Success(
        track = Track(
            id = createTrackId(track.key),
            title = track.title,
            artist = track.subtitle,
            album = track.sections
                ?.firstOrNull { section -> section?.type?.equals("SONG", true) ?: false }
                ?.metadata
                ?.firstOrNull { metadata -> metadata?.title?.equals("ALBUM", true) ?: false }
                ?.text,
            releaseDate = track.releasedate?.parseShazamReleaseDate(),
            duration = null,
            recognizedAt = matches?.firstOrNull()?.offset?.seconds,
            recognizedBy = RecognitionProvider.Shazam,
            recognitionDate = sampleStartTimestamp,
            lyrics = track.sections
                ?.firstOrNull { section -> section?.type?.equals("LYRICS", true) ?: false }
                ?.text
                ?.joinToString("\n")
                ?.run(::PlainLyrics),
            trackLinks = buildMap {
                track.appleMusicUrl()?.let { put(MusicService.AppleMusic, it) }
            },
            isrc = track.isrc?.normalizedIsrcOrNull(),
            artworkThumbUrl = this.track.images?.coverarthq?.toCcArtwork(400, 400)
                ?: track.images?.background?.toCcArtwork(400, 400)
                ?: track.images?.coverart?.toCcArtwork(400, 400),
            artworkUrl = track.images?.coverarthq?.toCcArtwork(1500, 1500)
                ?: track.images?.background?.toCcArtwork(1500, 1500)
                ?: track.images?.coverart?.toCcArtwork(1500, 1500),
            properties = Track.Properties(
                isFavorite = false,
                isViewed = false,
                themeSeedColor = null
            )
        )
    )
}

private val shazamReleaseDateFormatter = DateTimeFormatter.ofPattern("dd-MM-uuuu", Locale.ROOT)

// mzstatic size token, e.g. 400x400cc, 100x100bb, 1400x800sr-60.
private val appleArtworkSize = Regex("""\d+x\d+(?:bb|cc|sr|bf|w)(?=-\d+|\.)""")

private fun String.parseShazamReleaseDate(): LocalDate? =
    runCatching { LocalDate.parse(this, shazamReleaseDateFormatter) }.getOrNull()

@Suppress("unused")
internal fun ShazamResponseJson.Track.yearOnlyReleaseDate(): LocalDate? = runCatching {
    sections
        ?.firstOrNull { section -> section?.type?.equals("SONG", true) ?: false }
        ?.metadata
        ?.firstOrNull { metadata -> metadata?.title?.equals("RELEASED", true) ?: false }
        ?.text?.toIntOrNull()?.let { year ->
            LocalDate.ofYearDay(year, 1)
        }
}.getOrNull()


internal fun ShazamResponseJson.Track.appleSongId(): String? =
    trackadamid?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        ?: hub?.actions
            ?.firstOrNull { it?.type.equals("applemusicplay", true) }
            ?.id
            ?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }

private fun ShazamResponseJson.Track.appleMusicUrl(): String? {
    hub?.options
        ?.firstOrNull {
            it?.type.equals("open", true) &&
                    it?.providername.equals("applemusic", true)
        }
        ?.actions
        ?.firstOrNull { it?.name.equals("hub:applemusic:deeplink", true) }
        ?.uri
        ?.cleanAppleMusicUrl()
        ?.let { return it }
    val songId = appleSongId() ?: return null
    val albumId = albumadamid?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) } ?: return null
    return "https://music.apple.com/us/album/$albumId?i=$songId"
}

/** Keeps the track path and `i` (song id). Drops Shazam/iTunes affiliate query params. */
private fun String.cleanAppleMusicUrl(): String? {
    val hostStart = indexOf("music.apple.com")
    if (hostStart < 0) return null
    val withoutFragment = substring(hostStart).substringBefore('#')
    val path = withoutFragment.substringBefore('?')
    val songId = withoutFragment.substringAfter('?', "")
        .split('&')
        .firstOrNull { it.startsWith("i=") }
        ?.substringAfter("i=")
        ?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
        ?: return null // Not a track link.
    return "https://$path?i=$songId"
}

private fun String.toCcArtwork(width: Int, height: Int): String? =
    if (appleArtworkSize.containsMatchIn(this)) {
        appleArtworkSize.replace(this, "${width}x${height}cc")
    } else {
        null
    }

private fun createTrackId(shazamTrackKey: String): String {
    // Define some namespace for Shazam to distinguish result UUIDs in cases
    // when tracks recognized by different providers have the same remote ID
    val acrCloudIdNamespace = "35f0e68f-421e-40ce-847e-f5b3c5ab77e5"
    return UuidCreator.getNameBasedSha1(acrCloudIdNamespace, shazamTrackKey).toString()
}