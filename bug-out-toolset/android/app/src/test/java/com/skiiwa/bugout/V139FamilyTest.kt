package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc139 item 8: Emergency v1-d Family & friends (+ v1-d-a FIX-1/FIX-2). */
class V139FamilyTest {
    private val now = 1_800_000_000_000L; private val me = LatLon(32.78, -96.80)
    private fun s(n: String) = File("src/main/java/com/skiiwa/bugout", n).readText()
    @Test fun chipAges() { assertEquals(Family139.Age.LIVE, Family139.age(now - 60_000, now, me)); assertEquals(Family139.Age.RECENT, Family139.age(now - 10 * 60_000, now, me))
        assertEquals(Family139.Age.LAST, Family139.age(now - 40 * 60_000, now, me)); assertEquals(Family139.Age.NONE, Family139.age(now, now, null))
        assertEquals(setOf("●", "◐", "○", "⊘"), Family139.Age.values().map { it.icon }.toSet())   // grayscale: icon + text, never colour alone
        assertTrue(Family139.chipText(Family139.Age.LAST, now, now).startsWith("Last seen ")) }
    @Test fun dayColoursFromErratum() { assertEquals(0xFF006B4F, Family139.chipColor(Family139.Age.LIVE, false)); assertEquals(0xFF1A1A1A, Family139.chipColor(Family139.Age.RECENT, false))
        assertEquals(0xFFE69F00, Family139.iconColor(Family139.Age.RECENT, false)); assertEquals(0xFF5F6368, Family139.chipColor(Family139.Age.LAST, false)) }
    @Test fun sortLiveFirstThenDistanceThenName() { val far = LatLon(33.2, -96.8); val near = LatLon(32.79, -96.80)
        val r = Family139.rows(listOf(Family139.Peer("Zed", near, now - 20 * 60_000), Family139.Peer("Amy", far, now - 60_000), Family139.Peer("Bob", null, null),
            Family139.Peer("Al", near, now - 20 * 60_000)), me, now)
        assertEquals(listOf("Amy", "Al", "Zed", "Bob"), r.map { it.p.name }) }
    @Test fun routeAllSkipsNoFixAndConfirms() { val r = Family139.rows(listOf(Family139.Peer("A", LatLon(32.9, -96.8), now), Family139.Peer("B", LatLon(32.8, -96.8), now), Family139.Peer("C", null, null)), me, now)
        val (go, skip) = Family139.routeAll(r, me); assertEquals(listOf("B", "A"), go.map { it.name }); assertEquals(listOf("C"), skip.map { it.name })
        assertEquals("Route to 2 people?", Family139.confirm(go.size)) }
    @Test fun a11yAndEmpty() { val r = Family139.rows(listOf(Family139.Peer("Mia", null, null)), me, now).first()
        assertTrue(Family139.a11y(r, now).endsWith("Route button")); assertEquals("No one is sharing location yet.", Family139.EMPTY)
        assertTrue(s("Family139.kt").contains("Family139.ROW_DP.dp")); assertEquals(72, Family139.ROW_DP) }
    @Test fun peersComeFromReceivedMessagesOnly() { val m = Compose139.decode(Compose139.encode(Compose139.Draft(at = me), now, "Ruth's Razr"))!!; assertEquals("Ruth's Razr", m.from)
        val f = s("Family139.kt"); listOf("ContactsContract", "LocationManager", "FusedLocation", "requestLocationUpdates").forEach { assertFalse(it, f.contains(it)) } }
    @Test fun noDialAndNoManifestChange() { listOf("Family139.kt", "Vc136.kt", "Composer139.kt").forEach { n -> val t = s(n); assertFalse(t.contains("ACTION_DIAL")); assertFalse(t.contains("tel:")) }
        val mf = File("src/main/AndroidManifest.xml").readText(); assertFalse(mf.contains("READ_CONTACTS")) }
    @Test fun wiredAboveDestinationGridAndOpensPeerCard() { val v = s("Vc136.kt"); assertTrue(v.indexOf("family()") in 1 until v.indexOf("Band136(Emergency136.PICK"))
        assertTrue(s("MainActivity.kt").contains("MeshMap.openName = n; MeshMap.open = true")) }
}
