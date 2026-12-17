package com.mrsep.musicrecognizer.feature.recognition.car

import org.junit.Assert.assertEquals
import org.junit.Test

class CarSoundMeterTest {

    @Test
    fun `silence and empty history render an empty meter`() {
        assertEquals("□□□□□□□□□□", CarSoundMeter.render(emptyList()))
        assertEquals("□□□□□□□□□□", CarSoundMeter.render(listOf(0f, 0f)))
    }

    @Test
    fun `full level fills the meter and out of range values are clamped`() {
        assertEquals("■■■■■■■■■■", CarSoundMeter.render(listOf(1f)))
        assertEquals("■■■■■■■■■■", CarSoundMeter.render(listOf(3f)))
        assertEquals("□□□□□□□□□□", CarSoundMeter.render(listOf(-1f)))
    }

    @Test
    fun `meter shows the peak of the recent samples`() {
        assertEquals("■■■■■■□□□□", CarSoundMeter.render(listOf(0.2f, 0.6f, 0.1f)))
    }

    @Test
    fun `old peaks outside the window are ignored`() {
        val levels = listOf(1f) + List(CarSoundMeter.PEAK_WINDOW) { 0.3f }
        assertEquals("■■■□□□□□□□", CarSoundMeter.render(levels))
    }
}
