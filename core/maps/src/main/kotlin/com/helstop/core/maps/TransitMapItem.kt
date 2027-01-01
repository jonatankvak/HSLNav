package com.helstop.core.maps

import androidx.compose.runtime.Immutable
import com.helstop.core.model.GeoPoint
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode

@Immutable
data class TransitMapItem(
    val id: String,
    val name: String,
    val position: GeoPoint,
    val kind: TransitLocationKind,
    val modes: Set<TransitMode>,
    val discovered: Boolean,
    val newlyDiscovered: Boolean = false,
)

enum class TerritoryOverlayStatus {
    UNCLAIMED,
    IN_PROGRESS,
    CLAIMED,
}

@Immutable
data class TerritoryOverlay(
    val id: String,
    val name: String,
    val rings: List<List<GeoPoint>>,
    val status: TerritoryOverlayStatus,
)

/** @property mode the **Transport Mode** ridden here, or null when it is not known. */
@Immutable
data class JourneyTrail(
    val id: String,
    val points: List<GeoPoint>,
    val mode: TransitMode? = null,
)
