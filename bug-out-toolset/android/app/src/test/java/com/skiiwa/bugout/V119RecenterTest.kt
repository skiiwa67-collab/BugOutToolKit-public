package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** vc119 recenter centring (Chris 7:44/7:45): 2D double tap and 3D single tap both land YOU horizontally centred. */
class V119RecenterTest {
    private fun f(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    /** Recenter (2D double tap = FOCUS under the paddingTo pads; 3D single tap = follow CameraPosition pads): horizontal padding symmetric, YOU centred. */
    @Test fun recenterHorizontalPaddingSymmetric() { val dn = 2.625; val w = 1100.0
        val h = CamPad119.horizontal(0f, dn); assertEquals(h[0], h[1], 0.0); assertEquals(w / 2, CamPad119.focalX(w, h), 0.0)
        val ma = f("MapView.kt")
        assertTrue(ma.contains("val right = CamPad119.END_PX")); assertFalse(ma.contains("mapView.getLocationInWindow(it) }.let { loc -> (loc[0] + mapView.width - l)"))   // 2D: no right-stack pad
        assertTrue(ma.contains("CameraUpdateFactory.paddingTo((padStartDp * d).toDouble(), (padTopDp * d).toDouble(), right, (padBottomDp * d).toDouble())"))
        assertTrue(ma.contains(".padding(CamPad119.horizontal(c.padStartDp, dn).let { h -> doubleArrayOf(h[0], c.padTopDp * dn, h[1], c.padBottomDp * dn) })"))   // 3D follow / restore
        assertFalse(ma.contains("m.cameraPosition.padding?.getOrNull(2)"))   // never the stale right pad
        // before: right pad = right-stack keep-out (e.g. its left edge at 52% of the width) -> YOU at ~26% (Chris's shot: x 125 of 419)
        assertTrue(CamPad119.focalX(w, doubleArrayOf(0.0, w * 0.48)) / w < 0.30)
        // portrait: no side panel -> start pad 0 in both paths
        assertEquals(0f, Land.mapPadStart(false, true, true, 419f), 0f)
        // vertical placement unchanged: 3D still adds the lower-third top pad
        assertTrue(f("MainActivity.kt").contains("?: Nav3d.youExtraTopDp(navViewport)), navPadBottom, tick3d, padStart89)")) }
}
