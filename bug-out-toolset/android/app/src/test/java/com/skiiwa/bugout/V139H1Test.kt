package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** vc139 Sentinel H1: J-PAKE handshake + SAS on both screens before any bytes go to disk. */
class V139H1Test {
    private fun tmp() = kotlin.io.path.createTempDirectory("h1").toFile()
    private fun m(): List<Pair<WifiXfer127.Entry, File>> { val r = tmp(); File(r, "a.apk").writeBytes(ByteArray(50_000) { it.toByte() })
        return WifiNet128.manifest(listOf(WifiNet128.Item("app/BugOutToolKit.apk", File(r, "a.apk")))) }

    @Test fun rightCodeBothScreensShowSameSasThenTransfer() {
        val ss = ServerSocket(0); var hs = ""; var ok = false; val dest = tmp()
        val t = thread { ok = WifiNet128.host(ss, "123456", m(), confirm = { hs = it; true }) }
        var js = ""; val r = WifiNet128.join(InetSocketAddress("127.0.0.1", ss.localPort), "123456", dest) { js = it; true }; t.join(10_000)
        assertTrue(ok); assertEquals(4, hs.length); assertEquals(hs, js); assertEquals(listOf("app/BugOutToolKit.apk"), r.ok) }

    @Test fun receiverSaysNoMatchNothingWritten() {
        val ss = ServerSocket(0); var ok = true; val dest = tmp()
        val t = thread { ok = WifiNet128.host(ss, "123456", m(), confirm = { true }) }
        assertThrows(WifiNet128.SasMismatch::class.java) { WifiNet128.join(InetSocketAddress("127.0.0.1", ss.localPort), "123456", dest) { false } }
        t.join(10_000); assertFalse(ok); assertTrue(dest.walkTopDown().none { it.isFile }) }

    @Test fun senderSaysNoMatchReceiverGetsNothing() {
        val ss = ServerSocket(0); var ok = true; val dest = tmp()
        val t = thread { ok = WifiNet128.host(ss, "123456", m(), confirm = { false }) }
        assertThrows(WifiNet128.SasMismatch::class.java) { WifiNet128.join(InetSocketAddress("127.0.0.1", ss.localPort), "123456", dest) { true } }
        t.join(10_000); assertFalse(ok); assertTrue(dest.walkTopDown().none { it.isFile }) }

    /** A fake sender with a guessed code (the H1 attack) records the receiver's transcript. Under v1 the receiver's first
     *  confirm was HMAC(HKDF(x25519, code)) and could be checked offline for all 10^6 codes. Under v2 the receiver's confirm
     *  is a J-PAKE tag: both sides fail, and recomputing the v1 oracle for the TRUE code finds nothing on the wire. */
    @Test fun recordedTranscriptCannotConfirmAGuessedCode() {
        val ss = ServerSocket(0); val rec = ByteArrayOutputStream(); var hostErr: Throwable? = null
        val priv = com.google.crypto.tink.subtle.X25519.generatePrivateKey(); val pub = com.google.crypto.tink.subtle.X25519.publicFromPrivate(priv)
        val t = thread { ss.accept().use { s -> val i = DataInputStream(s.getInputStream()); val o = DataOutputStream(s.getOutputStream())
            hostErr = runCatching { WifiNet128.handshake(TeeIn(i, rec), o, "000000", host = true) }.exceptionOrNull() } }
        assertThrows(WifiNet128.WrongCode::class.java) { WifiNet128.join(InetSocketAddress("127.0.0.1", ss.localPort), "123456", tmp()) { true } }
        t.join(10_000); assertTrue(hostErr is WifiNet128.WrongCode)
        val wire = rec.toByteArray(); assertTrue("receiver sent J-PAKE proofs, not a 32-byte MAC", wire.size > 8 + 32 + 1000)
        assertEquals(2, java.nio.ByteBuffer.wrap(wire, 4, 4).int)
        // v1 oracle for the true code with the receiver's pub from the transcript: never present (attacker's own priv is unrelated to v2 keys)
        val theirPub = wire.copyOfRange(8, 40)
        val v1k = com.google.crypto.tink.subtle.Hkdf.computeHkdf("HMACSHA256", com.google.crypto.tink.subtle.X25519.computeSharedSecret(priv, theirPub),
            "123456".toByteArray() + pub + theirPub, "BugOutToolKit-wifixfer-v1".toByteArray(), 32)
        val mac = javax.crypto.Mac.getInstance("HmacSHA256").run { init(javax.crypto.spec.SecretKeySpec(v1k, "HmacSHA256")); doFinal("btk-confirm-join".toByteArray()) }
        assertFalse((0..wire.size - 32).any { o -> wire.copyOfRange(o, o + 32).contentEquals(mac) }) }

    private class TeeIn(i: InputStream, val rec: OutputStream) : DataInputStream(object : FilterInputStream(i) {
        override fun read(): Int = super.read().also { if (it >= 0) rec.write(it) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) rec.write(b, off, it) } })
}
