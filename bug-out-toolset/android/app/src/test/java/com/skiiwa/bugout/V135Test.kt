package com.skiiwa.bugout

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import com.skiiwa.bugout.mesh.BondUi

class V135Test {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun node(heard: Boolean, last: Long, bond: BondUi?, trust: TrustState = TrustState.UNKNOWN) =
        MeshNode(PeerId("A1"), "x", NodeKind.PEER, trust = trust, reachableNow = heard, lastSeenMs = last, bestRssiDbm = null, capabilities = emptySet(), address = "A1", bond = bond, radio = NodeRadio.CLASSIC)

    // item 1: tilt
    @Test fun overviewAutoEndsIn3dNavWithFix() { assertTrue(Tilt135.autoEnd(true, true, true, false, false, false)) }
    @Test fun overviewRespectsRealHolds() {
        assertFalse(Tilt135.autoEnd(true, true, true, panned = true, altHold = false, dotsHold = false))
        assertFalse(Tilt135.autoEnd(true, true, true, false, altHold = true, dotsHold = false))
        assertFalse(Tilt135.autoEnd(true, true, true, false, false, dotsHold = true))
        assertFalse(Tilt135.autoEnd(true, true, hasFix = false, panned = false, altHold = false, dotsHold = false))
        assertFalse(Tilt135.autoEnd(true, nav3d = false, hasFix = true, panned = false, altHold = false, dotsHold = false)) }
    @Test fun overviewEaseIsShort() { assertTrue(Tilt135.OVERVIEW_MS in 2000..5000) }
    @Test fun effectWiredAndPitchSteep() { assertTrue(s("MainActivity.kt").contains("Tilt135Effect(navActive && view3d")); assertTrue(SpeedCam127.pitch(0.0) >= 30.0)
        assertTrue(s("Vc135.kt").contains("Start122.overview = false")); assertFalse(s("Vc135.kt").contains("Follow126.lock")) }

    // item 2: alt labels
    @Test fun altLabelsStayBelowBanner() { val top = AltLbl135.topPx(120f, 2f); assertEquals(256f, top, 0.01f)
        assertFalse(AltLbl135.shows(100f, top)); assertTrue(AltLbl135.shows(300f, top)); assertEquals(300f, AltLbl135.bottomDp(80f, 300f), 0f)
        assertTrue(s("AltRoutes.kt").contains("AltRoutes.Box(startDp * dens, top135,")) }

    // item 3: peer card
    @Test fun peerStatuses() { val now = 10_000_000L
        assertEquals(Peer135.St.NOT_HEARD, Peer135.status(node(false, 0, null), now))
        assertEquals(Peer135.St.OFFLINE, Peer135.status(node(false, now - 2 * 3_600_000L, BondUi.PAIRED), now))
        assertEquals(Peer135.St.TRUSTED, Peer135.status(node(true, now, BondUi.PAIRED, TrustState.TRUSTED), now))
        assertEquals(Peer135.St.PAIRED, Peer135.status(node(true, now, BondUi.PAIRED), now)) }
    @Test fun okabeItoColours() { assertEquals(0xFF006B4F, Peer135.St.TRUSTED.day); assertEquals(0xFF009E73, Peer135.St.TRUSTED.night)
        assertEquals(0xFFF0E442, Peer135.St.PAIRED.night); assertTrue(Peer135.St.OFFLINE.dashed); assertEquals(32, Peer135.CHIP_DP); assertEquals(0.12f, Peer135.TINT, 0f) }
    @Test fun line2AndCap() { assertEquals("📱 ~10 ft · seen just now", Peer135.line2("📱", "~10 ft", "seen just now")); assertEquals(0.6f, Peer135.MAX_H, 0f) }
    @Test fun pillHidesWhileCardOpen() { assertFalse(Peer135.pillShown(true)); assertTrue(Peer135.pillShown(false))
        assertTrue(s("MeshMapScreen.kt").contains("if (Peer135.pillShown(selNode != null)) OfflineTray127(")) }
    @Test fun cardStructure() { val m = s("MeshMapScreen.kt"); assertTrue(m.contains("PeerActions135(")); assertTrue(m.contains("HowToSend135(hk.title)"))
        assertTrue(m.contains("Modifier.weight(1f, fill = false).verticalScroll")); assertTrue(s("Vc135.kt").contains("FlowRow(")) }
    @Test fun spokenTurnsInMenuAndSatInRouteOptions() { assertTrue(s("MainActivity.kt").contains("SpokenRow135 {"))
        val a = s("AltRoutes120.kt"); assertTrue(a.indexOf("MapData134()") > a.indexOf("fun AltRoutesSettings120")); assertTrue(s("Why126.kt").contains("MapDataPointer135()")) }

    // item 4: see-through panels
    @Test fun panelsSteps() { assertEquals(0, Panels135.clampPct(1f)); assertEquals(50, Panels135.clampPct(51f)); assertEquals(90, Panels135.clampPct(100f)); assertEquals(5, Panels135.STEP) }
    @Test fun nothingInvisibleAndBannerFloor() { assertTrue(Panels135.alphaFor(90) >= 0.10f); assertEquals(0.35f, Panels135.alphaFor(90, Panels135.BANNER_FLOOR), 0.001f) }
    @Test fun roseFloorRF2() { val c = Color(0xFF1A1F27); assertEquals(0.30f, Panels135.roseFill(c, true, 90).alpha, 0.01f); assertEquals(0.5f, Panels135.roseFill(c, true, 50).alpha, 0.01f) }
    @Test fun roseOffUnchangedTG1() { val c = Color(0xE61A1F27); assertEquals(c, Panels135.roseFill(c, false, 90)); assertEquals(c, Panels135.fade(c, 0)) }
    @Test fun haloBelow60() { assertFalse(Panels135.haloOn(40)); assertTrue(Panels135.haloOn(45)) }
    @Test fun contrastCT1() { for (night in listOf(false, true)) for (bd in listOf(Color.White, Color.Black, Color(0xFF808080))) {
        assertTrue(Panels135.contrastWithHalo(Color.White, bd, night) >= 4.5); assertTrue(Panels135.contrastWithHalo(Color.Black, bd, night) >= 4.5) } }
    @Test fun resetCT2() { Panels135.dayPct = 50; Panels135.nightPct = 40; Panels135.roseDay = true; Panels135.reset()
        assertEquals(0, Panels135.dayPct); assertEquals(0, Panels135.nightPct); assertFalse(Panels135.roseDay) }
    @Test fun seeThroughUnderBrightness() { assertTrue(s("LayersSheet.kt").contains("BrightnessRow(k, Modifier.row(-1)); Box(") && s("LayersSheet.kt").contains("{ SeeThrough135(k) }"))
        val v = s("Vc135.kt"); assertFalse(v.contains("Experimental. May be removed.")); assertTrue(v.contains("Include compass rose")) }   // vc136 item 5
    @Test fun excludedSurfacesUntouched() { assertTrue(s("NavGuide.kt").contains("Panels135.sheet(TC.panel, stop)")) }
    @Test fun rosePaintOnlyAtFill() { assertEquals(1, Regex("Panels135").findAll(s("SpeedDial.kt")).count()) }
}
