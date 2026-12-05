package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0679Test {
    private val home = LatLon(32.70, -97.20); private val fix = LatLon(31.0, -100.0)
    @Test fun encodeRoundTrip() { val c = CamState(30.123456, -101.5, 9.25, 12.0, 30.0, true)
        val d = CamPolicy.decode(CamPolicy.encode(c))!!; assertEquals(c.lat, d.lat, 1e-3); assertEquals(c.zoom, d.zoom, 1e-3); assertEquals(30.0, d.tilt, 0.1); assertTrue(d.panned) }
    @Test fun decodeRejectsJunk() { assertNull(CamPolicy.decode(null)); assertNull(CamPolicy.decode("x,y,z,1,2")); assertNull(CamPolicy.decode("95,0,5,0,0")); assertNull(CamPolicy.decode("1,2")) }
    @Test fun oldPrefWithoutPannedIsUnpanned() = assertFalse(CamPolicy.decode("30,-100,9,0,0")!!.panned)
    @Test fun startNeverHome() { assertEquals(CamPolicy.NEUTRAL, CamPolicy.start(null, null))
        assertNotEquals(home.lat, CamPolicy.NEUTRAL.lat, 0.5); assertNotEquals(Dfw.CENTER.lat, CamPolicy.NEUTRAL.lat, 0.5)
        val saved = CamState(31.0, -102.0, 8.0); assertEquals(saved, CamPolicy.start(null, saved)); val ses = CamState(1.0, 2.0, 3.0); assertEquals(ses, CamPolicy.start(ses, saved)) }
    @Test fun autoCenterOnlyFirstLaunchWithFix() { assertTrue(CamPolicy.autoCenter(false, fix, false))
        assertFalse(CamPolicy.autoCenter(true, fix, false)); assertFalse(CamPolicy.autoCenter(false, null, false)); assertFalse(CamPolicy.autoCenter(false, fix, true)) }
    @Test fun pannedMark() { assertTrue(CamPolicy.panned(false, true, false)); assertTrue(CamPolicy.panned(true, false, false)); assertFalse(CamPolicy.panned(true, true, true)); assertFalse(CamPolicy.panned(false, false, false)) }
    @Test fun familySpotOnlyWhenPanned() { assertNull(CamPolicy.pickedSpot(CamState(home.lat, home.lng, 11.0)))
        assertNull(CamPolicy.pickedSpot(null)); assertEquals(LatLon(31.0, -102.0), CamPolicy.pickedSpot(CamState(31.0, -102.0, 9.0, panned = true))) }
    @Test fun scaleLabelFollowsZoom() { val a = ScaleLabel.label(10.0, 3.0f); val b = ScaleLabel.label(80.0, 3.0f); assertNotEquals(a, b)
        assertTrue(ScaleLabel.feet(80.0, 3f) > ScaleLabel.feet(10.0, 3f)) }
    @Test fun groupSampleOnlyInDemo() { assertEquals(listOf(GroupSheet.EMPTY), GroupSheet.rows(false)); assertTrue(GroupSheet.rows(false).none { "Sam" in it || "Engine 12" in it })
        assertTrue(GroupSheet.rows(true).all { it.startsWith("Demo:") }) }
    @Test fun noHomeCameraFallbackInMapView() { val src = java.io.File("src/main/java/com/skiiwa/bugout/MapView.kt").readText()
        assertFalse(src.contains("var centered by")); assertFalse(src.contains("val c = mapCenter(dMe, dHome)")); assertTrue(src.contains("CamPolicy.autoCenter(")) }
    @Test fun familyUsesPickedSpot() { val src = java.io.File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertTrue(src.contains("FamilySetupBlock(CamPolicy.pickedSpot(Places.mapCam))")); assertFalse(src.contains("\"Members: me, Sam\"")) }
}
