package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.90 #7: Semi mode + truck profile persist, so the "Truck not set" / "Clearances not checked" caveat goes away once saved. */
class V0690SemiSavedTest {
    private val m = File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
    @Test fun modeRoundTrips() { TravelMode.entries.forEach { assertEquals(it, ModeStore.decode(it.name)) }
        assertEquals(TravelMode.FOOT, ModeStore.decode(null)); assertEquals(TravelMode.FOOT, ModeStore.decode("junk")) }
    @Test fun modePersistedAndLoaded() { assertTrue(m.contains("mutableStateOf(ModeStore.load(ctx))")); assertTrue(m.contains("tier = t; ModeStore.save(ctx, t)")) }
    @Test fun sampleRigCanBeSavedAsIs() { assertTrue(m.contains("TextButton({ setTruck(truck) }")); assertTrue(m.contains("TruckUi.settingsLine(truckOk)"))
        assertTrue(m.contains("if (!truckOk) { truckOk = true; TruckStore.confirm(ctx) }"))
        assertEquals(TruckUi.SAVED, TruckUi.saveLabel(true)); assertEquals(TruckUi.SAVE, TruckUi.saveLabel(false)) }
    @Test fun confirmedRigClearsTheCaveat() { val chk = FreightPack.RouteCheck(true, emptyList(), 0)
        assertEquals(Clearance.Kind.NOT_CHECKED, Clearance.caveat(chk, false, confirmed = false).kind)
        assertNotEquals(Clearance.Kind.NOT_CHECKED, Clearance.caveat(chk, false, confirmed = true).kind) }
}
