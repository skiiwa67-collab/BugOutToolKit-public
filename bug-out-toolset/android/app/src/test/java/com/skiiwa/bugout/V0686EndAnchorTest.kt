package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.86 b4: dial group >= 8dp above the End bar, from the bar's measured height; position only. */
class V0686EndAnchorTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun liftMath() { val d = 2.8125f
        assertEquals(0f, EndAnchor.liftPx(1000f, Float.NaN, d, 1.5f), 0f)
        assertEquals(0f, EndAnchor.liftPx(1000f, 1000f + 8 * d, d, 1.0f), 0.01f)          // fs1.0: already 8dp clear
        val barTop = EndAnchor.barTopFrom(2142f, 160f); val l = EndAnchor.liftPx(barTop - 6 * d, barTop, d, 1.5f)
        assertTrue(l > 0f); assertEquals(barTop - 6 * d - l + (8f + EndAnchor.overflowDp(1.5f)) * d, barTop, 0.01f) }
    @Test fun wiredPositionOnly() { val w = src("Wire86.kt"); val m = src("MainActivity.kt")
        assertTrue(w.contains("Row(Modifier.anchoredAboveEndBar(EndAnchor.shot), verticalAlignment = Alignment.Bottom) { SpeedDialCluster(48.0"))
        assertTrue(w.contains("Modifier.endBarAnchor(EndAnchor.shot)) }")); assertTrue(m.contains("val bm86 = endBarMod(l88).endBarAnchor(EndAnchor.live)") && src("Land.kt").contains("else Modifier.align(androidx.compose.ui.Alignment.BottomCenter).navigationBarsPadding()"))   // 0.6.88: portrait path via endBarMod
        assertTrue(m.contains("bottom = (if (l88.on) NavSpec.CLUSTER_GAP_DP else D95.ATTR_ROW_DP).dp).then(if (l88.on) Modifier else Modifier.anchoredAboveEndBar(EndAnchor.live))") /* 0.6.95 E1: attribution row under the cluster */); assertEquals(118, Dial.DIAM_DP); assertEquals(16, Dial.CARD_SP) }
}