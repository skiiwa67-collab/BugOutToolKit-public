package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc126b: HUD vanishes during nav (stale End-bar anchor). Before the fix a stale bar top lifted the cluster off screen. */
class Hud126Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    private val d = 2.625f
    @Test fun staleBarTopAboveGroupNeverLifts() {
        // PiP-window reading (bar top 300 px) while the portrait cluster sits at 1700..2000 px: old math lifted ~1720 px (off screen)
        assertTrue(EndAnchor.liftPx(2000f, 300f, d, 1f) > 1000f)   // documents the pre-fix behaviour of the 4-arg form
        assertEquals(0f, EndAnchor.liftPx(1700f, 2000f, 300f, d, 1f), 0f) }
    @Test fun liftIsCapped() {
        assertTrue(EndAnchor.liftPx(1000f, 2000f, 1200f, d, 1f) <= EndAnchor.MAX_LIFT_DP * d)
        assertEquals(0f, EndAnchor.liftPx(Float.NaN, 2000f, Float.NaN, d, 1f), 0f) }
    @Test fun anchorClearedWhenBarCloses() {
        assertFalse(Hud126.anchorValid(false)); assertTrue(Hud126.anchorValid(true))
        val m = src("MainActivity.kt"); assertFalse(m.contains("DisposableEffect(Unit) { onDispose { EndAnchor.live.barTopPx = Float.NaN } }"))
        assertTrue(m.contains("Hud126.BarGuard(arr86 || l88.on)")); assertTrue(src("Hud126.kt").contains("PipFeed.inPip) EndAnchor.live.barTopPx = Float.NaN"))
        assertTrue(src("Wire86.kt").contains("EndAnchor.liftPx(s.groupTopPx, s.groupBottomPx, s.barTopPx")) }
    @Test fun hudLogLine() { assertEquals("hud nav=true navRoute=true land89=false stop=PEEK sheet=NONE inPip=false", Hud126.line(true, true, false, "PEEK", "NONE", false)) }
}
class Hud126PipTest {
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun liveActivityStateWins() {
        org.junit.Assert.assertTrue(Hud126.stale(true, false)); org.junit.Assert.assertFalse(Hud126.stale(true, true)); org.junit.Assert.assertFalse(Hud126.stale(false, false))
        val m = src("MainActivity.kt"); org.junit.Assert.assertTrue(m.contains("if (hasFocus) Hud126.resync(this) }")); org.junit.Assert.assertTrue(m.contains("super.onStart(); Hud126.resync(this);")) }
}
class Hud126ExitTest {
    @org.junit.Test fun pipExitResetsTrimAndAnchor() { PipMap.trimLevel = 15; EndAnchor.live.barTopPx = 300f; Hud126.onPipMode(true)
        org.junit.Assert.assertEquals(15, PipMap.trimLevel); Hud126.onPipMode(false); org.junit.Assert.assertEquals(0, PipMap.trimLevel); org.junit.Assert.assertTrue(EndAnchor.live.barTopPx.isNaN()) }
    @org.junit.Test fun destroyAndExitWired() { val m = java.io.File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        org.junit.Assert.assertTrue(m.contains("Hud126.onDestroy(this); super.onDestroy()")); org.junit.Assert.assertTrue(m.contains("Hud126.onPipMode(isInPictureInPictureMode) }")) }
}
