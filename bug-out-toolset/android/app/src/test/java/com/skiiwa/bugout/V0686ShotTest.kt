package com.skiiwa.bugout

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 0.6.86 shot86 backdrop is debug-only; the layers shot opens the sheet content (not consumed by MainActivity). */
class V0686ShotTest {
    private val w = File("src/main/java/com/skiiwa/bugout/Wire86.kt").readText()
    private val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    @Test fun backdropDebugOnly() {
        assertTrue(w.contains("fun backdrop(night: Boolean): Modifier = if (BuildConfig.DEBUG && sample)"))
        assertTrue(w.contains("else Modifier\n") || w.contains("else Modifier\r\n"))
        if (!BuildConfig.DEBUG) assertTrue(Wire86.backdrop(false) === androidx.compose.ui.Modifier)
    }
    @Test fun releaseNoBackdrop() { val s = Wire86.sample; Wire86.sample = false; try { assertTrue(Wire86.backdrop(true) === androidx.compose.ui.Modifier) } finally { Wire86.sample = s } }
    @Test fun layersShotOpensSheet() { assertTrue(w.contains("\"layers\", \"layersfull\" -> Box("))   /* 0.6.89: in-window, side sheet in compact */; assertTrue(w.contains("LayersSheetContent(")); assertTrue(!m.contains("sheet = MapSheet.LAYERS; Wire86.open = null")) }
}
