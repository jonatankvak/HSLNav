package com.helstop.feature.profile

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.helstop.core.designsystem.HelStopDimens
import com.helstop.core.designsystem.HelStopIcons
import com.helstop.core.designsystem.HelStopSettingRow
import com.helstop.core.designsystem.HelStopTheme
import com.helstop.core.model.TransitDataFreshness
import java.time.ZoneId

internal const val DATA_CREDITS_TITLE = "Map and data credits"

internal const val DIGITRANSIT_TERMS_URL = "https://digitransit.fi/en/developers/apis/7-terms-of-use/"
internal const val CC_BY_4_0_URL = "https://creativecommons.org/licenses/by/4.0/"
internal const val OPEN_FREE_MAP_URL = "https://openfreemap.org"
internal const val OPEN_MAP_TILES_URL = "https://www.openmaptiles.org/"
internal const val OPEN_STREET_MAP_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"

@Composable
internal fun DataCreditsRoute(
    viewModel: ProfileViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dataFreshness by viewModel.dataFreshness.collectAsStateWithLifecycle()
    val context = LocalContext.current
    DataCreditsScreen(
        dataFreshness = dataFreshness,
        onOpenUrl = { url -> openExternalUrl(context, url) },
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * Credits everyone whose data the app shows, as their licenses ask for.
 *
 * @param dataFreshness null while it is not known how current the stops are.
 * @param onOpenUrl returns false when no app on the phone can open the link.
 */
@Composable
internal fun DataCreditsScreen(
    dataFreshness: TransitDataFreshness?,
    onOpenUrl: (String) -> Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HelStopTheme.colors
    val locale = LocalLocale.current.platformLocale
    val zoneId = ZoneId.systemDefault()
    val links = remember(dataFreshness, zoneId) { creditLinks(dataFreshness, zoneId) }
    val stopsDate = remember(dataFreshness, zoneId, locale) {
        dataFreshness?.let { stopsDateDescription(it, zoneId, locale) }
    }
    var failedUrl by rememberSaveable { mutableStateOf<String?>(null) }

    ProfilePage(title = DATA_CREDITS_TITLE, onBack = onBack, modifier = modifier) {
        Text(
            text = "Stops and routes come from HSL through Digitransit, licensed under CC BY 4.0.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkPrimary,
        )
        if (stopsDate != null) {
            Text(
                text = stopsDate,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
                modifier = Modifier.padding(top = HelStopDimens.Space4),
            )
        }
        links.forEach { link ->
            HelStopSettingRow(
                title = link.title,
                subtitle = link.subtitle,
                icon = HelStopIcons.OpenExternally,
                onClick = { failedUrl = if (onOpenUrl(link.url)) null else link.url },
                modifier = Modifier.semantics { stateDescription = "Opens in browser" },
            )
            if (failedUrl == link.url) {
                Text(
                    text = "No app on this phone can open this link.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.liveOnSoft,
                    modifier = Modifier
                        .padding(vertical = HelStopDimens.Space8)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        Text(
            text = "Map drawn with MapLibre.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkSecondary,
            modifier = Modifier.padding(top = HelStopDimens.Space12),
        )
    }
}

private class CreditLink(val title: String, val subtitle: String, val url: String)

private fun creditLinks(dataFreshness: TransitDataFreshness?, zoneId: ZoneId): List<CreditLink> {
    val feedVersion = dataFreshness?.bundledSnapshotFeedVersion ?: TransitDataFreshness.BUNDLED_HSL_GTFS_FEED_VERSION
    val digitransitYear = resolveCreditYear(
        dataFreshness?.latestTransitDataReceivedAtEpochMillis,
        feedVersion,
        zoneId,
    )
    val hslYear = resolveCreditYear(null, feedVersion, zoneId)
    return listOf(
        CreditLink(
            title = "Digitransit Terms of Use",
            subtitle = "© Digitransit $digitransitYear · © HSL $hslYear",
            url = DIGITRANSIT_TERMS_URL,
        ),
        CreditLink("CC BY 4.0 License", "Creative Commons Attribution 4.0", CC_BY_4_0_URL),
        CreditLink("OpenFreeMap", "Map tiles", OPEN_FREE_MAP_URL),
        CreditLink("OpenMapTiles", "© OpenMapTiles", OPEN_MAP_TILES_URL),
        CreditLink(
            title = "OpenStreetMap contributors",
            subtitle = "© OpenStreetMap contributors · ODbL",
            url = OPEN_STREET_MAP_COPYRIGHT_URL,
        ),
    )
}

internal fun openExternalUrl(
    context: Context,
    url: String,
    launcher: (Context, Intent) -> Unit = { ctx, intent -> ctx.startActivity(intent) },
): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
        if (context.findActivity() == null) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    return try {
        launcher(context, intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
