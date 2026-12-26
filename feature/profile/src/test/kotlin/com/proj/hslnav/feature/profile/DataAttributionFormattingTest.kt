package com.proj.hslnav.feature.profile

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DataAttributionFormattingTest {
    private val helsinkiZone = ZoneId.of("Europe/Helsinki")

    @Test
    fun formatTransitDataTimestamp_includesDateAndHelsinkiLocalTime() {
        // 12:30 UTC in December (EET, UTC+2) is 14:30 / 2:30 PM in Europe/Helsinki.
        val epochMillis = Instant.parse("2026-12-26T12:30:00Z").toEpochMilli()
        val formatted = formatTransitDataTimestamp(
            epochMillis = epochMillis,
            zoneId = helsinkiZone,
            locale = Locale.US,
        )

        assertTrue("Expected 'Dec 26' in '$formatted'", formatted.contains("Dec 26"))
        assertTrue("Expected year '2026' in '$formatted'", formatted.contains("2026"))
        assertTrue(
            "Expected Helsinki local time '2:30' or '14:30' in '$formatted'",
            formatted.contains("2:30") || formatted.contains("14:30"),
        )
    }

    @Test
    fun formatBundledSnapshotDateTime_includesDateAndTimeAndConvertsZone() {
        val helsinkiFormatted = formatBundledSnapshotDateTime(
            feedVersion = "2026-12-22 05:11:28",
            targetZoneId = helsinkiZone,
            locale = Locale.US,
        )
        assertTrue("Expected 'Dec 22' in '$helsinkiFormatted'", helsinkiFormatted.contains("Dec 22"))
        assertTrue("Expected '2026' in '$helsinkiFormatted'", helsinkiFormatted.contains("2026"))
        assertTrue(
            "Expected Helsinki time '5:11' or '05:11' in '$helsinkiFormatted'",
            helsinkiFormatted.contains("5:11") || helsinkiFormatted.contains("05:11"),
        )

        // 05:11 Europe/Helsinki (UTC+2 in December) is 03:11 UTC.
        val utcFormatted = formatBundledSnapshotDateTime(
            feedVersion = "2026-12-22 05:11:28",
            targetZoneId = ZoneOffset.UTC,
            locale = Locale.US,
        )
        assertTrue(
            "Expected UTC time '3:11' or '03:11' in '$utcFormatted'",
            utcFormatted.contains("3:11") || utcFormatted.contains("03:11"),
        )

        assertEquals(
            "custom-snapshot",
            formatBundledSnapshotDateTime("custom-snapshot", helsinkiZone, Locale.US),
        )
    }

    @Test
    fun resolveCreditYear_usesLiveTimestampElseBundledSnapshotElseDefault() {
        val live2027Millis = Instant.parse("2027-03-15T10:00:00Z").toEpochMilli()
        assertEquals(2027, resolveCreditYear(live2027Millis, "2026-12-22 05:11:28", helsinkiZone))
        assertEquals(2026, resolveCreditYear(null, "2026-12-22 05:11:28", helsinkiZone))
        assertEquals(2025, resolveCreditYear(null, "2025-06-01", helsinkiZone))
        assertEquals(2026, resolveCreditYear(null, "invalid", helsinkiZone))
    }
}
