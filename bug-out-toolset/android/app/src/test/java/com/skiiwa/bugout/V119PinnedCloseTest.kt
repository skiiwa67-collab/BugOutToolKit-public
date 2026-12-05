package com.skiiwa.bugout

import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** vc119: pinned close (davinci-pinned-close-v1 4a8c4b6c, saxon-gate-pinned-close-v1 3b8481e0 P1-P4). */
class V119PinnedCloseTest {
    private fun f(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    private fun md5(p: String) = java.security.MessageDigest.getInstance("MD5").digest(File("src/main/java/com/skiiwa/bugout/$p").readBytes()).joinToString("") { "%02x".format(it) }
    private fun l(c: androidx.compose.ui.graphics.Color) = c.toArgb().toLong() and 0xFFFFFFFFL
    private fun ok(what: String, ink: Long, surf: Long) {
        assertTrue("$what chip ${SheetClose119.cr(ink, surf)}", SheetClose119.chipOk(ink, surf))
        assertTrue("$what glyph ${SheetClose119.cr(surf, ink)}", SheetClose119.glyphOk(ink, surf)) }

    /** P1: every theme's runtime layersSkin (real panel / ink / ink2 through LayersSheet.skin), not the spec table. */
    @Test fun p1EveryLayersSkinTheme() { val dir = File("src/main/assets/themes")
        val themes = Themes.load(dir.list()!!.toList(), { File(dir, it).readText() }).ok; assertTrue(themes.size >= 5)
        themes.forEach { t -> val k = SheetClose119.skinOf(t); ok(t.file, k.text, k.surf) }
        val n = themes.first { ThemeMap.nightOps(it) }; assertEquals(0xFF0D0904, SheetClose119.skinOf(n).surf); assertEquals(0xFFD9B98C, SheetClose119.skinOf(n).text)
        val li = themes.first { LayersSheet.isLightTheme(it.id, it.name) }; assertEquals(0xFFFFFFFF, SheetClose119.skinOf(li).surf); assertEquals(0xFF1A1A1A, SheetClose119.skinOf(li).text)
        val k0 = LayersSheet.skin(false, SheetClose119.lum(NavSpec.SHEET).toFloat(), NavSpec.SHEET, 0xFFF2F2F2, 0xFFB8B8B8); ok("no theme", k0.text, k0.surf) }
    @Test fun p1OtherHosts() {
        ok("overlay sheet", l(Fg), OVERLAY_SURF); ok("settings hub", l(Fg), l(Bg)); ok("pin full", 0xFFFFFFFF, 0xFF0E1116); ok("M3 dark dialog", 0xFFE6E1E5, 0xFF2B2930)
        Area.values().forEach { a -> listOf(false, true).forEach { nt -> ok("settings ${a.title} night=$nt", l(a.glyphOn(nt)), l(a.tile(nt))) } } }
    /** P2: Search close against its own row: chip edge 8dp from the row's right edge, after the mic; centred (48dp target in a CenterVertically row). */
    @Test fun p2SearchOwnRow() { listOf(320f, 360f, 411f, 800f).forEach { w -> assertEquals(8f, SheetClose119.searchRow(w).chipEdgeDp, 0.001f) }
        val w = f("Wire86.kt"); val mic = w.indexOf("testTag(\"search:mic\")"); val close = w.indexOf("SheetClose(\"Search\", ink, Color(surf))")
        assertTrue(mic > 0 && close > mic); assertTrue(w.indexOf("testTag(\"search:back\")") in 1 until mic); assertTrue(w.contains("testTag(\"search:clear\"), contentAlignment = Alignment.Center) { Text(\"✕\""))
        assertTrue(w.contains("Row(Modifier.fillMaxWidth().heightIn(min = SearchScreen.BAR_DP.dp), verticalAlignment = Alignment.CenterVertically) {"))
        assertEquals(4f, SheetClose119.END_PAD_DP, 0f); assertEquals(48f, SheetClose119.TOUCH_DP, 0f); assertEquals(40f, SheetClose119.CHIP_DP, 0f) }
    /** P3: 360dp at font 1.3: field >= 120dp, mic and close never overlap. */
    @Test fun p3Search360Font13() { listOf(1f, 1.3f, 2f).forEach { fs -> val r = SheetClose119.searchRow(360f, fs)
        assertTrue("field ${r.fieldDp}", r.fieldDp >= SheetClose119.FIELD_MIN_DP); assertTrue(r.fieldDp - SheetClose119.CLEAR_DP > 0f); assertFalse(r.micCloseOverlap)
        assertTrue(r.micEnd <= r.closeStart && r.fieldEnd <= r.micStart && r.backEnd <= r.fieldStart) }
        assertTrue(SheetClose119.searchRow(320f, 1.3f).fieldDp >= SheetClose119.FIELD_MIN_DP) }
    /** P4: code lives in SheetClose.kt; App() only swaps two existing rows for helper calls; nothing new defined in App(). */
    @Test fun p4SheetCloseFileAndWiring() { val s = f("SheetClose.kt"); assertTrue(s.contains("fun SheetClose(sheet: String, ink: Color, surf: Color"))
        listOf("traversalIndex = 1f", "role = Role.Button", "SheetClose119.PRESS_SCALE", "HapticFeedbackConstants.CLOCK_TICK", "StrokeCap.Round", "keepOut(SheetClose119.tag(sheet))", "TextOverflow.Ellipsis").forEach { assertTrue(it, s.contains(it)) }
        val m = f("MainActivity.kt"); assertFalse(m.contains("\"▼ Close\"")); assertTrue(m.contains("if (header) OverlaySheetHead119(title) { sheet = MapSheet.NONE }")); assertTrue(f("Contacts126.kt").contains("SheetHead119(Contacts126.LABEL, TC.ink, TC.panel"))   /* vc126b: More sheet → Contacts sheet, same pinned close */
        assertFalse(m.contains("fun SheetClose")); assertTrue(m.contains("if (open) SheetClose(label, Fg, Color(OVERLAY_SURF), onClose = onToggle)"))
        assertTrue(f("LayersSheet.kt").contains("SheetHead119(\"Layers\", txt, Color(k.surf)")); assertTrue(f("SettingsPage.kt").contains("SheetClose(\"Settings\", Fg, Bg, onClose = onBack)"))
        assertTrue(f("SettingsPage.kt").contains("SheetClose(\"Settings\", on, tile, onClose = onClose)")); assertTrue(f("PinFlyout.kt").contains("SheetClose(\"Pin\""))
        assertTrue(f("PinEdit.kt").contains("{ PinDraft119.keep(p, name, note); onClose() }")); assertTrue(f("Wire86.kt").contains("SheetHead119(\"Mesh devices\""))
        // Layers header is outside the scroll; the scroll follows it
        val ls = f("LayersSheet.kt"); assertTrue(ls.indexOf("SheetHead119(\"Layers\"") < ls.indexOf("Column(Modifier.fillMaxWidth().verticalScroll(scroll)"))
        assertEquals("Close Layers", SheetClose119.label("Layers")); assertEquals("close:mesh-devices", SheetClose119.tag("Mesh devices")) }
    /** C.4: close on pin detail keeps the typed name; Save / Discard clear the draft. Route close never ends nav (NavPanel ✕ untouched). */
    @Test fun c4PinDraftAndNav() { val p = Place("Cabin", LatLon(1.0, 2.0), "n")
        PinDraft119.keep(p, "Cabin 2", "n"); assertEquals("Cabin 2", PinDraft119.name(p)); assertTrue(PinDraft119.has(p))
        PinDraft119.clear(p); assertEquals("Cabin", PinDraft119.name(p)); PinDraft119.keep(p, "Cabin", "n"); assertFalse(PinDraft119.has(p))
        assertTrue(f("NavPanel.kt").contains("Box(Modifier.size(NavText.STRESS_BTN_DP.dp).clickable(onClick = onClear).testTag(\"nav:clear\")"))
        assertFalse(f("SheetClose.kt").contains("navActive")) }
    /** Chris 7:37 HARD rule: the PiP menu files are byte-identical to vc118 (5151db4). Rose / RoseTap / GpsHub too. */
    @Test fun pipAndRoseUntouched() { assertEquals("3bbde37634f1c3401e94d0437272c4b7", md5("Pip.kt")); assertEquals("17f4b0cfc61134930b09036688b9c3a3", md5("PipPlan96.kt"))
        assertEquals("81fda9b9e546a4ffd9151482b96c5e92", md5("RoseTap.kt")); assertEquals("b3963f6640c2c7ec2b2d86bd70355f6c", md5("GpsHub.kt")) }
}
