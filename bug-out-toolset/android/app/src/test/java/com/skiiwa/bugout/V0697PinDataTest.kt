package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 C / F60a (gate e6e P-C6, hard gate: no data loss). */
class V0697PinDataTest {
    private fun src(n: String) = listOf("src/main/java/com/skiiwa/bugout/$n", "app/src/main/java/com/skiiwa/bugout/$n").map(::File).first { it.exists() }.readText()
    /** A 0.6.96 "places" pref value, escapes included (note with \n, \t and \\). */
    private val v096 = "Work\t32.7767\t-96.797\tDock 4 \\\\ gate\\n6am\\tonly\n" +
        "Aunt Jo\t32.9\t-96.8\n" +
        "Cabin\t33.1\t-97.05\tKey under \\\\rock\\\\\\nCall first"

    @Test fun migrationByteForByte() { val ps = Places.decode(v096)
        assertEquals(listOf("Work", "Aunt Jo", "Cabin"), ps.map { it.name })
        assertEquals("Dock 4 \\ gate\n6am\tonly", ps[0].note); assertEquals("", ps[1].note); assertEquals("Key under \\rock\\\nCall first", ps[2].note)
        assertEquals(v096, Places.encode(ps))   // 0.6.97 writes the exact 0.6.96 bytes back
        ps.zip(Places.decode(Places.encode(ps))).forEach { (a, b) -> assertArrayEquals(a.name.toByteArray(), b.name.toByteArray()); assertArrayEquals(a.note.toByteArray(), b.note.toByteArray()); assertEquals(a.at, b.at) }
    }
    @Test fun plansUnchanged() { val p = PlanInputs(pin = LatLon(32.7767, -96.797), stayH = 3.0)
        val q = MyPlans.decode(MyPlans.encode(p)); assertEquals(p.pin, q.pin); assertEquals(p.stayH, q.stayH); assertFalse(MyPlans.encode(p).contains("note")) }
    @Test fun roundTripTo096Format() { val ps = Places.decode(v096)
        val (store, after) = PinNotes.putMine(emptyMap(), ps, LatLon(32.7767, -96.797), "Work", "x\ty\nz")
        assertSame(ps, after); Places.encode(after).lines().forEach { assertTrue(it, it.split('\t').size in 3..4) }
        assertEquals(PinNotes.MyPin("Work", "x\ty\nz"), PinNotes.dec(store.values.single()))
        assertFalse(src("Places.kt").contains("photo")); assertFalse(src("PinNotes.kt").contains("Places.save")); assertFalse(src("PinNotes.kt").contains("Places.upsert"))
    }
    @Test fun myPinNeverOverwritesSavedPlace() { val ps = Places.decode(v096)
        listOf("Work", "work", "Aunt Jo", "Cabin", "MY PIN").forEach { n -> val (_, after) = PinNotes.putMine(emptyMap(), ps, LatLon(30.0, -97.0), n, "note"); assertEquals(Places.encode(ps), Places.encode(after)) }
        assertTrue(PinNotes.target(ps, LatLon(32.9, -96.8)) is PinNotes.Target.Saved); assertTrue(PinNotes.target(ps, LatLon(32.9 + 1e-4, -96.8)) is PinNotes.Target.Mine); assertTrue(PinNotes.target(ps, LatLon(32.90001, -96.8)) is PinNotes.Target.Saved)   // vc115 A: within MyPins.SNAP_M (2 m) is the same record
        assertEquals("pin_notes", PinNotes.STORE); assertNotEquals("bugout", PinNotes.STORE)
    }
    @Test fun limitsUnchanged() { assertEquals(60, PinEdit.NAME_MAX); assertEquals(1000, PinEdit.NOTE_MAX)
        assertEquals(PinNotes.MyPin(), PinNotes.dec(PinNotes.enc(PinNotes.MyPin("", "")))?.copy(note = "")); assertEquals(1000, PinNotes.dec(PinNotes.enc(PinNotes.MyPin("a", "n".repeat(1500))))!!.note.length)
        assertNull(PinNotes.dec(null)); assertNull(PinNotes.dec("noTab")) }
}
