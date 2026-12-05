package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.96 guard replaced by F53' (0.6.97, gate e6f §5 item 1 + e6e-b): rose single tap = recenter on the first tap-up,
 *  double tap = the plain 2D/3D switch, non-tap gestures go on to the map, a11y actions Recenter / Switch to 2D/3D. */
class V0696RoseTapGuardTest {
    private fun main(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
    private fun g() = RoseTap.Gesture(slopPx = 24f, doubleMs = 300L, longMs = 400L, doubleSlopPx = 300f)

    @Test fun singleTapFiresOnFirstTapUp() { val g = g(); assertEquals(RoseTap.Out.NONE, g.down(0, 10f, 10f)); assertEquals(RoseTap.Out.TAP, g.up(80, 12f, 11f)) }
    @Test fun doubleTapSwitchesOnce() { val g = g(); g.down(0, 10f, 10f); assertEquals(RoseTap.Out.TAP, g.up(80, 10f, 10f))
        g.down(200, 14f, 10f); assertEquals(RoseTap.Out.DOUBLE, g.up(260, 14f, 10f))
        g.down(380, 14f, 10f); assertEquals("triple tap = one switch", RoseTap.Out.TAP, g.up(440, 14f, 10f)) }
    @Test fun slowSecondTapIsTwoSingles() { val g = g(); g.down(0, 10f, 10f); g.up(80, 10f, 10f); g.down(500, 10f, 10f); assertEquals(RoseTap.Out.TAP, g.up(560, 10f, 10f)) }
    @Test fun panPinchLongPressPassToMap() {
        g().let { it.down(0, 10f, 10f); assertEquals(RoseTap.Out.PASS, it.move(40, 60f, 10f)); assertTrue(it.passing) }
        g().let { it.down(0, 10f, 10f); assertEquals(RoseTap.Out.PASS, it.secondPointer()) }
        g().let { it.down(0, 10f, 10f); assertEquals(RoseTap.Out.PASS, it.longTimeout()) }
        g().let { it.down(0, 10f, 10f); assertEquals(RoseTap.Out.NONE, it.move(40, 15f, 12f)); assertEquals(RoseTap.Out.TAP, it.up(90, 15f, 12f)) } }
    @Test fun doubleTapIsThePlainSwitch() { assertFalse(Browse3d.tap(true)); assertTrue(Browse3d.tap(false))   // incl. after a pinch-zoom in 3D: userZoom3d cleared, 3D -> 2D
        assertTrue(main("MainActivity.kt").contains("val roseSwitch: () -> Unit = { userZoom3d = null; set3d(Browse3d.tap(view3d)) }")) }
    @Test fun a11yActionsCallTheSameActions() { val r = main("RoseTap.kt")
        assertEquals("nav:rose", RoseTap.TAG); assertEquals("Recenter", RoseTap.A11Y_RECENTER); assertEquals("Switch to 2D/3D", RoseTap.A11Y_SWITCH); assertEquals("Compass, tap to recenter", RoseTap.CD)
        assertTrue(r.contains("CustomAccessibilityAction(RoseTap.A11Y_RECENTER) { me.onTap(); true }")); assertTrue(r.contains("CustomAccessibilityAction(RoseTap.A11Y_SWITCH) { me.onDouble(); true }"))
        assertTrue(r.contains("RoseTap.Out.TAP -> t?.onTap?.invoke(); RoseTap.Out.DOUBLE -> t?.onDouble?.invoke()")); assertFalse(r.contains("delay(") || r.contains("Timer")) }   // no auto-resume timer
    @Test fun roseHasNoComposeGestureHandler() { val dial = main("SpeedDial.kt")   // map gestures must keep passing through the rose box
        listOf("clickable", "combinedClickable", "pointerInput", "detectTapGestures", "onDoubleTap", "onDoubleClick", "draggable").forEach { assertFalse("SpeedDial.kt: $it", dial.contains(it)) }
        assertTrue(dial.contains("Box(if (onRoseTap != null) Modifier.roseTarget(onRoseTap, onRoseDouble ?: {}) else Modifier) {"))
        assertTrue(main("MapView.kt").contains("RoseTapMapView(ctx).apply { onCreate(null) }")) }
    @Test fun roseSizeUnchanged() { val d = main("SpeedDial.kt"); assertTrue(d.contains("Box(Modifier.size(Dial.DIAM_DP.dp, Dial.BOX3D_H.dp)")); assertTrue(d.contains("Box(Modifier.size(Dial.DIAM_DP.dp).testTag")) }
    @Test fun noDoubleTapCodeAddedAnywhere() {
        File("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" && it.name != "MeshMapScreen.kt" }.forEach { f ->
            val t = f.readText(); assertFalse("${f.name}: double-tap code", t.contains("onDoubleTap") || t.contains("onDoubleClick")) } }
}
