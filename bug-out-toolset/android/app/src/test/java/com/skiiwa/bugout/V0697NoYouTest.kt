package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 B / F59 (erratum 6e + 6e-a, gate e6e S(a)–S(e)): no YOU badge; dot unchanged; HOME at home; "Your location" a11y node. */
class V0697NoYouTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()
    private val mv by lazy { src("MapView.kt") }

    @Test fun zeroYouTextOnMap() {
        assertFalse(mv.contains("\"me-label\"")); assertFalse(mv.contains("\"you-box\"")); assertFalse(mv.contains("youText")); assertFalse(mv.contains("val meLabel")); assertFalse(mv.contains("meLabel["))
        assertFalse(mv.contains("MapLabels.of(")); assertFalse(Regex("textField\\([^)]*YOU").containsMatchIn(mv)); assertFalse(mv.contains("\"YOU"))
        assertTrue(mv.contains("fun meFc(at: LatLon?): FeatureCollection { val fc = labeledFc(at, \"\");"))
        listOf(null to null, LatLon(1.0, 1.0) to LatLon(1.0, 1.0), LatLon(1.0, 1.0) to LatLon(2.0, 2.0)).forEach { (m, h) -> assertFalse(MapLabels.of(m, h).toString().contains("YOU")) }
    }
    @Test fun homeAtHomeReadsHome() { val h = LatLon(32.7767, -96.797)
        assertEquals("HOME", MapLabels.of(h, h).home); assertEquals("HOME", MapLabels.of(LatLon(32.9, -96.8), h).home); assertEquals("", MapLabels.of(h, h).you)
        assertTrue(mv.contains("val text = ShotOverride.homeLabel(HomeLayout.text(km))")); assertTrue(HomeLayout.text(null) == "HOME")   // 0.6.97 HOME v1-c-c: one writer, homeDraw()
    }
    @Test fun dotUnchanged() {
        assertTrue(mv.contains("CircleLayer(\"me-halo\", \"me\").withProperties(circleColor(yd.halo), circleRadius(18f))"))
        assertTrue(mv.contains("CircleLayer(\"me-halo\", \"me\").withProperties(circleColor(YOU_CYAN), circleRadius(18f), circleOpacity(0.25f))"))
        assertTrue(mv.contains("CircleLayer(\"me-dot\", \"me\").withProperties(circleColor(yd?.fill ?: YOU_CYAN), circleRadius(8f)"))
        assertTrue(mv.contains("circleStrokeColor(yd?.ring ?: \"#FFFFFF\"), circleStrokeWidth(yd?.ringDp ?: 3f)"))
        assertTrue(mv.contains("SymbolLayer(\"me-arrow\", \"me\")")); assertTrue(mv.contains("CircleLayer(\"me-key\", \"me\")"))
        assertTrue(mv.contains("s.addImage(\"me-ko\", MapLabelKit.block((2 * MapLabelKit.YOU_KEEPOUT_DP * dn)"))
        assertEquals(22f, MapLabelKit.YOU_KEEPOUT_DP)
        val k = src("MapLabelKit.kt"); assertFalse(k.contains("22dp + 8dp padding = 30dp")); assertTrue(k.contains("YOU_KEEPOUT_DP = 22dp around the dot"))
    }
    @Test fun a11yYourLocation() {
        assertEquals("Your location", MapLabels.YOU_A11Y)
        assertTrue(mv.contains(".semantics { contentDescription = MapLabels.YOU_A11Y }.testTag(\"map:you\")"))
        val node = mv.substringAfter("// 0.6.97 F59 a11y").substringBefore("chooser?.let"); assertFalse(node.contains("clickable")); assertFalse(node.contains("pointerInput"))
    }
    @Test fun platesNeverCoverDotAndHalo() { val dn = 2.75f; val r = MapLabelKit.YOU_KEEPOUT_DP * dn; val halo = 18f * dn; val hw = 60f * dn; val h = 22f * dn; val lo = 16f * dn; val hi = 1080f - 64f * dn
        val you = 540f to 1200f
        listOf(540f to 1200f, 540f + 10f * dn to 1200f, 540f to 400f).forEach { (x, y) -> val pk = PlateYou.pick(x, y, hw, h, you, r, lo, hi, dn)
            val b = PlateYou.box(pk.anchor, x, y, hw, h, pk.offDp * dn); assertFalse("$x,$y $pk", PlateYou.hits(b, you.first, you.second, halo)) }
    }
}
