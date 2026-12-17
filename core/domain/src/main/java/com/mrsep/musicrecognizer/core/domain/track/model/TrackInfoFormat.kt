package com.mrsep.musicrecognizer.core.domain.track.model

/**
 * Joins [title] and [artist] into a single line, used when copying or sharing track info.
 * By default produces "Title - Artist", or "Artist - Title" if [artistFirst] is true.
 */
fun formatTitleAndArtist(title: String, artist: String, artistFirst: Boolean): String {
    return if (artistFirst) "$artist - $title" else "$title - $artist"
}

fun Track.formatTitleAndArtist(artistFirst: Boolean): String {
    return formatTitleAndArtist(title, artist, artistFirst)
}
