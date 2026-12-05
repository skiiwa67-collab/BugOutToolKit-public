package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc142 Saxon media dump #2 (ETA contrast) and #3 (upcoming row measured at its drawn width). */
class V142SaxonTest {
    @Test fun etaContrastEveryTheme() { var n = 0
        for (f in File("src/main/assets/themes").listFiles()!!.filter { it.name.endsWith(".json") }) { val t = f.readText()
            val panels = Regex("\"panel\"\\s*:\\s*\"#([0-9A-Fa-f]{6})\"").findAll(t).map { 0xFF000000L or it.groupValues[1].toLong(16) }.toList()
            val etas = Regex("\"(eta_fg|ink2)\"\\s*:\\s*\"#([0-9A-Fa-f]{6})\"").findAll(t).map { 0xFF000000L or it.groupValues[2].toLong(16) }.toList()
            for (p in panels) for (e in etas + 0xFF7FD1C1L) for (al in listOf(1f, 0.65f, 0.35f, 0.10f)) for (night in listOf(true, false)) { n++
                val bg = NavLink141.over(p, al, if (night) 0xFF000000L else 0xFFFFFFFFL)
                assertTrue("${f.name} ${e.toString(16)} a=$al", MyPins.contrast(Eta142.color(e, p, al, night), bg) >= 4.5) } }
        assertTrue(n > 0)
        assertEquals(Eta142.DEEP_GREEN, Eta142.color(0xFF7FD1C1L, 0xFFE8E2C4L, 0.35f, false))   // teal on the pale sheet -> #006B4F
        assertEquals(0xFF7FD8A0L, Eta142.color(0xFF7FD8A0L, 0xFF1E212AL, 1f, true))             // already readable: unchanged
    }
    @Test fun upcomingRowMeasuredAtDrawnWidth() {
        assertEquals(380f - 40f - 28f, Banner132.upColDp(380f), 0f); assertEquals(Banner132.COL_MIN_DP, Banner132.upColDp(100f), 0f)
        val u = File("src/main/java/com/skiiwa/bugout/BannerUi132.kt").readText()
        assertTrue(u.contains("constraints = Constraints(maxWidth = if (cur) colPx else upPx)"))
        assertTrue(u.contains("Text(NavSpec.arrow(r.steps[stepI].text), color = TC.bannerTxt, fontSize = 20.sp, modifier = Modifier.width(28.dp))"))   // 28dp arrow unchanged
        assertEquals(listOf(16, 15, 14), Banner132.SIZES)
    }
}
