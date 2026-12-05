package com.skiiwa.bugout

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Android side of the vault: Keystore KEK (auth every use, not bound to biometric enrollment) + enrollment canary + private storage. */
class VaultStore(private val ctx: Context) {
    private val dir = File(ctx.noBackupFilesDir, "vault").apply { mkdirs() }   // app-private, never backed up
    private val vmkFile = File(dir, "vmk.bin"); private val pkFile = File(dir, "phrasekey.bin"); private val docsDir = File(dir, "docs").apply { mkdirs() }
    private val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    val prefs = ctx.getSharedPreferences("vault", Context.MODE_PRIVATE)
    var strongBox = false; private set

    val isSetUp get() = vmkFile.exists()
    fun hasRecovery() = pkFile.exists()

    private fun kek(): SecretKey = (ks.getKey(KEK, null) as SecretKey?) ?: run {
        fun spec(sb: Boolean) = KeyGenParameterSpec.Builder(KEK, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256)
            .setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(false)
            .apply { if (Build.VERSION.SDK_INT >= 30) setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
                     if (sb && Build.VERSION.SDK_INT >= 28) setIsStrongBoxBacked(true) }.build()
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        try { g.init(spec(true)); g.generateKey().also { strongBox = true } }
        catch (e: Exception) { g.init(spec(false)); g.generateKey() }   // StrongBox unavailable -> TEE
    }
    /** Cipher for the BiometricPrompt CryptoObject: ENCRYPT to wrap a new VMK, DECRYPT to unwrap the stored one. */
    fun cipherForWrap(): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, kek()) }
    fun cipherForUnwrap(): Cipher { val b = vmkFile.readBytes()
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, kek(), GCMParameterSpec(128, b, 0, 12)) } }
    fun storeWrapped(authed: Cipher, vmk: ByteArray) { vmkFile.writeBytes(authed.iv + authed.doFinal(vmk)) }
    fun unwrap(authed: Cipher): ByteArray { val b = vmkFile.readBytes(); return authed.doFinal(b, 12, b.size - 12) }

    // ---- Biometric-enrollment canary: if the fingerprint set changed, require the PIN once ----
    fun biometricSetChanged(): Boolean {
        if (Build.VERSION.SDK_INT < 30) return false
        val k = ks.getKey(CANARY, null) as SecretKey? ?: return false
        return try { Cipher.getInstance("AES/GCM/NoPadding").init(Cipher.ENCRYPT_MODE, k); false } catch (_: KeyPermanentlyInvalidatedException) { true } catch (_: Exception) { false }
    }
    /** (Re)create the canary after a successful auth. Fails silently if no fingerprint is enrolled (then PIN-only). */
    fun resetCanary() { if (Build.VERSION.SDK_INT < 30) return
        runCatching { ks.deleteEntry(CANARY)
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply { init(KeyGenParameterSpec.Builder(CANARY, KeyProperties.PURPOSE_ENCRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUserAuthenticationRequired(true).setInvalidatedByBiometricEnrollment(true)
                .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG).build()) }.generateKey() } }

    /** Integrity/attestation check: warn (never block) if the key is not in secure hardware. */
    fun hardwareWarning(): String? = runCatching {
        val info = javax.crypto.SecretKeyFactory.getInstance(kek().algorithm, "AndroidKeyStore").getKeySpec(kek(), android.security.keystore.KeyInfo::class.java) as android.security.keystore.KeyInfo
        val hw = if (Build.VERSION.SDK_INT >= 31) info.securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX || info.securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT
            else @Suppress("DEPRECATION") info.isInsideSecureHardware
        if (hw) null else "Warning: vault key is NOT in secure hardware on this phone. Documents still open for you."
    }.getOrElse { "Warning: could not verify the vault key's hardware protection (${it.javaClass.simpleName}). Documents still open for you." }
    fun keyLevel(): String = runCatching {
        val info = javax.crypto.SecretKeyFactory.getInstance(kek().algorithm, "AndroidKeyStore").getKeySpec(kek(), android.security.keystore.KeyInfo::class.java) as android.security.keystore.KeyInfo
        if (Build.VERSION.SDK_INT >= 31) when (info.securityLevel) { KeyProperties.SECURITY_LEVEL_STRONGBOX -> "StrongBox"; KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "TEE"; else -> "software" } else "hardware-backed"
    }.getOrDefault("unknown")

    // ---- Documents (encrypted at rest; plaintext only in RAM while unlocked) ----
    fun docs(): List<VaultCore.Doc> = docsDir.listFiles()!!.filter { it.name.endsWith(".doc") }.mapNotNull { f -> runCatching {
        val o = org.json.JSONObject(f.readText()); val d = java.util.Base64.getDecoder()
        VaultCore.Doc(o.getString("id"), d.decode(o.getString("dek")), d.decode(o.getString("blob")), o.getLong("added")) }.getOrNull() }.sortedBy { it.addedMs }
    fun save(doc: VaultCore.Doc) { val e = java.util.Base64.getEncoder()
        File(docsDir, "${doc.id}.doc").writeText(org.json.JSONObject().put("id", doc.id).put("dek", e.encodeToString(doc.wrappedDek)).put("blob", e.encodeToString(doc.blob)).put("added", doc.addedMs).toString()) }
    fun remove(id: String) = File(docsDir, "$id.doc").delete()
    /** Recovery phrase key (Argon2id output) kept wrapped by the VMK so later backups don't need the words retyped. */
    fun storePhraseKey(vmk: ByteArray, salt: ByteArray, key: ByteArray, kdf: VaultCore.KdfParams) =
        pkFile.writeBytes(VaultCore.seal(vmk, salt + key + "${kdf.memKiB},${kdf.iterations},${kdf.parallelism}".toByteArray(), "phrasekey".toByteArray()))
    fun phraseKey(vmk: ByteArray): Triple<ByteArray, ByteArray, VaultCore.KdfParams>? = if (!pkFile.exists()) null else {
        val b = VaultCore.open(vmk, pkFile.readBytes(), "phrasekey".toByteArray()); val p = String(b, 48, b.size - 48).split(",").map { it.toInt() }
        Triple(b.copyOfRange(0, 16), b.copyOfRange(16, 48), VaultCore.KdfParams(p[0], p[1], p[2])) }
    /** Backup JSON using the stored phrase key (same salt/params), optionally sealed to the family key. */
    fun backupJson(vmk: ByteArray, familyPub: java.security.PublicKey?): String? { val (salt, key, kdf) = phraseKey(vmk) ?: return null
        return VaultCore.toJson(VaultCore.Backup(1, salt, kdf, VaultCore.seal(key, vmk, "backup-vmk".toByteArray()), familyPub?.let { VaultCore.sealTo(it, vmk) }, docs())) }
    /** Owner-triggered panic wipe (off by default): deletes the keys and every encrypted file. */
    fun wipe() { runCatching { ks.deleteEntry(KEK) }; runCatching { ks.deleteEntry(CANARY) }; dir.deleteRecursively(); dir.mkdirs(); docsDir.mkdirs() }
    companion object { const val KEK = "bugout_vault_kek"; const val CANARY = "bugout_vault_bio_canary" }
}
