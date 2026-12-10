package com.mrsep.musicrecognizer.feature.recognition.car

import org.junit.Assert.assertEquals
import org.junit.Test

class CarSoundMeterTest {

    @Test
    fun `levels map to lowest and highest bar and clamp out of range values`() {
        assertEquals('▁', CarSoundMeter.bar(0f))
        assertEquals('█', CarSoundMeter.bar(1f))
        assertEquals('▁', CarSoundMeter.bar(-0.5f))
        assertEquals('█', CarSoundMeter.bar(3f))
    }

    @Test
    fun `render pads short history with silence on the left`() {
        assertEquals("▁▁▁▁▁▁▁▁▁▁▁█", CarSoundMeter.render(listOf(1f)))
    }

    @Test
    fun `render keeps only the latest levels`() {
        val levels = List(20) { 0f } + List(CarSoundMeter.HISTORY_SIZE) { 1f }
        assertEquals("█".repeat(CarSoundMeter.HISTORY_SIZE), CarSoundMeter.render(levels))
    }

    @Test
    fun `empty history renders as silence`() {
        assertEquals("▁".repeat(CarSoundMeter.HISTORY_SIZE), CarSoundMeter.render(emptyList()))
    }
}
