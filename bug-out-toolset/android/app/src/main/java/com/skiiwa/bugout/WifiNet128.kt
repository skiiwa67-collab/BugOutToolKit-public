package com.skiiwa.bugout

import com.google.crypto.tink.subtle.X25519
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * vc128 Wi-Fi transfer network layer (TCP over the same Wi-Fi; discovery in XferNsd128). Pure JVM so it is unit-tested on loopback.
 * Wire v2: MAGIC, version, X25519 pubkeys (host first), J-PAKE rounds 1-3 on the 6-digit code, SAS confirm byte each way,
 * then the WifiXfer127 stream format (sealed 1 MB chunks, sha256 per file). Wrong code = confirm mismatch, nothing sent.
 * Host security: one receiver at a time, at most MAX_TRIES wrong codes then the host stops (no brute force of the 6 digits),
 * handshake read timeout, excluded paths (Takeout, keys, vault, config, local.properties, logs) are never listed or sent.
 */
object WifiNet128 {
    const val MAGIC = 0x42544B58; const val VERSION = 2; const val MAX_TRIES = 3; const val HANDSHAKE_MS = 15_000
    /** vc129 W-1 (Saxon): the hosting socket stops listening after this long with no receiver, and is always closed when host() returns. */
    const val HOST_IDLE_MS = 120_000
    /** vc129 W-1: close the hosting socket (screen exit / cancel / after transfer / timeout). Idempotent. */
    fun closeHost(ss: ServerSocket?) { runCatching { ss?.close() } }

    class WrongCode : Exception("That code didn't match. Check the sending phone.")
    class SasMismatch : Exception("The 4 digits didn't match on both phones. Nothing was received.")
    data class Item(val rel: String, val file: File)

    /** Manifest from explicit (relative path, file) pairs; directories expand; exclusions always applied. */
    fun manifest(items: List<Item>): List<Pair<WifiXfer127.Entry, File>> = items.flatMap { it ->
        if (it.file.isDirectory) it.file.walkTopDown().filter { f -> f.isFile }.map { f -> Item(it.rel + "/" + f.relativeTo(it.file).invariantSeparatorsPath, f) }.toList()
        else if (it.file.isFile) listOf(it) else emptyList() }
        .filterNot { WifiXfer127.excluded(it.rel) || WifiXfer127.excluded(it.file.invariantSeparatorsPath) }
        .map { WifiXfer127.Entry(it.rel, it.file.length(), WifiXfer127.sha256(it.file)) to it.file }

    /** vc139 Sentinel H1: J-PAKE (BouncyCastle, NIST 2048-bit group) bound to the 6-digit code replaces the HKDF(code)+HMAC confirm.
     *  Nothing either side sends can be tested offline against a guessed code; each connection is one online guess (host keeps MAX_TRIES).
     *  The session key mixes the X25519 secret with the J-PAKE key, and a 4-digit SAS from it is shown on BOTH screens;
     *  no file bytes move until both users confirm the SAS matches. */
    const val SAS_TIMEOUT_MS = 120_000
    private const val MAXBIG = 520   // bytes; 2048-bit group elements + sign byte, anything larger is refused
    private fun wBig(o: DataOutputStream, b: java.math.BigInteger) { val a = b.toByteArray(); o.writeShort(a.size); o.write(a) }
    private fun rBig(i: DataInputStream): java.math.BigInteger { val n = i.readUnsignedShort(); if (n == 0 || n > MAXBIG) throw WrongCode()
        val a = ByteArray(n); i.readFully(a); return java.math.BigInteger(a) }
    private fun wArr(o: DataOutputStream, a: Array<java.math.BigInteger>) { o.writeByte(a.size); a.forEach { wBig(o, it) } }
    private fun rArr(i: DataInputStream): Array<java.math.BigInteger> { val n = i.readUnsignedByte(); if (n !in 1..4) throw WrongCode(); return Array(n) { rBig(i) } }
    fun sas(k: ByteArray): String { val h = com.google.crypto.tink.subtle.Hkdf.computeHkdf("HMACSHA256", k, ByteArray(0), "btk-sas-v2".toByteArray(), 4)
        return "%04d".format(((h[0].toInt() and 0xff shl 24) or (h[1].toInt() and 0xff shl 16) or (h[2].toInt() and 0xff shl 8) or (h[3].toInt() and 0xff)).toLong().and(0xffffffffL) % 10_000) }

    /** Both sides: X25519 + J-PAKE + key confirm. Returns the session key or throws WrongCode. */
    fun handshake(inp: DataInputStream, out: DataOutputStream, code: String, host: Boolean): ByteArray {
        val priv = X25519.generatePrivateKey(); val pub = X25519.publicFromPrivate(priv)
        val theirs = ByteArray(32)
        if (host) { out.writeInt(MAGIC); out.writeInt(VERSION); out.write(pub); out.flush()
            require(inp.readInt() == MAGIC && inp.readInt() == VERSION) { "not a BugOutToolKit transfer" }; inp.readFully(theirs) }
        else { require(inp.readInt() == MAGIC && inp.readInt() == VERSION) { "not a BugOutToolKit transfer" }; inp.readFully(theirs)
            out.writeInt(MAGIC); out.writeInt(VERSION); out.write(pub); out.flush() }
        val me = if (host) "btk-host" else "btk-join"; val them = if (host) "btk-join" else "btk-host"
        val p = org.bouncycastle.crypto.agreement.jpake.JPAKEParticipant(me, code.toCharArray(), org.bouncycastle.crypto.agreement.jpake.JPAKEPrimeOrderGroups.NIST_2048)
        try {
            val r1 = p.createRound1PayloadToSend(); wBig(out, r1.gx1); wBig(out, r1.gx2); wArr(out, r1.knowledgeProofForX1); wArr(out, r1.knowledgeProofForX2); out.flush()
            p.validateRound1PayloadReceived(org.bouncycastle.crypto.agreement.jpake.JPAKERound1Payload(them, rBig(inp), rBig(inp), rArr(inp), rArr(inp)))
            val r2 = p.createRound2PayloadToSend(); wBig(out, r2.a); wArr(out, r2.knowledgeProofForX2s); out.flush()
            p.validateRound2PayloadReceived(org.bouncycastle.crypto.agreement.jpake.JPAKERound2Payload(them, rBig(inp), rArr(inp)))
            val km = p.calculateKeyingMaterial()
            // Receiver confirms first; J-PAKE confirm tags reveal nothing testable offline. Host hangs up on a mismatch.
            if (host) { val mine = p.createRound3PayloadToSend(km)   // BC needs it created first; it is only SENT after the receiver's tag validates
                p.validateRound3PayloadReceived(org.bouncycastle.crypto.agreement.jpake.JPAKERound3Payload(them, rBig(inp)), km); wBig(out, mine.macTag); out.flush() }
            else { wBig(out, p.createRound3PayloadToSend(km).macTag); out.flush()
                val tag = try { rBig(inp) } catch (e: java.io.IOException) { throw WrongCode() }
                p.validateRound3PayloadReceived(org.bouncycastle.crypto.agreement.jpake.JPAKERound3Payload(them, tag), km) }
            val (a, b) = if (host) pub to theirs else theirs to pub
            return WifiXfer127.sessionKey(priv, theirs, MessageDigest.getInstance("SHA-256").digest(km.toByteArray()), a, b)
        } catch (e: org.bouncycastle.crypto.CryptoException) { throw WrongCode() }
    }

    /** SAS gate, after the handshake: each side's user confirms the 4 digits; each side sends 1 (match) or 0. Both must be 1. */
    fun sasGate(inp: DataInputStream, out: DataOutputStream, k: ByteArray, confirm: (String) -> Boolean): Boolean {
        val mine = runCatching { confirm(sas(k)) }.getOrDefault(false); out.write(if (mine) 1 else 0); out.flush()
        val theirs = runCatching { inp.read() }.getOrDefault(-1) == 1
        return mine && theirs }

    /** Same stream format as WifiXfer127.send, from explicit files. */
    fun send(out: DataOutputStream, k: ByteArray, m: List<Pair<WifiXfer127.Entry, File>>, progress: (Long) -> Unit = {}) {
        out.writeInt(m.size); var done = 0L
        for ((e, f) in m) { out.writeUTF(e.path); out.writeLong(e.size); out.writeUTF(e.sha256)
            val n = ((e.size + WifiXfer127.CHUNK - 1) / WifiXfer127.CHUNK).toInt(); out.writeInt(n)
            f.inputStream().use { i -> for (c in 0 until n) { val b = i.readNBytes(WifiXfer127.CHUNK); val s = WifiXfer127.seal(k, e.path, c, b); out.writeInt(s.size); out.write(s); done += b.size; progress(done) } } }
        out.flush()
    }

    /** Sender side. Listens on [server] until one receiver completes or MAX_TRIES wrong codes. */
    fun host(server: ServerSocket, code: String, m: List<Pair<WifiXfer127.Entry, File>>, progress: (Long) -> Unit = {}, onWrong: (Int) -> Unit = {}, idleMs: Int = HOST_IDLE_MS, confirm: (String) -> Boolean): Boolean {
        var wrong = 0; runCatching { server.soTimeout = idleMs }   // vc129 W-1: accept() times out; use{} closes on every exit path
        try { server.use { ss -> while (wrong < MAX_TRIES) { val s = runCatching { ss.accept() }.getOrNull() ?: return false
            s.use { sock -> sock.soTimeout = HANDSHAKE_MS; sock.tcpNoDelay = true
                val inp = DataInputStream(BufferedInputStream(sock.getInputStream())); val out = DataOutputStream(BufferedOutputStream(sock.getOutputStream(), 1 shl 16))
                val k = try { handshake(inp, out, code, host = true) } catch (e: WrongCode) { wrong++; onWrong(wrong); null } catch (e: Exception) { null }
                if (k != null) { sock.soTimeout = SAS_TIMEOUT_MS; if (!sasGate(inp, out, k, confirm)) return false
                    sock.soTimeout = 60_000; send(out, k, m, progress); runCatching { inp.read() }; return true } } } }
        } finally { closeHost(server) }
        return false
    }

    /** Receiver side. Throws WrongCode on a bad code. */
    fun join(addr: InetSocketAddress, code: String, dest: File, confirm: (String) -> Boolean): WifiXfer127.Result = Socket().use { s ->
        s.connect(addr, HANDSHAKE_MS); s.soTimeout = 60_000; s.tcpNoDelay = true
        val inp = DataInputStream(BufferedInputStream(s.getInputStream(), 1 shl 16)); val out = DataOutputStream(BufferedOutputStream(s.getOutputStream()))
        val k = handshake(inp, out, code, host = false)
        s.soTimeout = SAS_TIMEOUT_MS; if (!sasGate(inp, out, k, confirm)) throw SasMismatch()
        s.soTimeout = 60_000
        WifiXfer127.receive(inp, k, dest, Xfer128.ALLOWED, Xfer128.MAX_BYTES).also { out.write(1); out.flush() } }

    fun mb(b: Long) = "%,d".format(b / 1_000_000)
    fun progressLine(done: Long, total: Long, bps: Double): String { val left = if (bps > 0) ((total - done) / bps).toLong() else -1
        return "${mb(done)} / ${mb(total)} MB · ${"%.1f".format(bps / 1e6)} MB/s" + if (left >= 0) " · about ${left / 60}:${"%02d".format(left % 60)} left" else "" }
}
