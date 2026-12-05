package com.skiiwa.bugout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
/** vc115 (Saxon gate b1e4073d, F1-F4; Da Vinci 4c16c2a4): A pin revert, B search error, C free pan, D/E kept pins + labels, F search sections. Synthetic points only. */
class V115Test {
    private val o = LatLon(10.0, 20.0)
    private fun north(m: Double) = LatLon(o.lat + m / 111_195.0, o.lng)

    // A: a rename/photo keyed on a replayed point snaps to the pin it belongs to
    @Test fun aSnapWithinTwoMetres() { assertEquals(o, MyPins.snap(north(1.0), listOf(o))); assertEquals(north(5.0), MyPins.snap(north(5.0), listOf(o))) }
    @Test fun aKeyOfMatchesTheKnownPin() { assertEquals(PinNotes.idOf(o), PinNotes.keyOf(north(1.5), listOf(o))); assertEquals(o, PinNotes.parseId(PinNotes.idOf(o))); assertNull(PinNotes.parseId("x")) }
    @Test fun aReuseCurrentThenNearestWithin25m() {
        assertEquals(o, MyPins.reuse(north(20.0), o, emptyList())); val far = north(500.0)
        assertEquals(far, MyPins.reuse(north(510.0), o, listOf(far))); assertNull(MyPins.reuse(north(100.0), o, listOf(far))) }
    @Test fun aTargetFindsSavedPlaceNearMatch() { val p = Place("Cabin", o)
        assertEquals(PinNotes.Target.Saved(p), PinNotes.target(listOf(p), north(1.0))); assertTrue(PinNotes.target(listOf(p), north(10.0)) is PinNotes.Target.Mine) }
    @Test fun aAddDedupesAndRemoves() { val ps = MyPins.add(MyPins.add(emptyList(), o, 1L), north(1.0), 2L); assertEquals(1, ps.size); assertTrue(MyPins.remove(ps, north(0.5)).isEmpty()) }
    @Test fun aEncDecRoundTrip() { val ps = listOf(MyPins.Pin(o, 5L, "12 Main St"), MyPins.Pin(north(100.0), 6L)); val back = MyPins.decAll(MyPins.encAll(ps))
        assertEquals(2, back.size); assertEquals("12 Main St", back[0].addr); assertEquals(6L, back[1].droppedMs); assertTrue(MyPins.meters(back[1].at, north(100.0)) < 0.2) }

    // B: online DNS/connect failure is not "offline"; one retry; logs scrub decimals
    @Test fun bErrorTextOnlineVsOffline() { val e = java.net.UnknownHostException("h")
        assertTrue(Places.errorText(e, null, true).contains("couldn't reach the server")); assertTrue(Places.errorText(e, null, false).contains("offline")); assertTrue(Places.errorText(e, null).contains("offline")) }
    @Test fun bRetryableOnlyTransient() { assertTrue(Places.retryable(java.net.SocketTimeoutException())); assertTrue(Places.retryable(java.net.ConnectException())); assertFalse(Places.retryable(IllegalStateException())); assertFalse(Places.retryable(null)) }
    @Test fun bLogLineScrubsDecimals() { val l = Places.logLine(java.io.IOException("fail at 32.123456,-96.654321 ok")); assertFalse(l.contains("32.12")); assertFalse(l.contains("96.65")); assertTrue(l.startsWith("IOException: ")) }

    // C: a real drag holds the camera; a nudge does not
    @Test fun cMovedThreshold() { assertFalse(CamPolicy.moved(30f, 0f, 1f)); assertTrue(CamPolicy.moved(30f, 30f, 1f)); assertFalse(CamPolicy.moved(100f, 0f, 3f)) }
    @Test fun cFollowHeldOnlyWhenPanned() { val c = CamState(0.0, 0.0, 15.0); assertFalse(CamPolicy.followHeld(null)); assertFalse(CamPolicy.followHeld(c)); assertTrue(CamPolicy.followHeld(c.copy(panned = true)))
        assertTrue(CamPolicy.panned(false, true, false)); assertFalse(CamPolicy.panned(true, true, true)) }

    // D: name/label rules; F4 the address never overwrites the name
    @Test fun dShownPrefersNameThenAddress() { assertEquals("Camp", MyPins.shown("Camp", "1 Rd")); assertEquals("1 Rd", MyPins.shown(PinNotes.MY_PIN, "1 Rd")); assertEquals(PinNotes.MY_PIN, MyPins.shown(null, "")) }
    @Test fun dLabelEllipsizesToWidth() { val n = MyPins.maxChars(1f); assertEquals("Short", MyPins.label("Short")); val l = MyPins.label("x".repeat(60)); assertEquals(n, l.length); assertTrue(l.endsWith("…"))
        assertTrue(MyPins.maxChars(2f) < n); assertTrue(MyPins.labelWidthPx(l, 1f) <= MyPins.LABEL_MAX_DP + 1f) }
    @Test fun f4AddressStaysSeparateFromName() { val ps = MyPins.withAddr(listOf(MyPins.Pin(o, 1L)), o, "9 Elm"); assertEquals("9 Elm", ps[0].addr)
        assertEquals("9 Elm", MyPins.withAddr(ps, o, "other")[0].addr); assertEquals("Camp", MyPins.shown("Camp", ps[0].addr)) }

    // E: cluster at 48dp with newest lead; labels zoom 14+, newest wins collisions, keep-outs respected
    @Test fun eClusterNewestLeads() { val ms = MyPins.cluster(listOf(MyPins.Pt(0, 0f, 0f, 1L), MyPins.Pt(1, 20f, 0f, 9L), MyPins.Pt(2, 300f, 0f, 5L)), 48f)
        assertEquals(2, ms.size); val c = ms.first { it.count == 2 }; assertEquals(1, c.lead); assertEquals(setOf(0, 1), c.members.toSet()) }
    @Test fun eLabelledZoomAndCollision() { val ms = listOf(MyPins.Mark(0, listOf(0), 0f, 100f), MyPins.Mark(1, listOf(1), 10f, 100f), MyPins.Mark(2, listOf(2), 500f, 100f))
        assertTrue(MyPins.labelled(ms, 13.0, { 100f }, 20f, 50f, emptyList()).isEmpty())
        val l = MyPins.labelled(ms, 15.0, { 100f }, 20f, 50f, emptyList()); assertEquals(2, l.size); assertTrue(2 in l)
        assertFalse(2 in MyPins.labelled(ms, 15.0, { 100f }, 20f, 50f, listOf(MyPins.Box(400f, 0f, 600f, 200f)))) }
    @Test fun eClearAndTapZoom() { val b = listOf(MyPins.Box(0f, 0f, 100f, 100f)); assertFalse(MyPins.clear(50f, 50f, 24f, b)); assertTrue(MyPins.clear(200f, 200f, 24f, b))
        assertEquals(16.0, MyPins.tapZoom(14.0), 1e-9); assertEquals(18.0, MyPins.tapZoom(17.5), 1e-9) }

    // F2: Nearest falls back to Newest without a fresh fix
    @Test fun f2NearestFallsBackToNewest() { assertEquals(MyPins.Sort.NEWEST, MyPins.effective(MyPins.Sort.NEAREST, null)); assertEquals(MyPins.Sort.NEWEST, MyPins.effective(MyPins.Sort.NEAREST, 31_000L))
        assertEquals(MyPins.Sort.NEAREST, MyPins.effective(MyPins.Sort.NEAREST, 5_000L)); assertEquals(MyPins.Sort.AZ, MyPins.effective(MyPins.Sort.AZ, null)) }
    @Test fun fSortAndFilter() { val rs = listOf(MyPins.Row("b", "", north(900.0), MyPins.Kind.PIN, 1L), MyPins.Row("a", "", north(10.0), MyPins.Kind.SAVED, 9L))
        assertEquals("a", MyPins.sort(rs, MyPins.Sort.NEAREST, o)[0].name); assertEquals("a", MyPins.sort(rs, MyPins.Sort.NEWEST, null)[0].name); assertEquals("a", MyPins.sort(rs, MyPins.Sort.AZ, null)[0].name)
        assertEquals(listOf("b"), MyPins.filter(rs, MyPins.Filter.PINS).map { it.name }); assertEquals(MyPins.Sort.NEAREST, MyPins.next(MyPins.Sort.AZ)) }

    // AT5.2 (+F3): every section accent keeps 3:1 on dark, light and mid-grey surfaces
    @Test fun at52AccentContrastAllGreys() { for (v in 0..255) { val g = 0xFF000000L or (v.toLong() shl 16) or (v.toLong() shl 8) or v.toLong()
        MyPins.Sec.values().forEach { s -> assertTrue("$s on grey $v", MyPins.contrast(MyPins.accent(s, g), g) >= MyPins.MIN_CONTRAST) } } }
    @Test fun at52MidGreyBand() { listOf(0xFF5E5E5EL, 0xFF6B6B6BL, 0xFF767676L, 0xFF808080L, 0xFF959595L).forEach { g -> assertTrue(MyPins.lum(g) in 0.10..0.32)
        MyPins.Sec.values().forEach { s -> assertTrue(MyPins.contrast(MyPins.accent(s, g), g) >= 3.0) } } }
}
