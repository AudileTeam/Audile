package com.mrsep.musicrecognizer.core.metadata.lyrics.kugou

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mrsep.musicrecognizer.core.domain.recognition.model.NetworkResult
import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionProvider
import com.mrsep.musicrecognizer.core.domain.track.model.Lyrics
import com.mrsep.musicrecognizer.core.domain.track.model.SyncedLyrics
import com.mrsep.musicrecognizer.core.domain.track.model.Track
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeTypeOf
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import kotlin.time.Duration.Companion.seconds

@RunWith(AndroidJUnit4::class)
class KuGouLyricsFetcherTest {

    private val track = Track(
        id = "id",
        title = "All I Need",
        artist = "Radiohead",
        album = "In Rainbows",
        releaseDate = null,
        duration = 228.seconds,
        recognizedAt = null,
        recognizedBy = RecognitionProvider.Shazam,
        recognitionDate = Instant.now(),
        lyrics = null,
        isrc = "GBSTK0700005",
        artworkThumbUrl = null,
        artworkUrl = null,
        trackLinks = emptyMap(),
        properties = Track.Properties(
            isFavorite = false,
            isViewed = false,
            themeSeedColor = null,
        ),
    )

    private val fetcher = KuGouLyricsFetcher(
        httpClientLazy = {
            HttpClient(OkHttp) {
                install(ContentNegotiation) {
                    json(Json {
                        explicitNulls = false
                        ignoreUnknownKeys = true
                    })
                }
            }
        },
        ioDispatcher = Dispatchers.IO,
    )

    @Test
    fun endpointTest(): Unit = runBlocking {
        val result = fetcher.fetch(track)

        result.shouldBeTypeOf<NetworkResult.Success<Lyrics?>>()
        val lyrics = result.data.shouldBeTypeOf<SyncedLyrics>()
        lyrics.plain.lowercase().shouldContain("waiting in the wings")
    }
}
