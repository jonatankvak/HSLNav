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

    /** Explored or claimed on the revealed **Journey**; lights up in gold (`DESIGN.md` §7.3). */
    HIGHLIGHTED,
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

/**
 * What [TransitMap] shows during Rewards (`DESIGN.md` §7.3 & §6.1): the journey's `live` path
 * drawing along the map, small pins for already-known stops, and larger gold-glowing pins with
 * name labels for newly discovered stops.
 *
 * @property journeyId identifies the revealed **Journey** so camera fitting resets for each one.
 * @property trail the recorded path of the **Journey** (or ongoing path while loading).
 * @property knownStops already-known stops visited on this **Journey** (small pins, no label).
 * @property newStops newly discovered stops in visit order (larger pins with gold glow and label).
 * @property pathProgress draw-phase provider for the fraction (`0f..1f`) of [trail] drawn so far (Beat 1).
 * @property revealNewStops whether new stops should pop in (Beat 2).
 * @property isAnimationFinished true when skipped, finished, or Reduced Motion is on.
 */
@Immutable
data class RewardMapOverlay(
    val journeyId: String,
    val trail: JourneyTrail?,
    val knownStops: List<TransitMapItem>,
    val newStops: List<TransitMapItem>,
    val pathProgress: () -> Float = { 1f },
    val revealNewStops: Boolean = true,
    val isAnimationFinished: Boolean = true,
)
