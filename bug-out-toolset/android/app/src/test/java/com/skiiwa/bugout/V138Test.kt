package com.skiiwa.bugout

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V138Test {
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun swallowLeavesSmallMovesToTheScroll() {
        assertFalse(SheetSwallow131.pastSlop(Offset(0f, 0f), Offset(0f, 10f), 16f)); assertFalse(SheetSwallow131.pastSlop(null, Offset(0f, 99f), 16f))
        assertTrue(SheetSwallow131.pastSlop(Offset(0f, 0f), Offset(0f, 17f), 16f))
        assertFalse(s("SheetSwallow131.kt").contains("changes.forEach { it.consume() }")) }
    @Test fun layersOrderUnchanged() { val l = s("LayersSheet.kt"); assertTrue(l.indexOf("BrightnessRow(") < l.indexOf("DayNightToggle130(k)")); assertTrue(l.indexOf("DayNightToggle130(k)") < l.indexOf("ThemeStrip130(")) }
}
