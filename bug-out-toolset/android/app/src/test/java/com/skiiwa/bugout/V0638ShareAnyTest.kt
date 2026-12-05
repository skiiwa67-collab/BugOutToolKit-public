package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import com.skiiwa.bugout.mesh.PairRules

/** 0.6.38: share the APK with any app (Quick Share) + save a copy to Downloads. */
class V0638ShareAnyTest {
    private val s = java.io.File("src/main/java/com/skiiwa/bugout/BtPairScreen.kt").readText()
    private fun body(fn: String) = s.substringAfter("fun $fn(").substringBefore("\n\n")
    @Test fun buttonsPresent() { assertTrue(s.contains("Text(\"Share app (any app)\")") && s.contains("Text(\"Save APK to Downloads\")")) }
    @Test fun shareAnyIsUnfilteredChooser() { val b = body("shareAny")
        assertTrue(b.contains("Intent.createChooser(send") && b.contains("PairRules.APK_MIME") && b.contains("FLAG_GRANT_READ_URI_PERMISSION") && b.contains("FileProvider.getUriForFile"))
        assertFalse("no package filter", b.contains("setComponent") || b.contains("setPackage") || b.contains("EXTRA_EXCLUDE_COMPONENTS") || b.contains("bluetoothShareComponent")) }
    @Test fun downloadsViaMediaStore() { val b = body("saveToDownloads")
        assertTrue(b.contains("MediaStore.Downloads.EXTERNAL_CONTENT_URI") && b.contains("DIRECTORY_DOWNLOADS") && b.contains("IS_PENDING"))
        assertTrue(b.contains("PairRules.apkFileName(BuildConfig.VERSION_NAME)") && b.contains("\"Download/\$real\"")) }
    @Test fun downloadsFileName() { assertEquals("BugOutToolKit-0.6.38.apk", PairRules.apkFileName("0.6.38")) }
    @Test fun toastsPath() { assertTrue(s.contains("\"Saved: \$p\"") && s.contains("Toast.LENGTH_LONG")) }
    @Test fun noPermsGrantedHere() { assertFalse(body("saveToDownloads").contains("cr.delete(") || s.contains("WRITE_EXTERNAL_STORAGE") || s.contains("pm grant")) }
}

/** 0.6.38 (Razr bond drop): listener kept up, discoverable prompt, auto OBEX send on BONDED, BT-only button, bond log. */
class V0638BondKeepTest {
    private val s = java.io.File("src/main/java/com/skiiwa/bugout/BtPairScreen.kt").readText()
    @Test fun bondLogged() { assertTrue(s.contains("\"Bond state: \${Friendly.mask(d.address)} \${bondName(prev)} -> \${bondName(st)}\"")) }
    @Test fun autoSendOnBonded() { val r = s.substringAfter("ACTION_BOND_STATE_CHANGED ->").substringBefore("ContextCompat.registerReceiver")
        assertTrue(r.contains("BOND_BONDED") && r.contains("startServer(app)") && r.contains("if (autoSendOnBond) onBonded")) ; assertTrue(s.contains("var autoSendOnBond by mutableStateOf(false)")) }   // 0.6.54: default OFF
    @Test fun btOnlyExplicitPackage() { val b = s.substringAfter("fun shareBluetoothOnly(").substringBefore("const val BT_PKG")
        assertTrue(b.contains(".setPackage(BT_PKG)") && s.contains("const val BT_PKG = \"com.android.bluetooth\"")); assertFalse(b.contains("createChooser"))
        assertTrue(s.contains("Text(\"Send app via Bluetooth only (as .zip)\")")) }
    @Test fun discoverablePromptNotAdb() { assertTrue(s.contains("askedDiscoverable = true") && s.contains("ACTION_REQUEST_DISCOVERABLE")); assertFalse(s.contains("adb")) }
}
