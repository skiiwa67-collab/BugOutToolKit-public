package com.skiiwa.bugout.mesh

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher

/** Authenticated key exchange that runs before ANY app data on a direct or relayed link (Sentinel section 9).
 *  SIGMA-I style with pinned identities from in-person QR pairing (Saxon R-2), BouncyCastle primitives only:
 *    m1 I->R: token(16) || ephI(32)
 *    m2 R->I: ephR(32) || Ed25519_R("btk-hs-v1R" || token || ephI || ephR)
 *    m3 I->R: Ed25519_I("btk-hs-v1I" || token || ephI || ephR)
 *  keys = HKDF(X25519(ephI, ephR), salt = token, info = "btk-hs-v1"||ephI||ephR) -> k_i2r || k_r2i.
 *  The responder only accepts a token it issued for a session it requested; anything else returns null (silent drop).
 *  A relay or rendezvous that swaps ephemerals cannot forge the pinned signatures, so it cannot sit in the middle. */
object PeerHandshake {
    private val rnd = SecureRandom()
    private fun t(tag: String, token: ByteArray, ei: ByteArray, er: ByteArray) = "btk-hs-v1$tag".toByteArray() + token + ei + er

    class Initiator(private val me: Ed25519PrivateKeyParameters, private val peerPub: ByteArray, val token: ByteArray) {
        private val eph = X25519PrivateKeyParameters(rnd); private val ei = eph.generatePublicKey().encoded
        fun m1(): ByteArray = token + ei
        /** Returns (m3, session) or null if the responder isn't the pinned peer. */
        fun onM2(m2: ByteArray): Pair<ByteArray, Session>? {
            if (m2.size != 96) return null
            val er = m2.copyOfRange(0, 32); val sig = m2.copyOfRange(32, 96)
            if (!Ed.verify(peerPub, t("R", token, ei, er), sig)) return null
            val k = keys(eph, er, token, ei, er)
            return Ed.sign(me, t("I", token, ei, er)) to Session(k.copyOfRange(0, 32), k.copyOfRange(32, 64))
        }
    }

    class Responder(private val me: Ed25519PrivateKeyParameters, private val peerPub: ByteArray, private val expectedToken: ByteArray) {
        private val eph = X25519PrivateKeyParameters(rnd); private val er = eph.generatePublicKey().encoded
        private var ei: ByteArray? = null
        fun onM1(m1: ByteArray): ByteArray? {
            if (m1.size != 48 || !MessageDigest.isEqual(m1.copyOfRange(0, 16), expectedToken)) return null
            ei = m1.copyOfRange(16, 48)
            return er + Ed.sign(me, t("R", expectedToken, ei!!, er))
        }
        fun onM3(m3: ByteArray): Session? {
            val i = ei ?: return null
            if (m3.size != 64 || !Ed.verify(peerPub, t("I", expectedToken, i, er), m3)) return null
            val k = keys(eph, i, expectedToken, i, er)
            return Session(k.copyOfRange(32, 64), k.copyOfRange(0, 32))
        }
    }

    private fun keys(eph: X25519PrivateKeyParameters, other: ByteArray, token: ByteArray, ei: ByteArray, er: ByteArray) =
        RelaySeal.hkdf(RelaySeal.x25519(eph, other), token, "btk-hs-v1".toByteArray() + ei + er, 64)

    fun newToken(): ByteArray = ByteArray(16).also(rnd::nextBytes)

    /** AEAD transport after the handshake: 8-byte counter nonce, strictly increasing (replay / reorder rejected). */
    class Session(private val sendKey: ByteArray, private val recvKey: ByteArray) {
        private var sendCtr = 0L; private var recvCtr = -1L
        private fun nonce(c: Long) = ByteArray(12).also { for (i in 0 until 8) it[4 + i] = (c ushr (56 - 8 * i)).toByte() }
        fun seal(p: ByteArray): ByteArray { val c = sendCtr++; val n = nonce(c)
            return n.copyOfRange(4, 12) + RelaySeal.gcm(Cipher.ENCRYPT_MODE, sendKey, n, ByteArray(0), p) }
        fun open(f: ByteArray): ByteArray? {
            if (f.size < 8 + 16) return null
            var c = 0L; for (i in 0 until 8) c = (c shl 8) or (f[i].toLong() and 0xff)
            if (c <= recvCtr) return null
            val p = runCatching { RelaySeal.gcm(Cipher.DECRYPT_MODE, recvKey, nonce(c), ByteArray(0), f.copyOfRange(8, f.size)) }.getOrNull() ?: return null
            recvCtr = c; return p
        }
    }
}
