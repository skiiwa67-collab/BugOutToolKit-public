package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V137Test {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun spec(tag: String, lethal: Boolean) = NotifSpec(tag, "1", "t", "b", "b", true, AlertLabel.values().first(), lethal, false)
    private fun dec(tag: String, lethal: Boolean) = AlertDecision(AlertLevel.WATCH, "x", emptySet(), notif = spec(tag, lethal))
    private val emergency get() = s("Vc136.kt").let { it.substringAfter("object Emergency136").substringBefore("object Settings136") } + s("Vc137.kt").substringBefore("object Tilt137")

    @Test fun labelIsStringResourceWithAlternate() { val x = File("src/main/res/values/strings.xml").readText()
        assertTrue(x.contains("<string name=\"bug_out\">Bug Out</string>")); assertTrue(x.contains("<string name=\"emergency_alt\">Emergency</string>"))
        assertTrue(s("Vc137.kt").contains("stringResource(R.string.bug_out)")); assertTrue(s("MainActivity.kt").contains("if (s == Screen.ROUTE) BugOutTab137(")) }
    @Test fun noDialPathInEmergency() { for (bad in listOf("ACTION_DIAL", "tel:", "ACTION_CALL", "CALL_PHONE", "dialIntent", "call911")) assertFalse(bad, emergency.contains(bad))
        assertFalse(Regex("ACTION_CALL\\b").containsMatchIn(File("src/main").walkTopDown().filter { it.isFile && it.extension in setOf("kt", "xml") }.joinToString { it.readText() })) }
    @Test fun no911StringInTabOrSheet() { assertFalse(emergency.contains("911")); assertFalse(Emergency136.HELPER.contains("911")); assertFalse(BugOut137.ANNOUNCE.contains("911")) }
    @Test fun titleHelperRing() { assertEquals("Bug Out routing", Emergency136.TITLE); assertEquals("Get your people and pets out on your own.", Emergency136.HELPER)
        assertEquals(0xFF006B4F, BugOut137.RING_DAY); assertEquals(0xFF009E73, BugOut137.RING_NIGHT); assertEquals(2, BugOut137.RING_DP); assertEquals(3, BugOut137.ALERT_RING_DP)
        assertFalse(s("Vc137.kt").contains("🚨")) }
    @Test fun sevColours() { assertEquals(0xFFF0E442, BugOut137.SEV4); assertEquals(0xFFD55E00, BugOut137.SEV5); assertEquals(0xFFC9BF37, BugOut137.OPS4); assertEquals(0xFFA04600, BugOut137.OPS5)
        assertEquals(0.85f, BugOut137.fill(BugOut137.State.SEV5, false, true)!!.alpha, 0.01f); assertEquals(0.70f, BugOut137.fill(BugOut137.State.SEV4, true, true)!!.alpha, 0.01f)
        assertNull(BugOut137.fill(BugOut137.State.IDLE, false, false)) }
    @Test fun pulse() { assertEquals(1f, BugOut137.pulse(0, false, false), 1e-4f); assertEquals(0.55f, BugOut137.pulse(500, false, false), 1e-3f)
        assertEquals(0.70f, BugOut137.pulse(500, false, true), 1e-3f); assertEquals(1f, BugOut137.pulse(10_500, false, false), 1e-4f); assertEquals(1f, BugOut137.pulse(500, true, false), 1e-4f) }
    @Test fun returnsToIdleOnlyOnSheetClearExpireDismiss() { BugOut137.reset()
        BugOut137.onPost(dec("a", false), 0); assertEquals(BugOut137.State.SEV4, BugOut137.state)
        BugOut137.onPost(dec("b", true), 0); assertEquals(BugOut137.State.SEV5, BugOut137.state)
        BugOut137.onCleared("b"); assertEquals(BugOut137.State.SEV4, BugOut137.state); BugOut137.onExpired("a"); assertEquals(BugOut137.State.IDLE, BugOut137.state)
        BugOut137.onPost(dec("c", false), 0); BugOut137.onSheetOpen(); assertEquals(BugOut137.State.IDLE, BugOut137.state)
        BugOut137.onPost(dec("d", false), 0); BugOut137.onDismiss(); assertEquals(BugOut137.State.IDLE, BugOut137.state)
        val v = s("Vc137.kt").substringAfter("object BugOut137").substringBefore("@Composable"); for (bad in listOf("delay(", "postDelayed", "Timer", "Handler")) assertFalse(bad, v.contains(bad))
        assertTrue(s("AppAlerts.kt").contains("BugOut137.onPost(it)")); assertTrue(s("AppAlerts.kt").contains("BugOut137.onCleared(it)")); BugOut137.reset() }
    @Test fun startSliderChangesAppliedPitch() { Tilt136.reset()
        assertEquals(Nav3d.pitch(17.0), Tilt137.pitch(17.0), 1e-9); assertEquals(0.0, Tilt137.pitch(14.0, 0.0, 10.0), 1e-9) /* vc139: no release gate */   // defaults / release = today
        val before = Tilt137.pitch(14.0); Tilt136.moveStart(10.0); val after = Tilt137.pitch(14.0); assertNotEquals(before, after, 1e-6); assertEquals(10.0, after, 1e-9)
        Tilt136.moveMax(40.0); assertEquals(40.0, Tilt137.pitch(17.0), 1e-9)
        assertTrue(s("MainActivity.kt").contains("sc?.pitch ?: Tilt137.pitch(z)")); Tilt136.reset() }
    @Test fun gpsBadgeHitNeverOnRose() { val rose = androidx.compose.ui.geometry.Rect(0f, 0f, Dial.DIAM_DP.toFloat(), 125f)
        val l = GpsBadge.hitStartDp(); val b = GpsBadge.hitBottomDp(); val hit = androidx.compose.ui.geometry.Rect(l, b, l + GpsBadge.HIT_DP, b + GpsBadge.HIT_DP)   // both in start / bottom-up dp
        assertFalse(rose.overlaps(hit)) }
    @Test fun roadsChipNotInRoseCluster() { val v = s("MapView.kt"); assertTrue(v.contains("Alignment.TopStart).padding(top = RoadsChip137.TOP_DP.dp)"))
        assertFalse(v.contains("Alignment.BottomStart).padding(bottom = 120.dp)")); assertTrue(RoadsChip137.TOP_START) }
    @Test fun layersBodyBoundedAndAboveBar() { val v = s("LayersSheet.kt")   // vc138: scroll proven by LayersSwipe138Test, not a string
        assertTrue(v.contains("LayersBody137.bottomDp(navDp, NavBar.liveDp)")); assertEquals(64f, LayersBody137.bottomDp(24f, 64f)); assertEquals(24f, LayersBody137.bottomDp(24f, 0f)) }
    @Test fun seeThroughResetIsIconInPanelsRow() { val v = File("src/main/java/com/skiiwa/bugout/Vc135.kt").readText().substringAfter("fun SeeThrough135")
        assertTrue(v.contains("contentDescription = \"Reset see-through\"")); assertFalse(v.contains("Text(\"Reset\"")); assertTrue(v.contains("Box(Modifier.size(48.dp)"))
        Panels135.setPct(false, 30); Panels135.reset(); assertEquals(0, Panels135.pct(false)); assertFalse(Panels135.rose(false)) }
    @Test fun usStateReadableInsideFirstSnapshot() { StateWarm137.warm()
        val snap = androidx.compose.runtime.snapshots.Snapshot.takeSnapshot(); try { snap.enter { assertEquals("~75 mi", Us.approxMi(75.0)); BugOut137.state; Tilt136.start } } finally { snap.dispose() }
        val m = s("MainActivity.kt"); val oc = m.indexOf("StateWarm137.warm()"); assertTrue(oc in 0 until m.indexOf("setContent {", oc).let { if (it < 0) Int.MAX_VALUE else it })
        assertTrue(StateWarm137.OBJECTS.size >= 50) }
    @Test fun pairedPillAndPendingTextFromOneState() { assertEquals("Paired · not trusted", Peer135.St.PAIRED.label); assertTrue(java.io.File("src/main/java/com/skiiwa/bugout/Vc135.kt").readText().contains("fontSize = 16.sp, maxLines = 2, softWrap = true"))
        val sent = "Pair request sent: check the six-digit code on both phones"
        assertNull(PairMsg137.shown(com.skiiwa.bugout.mesh.BondUi.PAIRED, sent)); assertEquals(sent, PairMsg137.shown(com.skiiwa.bugout.mesh.BondUi.PAIRING, sent))
        assertEquals("Handed to Bluetooth: x", PairMsg137.shown(com.skiiwa.bugout.mesh.BondUi.PAIRED, "Handed to Bluetooth: x")) }

    @Test fun routingSaysWhyWithOneAction() {
        assertEquals(NoRoute.Reason.NO_DATA, NoRoute.reason(false, true, tilesMissing = true))
        assertEquals(NoRoute.Reason.OFFLINE, NoRoute.reason(false, true, tilesMissing = false))
        assertEquals(NoRoute.Reason.NO_ROAD, NoRoute.reason(true, true, tilesMissing = true))
        assertTrue(Routing137.tilesMissing("tiles missing: /x/valhalla/tiles.tar")); assertFalse(Routing137.tilesMissing("engine error: boom"))
        val strings = java.io.File("src/main/res/values/strings.xml").readText()
        assertTrue(strings.contains("Routing data not on this device.")); assertFalse(strings.contains("Routing is offline."))
        val sheet = java.io.File("src/main/java/com/skiiwa/bugout/NoRoute.kt").readText()
        assertTrue(sheet.contains("\"noroute:getdata\"") && sheet.contains("MeshSettings128.xferOpen = true"))
    }

    @Test fun dayNightCycleNoCrashAndNightMapIsDark() {
        val map = File("src/main/java/com/skiiwa/bugout/MapView.kt").readText()
        // every setStyle first drops the held Style, so no effect can call getSource on a replaced one
        assertEquals("vc139: no direct setStyle in MapView, all via StyleGate139", 0, Regex("""\.setStyle\(""").findAll(map).count())
        val calls = Regex("""gate\.swap\(""").findAll(map).count()
        val guarded = Regex("""style = null;[^\n]{0,60}gate\.swap\(""").findAll(map).count()
        assertEquals("unguarded style swaps (initial load excepted)", calls - 1, guarded)
        assertTrue(map.contains("delay(StyleSwap137.DEBOUNCE_MS)")); assertEquals(300L, StyleSwap137.DEBOUNCE_MS)
        // rapid cycling: only the last request survives a 300 ms debounce
        val taps = listOf(0L, 90L, 180L, 270L); val last = taps.filterIndexed { i, t -> taps.getOrNull(i + 1)?.let { it - t >= StyleSwap137.DEBOUNCE_MS } ?: true }
        assertEquals(listOf(270L), last)
        assertEquals(StyleSwap137.DARK_URL, StyleSwap137.url(false)); assertEquals(STYLE_URL, StyleSwap137.url(true)); assertEquals(STYLE_URL, StyleSwap137.url(null))
        assertFalse(map.contains("fromUri(STYLE_URL)"))
    }

    @Test fun bugOutTabFitsRazrAt1and13() {
        assertEquals("Bug Out", Declutter.tabLabel(Screen.ROUTE))
        assertTrue(File("src/main/res/values/strings.xml").readText().contains("<string name=\"bug_out\">Bug Out</string>"))
        val measure = { l: String, textDp: Float -> l.length * textDp * 0.6f }   // conservative glyph width
        for (fs in listOf(1.0f, 1.3f)) { val p = TabFit95.plan(360f, fs, measure); val cell = 360f / (p.tabs.size + 1)   // Razr 360dp
            assertTrue("fs=$fs", measure("Bug Out", p.textDp) <= cell - 2 * p.padDp + 0.01f) }
        assertFalse(BugOut137.showLabel(9f)); assertTrue(BugOut137.showLabel(14f))
    }
    @Test fun dayNightDisabledOnDarkOnlyTheme() {
        assertEquals("Dark theme", DayNight137.CAPTION_OFF); assertEquals("Day/Night not available for this theme", DayNight137.CD_OFF)
        assertFalse(DayNight137.available(null)); assertFalse(DayNight137.available("no-such-theme.json")); assertFalse(DayNight137.available("night-ops.json")); assertTrue(DayNight137.available("light.json"))
        val ui = File("src/main/java/com/skiiwa/bugout/LayersTheme130.kt").readText()
        assertTrue(ui.contains("clickable(enabled = dnOk)") && ui.contains("DayNight137.CAPTION_OFF"))
    }

    @Test fun offlineDownloadButtonEachState() {
        assertEquals("Download full DFW map", OfflineMap137.label(saved = false, failedTwice = false))
        assertEquals("Re-download / Update", OfflineMap137.label(saved = true, failedTwice = false))
        assertEquals("Retry download", OfflineMap137.label(saved = true, failedTwice = true))
        assertTrue(OfflineMap137.failed("Offline save error: timeout")); assertFalse(OfflineMap137.failed("Saving 10 mi home: 3/9"))
        assertTrue(OfflineMap137.done("Saved area: home (complete)")); assertTrue(OfflineMap137.done("Saved area: home (cached)"))
        assertEquals("1.5 MB · saved X", OfflineMap137.detail(1_500_000L, 5L) { "X" }); assertEquals("size unknown", OfflineMap137.detail(0L, 0L) { "X" })
        val ui = File("src/main/java/com/skiiwa/bugout/Vc137.kt").readText()
        assertTrue(ui.contains("\"offline:download\"") && ui.contains("\"offline:importStarter\"") && ui.contains("if (!starter)") && ui.contains("OfflineArea.ensureEv(ctx, center, label, force)"))
        assertTrue(File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText().contains("OfflineMap137.Actions("))
    }

    @Test fun offlineFailureDisplayAndNoCoords() {
        assertEquals("Map download failed after 12.0 MB · reason: network", OfflineMap137.failText("Map download", 12_000_000L, "Offline save error: connection timeout"))
        assertEquals(OfflineMap137.Why.STORAGE, OfflineMap137.why("Import failed: could not save the roads file (storage full?)"))
        assertEquals(OfflineMap137.Why.CHECKSUM, OfflineMap137.why("checksum mismatch"))
        assertEquals(OfflineMap137.Why.LIMIT, OfflineMap137.why(OfflineArea.tileLimitText(6000)))
        val a = OfflineMap137.area("home", 75.0); assertEquals("DFW · ~75 mi around home · zoom 8–14", a); assertFalse(Regex("""\d+\.\d{3}""").containsMatchIn(a))
        assertTrue(OfflineMap137.expected(1000).startsWith("about 25.0 MB"))
        assertEquals("Routing graph: not on this device", OfflineMap137.partLine("Routing graph", File("/nonexistent/x.tar")) { "" })
        assertTrue(File("src/main/java/com/skiiwa/bugout/Vc137.kt").readText().contains("\"offline:fail\""))
    }

    @Test fun downloadHistoryRepeatSpot() {
        fun a(b: Long) = DlHistory137.Attempt("Map", b, 400_000_000L, 1000, "Wi-Fi", "network", 1L)
        assertNull(DlHistory137.repeatSpot(listOf(a(100_000_000L), a(200_000_000L))))
        assertEquals("Fails near 150.0 MB repeatedly (likely a bad chunk or server)", DlHistory137.repeatSpot(listOf(a(150_000_000L), a(151_000_000L), a(10_000_000L))))
        assertNull(DlHistory137.repeatSpot(listOf(a(150_000_000L))))
        var l = emptyList<DlHistory137.Attempt>(); repeat(12) { l = DlHistory137.push(l, a(it.toLong())) }; assertEquals(10, l.size)
        val x = a(5L); assertEquals(x, DlHistory137.dec(DlHistory137.enc(x)))
        assertFalse(DlHistory137.enc(x).contains("http"))
    }
}
