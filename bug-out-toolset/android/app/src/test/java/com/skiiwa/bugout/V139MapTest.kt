package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc139 Skippy P2-3 (night offline), P2-4 (serialized setStyle), P2-6 (release tilt). */
class V139MapTest {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun nightOfflineUsesCachedStyle_P2_3() { assertEquals(STYLE_URL, StyleSwap137.url(false, online = false)); assertEquals(StyleSwap137.DARK_URL, StyleSwap137.url(false, online = true))
        assertEquals(STYLE_URL, StyleSwap137.url(true, false)); assertFalse(s("MapView.kt").contains("StyleSwap137.url(DayNight126.day)")) }
    @Test fun staleStyleLoadIgnored_P2_4() { val g = StyleGate139(); val got = mutableListOf<String>()
        val a = g.guard<String>(g.next()) { got += "a:$it" }; val b = g.guard<String>(g.next()) { got += "b:$it" }
        a("old"); b("new"); assertEquals(listOf("b:new"), got)
        val c = g.guard<String>(g.next()) { got += "c" }; b("late"); c("x"); assertEquals(listOf("b:new", "c"), got) }
    @Test fun releaseTiltMatchesDebug() { assertEquals(30.0, Tilt134.LOW, 0.0); assertEquals(60.0, Tilt134.HIGH, 0.0)
        Tilt136.reset(); for (z in listOf(12.0, 14.0, 15.0, 16.0, 17.0, 19.0)) { assertEquals(Nav3d.pitch(z), Tilt137.pitch(z), 1e-9); assertEquals(Nav3d.pitch(z), Browse3d.pitch(true, z), 1e-9) }
        assertEquals(30.0, SpeedCam127.pitch(0.0), 1e-9); assertEquals(60.0, SpeedCam127.pitch(90.0), 1e-9)
        assertEquals(10.0, Tilt137.pitch(14.0, 10.0, 40.0), 1e-9)   // same mapping in every build
        assertFalse(s("Vc137.kt").contains("debug: Boolean = BuildConfig.DEBUG, start")) }
    @Test fun roseSingleTapLocksNo3dChange() { val a = s("MainActivity.kt"); val i = a.indexOf("val roseRecenter: () -> Unit"); val body = a.substring(i, a.indexOf("\n    LaunchedEffect", i))
        assertTrue(body.contains("Start122.recenter(); if (RoseRecenter118.restores3d(navActive, view3d)) { userZoom3d = null; tick3d++ }"))
        assertFalse(body.contains("set3d(")); assertFalse(body.contains("view3d = ")); assertFalse(RoseRecenter118.restores3d(false, false))
        assertTrue(a.contains("onRoseTap = roseRecenter, onRoseDouble = roseSwitch")) }
    @Test fun lockedNav3dUntouched() { assertEquals(listOf(45.0, 50.0, 55.0, 60.0), Nav3d.PITCH.values.toList()) }
}

/** vc139 Sentinel L2: a raw MapLibre error string never reaches a visible line. */
class V139SentinelL2Test {
    @Test fun failedEventShowsClassifiedReasonOnly() { val raw = "Offline save error: HTTP 503 at https://tiles.example/x.pbf (mbgl::OfflineDownload)"
        val (s, _) = OfflineMap137.next(OfflineMap137.S(busy = true), OfflineArea.Ev.Failed(raw), 1_048_576L)
        assertNull(s.prog); val m = s.failMsg!!; assertFalse(m.contains("https://")); assertFalse(m.contains("mbgl")); assertTrue(m.contains(OfflineMap137.Why.NETWORK.text)) }
    @Test fun styleFailLogClassified() { val a = File("src/main/java/com/skiiwa/bugout/MapView.kt").readText(); assertFalse(a.contains("\"Map style failed: \$err")); assertTrue(a.contains("OfflineMap137.why(err.toString()).text")) }
}

/** vc139 (Chris): speed zoom swing is small (17 → 16.5); tilt stays the main effect; manual +/− wins. */
class V139SpeedZoomTest {
    @Test fun smallZoomSwingTiltRises() { Tilt136.reset(); val v = listOf(20.0, 40.0, 70.0)
        val p = v.map { SpeedCam127.pitch(it) }; assertTrue(p[0] < p[1] && p[1] < p[2]); assertEquals(60.0, p[2], 1e-9)
        val z = v.map { SpeedCam127.zoom(it) }; assertTrue(z.all { it in 16.5..17.0 }); assertEquals(16.5, SpeedCam127.zoom(70.0), 1e-9); assertEquals(17.0, SpeedCam127.zoom(15.0), 1e-9)
        assertTrue(z.max() - z.min() <= 0.5 + 1e-9) }
    @Test fun minusTapStaysBelowDefaultWithTinySpeedOffset() { val def = Nav3d.zoomFor(null); val user = def - 1.0   // − pressed at 20 mph
        for (mph in listOf(20.0, 40.0, 70.0)) { val z = SpeedCam127.onTop(user, mph, 20.0); assertTrue(z < def); assertTrue(user - z in 0.0..0.5 + 1e-9) }
        assertEquals(user, SpeedCam127.onTop(user, 20.0, 20.0), 1e-9)   // no jump on the tap itself
        val a = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertTrue(a.contains("userZoom3d?.let { SpeedCam127.onTop(it, navMph ?: 0.0, mphAtZoom[0]) }")); assertTrue(a.contains("LaunchedEffect(navProg?.stepIndex, navRoute) { userZoom3d = null }")) }
    @Test fun zoomButtonsUnchangedFromVc137() { val m = File("src/main/java/com/skiiwa/bugout/MapView.kt").readText()
        assertTrue(m.contains("CamCmd.ZOOM_IN -> { if (cam3dNow != null) onUserZoomNow((m.cameraPosition.zoom + 1).coerceAtMost(m.maxZoomLevel)); m.ownAnimate(CameraUpdateFactory.zoomIn(), NavSpec.ANIM_MS) }"))
        assertTrue(m.contains("CamCmd.ZOOM_OUT -> { if (cam3dNow != null) onUserZoomNow((m.cameraPosition.zoom - 1).coerceAtLeast(m.minZoomLevel)); m.ownAnimate(CameraUpdateFactory.zoomOut(), NavSpec.ANIM_MS) }")) }
}
