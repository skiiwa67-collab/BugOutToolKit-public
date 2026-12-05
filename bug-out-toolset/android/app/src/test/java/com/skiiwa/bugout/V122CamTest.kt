package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** vc122 #1 browse-mode centring regression + #2 route start overview (Chris 9:49 CT). Pure rules + source wiring; no coordinates. */
class V122CamTest {
    private fun src(f: String) = java.io.File("src/main/java/com/skiiwa/bugout/$f").readText()
    @After fun tearDown() { Start122.tripEnded() }

    /** AT-C1: browse (portrait, no route, no side panel) recenter = the fix centred: symmetric horizontal pad, focal x = width / 2. */
    @Test fun browseRecenterTargetIsTheFixWithSymmetricHorizontalPadding() { val dn = 2.75; val w = 1080.0
        val p = Cam122.pad(0f, 0f, 0f, dn); assertEquals(p[0], p[2], 0.0); assertEquals(w / 2, CamPad119.focalX(w, doubleArrayOf(p[0], p[2])), 1e-9)
        // the stale fit pad (MapPad 64 / 150 dp) is what pushed YOU left; the recenter pad never inherits it
        val fit = MapPad.fitPx(dn.toFloat(), 160f, 290f); assertTrue(CamPad119.focalX(w, doubleArrayOf(fit[0].toDouble(), fit[2].toDouble())) < w / 2 - 50)
        val after = Cam122.pad(0f, 0f, 0f, dn); assertEquals(w / 2, CamPad119.focalX(w, doubleArrayOf(after[0], after[2])), 1e-9)
        // nav pads keep their vertical values, horizontal still symmetric
        val nav = Cam122.pad(0f, 120f, 200f, dn); assertEquals(120 * dn, nav[1], 1e-9); assertEquals(200 * dn, nav[3], 1e-9); assertEquals(nav[0], nav[2], 0.0)
        // landscape side panel is the only left pad (vc119 rule unchanged)
        assertEquals(300 * dn, Cam122.pad(300f, 0f, 0f, dn)[0], 1e-9); assertEquals(0.0, Cam122.pad(300f, 0f, 0f, dn)[2], 0.0) }
    /** AT-C2: the rose FOCUS (2D) and the browse 3D/2D ease (3D) both carry the explicit pad: the camera target is the fix, in the middle. */
    @Test fun browseMovesCarryTheExplicitPad() { val m = src("MapView.kt")
        assertTrue(m.contains("CamCmd.FOCUS -> c.at?.let { m.ownAnimate(CameraUpdateFactory.newCameraPosition(org.maplibre.android.camera.CameraPosition.Builder(m.cameraPosition).target(LatLng(it.lat, it.lng))"))
        assertEquals(2, Regex("\\.padding\\(Cam122\\.pad\\(padStartDp, padTopDp, padBottomDp, ctx\\.resources\\.displayMetrics\\.density\\.toDouble\\(\\)\\)\\)").findAll(m).count())
        assertFalse(m.contains("newLatLngZoom(LatLng(it.lat, it.lng), maxOf(m.cameraPosition.zoom, 16.0))"))
        assertTrue(m.contains("val right = CamPad119.END_PX")); assertEquals(0.0, CamPad119.END_PX, 0.0) }   // vc119 nav fix kept

    /** AT-S1: a GPS-start destination goes straight to guidance; another start keeps the preview. */
    @Test fun gpsStartBeginsGuidanceAtOnce() { assertTrue(Start122.guidanceAtOnce(true)); assertFalse(Start122.guidanceAtOnce(false))
        assertTrue(src("MainActivity.kt").contains("navPreview = !Start122.guidanceAtOnce(from == null)")) }
    /** AT-S2: trip start = overview (follow held, one fit) until one rose tap; then the follow runs. Trip end clears it. */
    @Test fun tripStartsOnTheOverviewAndOneRoseTapFollows() { val t0 = Start122.fitTick
        Start122.tripStarted(); assertTrue(Start122.overview); assertTrue(Start122.holdsOverview()); assertEquals(t0 + 1, Start122.fitTick)
        Start122.recenter(); assertFalse(Start122.holdsOverview())   // one tap
        Start122.tripStarted(); Start122.tripEnded(); assertFalse(Start122.overview)
        val a = src("MainActivity.kt"); val m = src("MapView.kt")
        assertTrue(a.contains("val roseRecenter: () -> Unit = { if (navActive) Places.mapCam = Places.mapCam?.copy(panned = false); Start122.recenter();"))   // the caller, not RoseTap
        assertTrue(a.contains("Start122.tripStarted() } else Start122.tripEnded() }"))
        assertTrue(m.contains("if (c != null && Start122.holdsOverview()) return@LaunchedEffect"))
        assertTrue(m.contains("LaunchedEffect(map, cam3d, Alt120.session.holdsFollow, Start122.overview)")) }
    /** AT-S3: the overview fit clears the top card, the sheet and the right rail (never less than the old 160 / 290 fit). */
    @Test fun overviewFitRespectsSheetAndRails() { assertEquals(160f, Start122.fitTopDp(0f), 0f); assertEquals(210f, Start122.fitTopDp(210f), 0f)
        assertEquals(290f, Start122.fitBottomDp(100f), 0f); assertEquals(480f, Start122.fitBottomDp(480f), 0f)
        val px = MapPad.fitPx(1f, Start122.fitTopDp(0f), Start122.fitBottomDp(0f)); assertEquals(MapPad.CONTROLS_RIGHT_DP.toInt(), px[2]); assertEquals(MapPad.LEFT_DP.toInt(), px[0])
        assertTrue(src("MapView.kt").contains("MapPad.fit(Fit126b.pts(p, me), ctx.resources.displayMetrics.density, Start122.fitTopDp(padTopDp), Start122.fitBottomDp(padBottomDp))")) }
}
