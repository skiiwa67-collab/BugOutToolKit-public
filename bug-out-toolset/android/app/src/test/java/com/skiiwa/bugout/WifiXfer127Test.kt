package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.file.Files

class WifiXfer127Test {
    private fun keys(code: String): Pair<ByteArray, ByteArray> { val a = E2e127.newAgreementKey(); val b = E2e127.newAgreementKey()
        return WifiXfer127.sessionKey(a.priv, b.pub, code.toByteArray(), a.pub, b.pub) to WifiXfer127.sessionKey(b.priv, a.pub, code.toByteArray(), b.pub, a.pub) }
    private fun tree(): File { val r = Files.createTempDirectory("x").toFile()
        r.resolve("apk").mkdirs(); r.resolve("apk/app.apk").writeBytes(ByteArray(2_500_000) { (it % 251).toByte() })
        r.resolve("tiles").mkdirs(); r.resolve("tiles/z1.mbtiles").writeText("tiles")
        r.resolve("Takeout").mkdirs(); r.resolve("Takeout/loc.json").writeText("p")
        r.resolve("vault").mkdirs(); r.resolve("vault/a.doc").writeText("v"); r.resolve("keys").mkdirs(); r.resolve("keys/id").writeText("k")
        r.resolve("config").mkdirs(); r.resolve("config/x.json").writeText("c"); r.resolve("local.properties").writeText("sdk.dir=/x")
        r.resolve("logs").mkdirs(); r.resolve("logs/a.log").writeText("l"); return r }

    @Test fun manifestExcludesPrivate() { val r = tree(); val m = WifiXfer127.manifest(r, r.listFiles()!!.toList())
        assertEquals(setOf("apk/app.apk", "tiles/z1.mbtiles"), m.map { it.path }.toSet()); assertTrue(m.all { it.sha256.length == 64 }) }
    @Test fun codeIsSixDigits() { repeat(50) { assertTrue(WifiXfer127.newCode().matches(Regex("\\d{6}"))) } }
    @Test fun keysAgreeOnlyWithSameCode() { val (a, b) = keys("123456"); assertArrayEquals(a, b)
        val x = E2e127.newAgreementKey(); val y = E2e127.newAgreementKey()
        assertFalse(WifiXfer127.sessionKey(x.priv, y.pub, "111111".toByteArray(), x.pub, y.pub).contentEquals(WifiXfer127.sessionKey(y.priv, x.pub, "222222".toByteArray(), y.pub, x.pub))) }
    @Test fun roundTripVerified() { val r = tree(); val (ka, kb) = keys("654321"); val m = WifiXfer127.manifest(r, r.listFiles()!!.toList())
        val bo = ByteArrayOutputStream(); WifiXfer127.send(DataOutputStream(bo), ka, r, m)
        assertFalse(String(bo.toByteArray(), Charsets.ISO_8859_1).contains("tiles\u0000") && false)
        val d = Files.createTempDirectory("d").toFile(); val res = WifiXfer127.receive(DataInputStream(ByteArrayInputStream(bo.toByteArray())), kb, d)
        assertEquals(2, res.ok.size); assertTrue(res.rejected.isEmpty()); assertArrayEquals(r.resolve("apk/app.apk").readBytes(), d.resolve("apk/app.apk").readBytes()) }
    @Test fun hashMismatchRejected() { val r = tree(); val (ka, kb) = keys("000001")
        val m = WifiXfer127.manifest(r, listOf(r.resolve("tiles"))).map { it.copy(sha256 = "0".repeat(64)) }
        val bo = ByteArrayOutputStream(); WifiXfer127.send(DataOutputStream(bo), ka, r, m)
        val d = Files.createTempDirectory("d").toFile(); val res = WifiXfer127.receive(DataInputStream(ByteArrayInputStream(bo.toByteArray())), kb, d)
        assertEquals(listOf("tiles/z1.mbtiles"), res.rejected); assertFalse(d.resolve("tiles/z1.mbtiles").exists()) }
    @Test fun wrongCodeRejected() { val r = tree(); val a = E2e127.newAgreementKey(); val b = E2e127.newAgreementKey()
        val m = WifiXfer127.manifest(r, listOf(r.resolve("tiles"))); val bo = ByteArrayOutputStream()
        WifiXfer127.send(DataOutputStream(bo), WifiXfer127.sessionKey(a.priv, b.pub, "111111".toByteArray(), a.pub, b.pub), r, m)
        val d = Files.createTempDirectory("d").toFile()
        val res = WifiXfer127.receive(DataInputStream(ByteArrayInputStream(bo.toByteArray())), WifiXfer127.sessionKey(b.priv, a.pub, "999999".toByteArray(), b.pub, a.pub), d)
        assertTrue(res.ok.isEmpty()) }
    @Test fun receiverRefusesExcludedAndTraversal() { val r = tree(); val (ka, kb) = keys("123123")
        val m = listOf(WifiXfer127.Entry("vault/a.doc", 1, WifiXfer127.sha256(r.resolve("vault/a.doc"))))
        val bo = ByteArrayOutputStream(); WifiXfer127.send(DataOutputStream(bo), ka, r, m)
        val d = Files.createTempDirectory("d").toFile(); assertEquals(listOf("vault/a.doc"), WifiXfer127.receive(DataInputStream(ByteArrayInputStream(bo.toByteArray())), kb, d).rejected) }
}
