package com.skiiwa.bugout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** vc124 (Chris 11:29): no persistent rig chips on the nav map; brief popups; hazmat = red border on the truck button. */
class V124PopupTest {
    private fun f(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    private fun cav(k: Clearance.Kind) = Clearance.Caveat(k, "long", "short", "tiny")

    @Test fun popupsAutoHide() { assertEquals(4000L, Toast124.SHOW_MS); assertEquals(300, Toast124.FADE_MS)
        assertTrue(Toast124.visible(0L, 0L)); assertTrue(Toast124.visible(0L, 3999L)); assertFalse(Toast124.visible(0L, 4000L)); assertFalse(Toast124.visible(0L, 3_600_000L)); assertFalse(Toast124.visible(null, 5L))
        val t = f("Toast124.kt"); assertTrue(t.contains("on = true; delay(Toast124.SHOW_MS); on = false")); assertTrue(t.contains("exit = fadeOut(tween(Toast124.FADE_MS))"))
        assertTrue(t.contains("maxLines = 1, softWrap = false")); assertTrue(t.contains("screenWidthDp * Toast124.MAX_W_FRAC")); assertEquals(0.4f, Toast124.MAX_W_FRAC, 0f) }
    @Test fun nothingPersistsOnTheNavMap() { val m = f("MainActivity.kt")
        assertFalse(m.contains("HazmatNavChip("))   // (1) the hazmat chip is gone
        assertTrue(m.contains("TruckModeChips(truck,") && m.contains("ModeChips.semi(navActive, navMode, tier) && !navActive) TruckModeChips"))   // (3) no truck pill while navigating
        assertTrue(m.contains("truckWarn = null, truckWarnTiny = null, postedCar = false"))   // (2)(3) nothing in the cluster
        assertTrue(m.contains("NavPopups124(navActive && navMode == TravelMode.SEMI, truck,")) }
    @Test fun tripPopupTextAndTap() { val t = Truck(); val s = Toast124.trip(t, true)
        assertTrue(s.startsWith("Truck · ")); assertTrue(s.endsWith(" · posted (car)")); assertFalse(Toast124.trip(t, false).contains("posted"))
        assertTrue(f("MainActivity.kt").contains("{ navStop = SheetStop.HALF; Toast124.tap++ }")) }
    @Test fun noClearancePopupWithoutConflict() { listOf(Clearance.Kind.NONE, Clearance.Kind.NOT_CHECKED, Clearance.Kind.UNKNOWN).forEach { assertNull(Toast124.clearance(cav(it))) }
        assertNull(Toast124.clearance(null)); assertEquals("short", Toast124.clearance(cav(Clearance.Kind.LOW))); assertEquals("short", Toast124.clearance(cav(Clearance.Kind.KEPT)))
        assertTrue(f("MainActivity.kt").contains("navCaveat()?.takeIf { Toast124.conflict(it) }")) }   // browse chip: no "none found" either
    @Test fun conflictPopupNeverBlocksNorReroutes() { val t = f("Toast124.kt"); val p = t.substring(t.indexOf("@Composable fun Popup124"))
        listOf("clickable", "pointerInput", "onClick", "Dialog", "Button").forEach { assertFalse(it, p.contains(it)) }
        val n = t.substring(t.indexOf("@Composable fun NavPopups124")); assertFalse(n.contains("->  Unit") || n.contains(": () -> Unit"))   // no callbacks: it cannot change the route
        listOf("bridgeEx", "reroute", "navRoute =").forEach { assertFalse(it, n.contains(it)) } }
    @Test fun hazmatRedBorderFollowsTheToggle() { Fam119.F.values().forEach { fm -> assertNull(Toast124.border(false, fm)); assertEquals(Toast124.hzRed(fm), Toast124.border(true, fm)) }
        assertEquals(0xFFB3261E, Toast124.hzRed(Fam119.F.LIGHT)); assertEquals(0xFFF2B8B5, Toast124.hzRed(Fam119.F.DARK))
        assertTrue(f("MainActivity.kt").contains("hz = Toast124.border(hzOn && navMode == TravelMode.SEMI, Fam119.current())"))
        val d = f("Declutter95.kt"); assertTrue(d.contains(".border(if (hz != null) 2.dp else 1.dp, hz?.let { Color(it) } ?: TC.chipBorder"))
        assertTrue(f("MapRail119.kt").contains("EtaChip95(r, p, nowMs, maxDp, onTap, hz, clr)")) }
}

/** vc124 (Chris 11:31): red vertical arrow along the truck icon on a real height conflict; clears when it passes; never blocks. */
class V124HeightArrowTest {
    private fun f(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    private fun cav(k: Clearance.Kind) = Clearance.Caveat(k, "l", "s", "t")
    @Test fun arrowOnlyOnARealConflictAndClears() { Fam119.F.values().forEach { fm ->
            assertEquals(Toast124.hzRed(fm), Toast124.arrow(true, cav(Clearance.Kind.LOW), fm)); assertEquals(Toast124.hzRed(fm), Toast124.arrow(true, cav(Clearance.Kind.KEPT), fm))
            listOf(Clearance.Kind.NONE, Clearance.Kind.NOT_CHECKED, Clearance.Kind.UNKNOWN).forEach { assertNull(Toast124.arrow(true, cav(it), fm)) }
            assertNull(Toast124.arrow(true, null, fm)); assertNull(Toast124.arrow(false, cav(Clearance.Kind.LOW), fm)) } }
    @Test fun arrowSitsOnTheTruckButtonAndNeverBlocks() {
        assertTrue(f("Declutter95.kt").contains("ModeIcon(it, ic, tint = TC.chipFg); clr?.let { c -> HeightArrow124(c, ic) }"))
        assertTrue(f("MainActivity.kt").contains("clr = Toast124.arrow(navMode == TravelMode.SEMI, navCaveat(), Fam119.current())"))
        val a = f("Toast124.kt").let { it.substring(it.indexOf("@Composable fun HeightArrow124"), it.indexOf("/** One compact popup")) }
        assertTrue(a.contains("Modifier.size((iconDp * Toast124.ARROW_W_FRAC).dp, iconDp.dp)"))   // as tall as the icon
        listOf("clickable", "pointerInput", "onClick", "navRoute", "bridgeEx").forEach { assertFalse(it, a.contains(it)) } }
}
