package com.mrsep.musicrecognizer.core.audio.audiorecord.soundsource

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import android.util.Log
import com.mrsep.musicrecognizer.core.audio.audiorecord.AudioRecordDispatcher
import com.mrsep.musicrecognizer.core.domain.recognition.AudioSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.yield
import kotlin.time.Clock

private const val TAG = "DefaultSoundSource"

internal class DefaultSoundSource(
    private val appContext: Context,
    private val mediaProjection: MediaProjection? = null,
) : SoundSource {

    override val audioSource = if (mediaProjection == null) AudioSource.MIC else AudioSource.DEVICE
    override val params: SoundSourceConfig? = SoundSourceConfigProvider.config

    private val soundLevelMeter = SoundLevelMeter(params)
    override val soundLevel by soundLevelMeter::soundLevel

    override val pcmChunkFlow: SharedFlow<Result<PcmChunk>> = flow {
        val params = checkNotNull(params) {
            "$TAG: No available configuration for audio recording"
        }
        var audioRecordRef: AudioRecord? = null
        try {
            val oneSecBuffer = params.audioFormat.sampleRate * params.bytesPerFrame
            val realBuffer = (params.minBufferSize * 10).coerceAtLeast(oneSecBuffer)
            val audioRecordBuilder = AudioRecord.Builder()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioRecordBuilder.setContext(appContext)
            }
            if (mediaProjection == null) {
                audioRecordBuilder.setAudioSource(DEFAULT_AUDIO_SOURCE)
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val captureConfig = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                        .build()
                    audioRecordBuilder.setAudioPlaybackCaptureConfig(captureConfig)
                } else {
                    error("AudioPlaybackCapture API is available on Android 10+")
                }
            }
            @SuppressLint("MissingPermission")
            val audioRecord = audioRecordBuilder
                .setAudioFormat(params.audioFormat)
                .setBufferSizeInBytes(realBuffer)
                .build()
            audioRecordRef = audioRecord
            audioRecord.startRecording()
            check(audioRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                "AudioRecord cant start recording, is audio input captured by another app?"
            }
            Log.d(TAG, "AudioRecord started")
            val startAnchor = Clock.System.now()
            val frameCount = params.chunkFrameCount
            var nextFrameIndex = 0L

            while (true) {
                val pcmChunk = ByteArray(params.chunkSize).apply {
                    val read = audioRecord.read(
                        this,
                        0,
                        this.size,
                        AudioRecord.READ_BLOCKING
                    )
                    check(read >= 0) { "AudioRecord returned error code ($read)" }
                    check(read == size) { "AudioRecord read $read bytes, expected $size" }
                    soundLevelMeter.processNewChunk(this.toShortArray())
                }
                val chunk = PcmChunk(
                    data = pcmChunk,
                    audioFormat = params.audioFormat,
                    firstFrameIndex = nextFrameIndex,
                    anchorInstant = startAnchor,
                )
                nextFrameIndex += frameCount
                emit(Result.success(chunk))
                yield()
            }
        } finally {
            audioRecordRef?.release()
            Log.d(TAG, "AudioRecord released")
        }
    }
        .catch { cause ->
            Log.e(TAG, "Error during audio recording", cause)
            emit(Result.failure(cause))
        }
        .shareIn(
            scope = CoroutineScope(AudioRecordDispatcher + SupervisorJob()),
            started = SharingStarted.WhileSubscribed(RECORDER_SHARING_TIMEOUT_MS),
            replay = 0
        )


    companion object {
        private const val DEFAULT_AUDIO_SOURCE = MediaRecorder.AudioSource.MIC
        private const val RECORDER_SHARING_TIMEOUT_MS = 0L
    }
}
