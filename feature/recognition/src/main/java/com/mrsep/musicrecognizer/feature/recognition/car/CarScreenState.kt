package com.mrsep.musicrecognizer.feature.recognition.car

import androidx.annotation.StringRes
import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionResult
import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionStatus
import com.mrsep.musicrecognizer.core.domain.recognition.model.RemoteRecognitionResult
import com.mrsep.musicrecognizer.feature.recognition.service.notificationTitleToMessageRes
import java.time.Instant
import com.mrsep.musicrecognizer.core.strings.R as StringsR

/**
 * What the car "now playing" screen shows.
 * Kept free of Android media classes so the mapping can be unit-tested.
 */
internal sealed interface CarScreenState {

    /** Waiting for the driver to press play. */
    data object Idle : CarScreenState

    data class Listening(val extraTime: Boolean) : CarScreenState

    data class Match(
        val trackId: String,
        val title: String,
        val artist: String,
        val album: String?,
        val artworkUrl: String?,
        val recognitionDate: Instant,
    ) : CarScreenState

    /** Recognition finished without a track; [titleRes] explains why. */
    data class Failure(@StringRes val titleRes: Int) : CarScreenState

    /** Recognition could not be started at all, e.g. missing permission. */
    data class Blocked(@StringRes val titleRes: Int, @StringRes val messageRes: Int) : CarScreenState
}

internal fun RecognitionStatus.toCarScreenState(): CarScreenState = when (this) {
    RecognitionStatus.Ready -> CarScreenState.Idle
    is RecognitionStatus.Recognizing -> CarScreenState.Listening(extraTime)
    is RecognitionStatus.Done -> when (val result = result) {
        is RecognitionResult.Success -> with(result.track) {
            CarScreenState.Match(
                trackId = id,
                title = title,
                artist = artist,
                album = album,
                artworkUrl = artworkUrl ?: artworkThumbUrl,
                recognitionDate = recognitionDate,
            )
        }
        is RecognitionResult.NoMatches ->
            CarScreenState.Failure(StringsR.string.result_title_no_matches)
        RecognitionResult.NoSoundDetected ->
            CarScreenState.Failure(StringsR.string.result_title_no_sound_detected)
        is RecognitionResult.ScheduledOffline ->
            CarScreenState.Failure(StringsR.string.result_title_recognition_scheduled)
        is RecognitionResult.Error -> when (val error = result.remoteError) {
            // Shazam answers too many requests with 429, the generic network message is misleading
            is RemoteRecognitionResult.Error.HttpError if error.code == 429 ->
                CarScreenState.Failure(StringsR.string.result_title_service_usage_limited)
            else -> CarScreenState.Failure(error.notificationTitleToMessageRes().first)
        }
    }
}
