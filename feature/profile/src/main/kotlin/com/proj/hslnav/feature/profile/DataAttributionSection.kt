package com.proj.hslnav.feature.profile

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.proj.hslnav.core.designsystem.HslNavDimens
import com.proj.hslnav.core.designsystem.HslNavIcons
import com.proj.hslnav.core.designsystem.HslNavListRow
import com.proj.hslnav.core.designsystem.HslNavTabularText
import com.proj.hslnav.core.designsystem.HslNavTheme
import com.proj.hslnav.core.model.TransitDataFreshness
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.FormatStyle
import java.util.Locale

internal const val DIGITRANSIT_TERMS_URL = "https://digitransit.fi/en/developers/apis/7-terms-of-use/"
internal const val CC_BY_4_0_URL = "https://creativecommons.org/licenses/by/4.0/"
internal const val OPEN_FREE_MAP_URL = "https://openfreemap.org"
internal const val OPEN_MAP_TILES_URL = "https://www.openmaptiles.org/"
internal const val OPEN_STREET_MAP_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"

private const val DEFAULT_CREDIT_YEAR = 2026
private val HELSINKI_ZONE: ZoneId = ZoneId.of("Europe/Helsinki")
private val GTFS_FEED_VERSION_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

@Composable
internal fun DataAttributionSection(
    dataFreshness: TransitDataFreshness?,
    modifier: Modifier = Modifier,
    onOpenUrl: ((String) -> Boolean)? = null,
) {
    val context = LocalContext.current
    val colors = HslNavTheme.colors
    val locale = LocalLocale.current.platformLocale
    val zoneId = ZoneId.systemDefault()
    val bundledFeedVersion = dataFreshness?.bundledSnapshotFeedVersion
        ?: TransitDataFreshness.BUNDLED_HSL_GTFS_FEED_VERSION

    val digitransitYear = remember(dataFreshness?.latestTransitDataReceivedAtEpochMillis, bundledFeedVersion, zoneId) {
        resolveCreditYear(dataFreshness?.latestTransitDataReceivedAtEpochMillis, bundledFeedVersion, zoneId)
    }
    val hslBundledYear = remember(bundledFeedVersion, zoneId) {
        resolveCreditYear(null, bundledFeedVersion, zoneId)
    }
    val formattedSnapshotDateTime = remember(bundledFeedVersion, zoneId, locale) {
        formatBundledSnapshotDateTime(bundledFeedVersion, zoneId, locale)
    }
    var failedUrl by rememberSaveable { mutableStateOf<String?>(null) }

    val handleLinkClick: (String) -> Unit = { url ->
        val opened = onOpenUrl?.invoke(url) ?: openExternalUrl(context, url)
        failedUrl = if (opened) null else url
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space12),
    ) {
        Text(
            text = "Data & map credits",
            style = MaterialTheme.typography.titleLarge,
            color = colors.inkPrimary,
            modifier = Modifier.semantics { heading() },
        )

        TransitDataFreshnessSummary(
            dataFreshness = dataFreshness,
            digitransitYear = digitransitYear,
            hslBundledYear = hslBundledYear,
            formattedSnapshotDateTime = formattedSnapshotDateTime,
            zoneId = zoneId,
            locale = locale,
        )

        Column {
            AttributionLinkRow(
                title = "Digitransit Terms of Use",
                subtitle = "© Digitransit $digitransitYear · © HSL $hslBundledYear",
                showTopDivider = true,
                onClick = { handleLinkClick(DIGITRANSIT_TERMS_URL) },
            )
            AttributionLinkRow(
                title = "CC BY 4.0 License",
                subtitle = "Creative Commons Attribution 4.0",
                onClick = { handleLinkClick(CC_BY_4_0_URL) },
            )
            AttributionLinkRow(
                title = "OpenFreeMap",
                subtitle = "Vector basemap tiles",
                onClick = { handleLinkClick(OPEN_FREE_MAP_URL) },
            )
            AttributionLinkRow(
                title = "OpenMapTiles",
                subtitle = "© OpenMapTiles",
                onClick = { handleLinkClick(OPEN_MAP_TILES_URL) },
            )
            AttributionLinkRow(
                title = "OpenStreetMap contributors",
                subtitle = "© OpenStreetMap contributors · ODbL",
                onClick = { handleLinkClick(OPEN_STREET_MAP_COPYRIGHT_URL) },
            )
        }

        if (failedUrl != null) {
            Text(
                text = "No browser app could open $failedUrl.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.liveOnSoft,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        val mapCreditFooter = "Map tiles by OpenFreeMap, © OpenMapTiles, and © OpenStreetMap contributors " +
            "(ODbL). Rendered with MapLibre."
        val footerText = if (dataFreshness != null && !dataFreshness.hasLiveTransitData) {
            mapCreditFooter
        } else {
            "Bundled offline HSL GTFS snapshot: $formattedSnapshotDateTime. $mapCreditFooter"
        }
        HslNavTabularText(
            text = footerText,
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkMuted,
        )
    }
}

@Composable
private fun TransitDataFreshnessSummary(
    dataFreshness: TransitDataFreshness?,
    digitransitYear: Int,
    hslBundledYear: Int,
    formattedSnapshotDateTime: String,
    zoneId: ZoneId,
    locale: Locale,
    modifier: Modifier = Modifier,
) {
    val colors = HslNavTheme.colors
    val latestFormatted = remember(dataFreshness?.latestTransitDataReceivedAtEpochMillis, zoneId, locale) {
        dataFreshness?.latestTransitDataReceivedAtEpochMillis?.let {
            formatTransitDataTimestamp(it, zoneId, locale)
        }
    }
    val catalogFormatted = remember(dataFreshness?.modeStopCatalogReceivedAtEpochMillis, zoneId, locale) {
        dataFreshness?.modeStopCatalogReceivedAtEpochMillis?.let {
            formatTransitDataTimestamp(it, zoneId, locale)
        }
    }
    val nearbyFormatted = remember(dataFreshness?.nearbyTransitReceivedAtEpochMillis, zoneId, locale) {
        dataFreshness?.nearbyTransitReceivedAtEpochMillis?.let {
            formatTransitDataTimestamp(it, zoneId, locale)
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(HslNavDimens.Space4),
    ) {
        Text(
            text = "Live transit data © Digitransit $digitransitYear and bundled offline GTFS snapshot " +
                "© HSL $hslBundledYear (Helsinki Region Transport), licensed under CC BY 4.0.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.inkSecondary,
        )

        if (dataFreshness != null) {
            val receivedLabel = if (latestFormatted != null) {
                "Transit data received: $latestFormatted"
            } else {
                "Transit data received: Bundled HSL GTFS snapshot ($formattedSnapshotDateTime) — " +
                    "live data not yet fetched"
            }
            HslNavTabularText(
                text = receivedLabel,
                style = MaterialTheme.typography.titleSmall,
                color = colors.inkPrimary,
            )

            val detailLabel = when {
                catalogFormatted != null && nearbyFormatted != null ->
                    "Mode stop catalogs (most recently updated): $catalogFormatted · " +
                        "Nearby stops: $nearbyFormatted."
                catalogFormatted != null ->
                    "Mode stop catalogs (most recently updated): $catalogFormatted."
                nearbyFormatted != null ->
                    "Nearby stops: $nearbyFormatted."
                else -> null
            }
            if (detailLabel != null) {
                HslNavTabularText(
                    text = detailLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.inkMuted,
                )
            }
        }
    }
}

@Composable
private fun AttributionLinkRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showTopDivider: Boolean = false,
) {
    HslNavListRow(
        title = title,
        subtitle = subtitle,
        showTopDivider = showTopDivider,
        showBottomDivider = true,
        trailing = {
            Icon(
                imageVector = HslNavIcons.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = HslNavTheme.colors.inkMuted,
            )
        },
        modifier = modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                stateDescription = "Opens in browser"
            },
    )
}

internal fun formatTransitDataTimestamp(
    epochMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): String = DateTimeFormatter
    .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    .withLocale(locale)
    .withZone(zoneId)
    .format(Instant.ofEpochMilli(epochMillis))

internal fun formatBundledSnapshotDateTime(
    feedVersion: String,
    targetZoneId: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault(),
): String {
    val parsed = parseFeedVersionDateTime(feedVersion) ?: return feedVersion
    val zoned = parsed.atZone(HELSINKI_ZONE).withZoneSameInstant(targetZoneId)
    return DateTimeFormatter
        .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .format(zoned)
}

internal fun resolveCreditYear(
    epochMillis: Long?,
    bundledFeedVersion: String,
    zoneId: ZoneId = ZoneId.systemDefault(),
): Int {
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
