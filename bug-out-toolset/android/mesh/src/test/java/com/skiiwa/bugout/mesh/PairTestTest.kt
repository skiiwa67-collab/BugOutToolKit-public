package com.skiiwa.bugout.mesh

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** 0.6.36 Bluetooth pair & test: state machine with fakes (no radios). */
class PairTestTest {
    private var now = 1_000_000L
    private val m = PairTestModel { now }
    @After fun tearDown() = PairLog.clear()
    private fun logs() = PairLog.all().map { it.second }

    @Test fun discoverable_grantedAndDeclined() {
        m.discoverable(300); assertEquals(now + 300_000, m.discoverableUntilMs); m.discoverable(0); assertNull(m.discoverableUntilMs)
        assertEquals(listOf("Discoverable for 300 s", "Discoverable request declined"), logs()) }
    @Test fun scan_listsNamesAndBond_ignoresQuickShare() {
        m.scanStarted(true); assertTrue(m.scanning)
        assertTrue(m.found("AA", "razr 2024", bonded = false, leOnly = false))
        assertTrue(m.found("BB", "Car", bonded = true, leOnly = false))
        assertFalse(m.found("CC", null, false, true, listOf("0000fe2c-0000-1000-8000-00805f9b34fb")))
        assertFalse("unnamed LE noise", m.found("DD", null, false, true))
        m.scanFinished(); assertFalse(m.scanning)
        assertEquals(listOf("AA", "BB"), m.devices.keys.toList()); assertEquals(BondUi.PAIRED, m.devices["BB"]!!.bond); assertEquals(BondUi.NONE, m.devices["AA"]!!.bond)
        assertTrue(logs().contains("Ignored Quick Share advert CC")); assertTrue(logs().last().startsWith("Scan finished: 2")) }
    @Test fun bond_pairingThenPaired() {
        m.found("AA", "razr", false, false); m.bondRequested("AA", true); assertEquals(BondUi.PAIRING, m.devices["AA"]!!.bond)
        m.bondChanged("AA", "razr", 11, 10); assertEquals(BondUi.PAIRING, m.devices["AA"]!!.bond)
        m.bondChanged("AA", "razr", 12, 11); assertEquals(BondUi.PAIRED, m.devices["AA"]!!.bond); assertEquals("razr: Paired", logs().last()) }
    @Test fun bond_cancelledIsFailed_andStartFailure() {
        m.found("AA", "razr", false, false); m.bondChanged("AA", "razr", 10, 11); assertEquals(BondUi.FAILED, m.devices["AA"]!!.bond)
        m.found("BB", "x", false, false); m.bondRequested("BB", false); assertEquals(BondUi.FAILED, m.devices["BB"]!!.bond)
        assertEquals(BondUi.NONE, PairRules.bondUi(10, null)) }
    @Test fun testFile_isSmallAndNamed() {
        val n = PairRules.testFileName(1_792_000_000_000L); assertTrue(n, Regex("bugout-test-\\d{8}-\\d{6}\\.txt").matches(n))
        assertTrue(PairRules.testFileBody("Moto G", now).toByteArray().size < PairRules.MAX_TEST_BYTES) }
    @Test fun share_handedOff_textSaysAcceptOnRazr() {
        m.found("AA", "razr", true, false); m.handedToShare("AA", "t.txt", 120, true, "com.android.bluetooth")
        assertEquals(SendUi.HANDED_TO_SHARE, m.send); assertEquals("Sent to razr, accept it on the razr", m.sendText)
        m.handedToShare("AA", "t.txt", 120, false, "none"); assertEquals(SendUi.FAILED, m.send) }
    @Test fun apk_mimeFallbackAndEstimate() {
        assertEquals(PairRules.APK_MIME, PairRules.apkMime(true)); assertEquals(PairRules.OCTET_MIME, PairRules.apkMime(false))
        assertEquals("BugOutToolKit-0.6.36.apk", PairRules.apkFileName("0.6.36"))
        assertEquals("about 3–10 minutes", PairRules.oppEstimate(57_100_000))
        m.found("AA", "razr", true, false)
        m.apkHandedToShare("AA", "BugOutToolKit-0.6.36.apk", 57_100_000, PairRules.OCTET_MIME, true, "com.android.bluetooth")
        assertTrue(m.sendText!!, m.sendText!!.contains("about 3–10 minutes") && m.sendText!!.contains("rename it to BugOutToolKit-0.6.36.apk"))
        m.apkHandedToShare("AA", "BugOutToolKit-0.6.36.apk", 57_100_000, PairRules.APK_MIME, true, "x"); assertFalse(m.sendText!!.contains("rename")) }
    @Test fun rfcomm_roundTripAck_delivered() {
        val body = "hello".toByteArray(); val wire = RfcommTest.encode("bugout-test-1.txt", body)
        val (n, b) = RfcommTest.decode(wire.inputStream())!!; assertEquals("bugout-test-1.txt", n); assertArrayEquals(body, b)
        val ack = RfcommTest.checkAck(RfcommTest.ackLine(n, b), "bugout-test-1.txt", body); assertTrue(ack.ok)
        m.found("AA", "razr", true, false); m.appSendStarted("AA", n); assertEquals(SendUi.SENDING_APP, m.send)
        m.appSendResult("AA", ack, null); assertEquals(SendUi.DELIVERED, m.send); assertEquals("Delivered ✓ to razr", m.sendText) }
    @Test fun rfcomm_rejectsBadInput_andNoAppFallsBack() {
        assertNull(RfcommTest.decode("NOPE\nx\n1\na".toByteArray().inputStream()))
        assertNull("oversize", RfcommTest.decode("BOTF1\nx\n5000\n".toByteArray().inputStream()))
        assertNull("path in name", RfcommTest.decode("BOTF1\n../x\n1\na".toByteArray().inputStream()))
        assertNull("truncated", RfcommTest.decode("BOTF1\nx\n4\nab".toByteArray().inputStream()))
        assertFalse(RfcommTest.checkAck("ACK x 1 00", "x", "a".toByteArray()).ok); assertEquals("no ack", RfcommTest.checkAck(null, "x", byteArrayOf()).reason)
        m.found("AA", "razr", true, false); m.appSendResult("AA", null, "connect failed")
        assertEquals(SendUi.FAILED, m.send); assertTrue(m.sendText!!.contains("use Bluetooth share")) }
    @Test fun bonded_listedOnTopWithoutScan_andResumeResync() {
        m.found("ZZ", "speaker", false, false); m.found("AA", "razr", false, false); m.bondRequested("AA", true)
        // pairing dialog paused us; on resume we re-read the bonded set instead of relying on a missed broadcast
        m.syncBonded(listOf(Triple("AA", "razr", false), Triple("KK", "Kinivo", false)))
        assertEquals(listOf("AA", "KK", "ZZ"), m.devices.keys.toList()); assertEquals(BondUi.PAIRED, m.devices["AA"]!!.bond); assertEquals(BondUi.NONE, m.devices["ZZ"]!!.bond)
        assertTrue(logs().contains("Paired device listed: razr"))
        m.syncBonded(listOf(Triple("KK", "Kinivo", false))); assertEquals(BondUi.NONE, m.devices["AA"]!!.bond) }
    @Test fun log_isCapped() { PairLog.cap = 3; try { repeat(5) { PairLog.add(it.toLong(), "m$it") }; assertEquals(listOf("m2", "m3", "m4"), logs()) } finally { PairLog.cap = 200 } }
}
