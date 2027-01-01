package com.mrsep.musicrecognizer.feature.recognition.car

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Recognition time shown next to the artist in Android Auto, so the driver can tell
 * when a song was heard. Unlike the library, the car always includes the time of day.
 */
internal object CarTimestamp {

    private const val SEPARATOR = " · "

    /**
     * Returns a skeleton for [android.text.format.DateFormat.getBestDateTimePattern]:
     * only the time for today, day and month for this year, the full date otherwise.
     */
    fun skeleton(instant: Instant, today: LocalDate, zone: ZoneId, is24Hour: Boolean): String {
        val date = instant.atZone(zone).toLocalDate()
        val time = if (is24Hour) "Hm" else "hm"
        return when {
            date == today -> time
            date.year == today.year -> "dMMM$time"
            else -> "dMMMy$time"
        }
    }

    fun withArtist(artist: String, timestamp: String): String = artist + SEPARATOR + timestamp
}
