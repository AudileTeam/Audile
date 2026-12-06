package com.mrsep.musicrecognizer.core.metadata.lyrics.paxsenix

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class ITunesSearchResponseJson(
    @SerialName("results")
    val results: List<ITunesSongJson> = emptyList(),
)

@Serializable
internal data class ITunesSongJson(
    @SerialName("trackId")
    val trackId: Long? = null,
    @SerialName("trackName")
    val trackName: String? = null,
    @SerialName("artistName")
    val artistName: String? = null,
    @SerialName("collectionName")
    val collectionName: String? = null,
    @SerialName("trackTimeMillis")
    val trackTimeMillis: Long? = null,
)

@Serializable
internal data class PaxsenixLyricsResponseJson(
    @SerialName("cached_at")
    val cachedAt: String? = null,
    @SerialName("type")
    val type: String? = null,
    @SerialName("content")
    val content: List<PaxsenixLyricsLineJson> = emptyList(),
    @SerialName("lyrics")
    val lyrics: List<PaxsenixLyricsLineJson> = emptyList(),
    @SerialName("elrc")
    val elrc: String? = null,
    @SerialName("elrcMultiPerson")
    val elrcMultiPerson: String? = null,
    @SerialName("lrc")
    val lrc: String? = null,
    @SerialName("plain")
    val plain: String? = null,
)

@Serializable
internal data class PaxsenixLyricsLineJson(
    @SerialName("timestamp")
    val timestamp: Long = 0,
    @SerialName("text")
    val text: List<PaxsenixLyricWordJson> = emptyList(),
    @SerialName("backgroundText")
    val backgroundText: List<PaxsenixLyricWordJson> = emptyList(),
    @SerialName("agent")
    val agent: String? = null,
    @SerialName("key")
    val key: String? = null,
    @SerialName("sectionBegin")
    val sectionBegin: Long? = null,
)

@Serializable
internal data class PaxsenixLyricWordJson(
    @SerialName("text")
    val text: String = "",
    @SerialName("part")
    val part: Boolean = false,
)
