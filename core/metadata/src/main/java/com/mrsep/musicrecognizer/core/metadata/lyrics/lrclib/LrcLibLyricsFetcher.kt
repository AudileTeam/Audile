package com.mrsep.musicrecognizer.core.metadata.lyrics.lrclib

import com.mrsep.musicrecognizer.core.common.di.IoDispatcher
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
import io.ktor.client.plugins.timeout
import io.ktor.client.request.parameter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

class LrcLibLyricsFetcher @Inject constructor(
    private val httpClientLazy: dagger.Lazy<HttpClient>,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : LyricsFetcher {

    override val source = LyricsSource.LrcLib

    override suspend fun fetch(track: Track): NetworkResult<Lyrics?> = withContext(ioDispatcher) {
        if (track.title.isBlank() || track.artist.isBlank()) {
            return@withContext NetworkResult.Success(null)
        }
        val client = httpClientLazy.get()
        client.getJson<LrcLibResponseJson>("https://lrclib.net/api/get") {
            // https://github.com/tranxuanthang/lrclib/discussions/91
            // Increase timeouts because LRCLIB has been experiencing high load recently,
            // resulting in longer response times than usual
            timeout {
                requestTimeoutMillis = 20_000
                connectTimeoutMillis = 20_000
                socketTimeoutMillis = 20_000
            }
            parameter("artist_name", track.artist)
            parameter("track_name", track.title)
            track.duration?.inWholeSeconds?.toString()?.let { duration ->
                parameter("duration", duration)
            }
        }.map { json ->
            json.syncedLyrics?.takeValidContent()?.parseToSyncedLyrics()
                ?: json.plainLyrics?.takeValidContent()?.let(::PlainLyrics)
        }
    }

    private fun String.takeValidContent() = trim().takeIf { it.isNotBlank() }

    private fun String.parseToSyncedLyrics(): SyncedLyrics? {
        return LyricsConverter().parseFromString(this, parseMetadata = true)
            ?.run { copyAndShiftByOffset(offset) }
            ?.lines?.run(::SyncedLyrics)
    }
}
