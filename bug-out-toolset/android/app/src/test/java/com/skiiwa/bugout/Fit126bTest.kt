package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class Fit126bTest {
    private val a = LatLon(32.75, -97.33); private val b = LatLon(32.80, -97.10)
    @Test fun dropsNullIsland() = assertEquals(listOf(a, b), Fit126b.pts(listOf(LatLon(0.0, 0.0), a, b), null))
    @Test fun dropsFarStaleFix() = assertEquals(listOf(a, b), Fit126b.pts(listOf(a, b), LatLon(47.6, -122.3)))
    @Test fun keepsNearFix() { val me = LatLon(32.74, -97.34); assertEquals(listOf(me, a, b), Fit126b.pts(listOf(a, b), me)) }
    @Test fun wiredAtTripStart() = assertTrue(java.io.File("src/main/java/com/skiiwa/bugout/MapView.kt").readText().contains("MapPad.fit(Fit126b.pts(p, me)"))
}
