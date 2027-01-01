package com.helstop.feature.profile

import androidx.compose.ui.graphics.vector.VectorPath
import com.helstop.core.data.territory.BundledTerritoryAssetSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TerritoryDrawingsTest {
    private val map = TerritoryDrawings.of("a Territory without a drawing")

    @Test
    fun everyTerritoryHasItsOwnDrawing() = runTest {
        val territories = BundledTerritoryAssetSource(Dispatchers.Unconfined).getTerritories()
        val drawings = territories.map { territory ->
            TerritoryDrawings.of(territory.id).also { drawing ->
                assertNotSame("${territory.id} needs a drawing", map, drawing)
                assertTrue("${territory.id} is empty", drawing.root.size > 0)
            }
        }
        // Two drawings with different names are never equal, so this compares their lines.
        val lines = drawings.map { drawing -> (drawing.root.first() as VectorPath).pathData }
        assertEquals(territories.size, lines.distinct().size)
    }

    @Test
    fun drawingsAreBuiltOnce() {
        assertSame(TerritoryDrawings.of("vantaa"), TerritoryDrawings.of("vantaa"))
    }
}
