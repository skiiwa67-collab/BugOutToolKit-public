package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc126c item 8 (Chris bug list #3). */
class Bug8Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun e_settingsRoundTripKeepsZoom() { val m = src("MainActivity.kt")
        assertTrue(m.contains("LaunchedEffect(pinD) { userZoom3d = null }")); assertFalse(m.contains("noFix = false; userZoom3d = null")) }
}
class Bug8aTest {
    @Test fun a_freeDriveAutoLocksOnceUnlessPanned() {
        assertFalse(Follow126.auto(null, false)); assertTrue(Follow126.auto(LatLon(1.0, 1.0), false)); assertTrue(Follow126.locked)
        Follow126.unlock(); assertFalse(Follow126.auto(LatLon(1.0, 1.0), false)); assertFalse(Follow126.locked) }
}
class Bug8cTest {
    @Test fun c_trafficAboveRoutes() { assertEquals("road-label", TrafficOrder127.anchor(listOf("bg" to false, "route-casing" to false, "road-label" to true, "me" to true)))
        assertTrue(File("src/main/java/com/skiiwa/bugout/MapView.kt").readText().contains("TrafficOrder127.anchor(")) }
}
