package com.proj.hslnav.feature.profile

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.TransitDataFreshness
import com.proj.hslnav.core.testing.fixtures.samplePopulatedPlayerProgression
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DataAttributionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun liveTransitData_showsDigitransitHslCreditTimestampMapCreditsAndSitsAboveReset() {
        val catalogMillis = Instant.parse("2026-12-25T10:15:00Z").toEpochMilli()
        val nearbyMillis = Instant.parse("2026-12-26T14:45:00Z").toEpochMilli()
        val freshness = TransitDataFreshness(
            latestTransitDataReceivedAtEpochMillis = nearbyMillis,
            modeStopCatalogReceivedAtEpochMillis = catalogMillis,
            nearbyTransitReceivedAtEpochMillis = nearbyMillis,
        )
        val expectedTimestamp = formatTransitDataTimestamp(nearbyMillis)
        val expectedCatalogTimestamp = formatTransitDataTimestamp(catalogMillis)
        val openedUrls = mutableListOf<String>()

        composeRule.setContent {
            HslNavTheme {
                ProfileScreen(
                    uiState = ProfileUiState.Content(samplePopulatedPlayerProgression()),
                    resetFailed = false,
                    onResetProgress = {},
                    dataFreshness = freshness,
                    onOpenUrl = { url ->
                        openedUrls += url
                        true
                    },
                )
            }
        }

        composeRule.onNodeWithText("Data & map credits").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Live transit data © Digitransit 2026", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("snapshot © HSL 2026", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Transit data received: $expectedTimestamp").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(
            "Mode stop catalogs (most recently updated): $expectedCatalogTimestamp",
            substring = true,
        ).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("live vehicle", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Map tiles by OpenFreeMap, © OpenMapTiles", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Rendered with MapLibre", substring = true).performScrollTo().assertIsDisplayed()

        val linkRows = listOf(
            "Digitransit Terms of Use" to DIGITRANSIT_TERMS_URL,
            "CC BY 4.0 License" to CC_BY_4_0_URL,
            "OpenFreeMap" to OPEN_FREE_MAP_URL,
            "OpenMapTiles" to OPEN_MAP_TILES_URL,
            "OpenStreetMap contributors" to OPEN_STREET_MAP_COPYRIGHT_URL,
        )

        linkRows.forEach { (label, _) ->
            composeRule.onNode(hasText(label) and hasStateDescription("Opens in browser") and hasClickAction())
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
                .performClick()
        }

        assertEquals(linkRows.map { it.second }, openedUrls)

        // Reset all progress must stay at the very end of Profile per DESIGN.md §7.4.
        val creditsBounds = composeRule.onNodeWithText("Data & map credits").getUnclippedBoundsInRoot()
        val resetBounds = composeRule.onNodeWithText("Reset all progress").performScrollTo().getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Data & map credits (${creditsBounds.bottom}) above Reset all progress (${resetBounds.top})",
            creditsBounds.bottom < resetBounds.top,
        )
    }

    @Test
    fun bundledOnlyFallback_showsSnapshotDateTimeWhenLiveDataNotFetchedYet() {
        val freshness = TransitDataFreshness()
        val expectedSnapshot = formatBundledSnapshotDateTime(freshness.bundledSnapshotFeedVersion)

        composeRule.setContent {
            HslNavTheme {
                ProfileScreen(
                    uiState = ProfileUiState.Content(samplePopulatedPlayerProgression()),
                    resetFailed = false,
                    onResetProgress = {},
                    dataFreshness = freshness,
                )
            }
        }

        composeRule.onNodeWithText(
            "Transit data received: Bundled HSL GTFS snapshot ($expectedSnapshot) — live data not yet fetched",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun unknownOrUnavailableFreshness_omitsReceivedLineWithoutFalselyClaimingNotFetched() {
        composeRule.setContent {
            HslNavTheme {
                DataAttributionSection(
                    dataFreshness = null,
                    onOpenUrl = { true },
                )
            }
        }

        composeRule.onNodeWithText("Data & map credits").assertIsDisplayed()
        composeRule.onNodeWithText("Transit data received:", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("live data not yet fetched", substring = true).assertDoesNotExist()
        composeRule.onNode(hasText("OpenMapTiles") and hasStateDescription("Opens in browser") and hasClickAction())
            .assertIsDisplayed()
        composeRule.onNodeWithText("Map tiles by OpenFreeMap, © OpenMapTiles", substring = true).assertIsDisplayed()
    }

    @Test
    fun unavailableBrowser_showsPoliteErrorWithoutCrashing() {
        composeRule.setContent {
            HslNavTheme {
                DataAttributionSection(
                    dataFreshness = TransitDataFreshness(),
                    onOpenUrl = { false },
                )
            }
        }

        composeRule.onNode(hasText("CC BY 4.0 License") and hasClickAction()).performClick()
        composeRule.onNodeWithText(
            "No browser app could open $CC_BY_4_0_URL.",
        ).assertIsDisplayed()
    }

    @Test
    fun compactPhoneWidth_rendersAttributionAndAccessibleTouchTargets() {
        val receivedMillis = Instant.parse("2026-12-26T18:05:00Z").toEpochMilli()
        val freshness = TransitDataFreshness(
            latestTransitDataReceivedAtEpochMillis = receivedMillis,
            nearbyTransitReceivedAtEpochMillis = receivedMillis,
        )

        composeRule.setContent {
            HslNavTheme {
                Box(modifier = Modifier.width(320.dp)) {
                    DataAttributionSection(
                        dataFreshness = freshness,
                        onOpenUrl = { true },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Data & map credits").assertIsDisplayed()
        listOf(
            "Digitransit Terms of Use",
            "CC BY 4.0 License",
            "OpenFreeMap",
            "OpenMapTiles",
            "OpenStreetMap contributors",
        ).forEach { label ->
            composeRule.onNode(hasText(label) and hasStateDescription("Opens in browser") and hasClickAction())
                .assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp)
        }
    }

    @Test
    fun openExternalUrl_catchesActivityNotFoundExceptionSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val result = openExternalUrl(
            context = context,
            url = CC_BY_4_0_URL,
            launcher = { _, _ -> throw ActivityNotFoundException("No browser installed") },
        )

        assertFalse(result)
        assertTrue(
            openExternalUrl(
                context = context,
                url = CC_BY_4_0_URL,
                launcher = { _, _ -> },
            ),
        )
    }
}
