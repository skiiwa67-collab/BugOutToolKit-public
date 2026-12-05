package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** vc139 item 5 (Send composer) + item 4 (Helios OSM attribution). */
class V139ComposeTest {
    private val src = File("src/main/java/com/skiiwa/bugout")
    private fun s(n: String) = File(src, n).readText()
    private fun photo() = File.createTempFile("pho", ".jpg").apply { writeBytes(ByteArray(2048) { it.toByte() }) }

    @Test fun anyCombinationRoundTrips() { val p = photo(); val at = LatLon(32.7767, -96.797)
        listOf(Compose139.Draft(text = "hi"), Compose139.Draft(at = at), Compose139.Draft(photo = p), Compose139.Draft("hi", p, at, "Home")).forEach { d ->
            val m = Compose139.decode(Compose139.encode(d))!!
            assertEquals(d.text, m.text); assertEquals(d.at, m.at); assertEquals(d.placeName, m.placeName)
            assertEquals(d.photo != null, m.photo != null); d.photo?.let { assertArrayEquals(it.readBytes(), m.photo) } } }
    @Test fun emptyDraftCannotSend() { assertFalse(Compose139.Draft().valid); assertFalse(Compose139.Draft(text = "   ").valid)
        assertThrows(IllegalArgumentException::class.java) { Compose139.encode(Compose139.Draft()) } }
    @Test fun malformedOrOutOfRangeRejected() {
        assertNull(Compose139.decode("nope".toByteArray()))
        assertNull(Compose139.decode("""{"v":1,"text":""}""".toByteArray()))
        assertNull(Compose139.decode("""{"v":1,"lat":95,"lng":0}""".toByteArray()))
        assertNull(Compose139.decode("""{"v":2,"text":"x"}""".toByteArray()))
        assertNull(Compose139.decode(ByteArray((Compose139.FILE_MAX + 1).toInt()))) }
    @Test fun transferCarriesOnlyTheMessageAndLandsInInbox() {
        assertTrue(Xfer128.ALLOWED.contains(Compose139.MSG_PATH))
        val x = s("XferScreen128.kt"); assertTrue(x.contains("r == Compose139.MSG_PATH -> Compose139.inboxFile(ctx)"))
        assertTrue(x.contains("listOf(WifiNet128.Item(Compose139.MSG_PATH, message))"))
        assertTrue(s("Import139.kt").contains("Compose139.read(src) == null) return Out.Refused")) }
    @Test fun badMessageRefusedOnImport() { val d = kotlin.io.path.createTempDirectory("c").toFile()
        val bad = File(d, "in.part").apply { writeText("{}") }
        assertTrue(Import139.install(bad, File(d, "m1.btkmsg")) is Import139.Out.Refused)
        val good = File(d, "in2.part").apply { writeBytes(Compose139.encode(Compose139.Draft(text = "ok"))) }
        assertTrue(Import139.install(good, File(d, "m2.btkmsg")) is Import139.Out.Ok) }
    @Test fun reachableFromAllFourEntries() {
        assertTrue(s("MeshMapScreen.kt").contains("PeerActions135(expanded, { Compose139.open = Compose139.For(name = name) }"))
        assertTrue(s("Vc135.kt").contains("card:menuSend"))
        assertTrue(s("PinFlyout.kt").contains("pin:flyout-send"))
        assertTrue(s("PlacesList123.kt").contains("PlaceMenu126.SEND to { Compose139.open"))
        assertEquals(PlaceMenu126.ORDER.indexOf(PlaceMenu126.SHARE) + 1, PlaceMenu126.ORDER.indexOf(PlaceMenu126.SEND))
        assertTrue(s("MainActivity.kt").contains("Composer139Host()")) }
    @Test fun ownTabletPathNeedsNoPairing() { assertEquals(Compose139.HOW, Compose139.targetLine(null)); assertEquals(Compose139.HOW, Compose139.targetLine(Compose139.For())) }
    @Test fun noNewPermissionForPhotos() { val c = s("Composer139.kt"); assertTrue(c.contains("PickVisualMedia")); assertFalse(c.contains("READ_MEDIA")); assertFalse(c.contains("requestPermission")) }

    // item 4: Helios OSM attribution - every bundled style credits OpenStreetMap and MapLibre's (i) stays on.
    @Test fun heliosOsmAttribution() { val a = File("src/main/assets")
        listOf("dfw-style.json", "dfw-style-dark.json").forEach { n -> val srcs = org.json.JSONObject(File(a, n).readText()).getJSONObject("sources")
            srcs.keys().forEach { k -> val o = srcs.getJSONObject(k); if (o.optString("type") == "vector") assertTrue("$n/$k", o.optString("attribution").contains("© OpenStreetMap")) } }
        assertTrue(s("MapView.kt").contains("isAttributionEnabled = true")) }
}
