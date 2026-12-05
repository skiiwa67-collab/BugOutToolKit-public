package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc140: ArtPad bug. Starter roads auto-loaded (vc139 item 1) on a phone with a complete saved area: the roads banner stayed up for good. */
class V140RoadsBannerTest {
    private val src = File("src/main/java/com/skiiwa/bugout/MapView.kt").readText()
    @Test fun artPadStateNoLongerNeedsBanner() {
        val base = MapTiles.pure(hasLocal = false, hasSavedOnline = true, hasStarter = true)
        assertEquals(BaseMap.STARTER, base)   // the ArtPad state
        assertFalse(RoadsBanner140.needed(base, hasSaved = true, usingBuiltin = false))
        assertFalse(RoadsBanner140.needed(BaseMap.ONLINE_SAVED, true, false)); assertFalse(RoadsBanner140.needed(BaseMap.FULL_LOCAL, false, false))
    }
    @Test fun stillShownWhenActuallyNeeded() {
        assertTrue(RoadsBanner140.needed(BaseMap.BUILTIN_LOW, false, false)); assertTrue(RoadsBanner140.needed(BaseMap.STARTER, false, false))
        assertTrue(RoadsBanner140.needed(BaseMap.ONLINE_SAVED, true, usingBuiltin = true))
    }
    @Test fun dismissSticksUntilStateChanges() {
        val k = RoadsBanner140.hideKey(BaseMap.STARTER, false)
        assertFalse(RoadsBanner140.show(BaseMap.STARTER, false, false, k))
        assertTrue(RoadsBanner140.show(BaseMap.BUILTIN_LOW, false, false, k))
        assertTrue(RoadsBanner140.show(BaseMap.STARTER, false, true, k))
    }
    @Test fun wiredWithCloseAndBack() {
        assertFalse(src.contains("if (base == BaseMap.BUILTIN_LOW || base == BaseMap.STARTER || usingBuiltin) MapRoadsBanner"))
        assertTrue(src.contains("if (roadsShow) MapRoadsBanner")); assertTrue(src.contains("BackHandler(enabled = roadsShow)"))
        assertTrue(src.contains("TextButton(onClose, Modifier.testTag(RoadsBanner140.CLOSE_TAG))"))
    }
}
