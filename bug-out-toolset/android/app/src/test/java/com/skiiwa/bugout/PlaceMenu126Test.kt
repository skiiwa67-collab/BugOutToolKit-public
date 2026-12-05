package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class PlaceMenu126Test {
    private val noop: () -> Unit = {}
    @Test fun menuHoldsHomeWorkShareInSpecOrder() {
        val m = PlaceMenu126.sorted(listOf("Remove" to noop, PlaceMenu126.SHARE to noop, "Directions" to noop, PlaceMenu126.SET_WORK to noop, PlaceMenu126.SET_HOME to noop))
        assertEquals(listOf("Directions", "Set as Home", "Set as Work", "Share location", "Remove"), m.map { it.first })
    }
    @Test fun shareTextHasNameAddrAndLink() {
        val t = PlaceMenu126.shareText(Place("Estes Park", LatLon(40.37717, -105.52167)), "Elkhorn Ave")
        assertEquals("Estes Park\nElkhorn Ave\nhttps://maps.google.com/?q=40.37717,-105.52167", t)
        assertFalse(PlaceMenu126.shareText(Place("X", LatLon(1.0, 2.0)), " ").contains("\n\n"))
    }
    @Test fun scrollTopOnlyOnRealResort() {
        assertFalse(PlaceMenu126.resorted(null, Places123.Sort.LAST))
        assertFalse(PlaceMenu126.resorted(Places123.Sort.LAST, Places123.Sort.LAST))
        assertTrue(PlaceMenu126.resorted(Places123.Sort.LAST, Places123.Sort.NEAREST))
    }
}
