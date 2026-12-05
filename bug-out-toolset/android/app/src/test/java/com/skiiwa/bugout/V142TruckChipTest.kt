package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc142: the truck height chip (testTag truck:chip / truck:unset) is absent from the map in truck mode, browse and nav. */
class V142TruckChipTest {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun chipOffMapInTruckMode() {
        assertFalse(TruckChip.ON_MAP)
        val m = src("MainActivity.kt")
        val calls = Regex("TruckModeChips\\(").findAll(m).map { it.range.first }.toList()
        assertEquals(1, calls.size)
        val line = m.substring(m.lastIndexOf('\n', calls[0]) + 1, calls[0])
        assertTrue(line.trimStart().startsWith("if (TruckChip.ON_MAP)"))
        listOf("truck:chip", "truck:unset").forEach { assertFalse(m.contains(it)) }
    }
    @Test fun magnifierBadgeAndProfileStay() {
        assertEquals("Truck · 13′6″", TruckChip.label(Truck(heightFt = 13.5), emoji = false))
    }
}
