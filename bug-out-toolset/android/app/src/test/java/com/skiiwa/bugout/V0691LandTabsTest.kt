package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.91 landscape End/ETA bar clears the bottom tab row (round-1 shot: tabs covered End + slim ETA at fs1.0). New piece AND what it touches. */
class V0691LandTabsTest {
    private fun src(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
    @Test fun padIsTabRowAboveInset() {
        assertEquals(56f, Land.tabPadDp(56f, 0f), 0.001f)      // side nav bar: full tab row
        assertEquals(40f, Land.tabPadDp(56f, 16f), 0.001f)     // gesture inset already padded by safeDrawing
        assertEquals(0f, Land.tabPadDp(0f, 16f), 0.001f)       // tabs hidden (IME / tight landscape): unchanged
        assertEquals(0f, Land.tabPadDp(10f, 16f), 0.001f) }
    @Test fun landscapeBarAndPanelUseIt() { val l = src("Land.kt")
        assertTrue(l.contains("WindowInsetsSides.Bottom + WindowInsetsSides.Start)).padding(bottom = Land.tabPadDp(NavBar.liveDp, landInsetDp()).dp).width(l.panelDp.dp)"))
        assertTrue(l.contains("l.barPx.toDp() } + 8.dp + Land.tabPadDp(NavBar.liveDp, landInsetDp()).dp)")) }
    @Test fun portraitPathAndClusterUntouched() { val l = src("Land.kt")
        assertTrue(l.contains("else Modifier.align(androidx.compose.ui.Alignment.BottomCenter).navigationBarsPadding()"))
        assertTrue(l.contains("graphicsLayer { scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0f, 1f) }"))
        assertTrue(src("MainActivity.kt").contains("val bm86 = endBarMod(l88).endBarAnchor(EndAnchor.live)"))   // dial still anchors on the (now raised) End bar
        assertEquals(64, Land.END_DP); assertEquals(0xFF8E2A1E, Land.END_ARGB) }
}
