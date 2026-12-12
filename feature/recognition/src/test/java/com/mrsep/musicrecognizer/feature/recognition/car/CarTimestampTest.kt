package com.mrsep.musicrecognizer.feature.recognition.car

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CarTimestampTest {

    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 12, 12)

    @Test
    fun `today shows only the time`() {
        val instant = Instant.parse("2026-12-12T13:43:00Z")
        assertEquals("Hm", CarTimestamp.skeleton(instant, today, zone, is24Hour = true))
        assertEquals("hm", CarTimestamp.skeleton(instant, today, zone, is24Hour = false))
    }

    @Test
    fun `earlier this year adds day and month`() {
        val instant = Instant.parse("2026-12-10T18:55:00Z")
        assertEquals("dMMMHm", CarTimestamp.skeleton(instant, today, zone, is24Hour = true))
    }

    @Test
    fun `previous year adds the year`() {
        val instant = Instant.parse("2025-12-24T20:00:00Z")
        assertEquals("dMMMyHm", CarTimestamp.skeleton(instant, today, zone, is24Hour = true))
    }

    @Test
    fun `day boundary follows the local time zone`() {
        // 23:30 UTC on Dec 11 is already Dec 12 in Berlin
        val instant = Instant.parse("2026-12-11T23:30:00Z")
        assertEquals("Hm", CarTimestamp.skeleton(instant, today, zone, is24Hour = true))
    }

    @Test
    fun `timestamp follows the artist`() {
        assertEquals("Coldplay · 14:43", CarTimestamp.withArtist("Coldplay", "14:43"))
    }
}
