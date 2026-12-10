package com.mrsep.musicrecognizer.feature.recognition.car

import kotlin.math.roundToInt

/**
 * Renders the microphone level as a horizontal text meter, because Android Auto
 * doesn't let media apps draw anything on the now-playing screen.
 * Block element glyphs of varying height render flat in the car font, so the meter uses squares.
 */
internal object CarSoundMeter {

    const val SEGMENTS = 10

    /** Number of recent samples whose peak is shown, which keeps the meter from flickering. */
    const val PEAK_WINDOW = 4

    private const val FILLED = '■'
    private const val EMPTY = '□'

    /** Shows the peak of the latest [PEAK_WINDOW] normalized levels (0..1). */
    fun render(levels: List<Float>): String {
        val peak = levels.takeLast(PEAK_WINDOW).maxOrNull() ?: 0f
        val filled = (peak.coerceIn(0f, 1f) * SEGMENTS).roundToInt()
        return FILLED.toString().repeat(filled) + EMPTY.toString().repeat(SEGMENTS - filled)
    }
}
