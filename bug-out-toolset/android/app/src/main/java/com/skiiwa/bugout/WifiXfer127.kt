package com.skiiwa.bugout

import com.google.crypto.tink.subtle.ChaCha20Poly1305
import com.google.crypto.tink.subtle.Hkdf
import com.google.crypto.tink.subtle.Random
import com.google.crypto.tink.subtle.X25519
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.MessageDigest

/**
 * vc127 Wi-Fi transfer over home Wi-Fi (LAN only, no relay/server). Sends APK, map tiles and app data.
 * Every file is listed in a manifest with sha256; chunks (1 MB) are sealed with ChaCha20-Poly1305 under a
 * session key from X25519 + HKDF bound to the 6-digit match code. Receiver verifies every hash before keeping a file.
 * NEVER sent: Takeout, keys, vault, config/local.properties, logs.
 */
object WifiXfer127 {
    const val CHUNK = 1 shl 20
    const val SERVICE = "_btkxfer._tcp."
    private val INFO = "BugOutToolKit-wifixfer-v2".toByteArray()
    private val EXCLUDE = listOf(Regex("(?i)takeout"), Regex("(?i)(^|/)(keys?|vault)(/|$|\\.)"), Regex("(?i)e2e_.*wrapped"),
        Regex("(?i)\\.(jks|keystore|pem|key)$"), Regex("(?i)local\\.properties$"), Regex("(?i)(^|/)config(/|$)"),
        Regex("(?i)(^|/)logs?(/|$)"), Regex("(?i)\\.log$"))

    fun excluded(rel: String) = EXCLUDE.any { it.containsMatchIn(rel) }
    data class Entry(val path: String, val size: Long, val sha256: String)

    fun sha256(f: File): String { val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i -> val b = ByteArray(65536); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) } }

    fun manifest(root: File, picks: List<File>): List<Entry> = picks.flatMap { p -> if (p.isDirectory) p.walkTopDown().filter { it.isFile }.toList() else listOf(p) }
        .map { it to it.relativeTo(root).invariantSeparatorsPath }.filterNot { excluded(it.second) }
        .map { (f, r) -> Entry(r, f.length(), sha256(f)) }

    fun newCode(): String = "%06d".format((Random.randInt() and 0x7fffffff) % 1_000_000)

    fun sessionKey(myPriv: ByteArray, theirPub: ByteArray, pake: ByteArray, aPub: ByteArray, bPub: ByteArray): ByteArray {
        val (lo, hi) = if (java.util.Arrays.compareUnsigned(aPub, bPub) <= 0) aPub to bPub else bPub to aPub
        return Hkdf.computeHkdf("HMACSHA256", X25519.computeSharedSecret(myPriv, theirPub), pake + lo + hi, INFO, 32)
    }
    fun aad(path: String, idx: Int) = "$path#$idx".toByteArray()
    fun seal(k: ByteArray, path: String, idx: Int, b: ByteArray): ByteArray = ChaCha20Poly1305(k).encrypt(b, aad(path, idx))
    fun open(k: ByteArray, path: String, idx: Int, b: ByteArray): ByteArray = ChaCha20Poly1305(k).decrypt(b, aad(path, idx))

    /** Stream protocol (after key exchange): count, then per file: path, size, sha, nChunks, [len, sealed]... */
    fun send(out: DataOutputStream, k: ByteArray, root: File, m: List<Entry>, progress: (Long) -> Unit = {}) {
        out.writeInt(m.size); var done = 0L
        for (e in m) { out.writeUTF(e.path); out.writeLong(e.size); out.writeUTF(e.sha256)
            val n = ((e.size + CHUNK - 1) / CHUNK).toInt(); out.writeInt(n)
            File(root, e.path).inputStream().use { i -> for (c in 0 until n) { val b = i.readNBytes(CHUNK); val s = seal(k, e.path, c, b); out.writeInt(s.size); out.write(s); done += b.size; progress(done) } } }
        out.flush()
    }

    class Result(val ok: List<String>, val rejected: List<String>)
    /** vc139 (Skippy P1-4/P2-1, Sentinel M2/M3): every number from the peer is bounded before it is used. */
    const val MAX_FILES = 16
    /** Tink ChaCha20Poly1305 output = 12-byte nonce + ciphertext + 16-byte tag. */
    const val TAG = 28
    class Bad(why: String) : java.io.IOException(why)
    /** Path is checked BEFORE anything touches the disk: canonical path inside dest, not excluded, and (if given) on the allow-list. */
    fun pathOk(dest: File, path: String, allowed: Set<String>?): Boolean {
        if (path.isEmpty() || path.contains("..") || path.startsWith("/") || path.contains('\\') || excluded(path)) return false
        if (allowed != null && path !in allowed) return false
        val root = dest.canonicalPath; return File(dest, path).canonicalPath.startsWith(root + File.separator) }
    fun chunksFor(size: Long) = (size + CHUNK - 1) / CHUNK
    /** Writes to a .part file and only keeps it when sha256 matches; excluded / off-list paths are drained without touching the disk.
     *  Throws [Bad] (whole transfer aborted) on a file count, size, chunk count or chunk length that is out of range or exceeds free space. */
    fun receive(inp: DataInputStream, k: ByteArray, dest: File, allowed: Set<String>? = null, maxBytes: Long = Long.MAX_VALUE, free: () -> Long = { dest.usableSpace }): Result {
        val ok = mutableListOf<String>(); val bad = mutableListOf<String>()
        val count = inp.readInt(); if (count < 0 || count > MAX_FILES) throw Bad("file count")
        var total = 0L
        repeat(count) { val path = inp.readUTF(); val size = inp.readLong(); val sha = inp.readUTF(); val n = inp.readInt()
            if (size < 0 || size > maxBytes || n.toLong() != chunksFor(size)) throw Bad("size")
            val keep = pathOk(dest, path, allowed)
            if (keep) { total += size; if (total > free() - (64L shl 20)) throw Bad("disk") }
            val part = if (keep) File(dest, "$path.part").also { it.parentFile?.mkdirs() } else null
            var good = keep; var wrote = 0L
            val o = part?.outputStream()
            try { repeat(n) { c -> val len = inp.readInt(); if (len <= 0 || len > CHUNK + TAG) throw Bad("chunk length")
                    val s = ByteArray(len); inp.readFully(s)
                    if (good) runCatching { open(k, path, c, s) }.onSuccess { o!!.write(it); wrote += it.size }.onFailure { good = false } } }
            catch (e: Exception) { o?.close(); part?.delete(); throw e }
            o?.close()
            if (good && wrote == size && sha256(part!!) == sha) { val f = File(dest, path); f.delete(); part.renameTo(f); ok += path } else { part?.delete(); bad += path } }
        return Result(ok, bad)
    }
}
