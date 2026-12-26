package com.proj.hslnav.core.model

/**
 * Timestamps describing when transit data from Digitransit/HSL was last received by this device,
 * paired with the feed version timestamp of the bundled HSL GTFS offline fallback assets.
 *
 * Digitransit and HSL CC BY 4.0 terms of use require crediting the data source and displaying the
 * date and time when transit data was received.
 */
data class TransitDataFreshness(
    val latestTransitDataReceivedAtEpochMillis: Long? = null,
    val modeStopCatalogReceivedAtEpochMillis: Long? = null,
    val nearbyTransitReceivedAtEpochMillis: Long? = null,
    val bundledSnapshotFeedVersion: String = BUNDLED_HSL_GTFS_FEED_VERSION,
) {
    val hasLiveTransitData: Boolean
        get() = latestTransitDataReceivedAtEpochMillis != null

    companion object {
        /**
         * HSL GTFS `feed_version` timestamp (`Europe/Helsinki`) of the bundled offline fallback
         * snapshots in `:core:data`. Keep in sync with `core/data/README.md`.
         */
        const val BUNDLED_HSL_GTFS_FEED_VERSION: String = "2026-12-22 05:11:28"
    }
}
