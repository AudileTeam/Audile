package com.mrsep.musicrecognizer.feature.library.presentation.model

import com.mrsep.musicrecognizer.core.domain.track.model.TrackPreview
import java.time.Instant
import javax.annotation.concurrent.Immutable

@Immutable
internal data class TrackUi(
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val artworkThumbUrl: String?,
    val recognitionDate: Instant,
    val isViewed: Boolean,
)

internal fun TrackPreview.toUi() = TrackUi(
    id = id,
    title = title,
    artist = artist,
    album = album,
    artworkThumbUrl = artworkThumbUrl ?: artworkUrl,
    recognitionDate = recognitionDate,
    isViewed = isViewed,
)
