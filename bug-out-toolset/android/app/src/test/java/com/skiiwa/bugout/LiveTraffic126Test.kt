package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class LiveTraffic126Test {
    @Test fun defaultsOnUnlessUserTurnedOff() { assertTrue(LiveTraffic126.initial(null)); assertFalse(LiveTraffic126.initial(false)); assertTrue(LiveTraffic126.initial(true)) }
    @Test fun appUsesPersistedState() { val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertTrue(m.contains("var trafficOn by remember { LiveTraffic126.state(ctx) }")); assertFalse(m.contains("var trafficOn by remember { mutableStateOf(false) }")) }
}
