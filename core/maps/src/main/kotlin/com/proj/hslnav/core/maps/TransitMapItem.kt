package com.proj.hslnav.core.maps

import androidx.compose.runtime.Immutable
import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode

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

@Immutable
data class JourneyTrail(
    val id: String,
    val points: List<GeoPoint>,
    val isActive: Boolean = false,
)
