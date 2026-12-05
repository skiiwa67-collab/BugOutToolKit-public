package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V0686NavChromeTest {
    @Test fun shortForms() { assertEquals("S Crave St", NavChrome.short("South Crave Street")); assertFalse(NavChrome.short("Main Street…").contains("…")) }
    @Test fun roadIsNotParsedFromStep() { assertFalse(File("src/main/java/com/skiiwa/bugout/NavChrome.kt").readText().contains("fun road(")) }   // 0.6.96 F48: Step.street
    @Test fun barOrder() { val b = NavChrome.bar(12.4, null, "4:20 PM"); assertEquals("End", b[0]); assertEquals("12 min", b[1]); assertEquals("4:20 PM", b[2]) }
    @Test fun recenterOnlyWhenNotFollowing() { assertTrue(NavChrome.showRecenter(false, true)); assertFalse(NavChrome.showRecenter(true, true)); assertFalse(NavChrome.showRecenter(false, false)) }
    @Test fun cardTwoLinesWired() { val g = File("src/main/java/com/skiiwa/bugout/NavGuide.kt").readText(); assertTrue(File("src/main/java/com/skiiwa/bugout/Banner132.kt").readText().contains("Road95.plain(src.text)")   /* vc132: banner text via Banner132.long */   /* 0.6.95 C10: plain words, wrap at word breaks, card grows */); assertFalse(g.contains("NavChrome.keep(stepT)")) }
    @Test fun roadPillAndLayersInNav() { val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText(); assertTrue(m.contains("RoadPill(navRoute?.steps?.getOrNull(navProg?.stepIndex ?: -1)?.street,")); assertTrue(m.contains("MapButtonColumn(view3d,"))   /* 0.6.89: Layers lives in the end-side column, browse + nav */ }
}
