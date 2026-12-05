package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0686LayersSheetTest {
    @Test fun twelveTilesDataDriven() { assertEquals(12, LayersSheet.TILES.size); assertEquals(3, LayersSheet.TILES.first { it.id == "bld3d" }.states); assertTrue(LayersSheet.HOOKS.contains("emergency_routes")) }
    @Test fun safetyDimsNotHides() { val a = LayersSheet.TILES.first { it.id == "alerts" }; assertTrue(LayersSheet.mapAlpha(a, false) > 0f); assertFalse(LayersSheet.alertsListHidden(a, false)) }
    @Test fun columnsAndPlacement() { assertEquals(2, LayersSheet.columns(false, 400))   /* v1.2: 2 portrait */; assertTrue(LayersSheet.columns(true, 900) in 4..5); assertEquals(LayersSheet.RIGHT_STACK, listOf("search"))   /* 0.6.97 6f §3 */; assertFalse(LayersSheet.showButton(true)) }
}
