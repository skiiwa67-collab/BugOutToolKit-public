package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.89 #10: nav/nav3d gate shots use the real nav screen with the map rendered (gate 0.6.88: mock nav on solid ground failed). */
class V0689RealNavTest {
    private val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    @Test fun navShotsAreReal() { assertEquals(setOf("nav", "nav3d"), Wire86.REAL_NAV); assertTrue(Wire86.REAL_NAV_LABEL.endsWith("(TEST)"))
        assertTrue(m.contains("if (s86 in Wire86.REAL_NAV) Wire86.realNav = s86 else Wire86.open = s86")) }
    @Test fun hookIsDebugShotOnlyAndNeverSaved() { val i = m.indexOf("LaunchedEffect(Wire86.realNav)"); assertTrue(i > 0); val b = m.substring(i, m.indexOf("\n", m.indexOf("\n", i) + 1))
        assertTrue(b.contains("BuildConfig.DEBUG && ShotOverride.on")); assertTrue(b.contains("plans = plans.copy(pin =")); assertFalse(b.contains("setPlans")); assertFalse(b.contains("MyPlans.save")) }
}
