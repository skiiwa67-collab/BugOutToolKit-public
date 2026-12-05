package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0686ArrivalGateTest {
    @Test fun arrivedRules() { assertTrue(ArrivalGate.arrived(true, ArrivalGate.Zone(true), null, 3.0, 0, 5000)); assertFalse(ArrivalGate.arrived(true, ArrivalGate.Zone(true), null, 3.0, 0, 4000))
        assertTrue(ArrivalGate.arrived(false, null, 20.0, 2.0, 0, 6000)); assertFalse(ArrivalGate.arrived(true, ArrivalGate.Zone(true, trusted = false), null, 2.0, 0, 9000)); assertFalse(ArrivalGate.arrived(true, ArrivalGate.Zone(true), null, 6.0, 0, 9000)) }
    @Test fun cardsAndFixes() { assertEquals("Truck entrance on right · Main St", ArrivalGate.cardText(true, null, "Main Street")); assertEquals(ArrivalGate.UNKNOWN, ArrivalGate.cardText(false, null, "x"))
        assertEquals(ArrivalGate.UNCONFIRMED, ArrivalGate.cardText(true, ArrivalGate.Zone(false), "x")); assertFalse(ArrivalGate.fix("Wrong place", ArrivalGate.Zone(true)).trusted); assertEquals("Save this gate", ArrivalGate.buttons(false)[1]); assertFalse(ArrivalGate.MESH_SHARE_DEFAULT)
        assertTrue(ArrivalGate.drawZone(0.2, false)); assertFalse(ArrivalGate.drawZone(1.0, false)) }
}
