package com.mrsep.musicrecognizer.feature.recognition.presentation.model

import androidx.compose.runtime.Immutable
import com.mrsep.musicrecognizer.core.domain.recognition.model.EnqueuedRecognition
import com.mrsep.musicrecognizer.core.domain.recognition.model.RecognitionWorkStatus
import java.io.File
import java.time.Instant

@Immutable
internal data class EnqueuedRecognitionUi(
    val id: Int,
    val title: String,
    val creationDate: Instant,
    val recordingFile: File,
    val status: RecognitionWorkStatus,
    val result: RemoteRecognitionResultUi?,
)

internal fun EnqueuedRecognition.toUi() = EnqueuedRecognitionUi(
    id = id,
    title = title,
    creationDate = creationDate,
    recordingFile = sampleFile,
    status = workStatus,
    result = result?.toUi(),
)
