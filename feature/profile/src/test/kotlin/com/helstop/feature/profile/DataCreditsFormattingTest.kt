package com.helstop.feature.profile

import com.helstop.core.model.TransitDataFreshness
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class DataCreditsFormattingTest {
    private val helsinkiZone = ZoneId.of("Europe/Helsinki")

    @Test
    fun stopsDate_saysTodayOnlyOnTheSameDayInTheZoneOfThePhone() {
        // 22:30 UTC is already the next day in Helsinki.
        val received = Instant.parse("2027-01-01T22:30:00Z")
        val freshness = TransitDataFreshness(latestTransitDataReceivedAtEpochMillis = received.toEpochMilli())

        assertEquals("Stops updated today, 00:30", summary(freshness, now = "2027-01-02T08:00:00Z"))
        assertEquals("Stops updated 2 Jan 2027, 00:30", summary(freshness, now = "2027-01-02T22:00:00Z"))
        assertEquals("Stops updated 2 Jan 2027, 00:30.", stopsDateDescription(freshness, helsinkiZone, Locale.UK))
    }

    @Test
    fun stopsDate_isTheOneOfTheBundledStopsUntilNewOnesLoad() {
        val freshness = TransitDataFreshness(bundledSnapshotFeedVersion = "2026-12-22 05:11:28")

        assertEquals("Stops from 22 Dec 2026", summary(freshness, now = "2027-01-02T08:00:00Z"))
        assertEquals(
            "These stops came with the app and are from 22 Dec 2026. New ones load when you are online.",
            stopsDateDescription(freshness, helsinkiZone, Locale.UK),
        )
    }

    @Test
    fun formatBundledSnapshotDate_convertsTheZoneAndKeepsWhatItCannotRead() {
        // 01:11 Europe/Helsinki (UTC+2 in December) is still the day before in UTC.
        assertEquals(
            "21 Dec 2026",
            formatBundledSnapshotDate("2026-12-22 01:11:28", ZoneOffset.UTC, Locale.UK),
        )
        assertEquals("custom-snapshot", formatBundledSnapshotDate("custom-snapshot", helsinkiZone, Locale.UK))
    }

    @Test
    fun resolveCreditYear_usesLiveTimestampElseBundledSnapshotElseDefault() {
        val live2027Millis = Instant.parse("2027-03-15T10:00:00Z").toEpochMilli()
        assertEquals(2027, resolveCreditYear(live2027Millis, "2026-12-22 05:11:28", helsinkiZone))
        assertEquals(2026, resolveCreditYear(null, "2026-12-22 05:11:28", helsinkiZone))
        assertEquals(2025, resolveCreditYear(null, "2025-06-01", helsinkiZone))
        assertEquals(2026, resolveCreditYear(null, "invalid", helsinkiZone))
    }

    private fun summary(freshness: TransitDataFreshness, now: String) =
        stopsDateSummary(freshness, Instant.parse(now).toEpochMilli(), helsinkiZone, Locale.UK)
}
