package com.skiiwa.bugout

import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Documents vault crypto core (0.6.8, Helios soft-PASS spec). Pure JVM so it is unit-tested; Android Keystore + BiometricPrompt
 * live in VaultAndroid.kt. Layout:
 *   Keystore KEK (hardware, non-exportable, auth every use)  --wraps-->  VMK (vault master key, RAM only while unlocked)
 *   VMK --wraps--> per-file random DEK  --AES-GCM-->  file bytes.
 * Recovery (opt-in): BIP39 24-word phrase -> Argon2id -> wraps VMK inside a backup file the owner saves where THEY choose.
 * Optional: VMK sealed to the other parent's family public key (ECIES P-256). Never synced over the mesh, never to any tier.
 */
object VaultCore {
    private val rnd = SecureRandom()
    fun random(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }
    fun zero(b: ByteArray?) { b?.fill(0) }

    /** AES-256-GCM: returns iv(12) || ciphertext+tag. aad binds context (file id / purpose). */
    fun seal(key: ByteArray, plain: ByteArray, aad: ByteArray = ByteArray(0)): ByteArray {
        val iv = random(12)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)); updateAAD(aad) }
        return iv + c.doFinal(plain)
    }
    fun open(key: ByteArray, blob: ByteArray, aad: ByteArray = ByteArray(0)): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, blob, 0, 12)); updateAAD(aad) }
        return c.doFinal(blob, 12, blob.size - 12)
    }

    /** One stored document: DEK wrapped by VMK, content sealed by DEK. Name/mime are inside the sealed payload (no plaintext metadata). */
    data class Doc(val id: String, val wrappedDek: ByteArray, val blob: ByteArray, val addedMs: Long)
    data class Plain(val name: String, val mime: String, val bytes: ByteArray)
    fun addDoc(vmk: ByteArray, p: Plain, id: String = newId(), now: Long = System.currentTimeMillis()): Doc {
        val dek = random(32)
        try {
            val header = "${p.name.replace("\n", " ")}\n${p.mime}\n".toByteArray()
            return Doc(id, seal(vmk, dek, "dek:$id".toByteArray()), seal(dek, header + p.bytes, "doc:$id".toByteArray()), now)
        } finally { zero(dek) }
    }
    fun readDoc(vmk: ByteArray, d: Doc): Plain {
        val dek = open(vmk, d.wrappedDek, "dek:${d.id}".toByteArray())
        try {
            val all = open(dek, d.blob, "doc:${d.id}".toByteArray())
            val n1 = all.indexOf('\n'.code.toByte()); val n2 = all.indexOfFirst2(n1 + 1)
            return Plain(String(all, 0, n1), String(all, n1 + 1, n2 - n1 - 1), all.copyOfRange(n2 + 1, all.size)).also { zero(all) }
        } finally { zero(dek) }
    }
    private fun ByteArray.indexOfFirst2(from: Int): Int { for (i in from until size) if (this[i] == '\n'.code.toByte()) return i; return size }

    // ---- Recovery phrase (BIP39, 24 words = 256-bit entropy + 8-bit checksum) ----
    fun phrase(entropy: ByteArray, words: List<String>): List<String> {
        require(entropy.size == 32 && words.size == 2048)
        val cs = MessageDigest.getInstance("SHA-256").digest(entropy)[0]
        val bits = BooleanArray(264) { i -> val b = if (i < 256) entropy[i / 8] else cs; (b.toInt() shr (7 - i % 8)) and 1 == 1 }
        return (0 until 24).map { w -> var v = 0; for (k in 0 until 11) v = (v shl 1) or (if (bits[w * 11 + k]) 1 else 0); words[v] }
    }
    /** Returns entropy, or null if a word is unknown or the checksum is wrong. */
    fun entropy(phrase: List<String>, words: List<String>): ByteArray? {
        if (phrase.size != 24) return null
        val idx = phrase.map { words.indexOf(it.trim().lowercase()) }; if (idx.any { it < 0 }) return null
        val bits = BooleanArray(264) { i -> (idx[i / 11] shr (10 - i % 11)) and 1 == 1 }
        val e = ByteArray(32) { b -> var v = 0; for (k in 0 until 8) v = (v shl 1) or (if (bits[b * 8 + k]) 1 else 0); v.toByte() }
        var cs = 0; for (k in 0 until 8) cs = (cs shl 1) or (if (bits[256 + k]) 1 else 0)
        return if ((MessageDigest.getInstance("SHA-256").digest(e)[0].toInt() and 0xff) == cs) e else null
    }
    /** Argon2id over the phrase entropy. Parameters are stored in the backup so they can be raised later. */
    data class KdfParams(val memKiB: Int = 65536, val iterations: Int = 3, val parallelism: Int = 1)
    fun argon2id(secret: ByteArray, salt: ByteArray, p: KdfParams): ByteArray {
        val gen = org.bouncycastle.crypto.generators.Argon2BytesGenerator()
        gen.init(org.bouncycastle.crypto.params.Argon2Parameters.Builder(org.bouncycastle.crypto.params.Argon2Parameters.ARGON2_id)
            .withSalt(salt).withMemoryAsKB(p.memKiB).withIterations(p.iterations).withParallelism(p.parallelism).build())
        return ByteArray(32).also { gen.generateBytes(secret, it) }
    }

    // ---- Optional seal to the other parent's family key (ECIES: P-256 ECDH + HKDF-SHA256 + AES-GCM) ----
    fun familyKeyPair() = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private fun hkdf(ikm: ByteArray, info: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256"); mac.init(SecretKeySpec(ByteArray(32), "HmacSHA256")); val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256")); return mac.doFinal(info.toByteArray() + byteArrayOf(1))
    }
    fun sealTo(recipient: PublicKey, secret: ByteArray): ByteArray {
        val eph = familyKeyPair()
        val k = hkdf(KeyAgreement.getInstance("ECDH").apply { init(eph.private); doPhase(recipient, true) }.generateSecret(), "bugout-vault-family-seal")
        val epub = eph.public.encoded
        return byteArrayOf((epub.size shr 8).toByte(), epub.size.toByte()) + epub + seal(k, secret, "family-seal".toByteArray()).also { zero(k) }
    }
    fun openFrom(me: PrivateKey, sealed: ByteArray): ByteArray {
        val n = ((sealed[0].toInt() and 0xff) shl 8) or (sealed[1].toInt() and 0xff)
        val epub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(sealed.copyOfRange(2, 2 + n)))
        val k = hkdf(KeyAgreement.getInstance("ECDH").apply { init(me); doPhase(epub, true) }.generateSecret(), "bugout-vault-family-seal")
        return open(k, sealed.copyOfRange(2 + n, sealed.size), "family-seal".toByteArray()).also { zero(k) }
    }

    // ---- Backup file (owner saves it to SD / USB / PC; never mesh; cloud only if the owner picks it) ----
    data class Backup(val version: Int, val salt: ByteArray, val kdf: KdfParams, val vmkByPhrase: ByteArray, val vmkSealedToFamily: ByteArray?, val docs: List<Doc>)
    fun makeBackup(vmk: ByteArray, phraseEntropy: ByteArray, docs: List<Doc>, family: PublicKey? = null, kdf: KdfParams = KdfParams()): Backup {
        val salt = random(16); val k = argon2id(phraseEntropy, salt, kdf)
        try { return Backup(1, salt, kdf, seal(k, vmk, "backup-vmk".toByteArray()), family?.let { sealTo(it, vmk) }, docs) } finally { zero(k) }
    }
    /** Recover the VMK from a backup + phrase (null = wrong phrase). Caller re-wraps it under the NEW phone's hardware key. */
    fun restoreVmk(b: Backup, phrase: List<String>, words: List<String>): ByteArray? {
        val e = entropy(phrase, words) ?: return null
        val k = argon2id(e, b.salt, b.kdf)
        return try { open(k, b.vmkByPhrase, "backup-vmk".toByteArray()) } catch (_: Exception) { null } finally { zero(k); zero(e) }
    }
    private fun b64(b: ByteArray) = java.util.Base64.getEncoder().encodeToString(b)
    private fun unb64(s: String) = java.util.Base64.getDecoder().decode(s)
    fun toJson(b: Backup): String = org.json.JSONObject().apply {
        put("format", "bugout-vault-backup"); put("version", b.version); put("salt", b64(b.salt))
        put("kdf", org.json.JSONObject().put("alg", "argon2id").put("memKiB", b.kdf.memKiB).put("iterations", b.kdf.iterations).put("parallelism", b.kdf.parallelism))
        put("vmkByPhrase", b64(b.vmkByPhrase)); b.vmkSealedToFamily?.let { put("vmkSealedToFamily", b64(it)) }
        put("docs", org.json.JSONArray().apply { b.docs.forEach { d -> put(org.json.JSONObject().put("id", d.id).put("dek", b64(d.wrappedDek)).put("blob", b64(d.blob)).put("added", d.addedMs)) } })
    }.toString()
    fun fromJson(s: String): Backup { val o = org.json.JSONObject(s); require(o.getString("format") == "bugout-vault-backup")
        val k = o.getJSONObject("kdf"); val a = o.getJSONArray("docs")
        return Backup(o.getInt("version"), unb64(o.getString("salt")), KdfParams(k.getInt("memKiB"), k.getInt("iterations"), k.getInt("parallelism")),
            unb64(o.getString("vmkByPhrase")), if (o.has("vmkSealedToFamily")) unb64(o.getString("vmkSealedToFamily")) else null,
            (0 until a.length()).map { i -> a.getJSONObject(i).let { d -> Doc(d.getString("id"), unb64(d.getString("dek")), unb64(d.getString("blob")), d.getLong("added")) } })
    }
}

/** Auto-lock policy: 2 minutes idle, or immediately when the app leaves the foreground. */
object VaultLock {
    const val IDLE_MS = 2 * 60_000L
    /** Grace while the vault's OWN camera/picker is in front: until its result returns, max 3 min. */
    const val PICKER_GRACE_MS = 3 * 60_000L
    fun shouldLock(lastActivityMs: Long, now: Long, inForeground: Boolean, graceUntil: Long = 0) =
        if (now < graceUntil) false else !inForeground || now - lastActivityMs >= IDLE_MS
    fun graceFrom(now: Long) = now + PICKER_GRACE_MS
}

/** Items handed back by the camera/picker. Held only in memory until encrypted; never dropped silently. */
class VaultInbox {
    private val q = ArrayDeque<VaultCore.Plain>()
    val size get() = q.size
    fun put(p: VaultCore.Plain) { q.addLast(p) }
    /** Encrypt everything with [vmk]; each item is zeroized after it is saved. Failed items stay queued. */
    fun drain(vmk: ByteArray, save: (VaultCore.Doc) -> Unit): Pair<Int, List<Throwable>> {
        var ok = 0; val errs = mutableListOf<Throwable>(); val keep = ArrayDeque<VaultCore.Plain>()
        while (q.isNotEmpty()) { val p = q.removeFirst()
            runCatching { save(VaultCore.addDoc(vmk, p)) }.onSuccess { ok++; VaultCore.zero(p.bytes) }.onFailure { errs += it; keep.addLast(p) } }
        q.addAll(keep); return ok to errs }
    fun clear() { q.forEach { VaultCore.zero(it.bytes) }; q.clear() }
}

/** Overwrite then delete a plaintext temp file. */
fun secureDelete(f: java.io.File): Boolean { if (!f.exists()) return true
    runCatching { java.io.RandomAccessFile(f, "rws").use { r -> val z = ByteArray(8192); var left = r.length(); r.seek(0)
        while (left > 0) { val n = minOf(left, z.size.toLong()).toInt(); r.write(z, 0, n); left -= n } } }
    return f.delete() }
