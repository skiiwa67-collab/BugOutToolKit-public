package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

/** 0.6.36 wiring: pair screen reachable from Radio diagnostics and Settings › Mesh › Radios; classic OPP share only; APK MIME fallback. */
class V0636BtPairTest {
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun reachableFromDiagnosticsAndSettings() { val u = src("RadioDiagUi.kt")
        assertEquals(2, Regex("BtPairScreen \\{ pair = false \\}").findAll(u).count()); assertTrue(u.contains("PairLogView(8)")) }
    @Test fun usesClassicShareNeverBle() { val s = src("BtPairScreen.kt")
        assertTrue(s.contains("Intent.ACTION_SEND") && s.contains("ACTION_REQUEST_DISCOVERABLE") && s.contains("EXTRA_DISCOVERABLE_DURATION, 300") && s.contains("createBond()"))
        assertTrue(s.contains("applicationInfo.sourceDir") && s.contains("PairRules.apkMime("))
        assertFalse("APK never over BLE", s.contains("BleAdapter(") || s.contains("startAdvertising") || s.contains("GattServer"))
        assertTrue(s.contains("ACTION_BOND_STATE_CHANGED") && s.contains("listenUsingRfcommWithServiceRecord")) }
    @Test fun v0637_controllerOwnsListeners() { val s = src("BtPairScreen.kt")
        assertFalse("receiver must not be registered inside the composable", Regex("DisposableEffect\\(Unit\\)").containsMatchIn(s))
        assertTrue(s.contains("object BtPair") && s.contains("fun refreshBonded(") && s.contains("Lifecycle.Event.ON_RESUME") && s.contains("NOT resolvable"))
        assertTrue(MeshOpen.CHIPS.contains("bt" to "Bluetooth pair & test") && src("MainActivity.kt").contains("MeshOpen.open(id)")) }   // 0.6.97: entry moved to Settings › Mesh › Open
    @Test fun permissionsOnlyOnTap() { val s = src("BtPairScreen.kt"); assertTrue(s.contains("perms.launch(BleAdapter.permissions())"))
        assertFalse(s.contains("pm grant")) }
}
