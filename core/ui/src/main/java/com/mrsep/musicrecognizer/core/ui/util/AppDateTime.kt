package com.mrsep.musicrecognizer.core.ui.util

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.core.content.ContextCompat
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Formatter
import java.util.Locale

val LocalTimeZone = compositionLocalOf { ZoneId.systemDefault() }
val LocalToday = compositionLocalOf { LocalDate.now(ZoneId.systemDefault()) }
val LocalIs24Hour = compositionLocalOf { localePrefers24Hour(Locale.getDefault()) }

private data class AppDateTime(
    val zone: ZoneId,
    val today: LocalDate,
    val is24Hour: Boolean,
)

@Composable
fun ProvideAppDateTime(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var dateTime by remember {
        val zone = ZoneId.systemDefault()
        mutableStateOf(
            AppDateTime(
                zone = zone,
                today = LocalDate.now(zone),
                is24Hour = DateFormat.is24HourFormat(context),
            )
        )
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val zone = zoneFromBroadcast(intent)
                dateTime = AppDateTime(
                    zone = zone,
                    today = LocalDate.now(zone),
                    is24Hour = DateFormat.is24HourFormat(context),
                )
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    CompositionLocalProvider(
        LocalTimeZone provides dateTime.zone,
        LocalToday provides dateTime.today,
        LocalIs24Hour provides dateTime.is24Hour,
        content = content,
    )
}

@Composable
@ReadOnlyComposable
fun formatRelativeToToday(instant: Instant): String {
    return formatRelativeToToday(
        instant = instant,
        today = LocalToday.current,
        zone = LocalTimeZone.current,
        locale = LocalLocale.current.platformLocale,
        context = LocalContext.current,
        is24Hour = LocalIs24Hour.current,
    )
}


@Composable
@ReadOnlyComposable
fun formatMediumDateTime(instant: Instant): String {
    val locale = LocalLocale.current.platformLocale
    val zone = LocalTimeZone.current
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(locale)
        .withZone(zone)
        .format(instant)
}

private fun formatRelativeToToday(
    instant: Instant,
    today: LocalDate,
    zone: ZoneId,
    locale: Locale,
    context: Context,
    is24Hour: Boolean,
): String {
    val flags = relativeDateTimeFlags(instant, today, zone)//.withHourCycle(is24Hour)
    // DateUtils formats with Locale.getDefault(); the Formatter locale is not read.
    // DateUtils automatically respects the user's system settings regarding the 24-hour time format.
    return DateUtils.formatDateRange(
        context,
        Formatter(locale),
        instant.toEpochMilli(),
        instant.toEpochMilli(),
        flags,
        zone.id,
    ).toString()
}

private fun relativeDateTimeFlags(instant: Instant, today: LocalDate, zone: ZoneId): Int {
    val date = instant.atZone(zone).toLocalDate()
    return when {
        date == today -> DateUtils.FORMAT_SHOW_TIME
        date.year == today.year -> DateUtils.FORMAT_ABBREV_ALL or DateUtils.FORMAT_NO_YEAR
        else -> DateUtils.FORMAT_ABBREV_ALL
    }
}

// Intent.EXTRA_TIMEZONE was declared in API 30, but this extra has shipped since API 1.
@SuppressLint("NewApi", "InlinedApi")
private fun zoneFromBroadcast(intent: Intent): ZoneId {
    val id = if (intent.action == Intent.ACTION_TIMEZONE_CHANGED) {
        intent.getStringExtra(Intent.EXTRA_TIMEZONE)
    } else {
        null
    }
    if (id == null) return ZoneId.systemDefault()
    return try {
        ZoneId.of(id, ZoneId.SHORT_IDS)
    } catch (_: DateTimeException) {
        ZoneId.systemDefault()
    }
}

@Suppress("DEPRECATION")
private fun Int.withHourCycle(is24Hour: Boolean): Int {
    if ((this and DateUtils.FORMAT_SHOW_TIME) == 0) return this
    return this or if (is24Hour) DateUtils.FORMAT_24HOUR else DateUtils.FORMAT_12HOUR
}

private fun localePrefers24Hour(locale: Locale): Boolean {
    val pattern = DateTimeFormatterBuilder.getLocalizedDateTimePattern(
        null,
        FormatStyle.SHORT,
        IsoChronology.INSTANCE,
        locale,
    )
    return pattern.indexOf('H') >= 0 || pattern.indexOf('k') >= 0
}
