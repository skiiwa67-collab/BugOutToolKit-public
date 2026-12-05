package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.68: speed cluster v1.5.1 + locked bug-out colours (route-styles v2.1). */
class V0668Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val locked = org.json.JSONObject(File("src/main/assets/themes/functional-locked.json").readText())

    @Test fun handoffMd5s() { assertEquals("459ef4faccf091dbad1c40ccace06a2b", Dial.HANDOFF_MD5); assertEquals("611b2979f6ab0c25bc6b144c6feccd53", Dial.MD5SUMS_MD5); assertEquals("144241ef44eb574ea9f891cbf2555d06", Dial.TOKENS_MD5) }
    @Test fun geometry() { assertEquals(118, Dial.DIAM_DP); assertEquals(34, Dial.SIGN_W); assertEquals(54, Dial.SIGN_H)   /* 0.6.86 half-size sign */; assertEquals(52, Dial.TAB_W); assertEquals(48, Dial.TAB_H)
        assertEquals(15 + Dial.TAB2D_X_DP, 139); assertEquals(15 + Dial.TAB3D_X_DP, 122); assertEquals(42f, Dial.ROSE_A_DP)
        assertEquals(16, Dial.READOUT_SP); assertEquals(43, Dial.SPEED_SP); assertEquals(32, Dial.speedSp(103.0)); assertEquals(43, Dial.speedSp(99.4)); assertEquals(16, Dial.CARD_SP); assertEquals(22, Dial.SIGN_NUM_SP) }
    @Test fun billboardSitsOnRose() { assertEquals(4f, Dial.ROSE_CY - Dial.BILL_BOTTOM, 0.01f); assertTrue(Dial.AVG_TOP < Dial.READ_TOP && Dial.READ_TOP < Dial.SPEED_TOP && Dial.SPEED_TOP < Dial.MPH_TOP) }
    @Test fun tabDigits() { assertEquals(16, Dial.tabSp(7)); assertEquals(15, Dial.tabSp(12)); assertEquals(13, Dial.tabSp(103)); assertTrue(src("SpeedDial.kt").contains("HaloText(\"over\", amber")) }
    @Test fun overIsImmediateHidesAfter1s() { val t = Dial.Tab(); assertTrue(t.update(true, 0)); assertTrue(t.update(false, 10)); assertTrue(t.update(false, 1009)); assertFalse(t.update(false, 1010)) }
    @Test fun ghostTint() { assertEquals(0.18f, Dial.ghostAlpha("#E2DFDA")); assertEquals(0.18f, Dial.ghostAlpha("#EDE0C4")); assertEquals(0.18f, Dial.ghostAlpha("#C9C29A"))
        assertEquals(0.32f, Dial.ghostAlpha("#12161A")); assertEquals(0.32f, Dial.ghostAlpha("#000000")); assertFalse(src("SpeedDial.kt").contains("background(TC.chipBg, RoundedCornerShape(10.dp))\n                    .border(3.dp, amber")) }
    @Test fun text3dAndHalo() { assertEquals(Dial.DARK_TEXT, Dial.text3d("#FFFFFF", "#E2DFDA")); assertEquals(0xFFFFFFFF, Dial.text3d("#FFFFFF", "#12161A"))
        assertEquals(1f, Dial.haloAlpha("night-ops")); assertEquals(0.85f, Dial.haloAlpha("dark")); assertEquals(Dial.NIGHT_HALO, Dial.tabHalo("night-ops", "#E69F00")); assertEquals(3f, Dial.HALO_DP) }
    @Test fun roseTiltsWithPitch() { val (x0, y0) = Dial.roseXY(0.0, 0.0, 60.0, 42f); assertEquals(0f, x0, 0.01f); assertEquals(-21f, y0, 0.01f)
        val (x1, y1) = Dial.roseXY(90.0, 0.0, 45.0, 42f); assertEquals(42f, x1, 0.01f); assertEquals(0f, y1, 0.01f)
        val (x2, _) = Dial.roseXY(0.0, 90.0, 45.0, 42f); assertEquals(-42f, x2, 0.01f) }   // map heading east: true north is screen-left
    @Test fun occludedGlyphs() { assertTrue(Dial.occluded(0f, Dial.ROSE_CY - 21f)); assertFalse(Dial.occluded(0f, Dial.ROSE_CY + 21f)); assertFalse(Dial.occluded(42f, Dial.ROSE_CY)) }
    @Test fun threeDWired() { assertTrue(src("MainActivity.kt").contains("pitch = cam3d?.pitch")); val d = src("SpeedDial.kt")
        assertTrue(d.contains("val p3 = pitch?.takeIf { !FxPower.kill }")); assertFalse(d.contains("TYPE_MAGNETIC_FIELD")) }   // fx3d_kill → 2D upright ring
    @Test fun lockedBugoutColours() { assertEquals("#2EB82E", Plans.GREEN); assertEquals("#F2E600", Plans.YELLOW); assertEquals("#E03A3A", Plans.RED)
        assertEquals("#2EB82E", locked.getString("route_bugout_green")); assertEquals("#F2E600", locked.getString("route_bugout_yellow")); assertEquals("#E03A3A", locked.getString("route_bugout_red"))
        assertEquals("#D55E00", locked.getString("lethal_sos")); assertFalse(Plans.COLORS.any { it.equals("#D55E00", true) }) }
    @Test fun bugoutShapes() { val g = RouteStyles.of(RouteKind.PLAN, 0); val y = RouteStyles.of(RouteKind.PLAN, 1); val r = RouteStyles.of(RouteKind.PLAN, 2)
        assertEquals(RouteStyle.Dash.SOLID, g.dash); assertFalse(g.double)
        assertTrue(y.double); assertEquals(110, y.chevronDp); assertEquals(10f, RouteWidth.YELLOW_GAP_DP)
        assertEquals(listOf(8f, 4f), r.dash.dp); assertEquals("#F5F5F5", r.brightCasing); assertEquals(3f, RouteWidth.RED_CASING_EXTRA); assertEquals(150, r.xTickDp) }
    @Test fun youDotStaysCodexV18() { val n = org.json.JSONObject(File("src/main/assets/themes/night-ops.json").readText()).getJSONObject("you_dot_night_ops")
        assertEquals(3, n.getInt("ring_dp")); assertEquals("#366984", n.getString("outer_ring")) }
}
