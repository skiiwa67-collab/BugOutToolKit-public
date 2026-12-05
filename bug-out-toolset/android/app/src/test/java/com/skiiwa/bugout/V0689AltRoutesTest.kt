package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.89 #7 alt-routes v1.2 (Da Vinci Soft-FAIL fixes). */
class V0689AltRoutesTest {
    private fun src(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
    private val m by lazy { src("MainActivity.kt") }
    private val card by lazy { m.substringAfter("fun RoutePreviewCard(").substringBefore("\n}\n") }
    private val opts by lazy { m.substringAfter("fun RouteOptions(").substringBefore("\n}\n") }

    @Test fun snapShowsWholeRowsOnly() {
        assertEquals(100 + 8 + 50, AltRoutes.snapHeight(listOf(100, 50, 70), 8, 200))
        assertEquals(100 + 8 + 50 + 8 + 70, AltRoutes.snapHeight(listOf(100, 50, 70), 8, 999))
        assertEquals(100, AltRoutes.snapHeight(listOf(100, 50), 8, 157))
        assertEquals(0.45f, AltRoutes.SHEET_FRAC, 0f) }

    @Test fun destLabelOrderAboveRightLeftBelow() { val scr = AltRoutes.Box(0f, 0f, 1000f, 1000f); val p = AltRoutes.Pt(500f, 500f)
        val bA = AltRoutes.Box(380f, 400f, 620f, 460f); val bR = AltRoutes.Box(530f, 480f, 760f, 505f); val bL = AltRoutes.Box(240f, 480f, 470f, 505f)
        assertTrue(AltRoutes.placeLabel(p, 200f, 40f, emptyList(), scr, 1f).b <= p.y)
        assertTrue(AltRoutes.placeLabel(p, 200f, 40f, listOf(bA), scr, 1f).l >= p.x)
        assertTrue(AltRoutes.placeLabel(p, 200f, 40f, listOf(bA, bR), scr, 1f).r <= p.x)
        assertTrue(AltRoutes.placeLabel(p, 200f, 40f, listOf(bA, bR, bL), scr, 1f).t >= p.y)
        val edge = AltRoutes.placeLabel(AltRoutes.Pt(990f, 10f), 200f, 40f, emptyList(), scr, 1f)   // never cut by the screen edge
        assertTrue(edge.l >= 0f && edge.r <= 1000f && edge.t >= 0f && edge.b <= 1000f) }

    @Test fun fastestTagAvoidsMainLineAndLabel() { val a = src("AltRoutes.kt")
        assertTrue(a.contains("obstacles + listOfNotNull(lbl), screen, dens, listOf(main) + altLines)"))
        assertTrue(a.contains("testTag(\"alt:destLabel\")")) }

    @Test fun profileLine() { Us.metric = false
        assertEquals("Truck profile: 13 ft 6 in · 80,000 lb · 72 ft", AltRoutes.profileLine(Truck(), true))
        assertEquals(ValhallaJson.TRUCK_UNSET, AltRoutes.profileLine(Truck(), false))
        try { Us.metric = true; assertEquals("Truck profile: 4.11 m · 36,287 kg · 21.9 m", AltRoutes.profileLine(Truck(), true)) } finally { Us.metric = false }
        assertTrue(card.contains("testTag(\"alt:profileEdit\")")); assertTrue(card.contains("widthIn(min = 48.dp)")) }

    @Test fun startPinnedFullWidthBlueNoCancelBeside() {
        val start = card.substringAfter("Button(onStart"); assertTrue(start.startsWith(", Modifier.fillMaxWidth().heightIn(min = 56.dp)"))
        assertTrue(start.contains("containerColor = Color(0xFF56B4E9)"))
        assertTrue("Start after the snapped rows (pinned)", card.indexOf("Button(onStart") > card.indexOf("SnapRows("))
        assertFalse(card.contains("FlowRow(")); assertFalse(card.contains("Text(\"Cancel\""))
        assertTrue(card.contains("testTag(\"nav:previewCancel\")")); assertTrue(card.contains("size(48.dp)"))
        assertTrue(card.contains("heightIn(max = capDp.dp)")); assertFalse(card.contains("verticalScroll(")) }

    @Test fun pickNotLavender() { assertFalse(opts.contains("TextButton(")); assertTrue(opts.contains("OutlinedButton({ onPick(o.id) }"))
        assertFalse(opts.contains("verticalScroll(")) }

    @Test fun shotYouBlueAndLabelPlaced() { val w = src("Wire86.kt").substringAfter("fun Shot87AltRoutes(").substringBefore("\n}\n")
        assertFalse(w.contains("0xFF1F6FEB")); assertTrue(w.contains("drawCircle(Color(0xFF56B4E9), 10.dp.toPx()"))
        assertTrue(w.contains("destLabel = \"Sample Truck Stop\"")); assertFalse(w.contains("Text(\"Sample Truck Stop\"")) }
}
