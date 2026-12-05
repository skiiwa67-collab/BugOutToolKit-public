package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

/** 0.6.39: Razr OBEX 207 on APK MIME -> BT-only send as .apk.zip / application/zip; instructions; failure message. */
class V0639ZipSendTest {
    private val s = java.io.File("src/main/java/com/skiiwa/bugout/BtPairScreen.kt").readText()
    @Test fun zipName() { assertEquals("BugOutToolKit-0.6.39.apk.zip", BtPair.zipName("0.6.39")); assertEquals("application/zip", BtPair.ZIP_MIME) }
    @Test fun btOnlyUsesZip() { val b = s.substringAfter("fun shareBluetoothOnly(").substringBefore("const val BT_PKG")
        assertTrue(b.contains("setType(ZIP_MIME)") && b.contains(".setPackage(BT_PKG)")); assertFalse(b.contains("APK_MIME") || b.contains("createChooser"))
        assertTrue(s.contains("BtPair.apkZipCopy(app)")) }
    @Test fun autoSendGoesThroughZipPath() { assertTrue(s.contains("BtPair.onBonded = { _ -> android.os.Handler(android.os.Looper.getMainLooper()).post { sendBtOnly() } }")) }
    @Test fun instructionsAndLabel() { assertTrue(s.contains("Text(\"Send app via Bluetooth only (as .zip)\")"))
        assertTrue(s.contains("open Files › Download, rename \$zn to .apk (remove .zip), then tap it to install.")) }
    @Test fun failureMessageAndLogging() { assertTrue(s.contains("\"Receiver rejected the file type; try the .zip send.\""))
        assertTrue(s.contains("ACTION_ACL_DISCONNECTED") && s.contains("OBEX send likely failed: \${Friendly.mask(d.address)}")) }
    @Test fun plainApkKept() { assertTrue(s.contains("Text(\"2. Send app over Bluetooth (~57 MB)\")") && s.contains("Text(\"Share app (any app)\")")) }
}
