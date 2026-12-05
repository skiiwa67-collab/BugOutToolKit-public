package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class Follow126Test {
    @Test fun roseTapLocksPanUnlocksTapRelocks() { Follow126.unlock(); Start122.recenter(); assertTrue(Follow126.locked)
        Follow126.unlock(); assertFalse(Follow126.locked); Start122.recenter(); assertTrue(Follow126.locked) }
    @Test fun noRouteDrives2d() { val me = LatLon(32.9, -97.0); assertTrue(Follow126.drives(true, false, me))
        assertFalse(Follow126.drives(true, true, me)); assertFalse(Follow126.drives(true, false, null)); assertFalse(Follow126.drives(false, false, me)) }
    @Test fun headingOrKeep() { assertEquals(90.0, Follow126.bearing(450.0, 10.0), 1e-9); assertEquals(10.0, Follow126.bearing(null, 10.0), 1e-9) }
    @Test fun tripStartAndArrivalUnlock() { Start122.recenter(); Start122.tripStarted(); assertFalse(Follow126.locked); Start122.recenter(); Start122.tripEnded(); assertFalse(Follow126.locked) }
    @Test fun wiredGestureUnlockAndRoseUntouched() { val mv = File("src/main/java/com/skiiwa/bugout/MapView.kt").readText()
        assertTrue(mv.contains("if (gesture[0]) { CamOwn.pending = false; Follow126.unlock() }")); assertTrue(mv.contains("Follow126.drives(Follow126.locked, cam3d != null, me)"))
        assertFalse(File("src/main/java/com/skiiwa/bugout/RoseTap.kt").readText().contains("Follow126")) }
}
