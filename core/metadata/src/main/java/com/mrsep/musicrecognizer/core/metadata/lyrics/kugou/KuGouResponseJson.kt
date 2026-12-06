package com.mrsep.musicrecognizer.core.metadata.lyrics.kugou

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class KuGouSearchResponseJson(
    @SerialName("candidates")
    val candidates: List<KuGouCandidateJson> = emptyList(),
)

@Serializable
internal data class KuGouCandidateJson(
    @SerialName("id")
    val id: String? = null,
    @SerialName("accesskey")
    val accessKey: String? = null,
    @SerialName("duration")
    val duration: Long? = null,
)

@Serializable
internal data class KuGouDownloadResponseJson(
    @SerialName("status")
    val status: Int? = null,
    @SerialName("content")
    val content: String? = null,
)
