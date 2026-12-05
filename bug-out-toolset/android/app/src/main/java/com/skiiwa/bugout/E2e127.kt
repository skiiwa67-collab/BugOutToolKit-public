package com.skiiwa.bugout

import com.google.crypto.tink.subtle.ChaCha20Poly1305
import com.google.crypto.tink.subtle.Hkdf
import com.google.crypto.tink.subtle.Random
import com.google.crypto.tink.subtle.X25519
import java.nio.ByteBuffer

/**
 * vc127 E2E core. Standard crypto only (Tink): X25519 ECDH -> HKDF-SHA256 -> ChaCha20-Poly1305.
 * The X25519 agreement key is a SEPARATE key from the mesh Ed25519 signing key (never converted/reused).
 * Keys at rest go through [KeyWrap] (Android Keystore AES-GCM on device, see E2eKeyStore127).
 * Replay: every envelope carries a random 16-byte id + timestamp; [Replay127] rejects repeats and stale ones.
 * Nothing here logs payloads, keys or coordinates. No network.
 */
object E2e127 {
    const val VERSION: Byte = 1
    const val MAX_AGE_MS = 72L * 3600_000   // matches relay 72h delete
    const val SKEW_MS = 5L * 60_000
    private val INFO = "BugOutToolKit-e2e-v1".toByteArray()

    class KeyPair(val priv: ByteArray, val pub: ByteArray)
    fun newAgreementKey(): KeyPair { val p = X25519.generatePrivateKey(); return KeyPair(p, X25519.publicFromPrivate(p)) }

    private fun key(myPriv: ByteArray, theirPub: ByteArray, ephPub: ByteArray, rcptPub: ByteArray): ByteArray {
        val shared = X25519.computeSharedSecret(myPriv, theirPub)
        return Hkdf.computeHkdf("HMACSHA256", shared, ephPub + rcptPub, INFO, 32)
    }

    /** Envelope: ver(1) | eph pub(32) | id(16) | ts(8) | aead(ct). Header is AAD. Ephemeral sender key per message. */
    fun seal(recipientPub: ByteArray, plain: ByteArray, now: Long): ByteArray {
        val eph = newAgreementKey(); val id = Random.randBytes(16)
        val hdr = ByteBuffer.allocate(1 + 32 + 16 + 8).put(VERSION).put(eph.pub).put(id).putLong(now).array()
        val k = key(eph.priv, recipientPub, eph.pub, recipientPub)
        return hdr + ChaCha20Poly1305(k).encrypt(plain, hdr)
    }

    class Opened(val id: String, val ts: Long, val plain: ByteArray)
    /** Throws on tamper / wrong key / replay / expiry. */
    fun open(me: KeyPair, env: ByteArray, now: Long, replay: Replay127): Opened {
        require(env.size > 57 + 28 && env[0] == VERSION) { "bad envelope" }
        val hdr = env.copyOfRange(0, 57); val b = ByteBuffer.wrap(hdr); b.get()
        val eph = ByteArray(32).also { b.get(it) }; val idB = ByteArray(16).also { b.get(it) }; val ts = b.long
        require(ts <= now + SKEW_MS && now - ts <= MAX_AGE_MS) { "expired" }
        val plain = ChaCha20Poly1305(key(me.priv, eph, eph, me.pub)).decrypt(env.copyOfRange(57, env.size), hdr)
        val id = idB.joinToString("") { "%02x".format(it) }
        require(replay.accept(id, ts, now)) { "replay" }
        return Opened(id, ts, plain)
    }
}

/** Seen-ids with expiry. Bounded; ids older than MAX_AGE are rejected by timestamp anyway. */
class Replay127(private val cap: Int = 4096) {
    private val seen = LinkedHashMap<String, Long>()
    @Synchronized fun accept(id: String, ts: Long, now: Long): Boolean {
        seen.entries.removeAll { now - it.value > E2e127.MAX_AGE_MS + E2e127.SKEW_MS }
        if (seen.containsKey(id)) return false
        seen[id] = ts; while (seen.size > cap) seen.remove(seen.keys.first())
        return true
    }
    @Synchronized fun clear() = seen.clear()
}

/** Key wrapping seam: Keystore on device, fake in JVM tests. */
interface KeyWrap { fun wrap(b: ByteArray): ByteArray; fun unwrap(b: ByteArray): ByteArray }

/** Stores the X25519 private key wrapped; separate file/alias from the Ed25519 mesh identity. */
class E2eKeys127(private val wrap: KeyWrap, private val read: () -> ByteArray?, private val write: (ByteArray?) -> Unit) {
    fun get(): E2e127.KeyPair {
        read()?.let { val p = wrap.unwrap(it); return E2e127.KeyPair(p, X25519.publicFromPrivate(p)) }
        val k = E2e127.newAgreementKey(); write(wrap.wrap(k.priv)); return k
    }
    /** Unpair / reset: wipes the stored key (Legal: Unpair wipes keys). */
    fun wipe() = write(null)
}
