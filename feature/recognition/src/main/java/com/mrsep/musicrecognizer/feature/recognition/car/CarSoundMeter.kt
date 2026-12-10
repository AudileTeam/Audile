package com.mrsep.musicrecognizer.feature.recognition.car

import kotlin.math.roundToInt

/**
 * Renders the microphone level as a short text waveform, because Android Auto
 * doesn't let media apps draw anything on the now-playing screen.
 */
internal object CarSoundMeter {

    private const val BARS = "▁▂▃▄▅▆▇█"
    const val HISTORY_SIZE = 12

    /** Maps a normalized level (0..1) to a block character. */
    fun bar(level: Float): Char {
        val index = (level.coerceIn(0f, 1f) * (BARS.length - 1)).roundToInt()
        return BARS[index]
    }

    /** The most recent [HISTORY_SIZE] levels, oldest first, padded with silence on the left. */
    fun render(levels: List<Float>): String = levels
        .takeLast(HISTORY_SIZE)
        .map(::bar)
        .joinToString("")
        .padStart(HISTORY_SIZE, BARS.first())
}
