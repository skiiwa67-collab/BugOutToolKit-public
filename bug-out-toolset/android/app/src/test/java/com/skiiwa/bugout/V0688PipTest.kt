package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.88 PiP v1 (davinci-pip-v1.md) + Sentinel addendum: FGS owns GPS, live data only, empty states, debug-only hook/toggle. */
class V0688PipTest {
    private val root = listOf(File("src"), File("app/src")).first { it.isDirectory }
    private fun f(p: String) = File(root, p).readText()
    private fun main(n: String) = f("main/java/com/skiiwa/bugout/$n")
    private fun kt(set: String) = File(root, set).walkTopDown().filter { it.extension == "kt" || it.extension == "xml" }.toList()

    @Test fun gpsOwnedByFgsNeverOnPause() { val m = main("MainActivity.kt")
        val pause = m.lines().filter { it.contains("override fun onPause") || it.contains("override fun onResume") || it.contains("onPictureInPictureModeChanged") || it.contains("onUserLeaveHint") }
        assertTrue(pause.size >= 4); pause.forEach { assertFalse(it, it.contains("acquire") || it.contains("release") || it.contains("removeUpdates")) }
        val p = main("Pip.kt"); assertFalse(p.contains("GpsHub.acquire") || p.contains("GpsHub.release") || p.contains("LocationService.stop"))
        assertTrue(f("main/AndroidManifest.xml").contains("android:foregroundServiceType=\"location\""))
        assertFalse(f("main/AndroidManifest.xml").contains("ACCESS_BACKGROUND_LOCATION"))
        assertFalse(main("Pip.kt").contains("RESUMED")) }
    @Test fun manifestAndParams() { val x = f("main/AndroidManifest.xml"); val p = main("Pip.kt")
        assertTrue(x.contains("android:supportsPictureInPicture=\"true\"") && x.contains("screenSize|smallestScreenSize|screenLayout|orientation"))
        assertTrue(x.contains("<receiver android:name=\".PipActionReceiver\" android:exported=\"false\""))
        assertFalse(x.contains("PipDebugReceiver") || x.contains("ENTER_PIP") || x.contains("setShowWhenLocked"))
        listOf("Rational(16, 9)", "setAutoEnterEnabled(active && !SecureHold.sensitive)", "setSeamlessResizeEnabled(false)", "setSourceRectHint", "FLAG_IMMUTABLE", "setClass(c, PipActionReceiver::class.java)",
            "Build.VERSION.SDK_INT in 26..30", "boundsInWindow").forEach { assertTrue(it, p.contains(it)) } }
    @Test fun muteUsesAutoMirroredVolumeIcons() {
        assertEquals("Mute voice", PipModel.muteTitle(false)); assertEquals("Unmute voice", PipModel.muteTitle(true))
        assertEquals(R.drawable.ic_pip_volume_off, PipModel.muteIcon(false)); assertEquals(R.drawable.ic_pip_volume_up, PipModel.muteIcon(true))
        listOf("volume_off", "volume_up").forEach { val d = f("main/res/drawable/ic_pip_$it.xml"); assertTrue(d.contains("android:autoMirrored=\"true\"")); assertTrue(d.contains("AutoMirrored")) }
        assertTrue(main("Pip.kt").contains("RemoteAction(Icon.createWithResource(c, PipModel.muteIcon(m)), t, t,")) }
    @Test fun endTripNeverEndsFromPip() { val p = main("Pip.kt"); val m = main("MainActivity.kt")
        val recv = p.substringAfter("class PipActionReceiver").substringBefore("/** Activity-level")
        assertFalse(recv.contains("endNav")); assertTrue(recv.contains("putExtra(Pip.EXTRA_END, true)"))
        assertTrue(m.contains("PipFeed.askEnd = true")); assertTrue(m.contains("PipEndAsk { endNav() }")) }
    @Test fun emptyStates() {   // 0.6.96 e5 F31: PiP has no speed / over-limit row (mph + limit args removed)
        assertTrue(PipModel.of(null, false, false, 0.5, "Turn right onto Test Ave", "6:00 PM").waiting)
        assertTrue(PipModel.of(30_000, false, false, 0.5, "Turn right onto Test Ave", "6:00 PM").let { it.waiting && it.dist == null })
        PipModel.of(1000, true, false, 0.5, "Turn right onto Test Ave", "6:00 PM").let { assertEquals(PipModel.REROUTE, it.dist); assertTrue(it.rerouting) }
        assertNull(PipModel.of(1000, false, false, 0.5, "", "6:00 PM").road)
        assertNull(PipModel.of(1000, false, false, 0.5, "Unknown road", "6:00 PM").road)
        assertNull(PipModel.of(1000, false, false, 0.5, "Go", null).eta)
        assertNull(PipModel.of(1000, false, false, 0.0, "Go", "--:--").let { it.dist ?: it.eta })
        assertTrue(PipModel.of(1000, false, true, 0.5, "Go", "x").let { it.arrived && it.dist == null && it.eta == null })
        assertFalse(PipView::class.java.declaredFields.any { it.name == "speed" || it.name == "over" }) }
    @Test fun hazardAndDropOrder() {
        assertEquals("TEST · SOS" to true, PipModel.hazard(listOf("TEST · Flood" to false, "TEST · SOS" to true)))   // 0.6.95 Q8c: TEST prefix, never " (TEST)"
        val p0 = main("Pip.kt"); assertFalse(p0.contains("row3") || p0.contains("ROW3_SP") || p0.contains("mph"))   // 0.6.96: speed row removed
        assertEquals(PipModel.LETHAL, 0xFFD55E00); assertEquals(PipModel.AMBER, 0xFFE69F00)
        val p = main("Pip.kt"); assertFalse(p.contains("\"safe\"", ignoreCase = true)); assertFalse(p.contains("SpeedDial") || p.contains("Rose"))
        Regex("""fontSize = (\d+)\.sp""").findAll(p).forEach { assertTrue(it.value, it.groupValues[1].toInt() >= 16) }
        listOf("MIN_SP", "DIST_SP", "ROAD_SP", "ETA_SP", "HAZ_SP").forEach { assertTrue(p.contains("const val $it")) } }
    @Test fun noSampleValuesInApp() { (kt("main")).filter { it.extension == "kt" }.forEach { s -> val t = s.readText()
        listOf("Main St\", \"0.3 mi", "Bridge out ahead", "13 ft 6 in", "6:13 PM").forEach { assertFalse("${s.name} has mock $it", t.contains(it)) } } }
    @Test fun debugHookAndToggleOnlyInDebug() { val d = f("debug/java/com/skiiwa/bugout/PipHooks.kt"); val r = f("release/java/com/skiiwa/bugout/PipHooks.kt"); val dm = f("debug/AndroidManifest.xml")
        assertTrue(dm.contains("android:permission=\"android.permission.DUMP\"") && dm.contains("\${applicationId}.debug.ENTER_PIP"))
        assertTrue(d.contains("const val KEY = \"allowGateShots\"") && d.contains("var allowShots by mutableStateOf(false); private set"))
        listOf("SharedPreferences", "getSharedPreferences", "edit()", "putBoolean", "DataStore").forEach { assertFalse("toggle persisted via $it", d.contains(it)) }
        assertTrue(d.contains("\"SCREENSHOTS ON\"") && d.contains("Color(0xFFE69F00), fontSize = 16.sp"))
        assertTrue(r.contains("val allowShots: Boolean get() = false"))
        listOf("allowGateShots", "clearFlags", "FLAG_SECURE", "ENTER_PIP", "getBooleanExtra", "Receiver").forEach { assertFalse("release stub has $it", r.contains(it)) }
        (kt("main") + kt("release")).forEach { s -> assertFalse("${s.path} has toggle key", s.readText().contains("allowGateShots")); assertFalse(s.readText().contains("PipDebugReceiver")) }
        assertFalse(File(root, "release/AndroidManifest.xml").exists() && File(root, "release/AndroidManifest.xml").readText().contains("ENTER_PIP")) }
    @Test fun releaseChecklistHasPipCheck() { val c = listOf(File("../docs/release-checklist.md"), File("docs/release-checklist.md")).first { it.exists() }.readText()
        listOf("aapt2 dump xmltree", "ENTER_PIP", "allowGateShots", "clearFlags", "FLAG_SECURE", "PipDebugReceiver").forEach { assertTrue(it, c.contains(it)) } }
}
