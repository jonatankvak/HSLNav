package com.helstop.feature.profile

import com.helstop.core.model.TransitDataFreshness
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.FormatStyle
import java.util.Locale

private const val DEFAULT_CREDIT_YEAR = 2026
private val HELSINKI_ZONE: ZoneId = ZoneId.of("Europe/Helsinki")
private val GTFS_FEED_VERSION_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

/** How current the stops are, short enough for a row: *Stops updated today, 09:12*. */
internal fun stopsDateSummary(
    freshness: TransitDataFreshness,
    nowEpochMillis: Long,
    zoneId: ZoneId,
    locale: Locale,
): String {
    val receivedAt = freshness.latestTransitDataReceivedAtEpochMillis
        ?: return "Stops from ${formatBundledSnapshotDate(freshness.bundledSnapshotFeedVersion, zoneId, locale)}"
    val received = Instant.ofEpochMilli(receivedAt).atZone(zoneId)
    val today = Instant.ofEpochMilli(nowEpochMillis).atZone(zoneId).toLocalDate()
    return if (received.toLocalDate() == today) {
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(received)
        "Stops updated today, $time"
    } else {
        "Stops updated ${formatTransitDataTimestamp(receivedAt, zoneId, locale)}"
    }
}

/** The same as [stopsDateSummary] in full, with the date and time that the data license asks for. */
internal fun stopsDateDescription(freshness: TransitDataFreshness, zoneId: ZoneId, locale: Locale): String {
    val receivedAt = freshness.latestTransitDataReceivedAtEpochMillis
    return if (receivedAt != null) {
        "Stops updated ${formatTransitDataTimestamp(receivedAt, zoneId, locale)}."
    } else {
        "These stops came with the app and are from " +
            "${formatBundledSnapshotDate(freshness.bundledSnapshotFeedVersion, zoneId, locale)}. " +
            "New ones load when you are online."
    }
}

internal fun formatTransitDataTimestamp(epochMillis: Long, zoneId: ZoneId, locale: Locale): String = DateTimeFormatter
    .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    .withLocale(locale)
    .withZone(zoneId)
    .format(Instant.ofEpochMilli(epochMillis))

internal fun formatBundledSnapshotDate(feedVersion: String, zoneId: ZoneId, locale: Locale): String {
    val parsed = parseFeedVersionDateTime(feedVersion) ?: return feedVersion
    return DateTimeFormatter
        .ofLocalizedDate(FormatStyle.MEDIUM)
        .withLocale(locale)
        .format(parsed.atZone(HELSINKI_ZONE).withZoneSameInstant(zoneId))
}

internal fun resolveCreditYear(epochMillis: Long?, bundledFeedVersion: String, zoneId: ZoneId): Int {
    if (epochMillis != null) {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).year
    }
    return parseFeedVersionDateTime(bundledFeedVersion)?.year
        ?: try {
            LocalDate.parse(bundledFeedVersion).year
        } catch (_: DateTimeParseException) {
            DEFAULT_CREDIT_YEAR
        }
}

private fun parseFeedVersionDateTime(feedVersion: String): LocalDateTime? =
    try {
        LocalDateTime.parse(feedVersion, GTFS_FEED_VERSION_FORMATTER)
    } catch (_: DateTimeParseException) {
        try {
            LocalDateTime.parse(feedVersion)
        } catch (_: DateTimeParseException) {
            null
        }
    }
