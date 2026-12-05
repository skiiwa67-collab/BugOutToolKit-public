package com.skiiwa.bugout

import com.skiiwa.bugout.mesh.WifiDirectRadio
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.74 mesh cleanup: Wi-Fi Direct discovery wired, mesh starts at launch, per-transport status card. */
class V0674Test {
    private fun src(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
    @Test fun meshStartsAtLaunch() { val m = src("MainActivity.kt"); assertTrue(m.contains("MeshPrefs.load(applicationContext); MeshRuntime.sync(applicationContext)")) }
    @Test fun wifiStartsWithMeshNotGatedOnBluetooth() { val r = src("MeshRuntime.kt"); val sync = r.substringAfter("fun sync(ctx: Context)").substringBefore("fun permissions()")
        assertTrue(sync.contains("WifiDirectRadio(c)")); assertTrue(sync.contains("if (MeshPrefs.enabled) {")); assertFalse(sync.contains("MeshPrefs.enabled && BleAdapter.hasPermissions"))
        assertFalse(r.contains("no Wi-Fi Direct adapter in this build yet")) }
    @Test fun permissionsAskedTogether() { assertEquals(listOf("android.permission.NEARBY_WIFI_DEVICES"), WifiDirectRadio.permissions(33).toList())
        assertEquals(listOf("android.permission.ACCESS_FINE_LOCATION"), WifiDirectRadio.permissions(31).toList())
        assertTrue(src("RadioDiagUi.kt").contains("ask.launch(MeshRuntime.permissions())")) }
    @Test fun problemsArePlainAndOrdered() {
        assertEquals(listOf("This phone has no Wi-Fi Direct."), WifiDirectRadio.problems(false, true, true, true, 31))
        assertTrue(WifiDirectRadio.problems(true, true, true, true, 31).isEmpty()); assertTrue(WifiDirectRadio.problems(true, true, true, false, 33).isEmpty())
        val p = WifiDirectRadio.problems(true, false, false, false, 31); assertEquals(3, p.size)
        assertTrue(p[0].startsWith("Location permission is off")); assertTrue(p[1].startsWith("Wi-Fi is off")); assertTrue(p[2].startsWith("Location is off"))
        assertTrue(WifiDirectRadio.problems(true, false, true, true, 33)[0].startsWith("Nearby devices permission is off")) }
    @Test fun statusCardShowsEachTransport() { val u = src("RadioDiagUi.kt"); assertTrue(u.contains("fun MeshStatusCard(")); assertTrue(u.contains("\"via \${p.transport}\""))
        val r = src("MeshRuntime.kt"); assertTrue(r.contains("TransportStatus(\"Bluetooth\"")); assertTrue(r.contains("TransportStatus(\"Wi-Fi Direct\"")) }
    @Test fun manifestDeclaresWifiPerms() { val m = File("../mesh/src/main/AndroidManifest.xml").readText()
        listOf("ACCESS_WIFI_STATE", "CHANGE_WIFI_STATE", "NEARBY_WIFI_DEVICES").forEach { assertTrue(it, m.contains("android.permission.$it")) }
        assertTrue(m.contains("android.hardware.wifi.direct\" android:required=\"false\"")) }
    @Test fun wifiNeverClaimsDelivery() { assertTrue(File("../mesh/src/main/java/com/skiiwa/bugout/mesh/WifiDirectRadio.kt").readText().contains("override fun send(frame: ByteArray, peer: String) = false")) }
    // Da Vinci 2026-10-22 mesh colours: purple = incoming only, cyan = outgoing/YOU only, neutral grid + peers, 48dp help.
    @Test fun meshColoursPerDaVinci() { val m = src("MeshMapScreen.kt")
        assertTrue(m.contains("val Grid = Color(0xFF8FA3B8)")); assertTrue(m.contains("drawLine(MeshMap.Grid.copy(alpha = al)"))
        assertFalse(m.contains("DevType.BUGOUT -> MeshMap.TrafficIn")); assertTrue(m.contains("DevType.BUGOUT -> MeshMap.PeerInk"))
        assertTrue(m.contains("\"↑ Out \"") && m.contains("\"↓ In \"")); assertTrue(m.contains("if (x.out) MeshMap.TrafficOut else MeshMap.TrafficIn"))
        assertTrue(m.contains("helpOpen = !helpOpen }, Modifier.size(48.dp)")) }
}