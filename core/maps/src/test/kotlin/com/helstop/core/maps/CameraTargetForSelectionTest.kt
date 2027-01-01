package com.helstop.core.maps

import com.helstop.core.model.GeoPoint
import com.helstop.core.model.TransitLocationKind
import com.helstop.core.model.TransitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CameraTargetForSelectionTest {
    private val stop = TransitMapItem(
        id = "HSL:1",
        name = "Lasipalatsi",
        position = GeoPoint(latitude = 60.17, longitude = 24.94),
        kind = TransitLocationKind.STOP,
        modes = setOf(TransitMode.TRAM),
        discovered = false,
        newlyDiscovered = false,
    )

    @Test
    fun cameraMovesOnceToEachNewlySelectedStop() {
        assertEquals(stop.position, cameraTargetForSelection(lastSelectedId = null, selectedItem = stop))
        assertEquals(stop.position, cameraTargetForSelection(lastSelectedId = "HSL:2", selectedItem = stop))
        // The same stop again is a rotation, a return to the map, or stops that were reloaded.
        assertNull(cameraTargetForSelection(lastSelectedId = stop.id, selectedItem = stop))
        assertNull(cameraTargetForSelection(lastSelectedId = stop.id, selectedItem = null))
    }
}
