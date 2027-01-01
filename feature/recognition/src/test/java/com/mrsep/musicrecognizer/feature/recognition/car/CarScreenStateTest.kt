package com.mrsep.musicrecognizer.feature.recognition.car

import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionProvider
import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionResult
import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionStatus
import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionTask
import com.mrsep.musicrecognizer.core.domain.recognition.model.RemoteRecognitionResult
import com.mrsep.musicrecognizer.core.domain.track.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import com.mrsep.musicrecognizer.core.strings.R as StringsR

class CarScreenStateTest {

    private val track = Track(
        id = "id-1",
        title = "Song",
        artist = "Artist",
        album = "Album",
        releaseDate = null,
        duration = null,
        recognizedAt = null,
        recognizedBy = RecognitionProvider.Shazam,
        recognitionDate = Instant.EPOCH,
        lyrics = null,
        isrc = null,
        artworkThumbUrl = "https://thumb",
        artworkUrl = null,
        trackLinks = emptyMap(),
        properties = Track.Properties(isFavorite = false, isViewed = false, themeSeedColor = null),
    )

    private val task = RecognitionTask.Ignored

    @Test
    fun `ready maps to idle`() {
        assertEquals(CarScreenState.Idle, RecognitionStatus.Ready.toCarScreenState())
    }

    @Test
    fun `recognizing maps to listening and keeps extra time flag`() {
        assertEquals(
            CarScreenState.Listening(extraTime = true),
            RecognitionStatus.Recognizing(extraTime = true).toCarScreenState()
        )
    }

    @Test
    fun `success maps to match and falls back to thumbnail artwork`() {
        val state = RecognitionStatus.Done(RecognitionResult.Success(track)).toCarScreenState()
        assertEquals(
            CarScreenState.Match("id-1", "Song", "Artist", "Album", "https://thumb", Instant.EPOCH),
            state
        )
    }

    @Test
    fun `unsuccessful results map to failure with matching title`() {
        val cases = mapOf(
            RecognitionResult.NoMatches(task) to StringsR.string.result_title_no_matches,
            RecognitionResult.NoSoundDetected to StringsR.string.result_title_no_sound_detected,
            RecognitionResult.ScheduledOffline(task) to StringsR.string.result_title_recognition_scheduled,
            RecognitionResult.Error(RemoteRecognitionResult.Error.BadConnection, task) to
                    StringsR.string.result_title_bad_connection,
            RecognitionResult.Error(RemoteRecognitionResult.Error.AuthError, task) to
                    StringsR.string.result_title_auth_error,
            RecognitionResult.Error(RemoteRecognitionResult.Error.HttpError(429, ""), task) to
                    StringsR.string.result_title_service_usage_limited,
            RecognitionResult.Error(RemoteRecognitionResult.Error.HttpError(500, ""), task) to
                    StringsR.string.result_title_bad_network_response,
        )
        cases.forEach { (result, titleRes) ->
            assertEquals(
                CarScreenState.Failure(titleRes),
                RecognitionStatus.Done(result).toCarScreenState()
            )
        }
    }
}
