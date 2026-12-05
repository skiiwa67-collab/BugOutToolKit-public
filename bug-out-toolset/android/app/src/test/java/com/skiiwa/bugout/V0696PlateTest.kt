package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.96 Item P (Saxon e6a §8 P1-P4): the plate moves off YOU; MY PIN is never dropped by a plate; lethal look unchanged.
 *  Chris 10:55 CT: no "YOU badge never disappears" guard in 0.6.96 (the badge goes in 0.6.97 F59). */
class V0696PlateTest {
    private val dn = 2.8125f; private val lo = 16f * dn; private val hi = 1080f - 72f * dn
    private val hw = 60f * dn; private val h = 12f * dn * 1.4f + 4f * dn; private val r = MapLabelKit.YOU_KEEPOUT_DP * dn
    private fun main(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()

    @Test fun anchorOrderIsCenterTopBottomLeftRight() = assertEquals(listOf("center", "top", "bottom", "left", "right"), PlateYou.ORDER)

    @Test fun pureAnchorPicks() { val you = 540f to 1200f
        assertEquals(PlateYou.Pick("center", 0f), PlateYou.pick(540f, 800f, hw, h, you, r, lo, hi, dn))   // far from YOU: unchanged
        assertEquals(PlateYou.Pick("left", 0f), PlateYou.pick(300f + r + 1f, 1200f, hw, h, 300f to 1200f, r, lo, hi, dn)) }   // right of YOU: grows rightwards

    @Test fun firstFreeAnchorWins() { val you = 540f to 1200f
        val p = PlateYou.pick(540f, 1200f + r + 1f, hw, h, you, r, lo, hi, dn)   // point just below the keep-out: center overlaps, "top" hangs below -> clear
        assertEquals(PlateYou.Pick("top", 0f), p)
        val q = PlateYou.pick(540f, 1200f - r - 1f, hw, h, you, r, lo, hi, dn)   // just above: center + top overlap, "bottom" sits above -> clear
        assertEquals(PlateYou.Pick("bottom", 0f), q) }

    @Test fun fallbackOffsetsAtLeast30dpAwayFromYou() { val you = 540f to 1200f
        val p = PlateYou.pick(540f, 1200f, hw, h, you, r, lo, hi, dn)
        assertEquals("center", p.anchor); assertTrue(kotlin.math.abs(p.offDp) >= PlateYou.FALLBACK_DP)
        assertTrue(PlateYou.pick(540f, 1210f, hw, h, you, r, lo, hi, dn).offDp > 0f)     // point below YOU -> pushed down
        assertTrue(PlateYou.pick(540f, 1190f, hw, h, you, r, lo, hi, dn).offDp < 0f) }   // above -> pushed up

    @Test fun edgesStillRespected() { val you = 540f to 1200f
        val b = PlateYou.pick(lo + 10f, 600f, hw, h, you, r, lo, hi, dn)
        assertTrue(PlateYou.inside(PlateYou.box(b.anchor, lo + 10f, 600f, hw, h), lo, hi))
        assertEquals(PlateEdge.anchor(300f, hw, lo, hi), PlateYou.pick(300f, 600f, hw, h, null, r, lo, hi, dn).anchor) }   // no fix: 0.6.95 behaviour

    /** P2-P4: plates never enter collision or the keep-out source, so MY PIN cannot be dropped by them; look is unchanged. */
    @Test fun platesCannotDropYouOrPinAndLookUnchanged() { val mv = main("MapView.kt")
        val plate = mv.substringAfter("fun plate(id: String, src: String)").substringBefore("fun mark(")
        listOf("textAllowOverlap(true)", "textIgnorePlacement(true)", "iconAllowOverlap(true)", "iconIgnorePlacement(true)", "textColor(hl.fg)", "iconImage(\"hz-box\")",
            "textOffset(coalesce(get(\"off\")").forEach { assertTrue(it, plate.contains(it)) }
        assertTrue(mv.contains("plate(\"hazard-label\", \"hazard-pts\")") && mv.contains(", \"me-halo\")"))   // z-order: below YOU
        assertFalse("plates must not feed the keep-out source", Regex("KeepOut\\.(put|rects\\[)\\s*\\(?\"(plate|hazard)").containsMatchIn(mv))
        assertTrue(mv.contains("PinSide95.side("))   // MY PIN never dropped (YOU-badge guard removed: Chris 10:55, F59 in 0.6.97)
        assertTrue(main("Palette.kt").contains("\"fire\" to Pal(\"Fire\", \"#D55E00\"") && main("Palette.kt").contains("\"water\" to Pal(\"Water\", \"#56B4E9\"")) }
}
