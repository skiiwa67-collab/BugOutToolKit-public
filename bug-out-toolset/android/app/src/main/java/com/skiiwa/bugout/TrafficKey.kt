package com.skiiwa.bugout

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 0.6.14 (Perseus): the TomTom key is NOT in the APK. Entered at runtime (Settings → General → Live traffic key, masked) and
 * stored AES-GCM-encrypted under an Android Keystore key (non-exportable). Never logged. Traffic shows "no key" until set.
 */
object TrafficKey {
    private const val ALIAS = "bugout_traffic_key_v1"; private const val PREFS = "traffic_key"
    @Volatile private var cache: String? = null
    private fun sk(): SecretKey { val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()) }.generateKey() }
    fun set(c: Context, key: String) { val k = key.trim(); if (k.isEmpty()) { clear(c); return }
        val ci = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, sk()) }
        val ct = ci.doFinal(k.toByteArray()); val b = java.util.Base64.getEncoder()
        c.getSharedPreferences(PREFS, 0).edit().putString("iv", b.encodeToString(ci.iv)).putString("ct", b.encodeToString(ct)).apply(); cache = k }
    fun get(c: Context): String { cache?.let { return it }
        val p = c.getSharedPreferences(PREFS, 0); val iv = p.getString("iv", null) ?: return ""; val ct = p.getString("ct", null) ?: return ""
        return runCatching { val d = java.util.Base64.getDecoder()
            String(Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, sk(), GCMParameterSpec(128, d.decode(iv))) }.doFinal(d.decode(ct))) }
            .getOrDefault("").also { if (it.isNotEmpty()) cache = it } }   // 0.6.15 item 18: never cache a lost (empty) key
    const val REENTER = "Traffic key was lost (backup/restore or reset). Please re-enter it."
    /** Stored ciphertext exists but no longer decrypts (Keystore key gone). */
    fun needsReentry(c: Context): Boolean = c.getSharedPreferences(PREFS, 0).contains("ct") && get(c).isEmpty()
    fun clear(c: Context) { c.getSharedPreferences(PREFS, 0).edit().clear().apply(); cache = null }
    /** Masked display: never more than the last 2 characters. */
    fun masked(k: String) = if (k.isEmpty()) "no key" else "•".repeat(8) + " (set)"   // 0.6.54 (Saxon 4): no key characters shown
}
