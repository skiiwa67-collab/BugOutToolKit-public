package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.97 batch 1 item 4: pin notes v1-d contact hook, gate e6f P-D1..P-D5. */
class V0697PinContactsTest {
    private val dir = listOf("src/main/java/com/skiiwa/bugout", "app/src/main/java/com/skiiwa/bugout").map(::File).first { it.isDirectory }
    private val main = dir.parentFile.parentFile.parentFile.parentFile
    private fun src(n: String) = File(dir, n).readText()
    private val others by lazy { dir.listFiles()!!.filter { it.name.endsWith(".kt") && it.name != "PinContacts.kt" } }
    private val pin = Place("Dock 4", LatLon(32.7767, -96.797), "Gate 1234")

    @Test fun pd1_noContactsRequestAtStartOrPinCreate() {
        PinContacts.Action.values().filter { it != PinContacts.Action.LINK }.forEach { a -> listOf(false, true).forEach { g -> assertFalse("$a", PinContacts.mayAsk(a, g)) } }
        assertTrue(PinContacts.mayAsk(PinContacts.Action.LINK, granted = false)); assertFalse(PinContacts.mayAsk(PinContacts.Action.LINK, granted = true))
        var asked: String? = null; var picked = 0
        PinContacts.linkAction(false, { asked = it }, { picked++ }); assertEquals("android.permission.READ_CONTACTS", asked); assertEquals(0, picked)
        asked = null; PinContacts.linkAction(true, { asked = it }, { picked++ }); assertNull(asked); assertEquals(1, picked)
        others.forEach { f -> val t = f.readText(); listOf("READ_CONTACTS", "ContactsContract", "PinContacts.linkAction").forEach { assertFalse("${f.name}: $it", t.contains(it)) } }
        val pc = src("PinContacts.kt"); assertEquals(1, Regex("request\\(PERMISSION\\)").findAll(pc).count())
    }
    @Test fun pd2_denialFixturePinWorksKeyStays() {
        val store = mutableMapOf(PinContacts.idOf(pin) to "0r1-ABC")
        var lookups = 0
        assertNull(PinContacts.resolve(false, store[PinContacts.idOf(pin)]) { lookups++; PinContacts.Contact("Ann", null) }); assertEquals(0, lookups)
        assertNull(PinContacts.resolve(true, store[PinContacts.idOf(pin)]) { throw SecurityException("revoked") })
        assertEquals("0r1-ABC", store[PinContacts.idOf(pin)])
        assertEquals(listOf(pin), Places.decode(Places.encode(listOf(pin))))
        val renamed = PinEdit.apply(listOf(pin), pin, "Dock 5", "Gate 9"); assertEquals(PinContacts.idOf(pin), PinContacts.idOf(renamed.single()))
        assertEquals(PinContacts.Contact("Ann", "content://p/1"), PinContacts.resolve(true, store[PinContacts.idOf(pin)]) { PinContacts.Contact("Ann", "content://p/1") })
        assertNull(PinContacts.resolve(true, null) { error("no lookup without a key") })
        val pc = src("PinContacts.kt").substringAfter("fun resolve("); assertFalse(pc.substringBefore("fun flyoutSide").contains("unlink"))
    }
    @Test fun pd3_contactDataAbsentFromPayloads() {
        others.forEach { f -> val t = f.readText(); listOf("PinContacts", "pin_contacts", "lookupKey", "PHOTO_THUMBNAIL_URI").forEach { assertFalse("${f.name}: $it", t.contains(it)) } }
        val enc = Places.encode(listOf(pin)); assertFalse(enc.contains("0r1")); assertEquals(3, enc.count { it == '\t' })
        File(main, "res/xml").listFiles()!!.forEach { assertFalse(it.name, it.readText().contains("shared_prefs")) }
        assertTrue(src("PinContacts.kt").contains("getSharedPreferences(STORE, Context.MODE_PRIVATE)")); assertNotEquals("bugout", PinContacts.STORE)
    }
    @Test fun pd4_oldPinsLoadUnchanged() {
        val old = "Work\t32.9\t-97.0\nPlace 1\t33.0\t-96.5\tline one\\nline two"
        val ps = Places.decode(old); assertEquals(2, ps.size); assertEquals("line one\nline two", ps[1].note); assertEquals(old, Places.encode(ps))
        assertTrue(src("Places.kt").contains("data class Place(val name: String, val at: LatLon, val note: String = \"\")"))
        assertNull(PinContacts.resolve(true, emptyMap<String, String>()[PinContacts.idOf(ps[0])]) { PinContacts.Contact("x", null) })
    }
    @Test fun pd5_flyoutKeepOutsWithContactChip() {
        val dn = 2.75f; val w = 330f; val h = 110f; val vw = 1080f; val vh = 2340f
        val lethal = PinSide95.R(0f, 900f, vw, 1000f); val sheet = PinSide95.R(0f, 1300f, vw, vh); val rose = PinSide95.R(0f, 1050f, 200f, 1250f)
        val kR = PinSide95.R(904f, 0f, vw, vh)
        val a = PinSide95.R(310f, 1160f, 390f, 1240f); val keepA = listOf(lethal, sheet, rose, a, kR)
        val sA = PinContacts.flyoutSide(350f, 1200f, w, h, dn, keepA, vw, vh, chip = true); assertNotNull(sA)
        val rA = PinSide95.rect(sA!!, 350f, 1200f, w + PinContacts.CHIP_DP * dn, h, dn); assertTrue(keepA.none { it.hits(rA) })
        assertNotEquals(PinSide95.Side.ABOVE, sA)
        val b = PinSide95.R(500f, 1160f, 580f, 1240f)
        assertNull(PinContacts.flyoutSide(540f, 1200f, w, h, dn, listOf(lethal, sheet, rose, b, kR), vw, vh, chip = true))
    }
}
