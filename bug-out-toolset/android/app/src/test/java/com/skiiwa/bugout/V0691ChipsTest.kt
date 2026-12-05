package com.skiiwa.bugout

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.91 #1 caveat chip overlap + #2 48dp touch targets + #3 PiP badge margin (Da Vinci gate 0.6.90). New piece AND the systems it touches. */
class V0691ChipsTest {
    private fun src(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
    private fun dbg(f: String) = File("src/debug/java/com/skiiwa/bugout/$f").readText()

    @Test fun caveatDrawnOnce() {
        for (nav in listOf(true, false)) for (m in TravelMode.entries)
            assertFalse("caveat twice nav=$nav $m", CaveatOnce.inChips(nav) && CaveatOnce.inCluster(nav, m))
        assertTrue(CaveatOnce.inChips(false)); assertTrue(CaveatOnce.inCluster(true, TravelMode.SEMI))
        assertFalse(CaveatOnce.inCluster(true, TravelMode.entries.first { it != TravelMode.SEMI }))
        val m = src("MainActivity.kt")
        assertTrue(m.contains("TruckModeChips(truck, if (CaveatOnce.inChips(navActive)) navCaveat()?.takeIf { Toast124.conflict(it) } else null,"))
        assertTrue(m.contains("truckWarn = null, truckWarnTiny = null, postedCar = false /* vc124"))
    }
    @Test fun chipsFlowWithEightDpGaps() {
        assertEquals(8, CaveatOnce.GAP_DP)
        val t = src("Truck80.kt")
        assertTrue(t.contains("horizontalArrangement = Arrangement.spacedBy(CaveatOnce.GAP_DP.dp), verticalArrangement = Arrangement.spacedBy(CaveatOnce.GAP_DP.dp)"))
        assertFalse(t.substringAfter("fun TruckModeChips").substringBefore("/** 0.6.80 (Skippy P1)").contains(".offset("))   // no stacking/offset
    }
    /** The overlap seen in the 0.6.90 shot: the lifted GPS age chip landed under the cluster's warn chip. */
    @Test fun gpsChipClearsWarnChipToo() {
        val speed = Rect(0f, 1300f, 300f, 1800f); val warn = Rect(0f, 1200f, 700f, 1290f); val chip = Rect(10f, 1700f, 360f, 1760f)
        val box = GpsAgeChip.clusterBox(speed, warn)!!
        val lifted = chip.translate(0f, -GpsAgeChip.lift(chip, box, 8f).toFloat())
        assertFalse(lifted.overlaps(speed)); assertFalse(lifted.overlaps(warn))
        assertEquals(speed, GpsAgeChip.clusterBox(speed, null)); assertEquals(warn, GpsAgeChip.clusterBox(null, warn)); assertNull(GpsAgeChip.clusterBox(null, null))
        // existing behaviour kept: no overlap -> no lift
        assertEquals(0, GpsAgeChip.lift(Rect(400f, 1700f, 600f, 1760f), speed, 8f))
        assertTrue(src("SpeedDial.kt").contains("testTag(\"nav:truck-unset\").keepOut(CaveatOnce.WARN_KEY)"))
        assertTrue(src("GpsUi.kt").contains("k(CaveatOnce.WARN_KEY)"))
    }
    @Test fun touchTargets48NoRestyle() {
        val m = src("MainActivity.kt")
        assertEquals(2, Regex("""modifier = Modifier\.tap48\(\)\.heightIn\(min = 44\.dp\)""").findAll(m).count())   // 2x Places, same 44dp chip look (0.6.96 T1: mode pill removed)
        assertTrue(m.contains("Modifier.tap48().heightIn(min = 40.dp).clickable { more = !more }"))
        assertEquals(48, Tap48.DP)
        assertTrue(src("Tap48.kt").contains("minimumInteractiveComponentSize()"))
    }
    @Test fun pipBadgeMarginAndSystemClose() {
        val d = dbg("PipHooks.kt")
        assertTrue(d.contains("const val BADGE_BOTTOM_DP = 4") && d.contains("m.padding(bottom = BADGE_BOTTOM_DP.dp)"))
        val p = src("Pip.kt")
        assertFalse(p.contains("setCloseAction")); assertFalse(p.contains("\"×\""))   // the × is system PiP chrome, not ours
    }
    @Test fun clusterUntouched() {
        val s = src("SpeedDial.kt")
        assertTrue(s.contains("Column(Modifier.width(Dial.DIAM_DP.dp).keepOut(\"speed\"), horizontalAlignment = Alignment.CenterHorizontally)"))
        assertTrue(s.contains("Row(Modifier.testTag(\"nav:cluster\"), verticalAlignment = Alignment.Bottom)"))
    }
}
