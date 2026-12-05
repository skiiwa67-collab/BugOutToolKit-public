package com.skiiwa.bugout.mesh

import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Relay sealed-box, byte-compatible with relay/relay/alert.go SealX25519:
 *  ephPub(32) || nonce(12) || AES-256-GCM(HKDF-SHA256(X25519(eph, recip), salt = ephPub||recipPub, info = "btk-seal-v1")). */
object RelaySeal {
    private val rnd = SecureRandom()
    fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray, n: Int): ByteArray =
        ByteArray(n).also { HKDFBytesGenerator(SHA256Digest()).apply { init(HKDFParameters(ikm, salt, info)) }.generateBytes(it, 0, n) }
    fun x25519(priv: X25519PrivateKeyParameters, pub: ByteArray): ByteArray =
        ByteArray(32).also { X25519Agreement().apply { init(priv) }.calculateAgreement(X25519PublicKeyParameters(pub, 0), it, 0) }
    fun gcm(mode: Int, key: ByteArray, nonce: ByteArray, aad: ByteArray, data: ByteArray): ByteArray =
        Cipher.getInstance("AES/GCM/NoPadding").run { init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce)); updateAAD(aad); doFinal(data) }

    fun seal(recipPub: ByteArray, plain: ByteArray, aad: ByteArray): ByteArray {
        val eph = X25519PrivateKeyParameters(rnd); val ep = eph.generatePublicKey().encoded
        val key = hkdf(x25519(eph, recipPub), ep + recipPub, "btk-seal-v1".toByteArray(), 32)
        val n = ByteArray(12).also(rnd::nextBytes)
        return ep + n + gcm(Cipher.ENCRYPT_MODE, key, n, aad, plain)
    }
    /** Returns null on any failure (tamper, wrong key, short). */
    fun open(priv: X25519PrivateKeyParameters, sealed: ByteArray, aad: ByteArray): ByteArray? = runCatching {
        require(sealed.size >= 60)
        val ep = sealed.copyOfRange(0, 32)
        val key = hkdf(x25519(priv, ep), ep + priv.generatePublicKey().encoded, "btk-seal-v1".toByteArray(), 32)
        gcm(Cipher.DECRYPT_MODE, key, sealed.copyOfRange(32, 44), aad, sealed.copyOfRange(44, sealed.size))
    }.getOrNull()
}

/** ALERT_SECURITY from the relay: blob = Ed25519 sig(64) || sealed; sig over "btk-alert-v1"+mailbox+sealed by the pinned relay key. */
object RelayAlert {
    data class Alert(val code: String, val count: Long, val ts: Long)
    fun open(blob: ByteArray, relayPub: ByteArray, mailbox: String, xPriv: X25519PrivateKeyParameters): Alert? {
        if (blob.size < 64 + 60) return null
        val sig = blob.copyOfRange(0, 64); val sealed = blob.copyOfRange(64, blob.size)
        if (!Ed.verify(relayPub, "btk-alert-v1$mailbox".toByteArray() + sealed, sig)) return null
        val pt = RelaySeal.open(xPriv, sealed, byteArrayOf(MsgType.ALERT_SECURITY.toByte())) ?: return null
        val m = runCatching { FlatJson.read(String(pt)) }.getOrNull() ?: return null
        if ((m["type"] as? Long)?.toInt() != MsgType.ALERT_SECURITY) return null
        return Alert(m["code"] as? String ?: return null, m["count"] as? Long ?: 0, m["ts"] as? Long ?: 0)
    }
}

internal object Ed {
    fun verify(pub: ByteArray, msg: ByteArray, sig: ByteArray): Boolean = runCatching {
        org.bouncycastle.crypto.signers.Ed25519Signer().run {
            init(false, org.bouncycastle.crypto.params.Ed25519PublicKeyParameters(pub, 0)); update(msg, 0, msg.size); verifySignature(sig) }
    }.getOrDefault(false)
    fun sign(sk: org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters, msg: ByteArray): ByteArray =
        org.bouncycastle.crypto.signers.Ed25519Signer().run { init(true, sk); update(msg, 0, msg.size); generateSignature() }
}
