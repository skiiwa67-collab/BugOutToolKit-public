package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.77 scope (Ada 12:15): each item proven by logic or by source. */
class V0677Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()

    @Test fun p0MeasuredTabBar() { val m = src("MainActivity.kt")
        assertTrue(m.contains("onSizeChanged { NavBar.liveDp = it.height / tabDensity }"))
        assertFalse(m.contains("- NavBar.HEIGHT_DP"))                       // nav sheet / viewport use the measured bar
        assertFalse(m.contains("navigationBarsPadding().padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp + NavBar.HEIGHT)"))
        NavBar.liveDp = 91.5f; assertEquals(91.5f, NavBar.HEIGHT.value); NavBar.liveDp = NavBar.HEIGHT_DP.toFloat() }

    @Test fun mapOverlaysAdaptive() { val v = src("MapView.kt")
        assertFalse(v.contains("bottom = 96.dp")); assertFalse(v.contains("EXTRA_DP = 56")); assertFalse(v.contains("(100 * density)"))
        assertTrue(v.contains("LaunchedEffect(map, NavBar.liveDp, MapAttr.chromeDp, MapAttr.logoWdp, attrLeftPx)")); assertTrue(v.contains("WindowInsets.safeDrawing.getLeft"))
        assertEquals(60f, MapAttr.bottomDp(52f, 0f)); assertEquals(30, MapAttr.px(10f, 3f)) }

    @Test fun meshNeverFakesRelay() {
        assertFalse(MeshSend.reached(0)); assertTrue(MeshSend.reached(1)); assertEquals("Not sent: no mesh peers nearby", MeshSend.NO_PEERS)
        val m = src("MainActivity.kt"); assertTrue(m.contains("MeshRuntime.sendFamilyText(b).also { if (MeshSend.reached(it)) relay(\"mesh\") }"))
        assertFalse(m.contains("queueTick++; relay(\"mesh\") }"))
        // no relay = no lastSentMs reset, so NOT REACHED stays
        val sf = StoreForward(); val th = MessageThread("Kid"); th.send("hi", sf); assertNull(sf.lastSentMs); assertEquals(MsgStatus.QUEUED, th.msgs[0].status)
        val u = src("FamilyUi.kt"); assertTrue(u.contains("if (MeshSend.reached(r)) onClose() else meshResult = r")); assertTrue(u.contains("\"Share instead\"")) }

    @Test fun previewShowsExactCoordsAndToggleVisible() {
        val b = FamilyMsg.body("Safe", "", LatLon(40.68920, -74.04450), null, null, 0L, withLoc = true)
        assertTrue(b.contains("My location: 40.68920, -74.04450")); assertEquals("Location ON: exact coordinates included", FamilyMsg.locLabel(true))
        val u = src("FamilyUi.kt"); assertTrue(u.contains("rememberSaveable { mutableStateOf(true) }")); assertTrue(u.contains("testTag(\"msg:preview\")")); assertTrue(u.contains("Switch(withLoc")) }

    @Test fun rotationKeepsStartAndDraft() { val m = src("MainActivity.kt")
        listOf("var msgDraft by androidx.compose.runtime.saveable.rememberSaveable", "var startPick by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = Saves.PLACE)",
            "var navFrom by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = Saves.LATLON)").forEach { assertTrue(it, m.contains(it)) }
        assertTrue(src("FamilyUi.kt").contains("var free by androidx.compose.runtime.saveable.rememberSaveable")) }

    @Test fun noGpsNoNumbers() {
        assertEquals("— (no GPS fix)", FamilyStart.reachLine(false, 12.0)); assertEquals("~12 min by road", FamilyStart.reachLine(true, 12.4))
        assertEquals("— no road route", FamilyStart.reachLine(true, Double.MAX_VALUE))
        val m = src("MainActivity.kt"); assertTrue(m.contains("if (famFrom == null) ReunionCheck(true")); assertFalse(m.contains("haversineKm(parentAt, mem.at)"))
        assertFalse(m.contains("Reunion.check(parentAt")) }

    @Test fun homeWorkConfirmAndSearchRows() {
        assertTrue(HomeWork.needsConfirm(true)); assertFalse(HomeWork.needsConfirm(false)); assertEquals("Replace Home?", HomeWork.title("Home"))
        val m = src("MainActivity.kt"); assertTrue(m.contains("testTag(\"result:home\")") && m.contains("testTag(\"result:work\")"))
        assertTrue(m.contains("confirmSet = Place(\"Home\", h)")); assertTrue(m.contains("confirmSet = Place(\"Work\", at)")) }
}
