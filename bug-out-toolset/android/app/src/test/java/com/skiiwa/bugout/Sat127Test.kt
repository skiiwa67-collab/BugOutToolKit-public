package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class Sat127Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun sourcesAndCredits() {
        assertEquals(Sat127.Src.USGS, Sat127.src(LatLon(46.8, -100.8))); assertEquals(Sat127.Src.EOX, Sat127.src(LatLon(48.2, 16.4)))
        assertTrue(Sat127.US_URL.endsWith("/tile/{z}/{y}/{x}")); assertEquals(16, Sat127.US_MAXZOOM)
        assertEquals("Imagery: USDA, USGS The National Map: Orthoimagery", Sat127.US_CREDIT)
        assertEquals("EOxCloudless https://cloudless.eox.at by EOX IT Services GmbH (Contains modified Copernicus Sentinel data 2016 & 2017)", Sat127.EOX_CREDIT); assertEquals("https://creativecommons.org/licenses/by/4.0/", Sat127.EOX_LICENSE_URL)
        assertTrue(Sat127.EOX_URL.contains("s2cloudless_3857/")) }   // 2016 layer only (no _2018.. suffix)
    @Test fun autoOnlyTruckerOncePerDest() { val d = LatLon(46.8, -100.8); val near = LatLon(46.805, -100.8)
        assertFalse(Sat127.tick(false, near, d, true, false)); assertFalse(Sat127.on)
        assertTrue(Sat127.tick(true, near, d, true, false)); assertTrue(Sat127.on)
        assertFalse(Sat127.tick(true, near, d, true, false))
        Sat127.tick(true, near, d, false, true); assertFalse(Sat127.on)
        Sat127.tick(true, null, null, false, false) }
    @Test fun manualOverrides() { val d = LatLon(40.0, -90.0); Sat127.pick(LayersSheet.MapType.DEFAULT)
        assertFalse(Sat127.tick(true, LatLon(40.001, -90.0), d, true, false)); Sat127.tick(true, null, null, false, false) }
    @Test fun fade400() { assertEquals(400L, Sat127.FADE_MS); assertEquals(0.5f, Sat127.fade(200), 0.01f); assertEquals(1f, Sat127.fade(999), 0f) }
    @Test fun wiredOnlineNoPackNoTomTom() { val m = src("MapView.kt")
        assertTrue(m.contains("RasterSource(\"sat\"")); val s = src("Sat127.kt")
        assertFalse(s.contains("pmtiles://") || s.contains(".pmtiles")); assertFalse(s.lowercase().contains("tomtom.com")); assertTrue(src("MainActivity.kt").contains("Sat127.pick(it)")) }
}
