package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.71: 3D user zoom held, NO GPS FIX pill/label, 3D camera bearing from the heading ladder. */
class V0671Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()

    // (a) 3D zoom-out stays put
    @Test fun userZoomHeldOverAuto() { assertEquals(13.2, Nav3d.zoom3d(13.2, Nav3d.zoomFor(10.0)), 0.0); assertEquals(17.0, Nav3d.zoom3d(null, Nav3d.zoomFor(10.0)), 0.0) }
    @Test fun tapRestoresOnlyWhenZoomedIn3d() { assertTrue(Nav3d.tapRestores(true, 13.0)); assertFalse(Nav3d.tapRestores(true, null)); assertFalse(Nav3d.tapRestores(false, 13.0)) }
    @Test fun userZoomDetection() { assertTrue(Nav3d.userZoomed(false, 15.9, 17.0)); assertFalse(Nav3d.userZoomed(true, 15.9, 17.0))   // our own ease is not the user
        assertFalse(Nav3d.userZoomed(false, 17.02, 17.0)); assertFalse(Nav3d.userZoomed(false, 15.0, null)) }
    @Test fun pitchStaysClampedWhenZoomedOut() { assertEquals(45.0, Nav3d.pitch(Nav3d.zoom3d(11.0, 17.0)), 0.0) }
    @Test fun zoomWiring() { val m = src("MainActivity.kt"); val v = src("MapView.kt")
        assertTrue(m.contains("userZoom3d?.let { SpeedCam127.onTop(it, navMph ?: 0.0, mphAtZoom[0]) } ?: Nav3d.zoom3d(null, Nav3d.zoomFor(navMph))") /* vc139 */); assertTrue(m.contains("onUserZoom3d = { userZoom3d = it }"))
        assertTrue(m.contains("if (navActive && Nav3d.tapRestores(view3d, userZoom3d)) { userZoom3d = null; tick3d++ }"))
        assertTrue(v.contains("val own = CamOwn.pending; CamOwn.pending = false")); assertFalse(Regex("\\.(easeCamera|moveCamera|animateCamera)\\(").findAll(v).any { v.substring(maxOf(0, it.range.first - 40), it.range.first).contains("CamOwn").not() }); assertTrue(v.contains("if (c != null && gesture[0]) return@LaunchedEffect"))
        assertTrue(v.contains("if (cam3dNow != null) onUserZoomNow((m.cameraPosition.zoom - 1)")) }

    // (b) NO GPS FIX
    @Test fun pillAfterTwoSecondsHiddenOnCog() { val g = NoFixPill.Gate()
        assertFalse(g.update(HeadingLadder.Src.SENSOR, 0, false)); assertFalse(g.update(HeadingLadder.Src.SENSOR, 1999, false)); assertTrue(g.update(HeadingLadder.Src.SENSOR, 2000, false))
        assertFalse(g.update(HeadingLadder.Src.COG, 2001, false))   // the moment GPS course takes over
        assertFalse(g.update(HeadingLadder.Src.NONE, 2100, false)); assertTrue(g.update(HeadingLadder.Src.HELD_COG, 4100, false)) }
    @Test fun pillHiddenInScreenshotModeAndForced() { val g = NoFixPill.Gate(); g.update(HeadingLadder.Src.SENSOR, 0, true); assertFalse(g.update(HeadingLadder.Src.SENSOR, 5000, true))
        assertFalse(g.update(HeadingLadder.Src.FORCED, 9000, false)) }
    @Test fun pillTokens() { assertEquals("NO GPS FIX", NoFixPill.TEXT); assertEquals(4, NoFixPill.GAP_DP); assertEquals(9, NoFixPill.SP_2D); assertEquals(10, NoFixPill.SP_3D)
        assertEquals(0.85f, NoFixPill.BG_ALPHA, 0f); assertEquals(1, NoFixPill.OUTLINE_DP); assertEquals("#B5762A", NoFixPill.ink("night-ops", "#A8702C")); assertEquals("#8899AA", NoFixPill.ink("dark", "#8899AA")) }
    @Test fun pillMovesUnderSignOnCollision() { val p = NoFixPill.Box(10f, 200f, 90f, 214f)
        assertEquals(NoFixPill.Spot.UNDER_RING, NoFixPill.spot(p, listOf(NoFixPill.Box(100f, 0f, 200f, 300f))))
        assertEquals(NoFixPill.Spot.UNDER_SIGN, NoFixPill.spot(p, listOf(NoFixPill.Box(80f, 205f, 200f, 300f)))); assertEquals(NoFixPill.Spot.UNDER_RING, NoFixPill.spot(null, listOf(p))) }
    @Test fun pillWiring() { val d = src("SpeedDial.kt"); val m = src("MainActivity.kt")
        assertTrue(d.contains("offset(y = (Dial.DIAM_DP + NoFixPill.GAP_DP).dp)")); assertTrue(d.contains("testTag(\"nav:nofix\")")); assertTrue(d.contains("testTag(\"nav:nofix-3d\")"))
        assertTrue(d.contains("noFix && !shot")); assertTrue(m.contains("noFix = noFixGate.update(p.src, t, ShotOverride.on)")); assertTrue(m.contains("headSrc = dialSrc, noFix = noFix && l88.on)") /* 0.6.95 E2-1: portrait nav uses the GPS badge */) }

    // (c) 3D camera bearing from the ladder
    @Test fun headingCamFirstSampleAndDeadband() { val h = Nav3d.HeadingCam(); assertEquals(90.0, h.update(90.0, 0.066)!!, 0.0)
        assertEquals(90.0, h.update(91.9, 1.0)!!, 0.0)   // inside 2°
        assertEquals(90.0, h.update(null, 1.0)!!, 0.0) }   // ladder NONE holds
    @Test fun headingCamLowPassHalfSecond() { val h = Nav3d.HeadingCam(); h.update(0.0, 0.0); val v = h.update(20.0, 0.5)!!
        assertEquals(20 * (1 - Math.exp(-1.0)), v, 1e-9); assertEquals(0.5, Nav3d.HCAM_TAU_S, 0.0); assertEquals(2.0, Nav3d.HCAM_DEADBAND, 0.0) }
    @Test fun headingCamShortArcThroughNorth() { val h = Nav3d.HeadingCam(); h.update(350.0, 0.0); val v = h.update(10.0, 0.5)!!; assertTrue(v > 350.0 || v < 10.0) }
    @Test fun bearingChangedThreshold() { assertTrue(Nav3d.bearingChanged(null, 3.0)); assertFalse(Nav3d.bearingChanged(3.0, 3.4)); assertTrue(Nav3d.bearingChanged(359.8, 0.4)); assertFalse(Nav3d.bearingChanged(1.0, null)) }
    @Test fun bearingWiring() { val m = src("MainActivity.kt")
        assertTrue(m.contains("val b = headCam.update(p.deg, (t - last) / 1000.0)")); assertTrue(m.contains("if (Nav3d.bearingChanged(navBearing, b)) navBearing = b"))
        assertFalse(m.contains("navBearing = bearing3d.update(")) }
}
