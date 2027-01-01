package com.helstop.feature.profile

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.model.TransitDataFreshness
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val NO_BROWSER = "No app on this phone can open this link."

class DataCreditsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val freshness = TransitDataFreshness(
        latestTransitDataReceivedAtEpochMillis = Instant.parse("2027-01-02T07:12:00Z").toEpochMilli(),
    )
    private val openedUrls = mutableListOf<String>()
    private var timesClosed = 0

    @Test
    fun everySourceIsCreditedWithALink() {
        showScreen(freshness)

        composeRule.onNodeWithText("licensed under CC BY 4.0", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(stopsDateDescription(freshness, ZoneId.systemDefault(), Locale.getDefault()))
            .assertIsDisplayed()
        composeRule.onNodeWithText("© Digitransit 2027 · © HSL 2026").assertExists()
        composeRule.onNodeWithText("© OpenStreetMap contributors · ODbL").assertExists()
        composeRule.onNodeWithText("Map drawn with MapLibre.").performScrollTo().assertIsDisplayed()

        val links = listOf(
            "Digitransit Terms of Use" to DIGITRANSIT_TERMS_URL,
            "CC BY 4.0 License" to CC_BY_4_0_URL,
            "OpenFreeMap" to OPEN_FREE_MAP_URL,
            "OpenMapTiles" to OPEN_MAP_TILES_URL,
            "OpenStreetMap contributors" to OPEN_STREET_MAP_COPYRIGHT_URL,
        )
        links.forEach { (title, _) -> link(title).performScrollTo().assertHeightIsAtLeast(48.dp).performClick() }
        assertEquals(links.map { it.second }, openedUrls)

        composeRule.onNodeWithContentDescription("Back").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, timesClosed)
    }

    @Test
    fun anUnknownDate_isLeftOut() {
        showScreen(freshness = null)
        link("OpenMapTiles").assertExists()
        composeRule.onNodeWithText("Stops updated", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("came with the app", substring = true).assertDoesNotExist()
    }

    @Test
    fun withoutABrowser_theMessageIsBelowTheLinkThatWasTapped() {
        showScreen(freshness, canOpen = false)
        composeRule.onNodeWithText(NO_BROWSER).assertDoesNotExist()

        link("OpenFreeMap").performScrollTo().performClick()
        val message = composeRule.onNodeWithText(NO_BROWSER).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(link("OpenFreeMap").getUnclippedBoundsInRoot().bottom <= message.top)
        assertTrue(message.bottom <= link("OpenMapTiles").getUnclippedBoundsInRoot().top)
    }

    @Test
    fun withTheLargestText_everythingCanBeReached() {
        showScreen(freshness, fontScale = 2f)
        link("OpenStreetMap contributors").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Map drawn with MapLibre.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed()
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

    private fun link(title: String) =
        composeRule.onNode(hasText(title) and hasStateDescription("Opens in browser") and hasClickAction())

    private fun showScreen(freshness: TransitDataFreshness?, canOpen: Boolean = true, fontScale: Float = 1f) =
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                HelStopTheme {
                    DataCreditsScreen(
                        dataFreshness = freshness,
                        onOpenUrl = { url ->
                            openedUrls += url
                            canOpen
                        },
                        onBack = { timesClosed++ },
                    )
                }
            }
        }
}
