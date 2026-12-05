package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.52 #5: Back from a card closes only the card; the open-map intent reaches a running activity. */
class V0652BackTest {
    private val map = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    private val act = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    private val man = File("src/main/AndroidManifest.xml").readText()
    @Test fun backClosesCardFirst() { assertTrue(map.contains("Dialog(::onBack,"))
        assertTrue(map.contains("sel != null -> { sel = null; cardTopPx = Float.MAX_VALUE }; else -> onClose()"))
        assertFalse(map.contains("Dialog(onClose,")) }
    @Test fun openMapIntentWhileRunning() { assertTrue(man.contains("android:launchMode=\"singleTop\""))
        assertTrue(act.contains("super.onNewIntent(intent); setIntent(intent)")) }
}

/** 0.6.52 #1/#2: transfer history format + readout. */
class V0652TransferTest {
    private val bt = File("src/main/java/com/skiiwa/bugout/BtPairScreen.kt").readText()
    private val map = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    private val set = File("src/main/java/com/skiiwa/bugout/RadioDiagUi.kt").readText()
    private val x = Xfer("AA:BB:CC:DD:EE:FF", true, "BugOutToolKit-0.6.52.apk.zip", 12_400_000, 82_000, 1_760_000_000_000, "ok (est.)", "Bluetooth share (OBEX)")
    @Test fun roundTripNeverLosesFields() { assertEquals(x, Transfers.decode(Transfers.encode(x)))
        val tabby = x.copy(file = "a\tb\nc"); assertEquals("a b c", Transfers.decode(Transfers.encode(tabby))!!.file)
        assertNull(Transfers.decode("garbage")); assertNull(Transfers.decode("a\tout\tf\tNaN\t1\t2\tok\tv")) }
    @Test fun readoutSizeTimeSpeed() { assertEquals("12.4 MB in 82 s · 0.15 MB/s (est.)", Transfers.readout(x))
        assertEquals("812 B in 0.4 s · 2 KB/s", Transfers.readout(x.copy(bytes = 812, ms = 400, result = "ok")))
        assertNull(Transfers.mbps(10, 0)); assertNull(Transfers.mbps(0, 10))
        val k = Transfers.key("AA:BB:CC:DD:EE:FF"); assertEquals(listOf(x.copy(mac = k, ts = 3), x.copy(mac = k, ts = 1)), Transfers.forMac(listOf(x.copy(mac = k, ts = 1), x.copy(mac = Transfers.key("11:22:33:44:55:66")), x.copy(mac = k, ts = 3)), "aa:bb:cc:dd:ee:ff")) }
    @Test fun everyPathRecords() { assertEquals(4, Regex("Transfers\\.add\\(").findAll(bt).count())   // OBEX ok/failed, RFCOMM send, RFCOMM receive
        assertTrue(bt.contains("noteObexStart(target, file.name, file.length())") && bt.contains("noteObexStart(btSendTarget, names,"))
        assertTrue(map.contains("testTag(\"card:transfers\")") && map.contains("Transfers.plain(x)"))
        assertTrue(set.contains("Tog(\"Keep transfer history\"") && set.contains("Clear history (")) }
}

/** 0.6.52 #2b: arrows along the link in the transfer direction, width by bytes, speed by throughput. */
class V0652FlowTest {
    private val map = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    private fun x(out: Boolean, ts: Long, bytes: Long = 1_000_000) = Xfer("m", out, "f", bytes, 1000, ts, "ok", "v")
    @Test fun directionAndTwoWay() { val now = 100_000L
        assertNull(MeshGraph.flow(now, null, emptyList(), null))
        assertNull(MeshGraph.flow(now, null, listOf(x(true, now - 30_000)), null))   // finished > 20 s ago: still
        assertEquals(setOf(1), MeshGraph.flow(now, Transfers.Live(true, 10, now - 1000), emptyList(), null)!!.lanes)
        assertEquals(setOf(-1), MeshGraph.flow(now, null, listOf(x(false, now - 5000)), null)!!.lanes)
        assertEquals(setOf(1, -1), MeshGraph.flow(now, Transfers.Live(true, 10, now), listOf(x(false, now - 1000)), null)!!.lanes) }
    @Test fun widthAndSpeedScale() { assertTrue(MeshGraph.flowWidthDp(12_000_000) > MeshGraph.flowWidthDp(20_000))
        assertEquals(3f, MeshGraph.flowWidthDp(null)); assertTrue(MeshGraph.flowWidthDp(Long.MAX_VALUE) <= 8f)
        assertTrue(MeshGraph.arrowCycles(2e6) > MeshGraph.arrowCycles(80e3)); assertEquals(1, MeshGraph.arrowCycles(null))
        // out arrows run YOU→node (t grows), in arrows node→YOU
        assertTrue(MeshGraph.arrowT(0.2f, 1, 0, 3, 1) > MeshGraph.arrowT(0.1f, 1, 0, 3, 1)); assertTrue(MeshGraph.arrowT(0.2f, 1, 0, 3, -1) < MeshGraph.arrowT(0.1f, 1, 0, 3, -1))
        assertFalse(map.contains("drawCircle(col, 4f")) }   // arrows, not dots
}

/** 0.6.52 #4 radial art pass. */
class V0652ArtTest {
    private val map = File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText()
    private fun n(id: String, ty: DevType = DevType.PHONE, heard: Boolean = true, role: NodeRole = NodeRole.NONE, bond: BondUi = BondUi.NONE) =
        MeshNode(PeerId(id), "dev$id", NodeKind.PEER, nodeRole = role, reachableNow = heard, lastSeenMs = 1L, bestRssiDbm = -60,
            capabilities = emptySet(), address = id, bond = bond, radio = NodeRadio.CLASSIC, type = ty)
    @Test fun logScaleWithMinDistance() { val rs = listOf(-30, -50, -60, -70, -80, -90, -100).map { MeshGraph.ringR(it) }
        assertEquals(rs.sorted(), rs); assertTrue(rs.all { it >= MeshGraph.R_MIN && it <= MeshGraph.R_MAX })
        assertTrue("never on top of YOU / the compass", MeshGraph.R_MIN > MeshGraph.TICK_R + 0.6f)
        assertTrue((MeshGraph.ringR(-60) - MeshGraph.ringR(-50)) > (MeshGraph.ringR(-100) - MeshGraph.ringR(-90)) * 0.9f) }   // log: near spread ≥ far spread
    @Test fun spreadFitsAndEveryNodeTappable() { val nodes = (0 until 9).map { n("A1:00:00:00:00:0$it", heard = it % 2 == 0) }
        val pos = nodes.mapIndexed { i, x -> x.id to MeshGraph.place(i, MeshGraph.ringRssi(-50 - i * 6)) }.toMap()
        val rail = floatArrayOf(1080f - 190f, 2100f - 630f); val you = MeshGraph.V3(0f, 0f, MeshGraph.NODE_H)
        val z = MeshGraph.spreadZoom(pos.values.toList() + you, 0f, 1080f, 0f, 2100f, 63f, rail)
        assertTrue(z > MeshGraph.fitZoom(pos.values.toList() + you, 0f, 1080f, 0f, 2100f, 63f, railRect = rail) * 0.75f)
        nodes.forEach { x -> val p = MeshGraph.projectIn(pos.getValue(x.id), 0f, z, 1080f, 0f, 2100f)
            assertTrue(p.x in 0f..1080f && p.y in 0f..2100f); assertFalse(p.x > rail[0] && p.y > rail[1])
            assertEquals(x.id, MeshGraph.hitTest(nodes, pos, 0f, z, 1080f, 0f, 2100f, p.x, p.y, 126f)?.id) } }
    @Test fun priorityOrder() { val sel = "S"
        val r = listOf(MeshGraph.rank(n("S"), sel, false), MeshGraph.rank(n("a"), sel, true), MeshGraph.rank(n("b", role = NodeRole.FAMILY), sel, false),
            MeshGraph.rank(n("c", DevType.BUGOUT), sel, false), MeshGraph.rank(n("d"), sel, false), MeshGraph.rank(n("e", DevType.COMPUTER), sel, false), MeshGraph.rank(n("f", DevType.COMPUTER, heard = false), sel, false))
        assertEquals(r.sorted(), r); assertEquals(r.toSet().size, r.size) }
    @Test fun overlapShrinksOnlyTheLessImportant() { val c = listOf(floatArrayOf(0f, 0f, 50f), floatArrayOf(40f, 0f, 50f), floatArrayOf(500f, 0f, 50f))
        val o = MeshGraph.overlaps(c, listOf(0, 4, 4)); assertEquals(0f, o[0]); assertTrue(o[1] > 0.5f); assertEquals(0f, o[2]) }
    @Test fun easedHysteresis() { var s = 1f; repeat(20) { s = MeshGraph.nextScale(s, 0.9f, 16, false) }; assertEquals(MeshGraph.SCALE_MIN, s, 0.02f)
        assertEquals(0.7f, MeshGraph.nextScale(0.7f, 0.05f, 16, false), 1e-5f)   // between 0 and 10 %: hold (no flicker)
        assertTrue(MeshGraph.nextScale(0.7f, 0f, 16, false) > 0.7f); assertEquals(1f, MeshGraph.nextScale(0.7f, 0f, 150, false), 1e-5f)   // full ease in 150 ms
        assertEquals(1f, MeshGraph.nextScale(0.6f, 1f, 16, true))   // YOU / selected / SOS never shrink
        assertEquals(16f, MeshGraph.labelSp(1f)); assertEquals(16f, MeshGraph.labelSp(0.6f)); assertTrue(MeshGraph.iconOnly(0.6f, 0.8f, false)); assertFalse(MeshGraph.iconOnly(0.6f, 0.8f, true)) }
    @Test fun artRules() { assertTrue(map.contains("drawCircle(MeshMap.TrafficOut, youR, Offset(youP.x, youP.y))"))   // YOU = cyan dot
        assertFalse(map.contains("drawCircle(col.copy(alpha = 0.18f), r * 2.2f"))   // no grey halo blobs
        assertTrue(map.contains("drawCircle(MeshMap.TrafficOut, r * 1.3f"))   // thin 1.3× selection ring
        assertTrue(map.contains("MeshGraph.outside(p.x, p.y, youP.x, youP.y"))   // links end at node edges
        assertTrue(map.contains("MeshGraph.TAP_DP.dp.toPx()"))   // hit target stays 48dp whatever the scale
        assertTrue(map.contains("softLbls.forEach") && map.contains("MeshGraph.freeOf(r0, taken)")) }   // compass + ring labels yield
}

/** 0.6.52 device check: a cancelled Bluetooth device picker must not create a transfer or arrows. */
class V0652ObexHonestTest {
    private val bt = File("src/main/java/com/skiiwa/bugout/BtPairScreen.kt").readText()
    @Test fun recordOnlyAfterLinkUp() { assertTrue(bt.contains("btSendLinked = true; btLinkUpMs = System.currentTimeMillis(); Transfers.start(d.address, true, btSendBytes)"))
        assertTrue(bt.contains("d.address == btSendTarget && !btSendLinked) { btSendStartedMs = 0; Transfers.live.remove(d.address) }"))
        assertFalse(bt.substringAfter("fun noteObexStart").substringBefore("}").contains("Transfers.start")) }
}

/** 0.6.52 #3: send/receive help per device type. */
class V0652SendHelpTest {
    @Test fun kinds() { assertEquals(SendHelp.Kind.WINDOWS, SendHelp.kind(DevType.COMPUTER, "DESKTOP-IL3DRNC")); assertEquals(SendHelp.Kind.COMPUTER, SendHelp.kind(DevType.COMPUTER, "MINIME"))   /* 0.6.53: unknown computer ≠ Windows */
        assertEquals(SendHelp.Kind.MAC, SendHelp.kind(DevType.COMPUTER, "Chris's MacBook Air")); assertEquals(SendHelp.Kind.CHROMEBOOK, SendHelp.kind(DevType.COMPUTER, "Chromebook 14"))
        assertEquals(SendHelp.Kind.QUEST, SendHelp.kind(DevType.VR, "Quest 3")); assertEquals(SendHelp.Kind.PHONE, SendHelp.kind(DevType.PHONE, "motorola razr"))
        assertEquals(SendHelp.Kind.PHONE, SendHelp.kind(DevType.COMPUTER, "Galaxy Tab A")); assertEquals(SendHelp.Kind.GENERIC, SendHelp.kind(DevType.AUDIO, "JBL")) }
    @Test fun text() { assertTrue(SendHelp.send(SendHelp.Kind.WINDOWS)[0].contains("Receive files")); assertTrue(SendHelp.send(SendHelp.Kind.PHONE).joinToString().contains("Accept"))
        assertTrue(SendHelp.apkNote("0.6.52").contains(".apk.zip") && SendHelp.apkNote("0.6.52").contains("rename it back"))
        SendHelp.Kind.entries.forEach { assertTrue(SendHelp.send(it).isNotEmpty() && SendHelp.receive(it).isNotEmpty()) }
        assertTrue(File("src/main/java/com/skiiwa/bugout/MeshMapScreen.kt").readText().contains("testTag(\"card:sendHelp\")")) }
}

/** 0.6.52 #6: Map drawer places + compact drawers. */
class V0652PlacesTest {
    private val main = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    @Test fun storeRoundTripAndWorkFirst() { val ps = Places.upsert(Places.upsert(emptyList(), Place("Gym", LatLon(1.0, 2.0))), Place("Work", LatLon(3.0, 4.0)))
        assertEquals(listOf("Work", "Gym"), ps.map { it.name }); assertEquals(ps, Places.decode(Places.encode(ps)))
        assertEquals(1, Places.upsert(ps, Place("work", LatLon(5.0, 6.0))).count { it.name.equals("work", true) })
        assertEquals("Place 1", Places.nextName(ps)); assertEquals("Place 2", Places.nextName(ps + Place("Place 1", LatLon(0.0, 0.0))))
        assertTrue(Places.decode("bad\nx\t1\tz").isEmpty()) }
    @Test fun nominatimParse() { val r = Places.parseNominatim("""[{"lat":"32.75","lon":"-97.33","display_name":"Fort Worth, Tarrant County, Texas"}]""")
        assertEquals(1, r.size); assertEquals(32.75, r[0].at.lat, 1e-9); assertTrue(Places.parseNominatim("not json").isEmpty()) }
    @Test fun drawerWired() { assertTrue(main.contains("sheet == MapSheet.PLACES) Sheet(if (addName != null) \"Add place\" else \"Places\", places = true)") && main.contains("+ Add place (map center)") && main.contains("setPlans(plans.copy(pin = dp0.at))"))
        assertTrue(main.contains("contentDescription = \"Places\"")) }
}

class V0653TransferTest {
    private val ok = Xfer("k", true, "bugout-test.txt", 139, 8_000, 1_000, "ok (est.)", "Bluetooth share (OBEX)")
    @Test fun razrSendRootCause() { assertFalse(Transfers.obexDelivered(900)); assertTrue(Transfers.obexDelivered(7_800))   // Chris 13:01: link up 7.9 s = delivered, not "failed"
        assertEquals("139 B in 8.0 s · 17 B/s (est.)", Transfers.readout(ok)) }
    @Test fun v2RoundTripTornAndV1() { val x = ok.copy(raw = "r", bps = 17.4); assertEquals(x, Transfers.decode(Transfers.encode(x)))
        assertNull(Transfers.decode(Transfers.HEADER)); assertNull(Transfers.decode("k\tout\tf\t1"))
        val v1 = Transfers.decode("FC:6D:77:B6:30:13\tout\tf\t139\t1189\t5\tfailed: read failed, socket might closed or timeout, read ret: -1\tApp link (RFCOMM)")!!
        val m = Transfers.migrate(v1, "s"); assertFalse(m.mac.contains(':')); assertEquals("failed", m.result); assertTrue(m.raw.startsWith("read failed"))
        assertEquals(Transfers.hash("fc:6d:77:b6:30:13", "s"), m.mac) }
    @Test fun plainErrorsAndRows() { assertEquals(Transfers.FAIL_TEXT, Transfers.plain(ok.copy(result = "failed")))
        assertEquals(Transfers.FAIL_TEXT, MeshGraph.plainMsg("read failed, socket might closed or timeout, read ret: -1"))
        assertTrue(Transfers.line(ok) { "Oct 15 13:01" }.let { it.startsWith("↑ to") && it.contains("139 B") && it.contains("B/s") && it.contains("Oct 15 13:01") }) }
    @Test fun pruneAndCap() { val now = 100L * 86_400_000L
        val xs = (0 until 600).map { ok.copy(ts = now - it * 1000L) } + ok.copy(ts = now - 31L * 86_400_000L)
        val p = Transfers.prune(xs, now, 30); assertEquals(Transfers.MAX_ROWS, p.size); assertTrue(p.all { now - it.ts <= 30L * 86_400_000L }) }
    @Test fun arrowsUseThisTransfer() { assertEquals(17.4, MeshGraph.currentBps(2_000, listOf(ok.copy(ts = 1_500, bps = 17.4)))!!, 0.01); assertNull(MeshGraph.currentBps(90_000, listOf(ok))) }
}

class V0653SendHelpTest {
    @Test fun kinds() { assertEquals(SendHelp.Kind.IOS, SendHelp.kind(DevType.PHONE, "Chris's iPhone")); assertEquals(SendHelp.Kind.LINUX, SendHelp.kind(DevType.COMPUTER, "ubuntu-box"))
        assertEquals(SendHelp.Kind.COMPUTER, SendHelp.kind(DevType.COMPUTER, "Portable Speaker PC")); assertEquals(SendHelp.Kind.PHONE, SendHelp.kind(DevType.OTHER, "Galaxy Tab S9"))
        assertFalse(SendHelp.showApkNote(SendHelp.Kind.IOS)); assertFalse(SendHelp.showApkNote(SendHelp.Kind.QUEST)); assertTrue(SendHelp.showApkNote(SendHelp.Kind.PHONE))
        assertTrue(SendHelp.send(SendHelp.Kind.PHONE)[0].contains("discoverable")); assertEquals("1. a", SendHelp.numbered(listOf("a", "  b", "c"))[0]); assertEquals("2. c", SendHelp.numbered(listOf("a", "  b", "c"))[2]) }
}

class V0653PlacesTest {
    private val main = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    @Test fun privacyAndWording() { assertEquals("~32.72, -97.23", Places.rounded(LatLon(32.72148, -97.22698)))
        assertFalse(main.contains("PlaceRow(\"⌂\", \"Home\", home?.let { fmt(it) }")); assertFalse(main.contains("map centre")); assertTrue(main.contains("\"Search uses OpenStreetMap online.\""))
        assertFalse(main.contains("Color(0xF51A1F27)")) }
    @Test fun hitsSortedDedupedWithCityState() { val j = """[{"lat":"43.0","lon":"-106.0","display_name":"Sundance Square, Sundance, Crook County, Wyoming","address":{"town":"Sundance","ISO3166-2-lvl4":"US-WY"}},
        {"lat":"32.755","lon":"-97.331","display_name":"Sundance Square, Fort Worth, Tarrant County, Texas","address":{"city":"Fort Worth","ISO3166-2-lvl4":"US-TX"}},
        {"lat":"32.755","lon":"-97.331","display_name":"Sundance Square, Fort Worth, Tarrant County, Texas","address":{"city":"Fort Worth","ISO3166-2-lvl4":"US-TX"}}]"""
        val r = Places.parseHits(j, LatLon(32.72, -97.22)); assertEquals(2, r.size); assertEquals("Fort Worth, TX", r[0].line); assertTrue(r[0].meters!! < 16_000)
        assertTrue(Places.searchUrl("x", LatLon(32.7, -97.2)).contains("viewbox=")) }
    @Test fun errorsDistinct() { assertTrue(Places.errorText(java.net.UnknownHostException(), null).contains("offline")); assertTrue(Places.errorText(null, 429).contains("busy"))
        assertFalse(Places.errorText(null, 500).contains("offline")) }
    @Test fun duplicates() { val ps = listOf(Place("Gym", LatLon(32.0, -97.0))); assertNotNull(Places.duplicateOf(ps, "gym", LatLon(1.0, 1.0))); assertNotNull(Places.duplicateOf(ps, "New", LatLon(32.0002, -97.0))); assertNull(Places.duplicateOf(ps, "New", LatLon(33.0, -97.0))) }
    @Test fun starterNeverHome() { assertFalse(File("src/main/java/com/skiiwa/bugout/BtPairScreen.kt").readText().contains("?: HomeStore.get(c) ?: LatLon")) }
}

class V0653LabelTest {
    @Test fun edgeNodeLabelStaysByNode() { val l = MeshGraph.Lbl(905f, 1083f, 420f, 110f, 24f, false)
        val you = floatArrayOf(474f, 1017f, 606f, 1149f)
        val s = MeshGraph.placeLabels(listOf(l), 40f, 870f, 0f, 2400f, avoid = listOf(you), shortW = listOf(330f), railTop = 1650f, fullMaxX = 1064f)[0]
        val w = if (s.short) 330f else 420f
        assertTrue("x=${s.x} y=${s.y}", kotlin.math.abs(s.y + 55f - 1083f) < 260f && s.x <= 905f + 60f && s.x + w >= 905f - 80f) }
    @Test fun headingAndCompass() { assertEquals("Heading 0° N", MeshGraph.headingText(0f)); assertEquals("Heading 90° E", MeshGraph.headingText(-90f))
        assertFalse(MeshGraph.showDegrees(10_000, 0)); assertTrue(MeshGraph.showDegrees(10_000, 9_000)); assertTrue(MeshGraph.compassR() > MeshGraph.ringR(-90))
        assertEquals(listOf(0 to MeshGraph.LINK_IDLE), MeshGraph.linkLanes(MeshGraph.LineStyle.PAIRED_SILENT, false)); assertEquals(2, MeshGraph.linkLanes(MeshGraph.LineStyle.OTHER, true).size)
        assertEquals("", MeshGraph.cardRate(null)); assertTrue(MeshGraph.noWrap("~30 ft").none { it == ' ' }) }
}
