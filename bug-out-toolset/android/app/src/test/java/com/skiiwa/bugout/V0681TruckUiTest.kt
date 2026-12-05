package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0681TruckUiTest {
    @Test fun flagsOnHearted() { assertTrue(TruckUi.SHOW_UNSET_CHIP); assertTrue(TruckUi.SHOW_INLINE_ERRORS); assertNotNull(TruckUi.chip(false)); assertNull(TruckUi.chip(true)) }
    @Test fun labels() { assertEquals("⚠ Truck not set · using sample 13′6″", TruckUi.unsetLabel(true)); assertEquals("⚠ Truck not set", TruckUi.unsetLabel(false)) }
    @Test fun errors() {
        assertNull(TruckUi.error(TruckUi.Field.HEIGHT_FT, "13")); assertNotNull(TruckUi.error(TruckUi.Field.HEIGHT_FT, "16")); assertNotNull(TruckUi.error(TruckUi.Field.HEIGHT_FT, "x"))
        assertNotNull(TruckUi.error(TruckUi.Field.HEIGHT_IN, "12")); assertNull(TruckUi.error(TruckUi.Field.WEIGHT, "80000")); assertNotNull(TruckUi.error(TruckUi.Field.WEIGHT, "NaN"))
        assertNotNull(TruckUi.error(TruckUi.Field.TRAILER, "70")); assertNotNull(TruckUi.error(TruckUi.Field.AXLES, "5.5")); assertNull(TruckUi.error(TruckUi.Field.AXLES, "5"))
        assertEquals("Enter 2–12 axles", TruckUi.error(TruckUi.Field.AXLES, "1"))
        assertTrue(TruckUi.canSave(mapOf(TruckUi.Field.HEIGHT_FT to "13", TruckUi.Field.HEIGHT_IN to "6", TruckUi.Field.WEIGHT to "80000", TruckUi.Field.TRAILER to "53", TruckUi.Field.AXLES to "5")))
        assertFalse(TruckUi.canSave(mapOf(TruckUi.Field.HEIGHT_FT to "13")))
    }
}
