package com.helstop.feature.journey

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLocale
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Dates and times of **Journeys** in the order and words of the player's [locale]. */
internal class JourneyDates(private val locale: Locale, private val zoneId: ZoneId) {
    private val day = pattern("dMMM")
    private val month = pattern("LLLLyyyy")
    private val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zoneId)

    /** *1 Jan* */
    fun day(epochMillis: Long): String = day.format(Instant.ofEpochMilli(epochMillis))

    /** *January 2027* */
    fun month(epochMillis: Long): String = month.format(Instant.ofEpochMilli(epochMillis))

    /** *14:10* */
    fun time(epochMillis: Long): String = time.format(Instant.ofEpochMilli(epochMillis))

    private fun pattern(skeleton: String): DateTimeFormatter =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).withZone(zoneId)
}

@Composable
internal fun rememberJourneyDates(): JourneyDates {
    val locale = LocalLocale.current.platformLocale
    val zoneId = ZoneId.systemDefault()
    return remember(locale, zoneId) { JourneyDates(locale, zoneId) }
}

internal fun journeyDuration(millis: Long): String {
    val minutes = (millis / MillisPerMinute).coerceAtLeast(1)
    val hours = minutes / MinutesPerHour
    return if (hours == 0L) "$minutes min" else "$hours h ${minutes % MinutesPerHour} min"
}

private const val MillisPerMinute = 60_000L
private const val MinutesPerHour = 60L
