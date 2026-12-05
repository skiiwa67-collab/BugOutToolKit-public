package com.skiiwa.bugout
import org.junit.Assert.*
import org.junit.Test
class V0653TinkabotTest {
    @Test fun nominatimGate_spacesRequests() { val g = Places.Gate; val t = 10_000_000L
        g.waitMs(t); assertTrue(g.waitMs(t) >= Places.Gate.MIN_GAP_MS - 1); assertTrue(g.waitMs(t + 100_000) == 0L) }
    @Test fun starterImport_capped() { val o = java.io.ByteArrayOutputStream()
        assertEquals(10L, StarterTiles.copyCapped(ByteArray(10).inputStream(), o, 10))
        assertThrows(java.io.IOException::class.java) { StarterTiles.copyCapped(ByteArray(11).inputStream(), java.io.ByteArrayOutputStream(), 10) } }
}
class V0653NetTest {
    @Test fun usgsFollowOnlyHttpsUsgs() { val i = object { fun ok(u: String) = QuakeRadius.usgsHttps(u) }
        assertTrue(i.ok("https://earthquake.usgs.gov/a/info.json")); assertFalse(i.ok("http://earthquake.usgs.gov/a"))
        assertFalse(i.ok("https://evilusgs.gov/a")); assertFalse(i.ok("https://usgs.gov.evil.com/a")) }
    @Test fun fetcherClosedOnFailure() { val r = UrlFetcher.get("https://127.0.0.1:1/x", emptyMap()); assertEquals(-1, r.code) }
}
class V0653OsmTest {
    @Test fun uaHasProjectContactNoEmail() { val u = Places.userAgent("0.6.53"); assertTrue(u.startsWith("BugOutToolKit/0.6.53"))
        assertTrue(Places.CONTACT in u); assertFalse('@' in u) }
    @Test fun osmCredit() = assertEquals("© OpenStreetMap contributors", Places.OSM_CREDIT)
}
class V0653LogTest {
    @Test fun routingLogsDebugOnly() { java.io.File("src/main/java/com/skiiwa/bugout/RoutingAndroid.kt").readLines().filter { "android.util.Log." in it }
        .also { assertTrue(it.isNotEmpty()) }.forEach { assertTrue(it, "if (BuildConfig.DEBUG) android.util.Log." in it ||
            (it.contains("android.util.Log.w(\"BugOutRoute\", \"route failed: \${RouteErr.last}\")") && "url" !in it.lowercase() && "key" !in it.lowercase())) } }   // vc114 E4: the one release line is the error code only
}
class V0653CommitTest {
    @Test fun commitReportsFailure() { val d = kotlin.io.path.createTempDirectory().toFile(); val s = java.io.File(d, "a"); s.writeText("roads")
        assertTrue(StarterTiles.commit(s, java.io.File(d, "b"))); assertEquals("roads", java.io.File(d, "b").readText())
        assertFalse(StarterTiles.commit(java.io.File(d, "missing"), java.io.File(d, "c")))
        val s2 = java.io.File(d, "a2").apply { writeText("x") }; val busy = java.io.File(d, "busy").apply { mkdirs(); java.io.File(this, "k").writeText("k") }; assertFalse(StarterTiles.commit(s2, busy)) }
}
