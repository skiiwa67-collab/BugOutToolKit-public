package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 F60d (gate e6e P-C1..P-C5, P-C8, pin notes v1 P1/P7): tapping MY PIN. */
class V0697PinTapTest {
    private fun src(n: String) = File(listOf("src/main/java/com/skiiwa/bugout", "app/src/main/java/com/skiiwa/bugout").first { File(it).exists() }, n).readText()
    private fun g() = RoseTap.Gesture(slopPx = 24f, doubleMs = 300L, longMs = 400L, doubleSlopPx = 300f)
    private val pin = PinTap.R(480f, 900f, 576f, 996f)   // 48dp box at 2x
    private val W = 1080f; private val H = 2400f; private val w = 520f; private val h = 400f; private val gap = 16f

    @Test fun p_c1_firstTapUpActsDoubleConsumedOffPinPasses() {
        val v = src("RoseTap.kt"); assertTrue(v.contains("PinTap.hit(wx(ev), wy(ev))")); assertTrue(v.contains("if (!tracking) return super.dispatchTouchEvent(ev)"))
        assertTrue(v.contains("cur = RoseTap.Target(pin!!.onTap, pin.onDouble)")); assertTrue(v.contains("private val gRose = gesture(); private val gPin = gesture()"))
        g().let { it.down(0, 10f, 10f); assertEquals(RoseTap.Out.TAP, it.up(80, 10f, 10f)); it.down(200, 12f, 10f); assertEquals("double consumed, no zoom", RoseTap.Out.DOUBLE, it.up(260, 12f, 10f)) } }
    @Test fun p_c8_panPinchLongPressStillReachTheMap() {
        g().let { it.down(0, 10f, 10f); assertEquals(RoseTap.Out.PASS, it.move(40, 80f, 10f)) }
        g().let { it.down(0, 10f, 10f); assertEquals(RoseTap.Out.PASS, it.secondPointer()) }
        g().let { it.down(0, 10f, 10f); assertEquals(RoseTap.Out.PASS, it.longTimeout()) }
        src("MapView.kt").let { mv -> assertTrue(mv.contains("m.addOnMapLongClickListener { ll -> ")); assertTrue(mv.contains("lp(LatLon(ll.latitude, ll.longitude)); true }")) } }   // vc113 item 3: the listener also notes "long-press on You" first
    @Test fun p_c2_tapLadder() { val U = PinTap.Ui.NONE
        assertEquals(PinTap.Ui.EDIT, PinTap.onTap(false, U)); assertEquals(PinTap.Ui.EDIT, PinTap.onTap(false, PinTap.Ui.EDIT))
        assertEquals(PinTap.Ui.FLYOUT, PinTap.onTap(true, U)); assertEquals(PinTap.Ui.FULL, PinTap.onDouble(true, PinTap.Ui.FLYOUT))
        assertEquals("triple tap opens nothing more", PinTap.Ui.FULL, PinTap.onTap(true, PinTap.Ui.FULL)); assertEquals(PinTap.Ui.FULL, PinTap.onDouble(true, PinTap.Ui.FULL)) }
    @Test fun hasData() { val at = LatLon(1.0, 2.0); val m = PinNotes.Target.Mine(at)
        assertFalse(PinTap.Rec(m, PinNotes.MY_PIN, "", false, null).hasData); assertTrue(PinTap.Rec(m, PinNotes.MY_PIN, "gate 4411", false, null).hasData)
        assertTrue(PinTap.Rec(m, PinNotes.MY_PIN, "", true, null).hasData); assertTrue(PinTap.Rec(m, "Dock 7", "", false, null).hasData)
        assertTrue(PinTap.Rec(PinNotes.Target.Saved(Place("Work", at)), "Work", "", false, "Work").hasData) }
    @Test fun p_c3_flyoutOrderAboveBelowLeftRight() {
        assertEquals(PinTap.Side.ABOVE, PinTap.place(pin, w, h, gap, emptyList(), W, H)!!.first)
        val top = PinTap.R(0f, 0f, W, 890f); assertEquals(PinTap.Side.BELOW, PinTap.place(pin, w, h, gap, listOf(top), W, H)!!.first)
        val bot = PinTap.R(0f, 1000f, W, H); val narrow = PinTap.R(0f, 0f, W, 890f)
        val pinL = PinTap.R(900f, 900f, 996f, 996f); assertEquals(PinTap.Side.START, PinTap.place(pinL, w, h, gap, emptyList(), W, H)!!.first)
        val pinR = PinTap.R(60f, 900f, 156f, 996f); assertEquals(PinTap.Side.END, PinTap.place(pinR, w, h, gap, emptyList(), W, H)!!.first)
        assertNull("no free side: caller opens the full view", PinTap.place(pin, w, h, gap, listOf(narrow, bot), W, H)) }
    @Test fun p_c3_dotHaloAndKeepOutsAvoided() { val dot = PinTap.R(400f, 400f, 700f, 880f)
        val r = PinTap.place(pin, w, h, gap, listOf(dot), W, H)!!; assertNotEquals(PinTap.Side.ABOVE, r.first); assertFalse(r.second.hits(dot))
        val m = src("MapView.kt"); assertTrue(m.contains("KeepOut.all(mapView.width, mapView.height, dn).map { (_, r) -> PinTap.R("))
        assertTrue(m.contains("MapLabelKit.YOU_KEEPOUT_DP * dn; PinTap.R(q.x - k, q.y - k, q.x + k, q.y + k)")); assertTrue(m.contains("if (spot == null) LaunchedEffect(Unit) { pinUi = PinTap.Ui.FULL }")) }
    @Test fun p_c4_fullViewDialogBackEdit48dpAndAlertsStillFire() { val f = src("PinFlyout.kt")
        assertTrue(f.contains("DialogProperties(usePlatformDefaultWidth = false)")); assertTrue(f.contains("heightIn(min = 48.dp).testTag(\"pin:full-back\")")); assertTrue(f.contains("heightIn(min = 48.dp).testTag(\"pin:full-edit\")"))
        assertTrue(f.contains("heightIn(min = 48.dp).testTag(\"pin:flyout-edit\")")); assertTrue(f.contains("maxLines = PinTap.NOTE_LINES, overflow = TextOverflow.Ellipsis")); assertTrue(f.contains("BackHandler(onBack = onClose)"))
        listOf("PinFlyout.kt", "PinTap.kt", "PinNotes.kt", "PinPhotos.kt").forEach { assertFalse(it, src(it).contains("AppAlerts")) }
        val ma = src("MainActivity.kt"); assertTrue(ma.contains("AlertLogicTree.run")); assertFalse(ma.contains("pinUi")); assertFalse(src("AppAlerts.kt").contains("PinTap")) }
    @Test fun p_c5_myPinLabelUnchanged() { assertTrue(src("MapView.kt").contains("SymbolLayer(\"planpin-label\", \"planpin\").withProperties(textFont(arrayOf(\"Noto Sans Regular\")), textField(get(\"label\"))")) }   // vc115 D: the shown name (MY PIN until renamed / addressed)
    @Test fun p1_badge20dpOnOwnLayer() { assertTrue(PinTap.BADGE_DP >= 16f); val m = src("MapView.kt")
        assertTrue(m.contains("SymbolLayer(\"planpin-badge\", \"planpin-badge\")")); assertTrue(m.contains("pointFc(planPin?.takeIf { pinRec?.photo == true })")) }
    @Test fun p7_a11y() { assertEquals("My pin, has photo and note", PinTap.a11y(null, true, true)); assertEquals("My pin, has photo", PinTap.a11y(null, true, false))
        assertEquals("My pin, has note", PinTap.a11y(null, false, true)); assertEquals("My pin, empty", PinTap.a11y(null, false, false)); assertEquals("Work", PinTap.a11y("Work", true, true))
        assertEquals(listOf("Show note", "Open full view", "Edit pin"), listOf(PinTap.A_NOTE, PinTap.A_FULL, PinTap.A_EDIT))
        val node = src("MapView.kt").substringAfter("// 0.6.97 F60d: MY PIN tap box").substringBefore("if (pinUi == PinTap.Ui.FLYOUT)")
        assertTrue(node.contains(".testTag(PinTap.TAG)")); assertFalse(node.contains("clickable")); assertFalse(node.contains("pointerInput")) }
    @Test fun hitBox48dp() { assertEquals(48f, PinTap.HIT_DP); assertEquals(40f, PinTap.ICON_DP) }
    @Test fun editSavesToTheRightStore() { val m = src("MapView.kt")
        assertTrue(m.contains("is PinNotes.Target.Saved -> Places.save(ctx, PinEdit.apply(Places.load(ctx), t.place, n, note))")); assertTrue(m.contains("is PinNotes.Target.Mine -> PinNotes.saveMine(ctx, at, n, note)")) }
    @Test fun noDemoWording() { listOf("PinFlyout.kt", "PinTap.kt", "PinNotes.kt", "PinPhotos.kt").forEach { assertFalse(it, src(it).lowercase().contains("demo")) } }
}
