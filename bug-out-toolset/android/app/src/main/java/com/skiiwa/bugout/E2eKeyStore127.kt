package com.skiiwa.bugout

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Android Keystore AES-GCM wrap (same pattern as VaultAndroid), own alias. */
class KeystoreWrap127 : KeyWrap {
    private val alias = "btk_e2e_kek_v1"
    private val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun kek(): SecretKey = (ks.getKey(alias, null) as SecretKey?) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
        init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        generateKey() }
    override fun wrap(b: ByteArray): ByteArray { val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, kek()) }; return c.iv + c.doFinal(b) }
    override fun unwrap(b: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, kek(), GCMParameterSpec(128, b, 0, 12)) }.doFinal(b, 12, b.size - 12)
}

object E2eStore127 {
    fun keys(ctx: Context): E2eKeys127 { val f = File(ctx.noBackupFilesDir, "e2e_x25519.wrapped")
        return E2eKeys127(KeystoreWrap127(), { if (f.exists()) f.readBytes() else null }, { b -> if (b == null) f.delete() else f.writeBytes(b) }) }
}
