package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.86 Da Vinci batch-3: alt callouts hidden in nav, single-line Re-center with icon-only fallback, 3D rose centered on the pill. */
class V0686Batch3Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun altsHiddenInNavShownInPreview() { assertFalse(AltRoutes.drawAlts(false, false, false, false)); assertTrue(AltRoutes.drawAlts(true, false, false, false)); assertTrue(AltRoutes.drawAlts(false, true, false, false))
        assertTrue(src("Wire86.kt").contains("if (AltRoutes.drawAlts(preview = false, navOptionsOpen = false")) }
    @Test fun recenterSingleLineOrIcon() {   // 0.6.97 F53': the Re-center pill is gone (dead code removed); the rose recentres
        val c = src("NavChrome.kt"); assertFalse(c.contains("RecenterPill")); assertFalse(c.contains("RECENTER")); assertFalse(c.contains("nav:recenter")) }
    @Test fun roseAnchoredToPill() { val n = src("NavBaseline.kt"); assertTrue(n.contains("if (rose3d) TiltedRose(roseDeg, pitch) }")); assertFalse(n.contains("offset(y = (-14).dp)")); assertTrue(n.contains("Column(horizontalAlignment = Alignment.CenterHorizontally) {   // batch-3")) }
}
