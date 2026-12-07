package com.mrsep.musicrecognizer.core.domain.preferences

import com.mrsep.musicrecognizer.core.domain.track.model.LyricsSource

data class LyricsSourcePreference(
    val source: LyricsSource,
    val enabled: Boolean,
) {
    companion object {
        val defaultOrder: List<LyricsSourcePreference> =
            LyricsSource.entries.map { LyricsSourcePreference(it, enabled = true) }

        /** Sources missing from [stored] are appended enabled. */
        fun normalize(stored: List<LyricsSourcePreference>): List<LyricsSourcePreference> {
            val seen = mutableSetOf<LyricsSource>()
            val kept = stored.filter { seen.add(it.source) }
            val missing = LyricsSource.entries
                .filter { it !in seen }
                .map { LyricsSourcePreference(it, enabled = true) }
            return kept + missing
        }
    }
}
