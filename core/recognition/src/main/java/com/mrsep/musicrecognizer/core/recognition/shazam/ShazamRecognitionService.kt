package com.mrsep.musicrecognizer.core.recognition.shazam

import android.util.Log
import com.mrsep.musicrecognizer.core.common.di.IoDispatcher
import com.mrsep.musicrecognizer.core.domain.recognition.AudioSample
import com.mrsep.musicrecognizer.core.domain.recognition.model.RecordingScheme
import com.mrsep.musicrecognizer.core.domain.recognition.model.RemoteRecognitionResult
import com.mrsep.musicrecognizer.core.recognition.BaseRemoteRecognitionService
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import io.ktor.util.appendAll
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

private const val TAG = "ShazamRecognitionService"

internal class ShazamRecognitionService @Inject constructor(
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val httpClientLazy: dagger.Lazy<HttpClient>,
    private val signatureGenerator: ShazamSignatureGenerator,
) : BaseRemoteRecognitionService(ioDispatcher) {

    override val recordingScheme = RecordingScheme(
        steps = listOf(
            RecordingScheme.Step(recordings = listOf(3.seconds, 6.seconds)),
            RecordingScheme.Step(recordings = listOf(3.seconds, 6.seconds, 9.seconds)),
        ),
        fallback = 10.seconds,
        encodeSteps = false,
    )

    override val autoRecognitionSampleDuration = 8.seconds

    override suspend fun recognize(sample: AudioSample): RemoteRecognitionResult {
        if (sample.duration > SAMPLE_DURATION_LIMIT) {
            Log.w(TAG, "It is discouraged to use samples longer than $SAMPLE_DURATION_LIMIT" +
                    " (attempt with ${sample.duration})")
        }
        return withContext(Dispatchers.IO) {
            val signature = signatureGenerator.generate(sample.file).getOrElse { cause ->
                return@withContext RemoteRecognitionResult.Error.UnhandledError(
                    message = "Failed to create Shazam signature for audio sample",
                    cause = cause,
                )
            }
            val timestamp = Instant.now().epochSecond
            val shazamRequest = ShazamRequestJson(
                geolocation = ShazamRequestJson.Geolocation(
                    altitude = Random.nextDouble() * 400 + 100,
                    latitude = Random.nextDouble() * 180 - 90,
                    longitude = Random.nextDouble() * 360 - 180
                ),
                signature = ShazamRequestJson.Signature(
                    samplems = sample.duration.inWholeMilliseconds,
                    timestamp = timestamp,
                    uri = signature
                ),
                timestamp = timestamp,
                timezone = TIMEZONES.random(),
            )

            val httpClient = httpClientLazy.get()
            val response = try {
                httpClient.post {
                    url {
                        takeFrom("https://amp.shazam.com/discovery/v5/en/US/web/-/tag/")
                        val uuid1 = UUID.randomUUID().toString().uppercase()
                        val uuid2 = UUID.randomUUID().toString()
                        appendPathSegments(uuid1, uuid2)
                        @Suppress("SpellCheckingInspection")
                        parameters.appendAll(
                            "sync" to "true",
                            "webv3" to "true",
                            "sampling" to "true",
                            "connected" to "",
                            "shazamapiversion" to "v3",
                            "sharehub" to "true",
                            "video" to "v3",
                        )
                    }
                    headers {
                        append(HttpHeaders.UserAgent, USER_AGENTS.random())
                        append(HttpHeaders.ContentLanguage, "en_US")
                    }
                    contentType(ContentType.Application.Json)
                    setBody(shazamRequest)
                }
            } catch (_: IOException) {
                return@withContext RemoteRecognitionResult.Error.BadConnection
            }
            if (response.status.isSuccess()) {
                try {
                    response.body<ShazamResponseJson>()
                        .toRecognitionResult(sample.timestamp, sample.duration)
                } catch (e: Exception) {
                    ensureActive()
                    RemoteRecognitionResult.Error.UnhandledError(e.message ?: "", e)
                }
            } else {
                RemoteRecognitionResult.Error.HttpError(
                    code = response.status.value,
                    message = when (response.status.value) {
                        429 -> "Rate limit exceeded. Please try again later."
                        else -> response.status.description
                    }
                )
            }
        }
    }

    companion object {
        val SAMPLE_DURATION_LIMIT = 12.seconds

        @Suppress("SpellCheckingInspection")
        private val USER_AGENTS = listOf(
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:161.0) Gecko/20100101 Firefox/161.0",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15.8; rv:161.0) Gecko/20100101 Firefox/161.0",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_8_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/27.0 Safari/605.1.15",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/158.0.0.0 Safari/537.36 Edg/158.0.4370.45",
        )

        @Suppress("SpellCheckingInspection")
        private val TIMEZONES = listOf(
            "Europe/Amsterdam",
            "Europe/Andorra",
            "Europe/Astrakhan",
            "Europe/Athens",
            "Europe/Belgrade",
            "Europe/Berlin",
            "Europe/Bratislava",
            "Europe/Brussels",
            "Europe/Bucharest",
            "Europe/Budapest",
            "Europe/Busingen",
            "Europe/Chisinau",
            "Europe/Copenhagen",
            "Europe/Dublin",
            "Europe/Gibraltar",
            "Europe/Guernsey",
            "Europe/Helsinki",
            "Europe/Isle_of_Man",
            "Europe/Istanbul",
            "Europe/Jersey",
            "Europe/Kaliningrad",
            "Europe/Kirov",
            "Europe/Kyiv",
            "Europe/Lisbon",
            "Europe/Ljubljana",
            "Europe/London",
            "Europe/Luxembourg",
            "Europe/Madrid",
            "Europe/Malta",
            "Europe/Mariehamn",
            "Europe/Minsk",
            "Europe/Monaco",
            "Europe/Moscow",
            "Europe/Oslo",
            "Europe/Paris",
            "Europe/Podgorica",
            "Europe/Prague",
            "Europe/Riga",
            "Europe/Rome",
            "Europe/Samara",
            "Europe/San_Marino",
            "Europe/Sarajevo",
            "Europe/Saratov",
            "Europe/Simferopol",
            "Europe/Skopje",
            "Europe/Sofia",
            "Europe/Stockholm",
            "Europe/Tallinn",
            "Europe/Tirane",
            "Europe/Ulyanovsk",
            "Europe/Vaduz",
            "Europe/Vatican",
            "Europe/Vienna",
            "Europe/Vilnius",
            "Europe/Volgograd",
            "Europe/Warsaw",
            "Europe/Zagreb",
            "Europe/Zurich"
        )
    }
}
