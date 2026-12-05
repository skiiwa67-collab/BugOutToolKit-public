package com.skiiwa.bugout.mesh

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

/** Client for the MiniME relay (relay/relay/server.go). TLS 1.3 with SPKI pin, then Ed25519 challenge auth.
 *  Frame = u32 BE length + JSON. Only sealed (enc=1) data is ever sent; [put] refuses anything else locally too. */
class RelayClient private constructor(private val sock: SSLSocket) : AutoCloseable {
    private val inp = DataInputStream(sock.inputStream); private val out = DataOutputStream(sock.outputStream)

    data class Blob(val id: String, val data: ByteArray)

    companion object {
        const val AUTH_CONTEXT = "btk-relay-auth-v1"
        fun pinnedTrust(pinHex: String) = object : X509TrustManager {
            override fun checkClientTrusted(c: Array<X509Certificate>, a: String) = throw java.security.cert.CertificateException()
            override fun checkServerTrusted(c: Array<X509Certificate>, a: String) {
                val h = MessageDigest.getInstance("SHA-256").digest(c[0].publicKey.encoded).hex()
                if (!MessageDigest.isEqual(h.toByteArray(), pinHex.lowercase().toByteArray())) throw java.security.cert.CertificateException("pin")
            }
            override fun getAcceptedIssuers() = arrayOf<X509Certificate>()
        }

        fun connect(ep: RelayEndpoint, me: Ed25519PrivateKeyParameters, timeoutMs: Int = 8000): RelayClient {
            val ctx = SSLContext.getInstance("TLSv1.3").apply { init(null, arrayOf(pinnedTrust(ep.spkiPin)), SecureRandom()) }
            val s = ctx.socketFactory.createSocket() as SSLSocket
            s.enabledProtocols = arrayOf("TLSv1.3"); s.soTimeout = timeoutMs
            s.connect(InetSocketAddress(ep.host, ep.port), timeoutMs); s.startHandshake()
            val c = RelayClient(s)
            try {
                c.send(mapOf("op" to "hello", "pub" to me.generatePublicKey().encoded.hex()))
                val nonce = Base64.getDecoder().decode(c.recv()["nonce"] as String)
                val sig = Ed.sign(me, AUTH_CONTEXT.toByteArray() + nonce + ep.spkiPin.unhex())
                c.send(mapOf("op" to "auth", "sig" to Base64.getEncoder().encodeToString(sig)))
                require(c.recv()["ok"] == true) { "auth" }
            } catch (e: Exception) { c.close(); throw e }
            return c
        }
        fun mailbox(pub: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(pub).copyOfRange(0, 16).hex()
    }

    private fun send(m: Map<String, Any?>) { val b = FlatJson.write(m, true).toByteArray(); out.writeInt(b.size); out.write(b); out.flush() }
    private fun recv(): Map<String, Any?> { val n = inp.readInt(); require(n in 1..(4 shl 20)) { "frame" }
        val b = ByteArray(n); inp.readFully(b); return MiniJson.obj(String(b)) }
    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)

    private fun put(op: String, to: String, sealed: ByteArray, enc: Int): String? {
        require(enc == 1) { "plaintext never goes to the relay" }
        send(mapOf("op" to op, "to" to to, "enc" to 1, "data" to b64(sealed)))
        val r = recv(); return if (r["ok"] == true) r["id"] as? String else null
    }
    fun putSignal(to: String, sealed: ByteArray, enc: Int = 1) = put("sig_put", to, sealed, enc)
    fun putBlob(to: String, sealed: ByteArray, enc: Int = 1) = put("blob_put", to, sealed, enc)
    private fun blobs(op: String): List<Blob> { send(mapOf("op" to op)); val r = recv()
        @Suppress("UNCHECKED_CAST") val l = r["blobs"] as? List<Map<String, Any?>> ?: return emptyList()
        return l.map { Blob(it["id"] as String, Base64.getDecoder().decode(it["data"] as String)) } }
    fun takeSignals() = blobs("sig_take")
    fun fetch() = blobs("blob_fetch")
    fun ack(id: String) { send(mapOf("op" to "blob_ack", "id" to id)); recv() }
    fun whoami(): String? { send(mapOf("op" to "whoami")); return (recv()["endpoint"] as? String)?.takeIf { it.isNotEmpty() } }
    fun flag(): String? { send(mapOf("op" to "flag")); return (recv()["flag"] as? String)?.let { String(Base64.getDecoder().decode(it)) } }
    override fun close() { runCatching { sock.close() } }
}

/** Tiny recursive JSON reader (objects, arrays, strings, numbers, bools, null) for relay responses. Bounded depth. */
internal object MiniJson {
    fun obj(s: String): Map<String, Any?> { val p = P(s); @Suppress("UNCHECKED_CAST") return p.value(0) as Map<String, Any?> }
    private class P(val s: String) { var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(d: Int): Any? { require(d < 8) { "deep" }; ws(); require(i < s.length) { "eof" }
            return when (s[i]) {
                '{' -> { i++; val m = LinkedHashMap<String, Any?>(); ws(); if (s[i] == '}') { i++; return m }
                    while (true) { ws(); val k = str(); ws(); require(s[i++] == ':'); m[k] = value(d + 1); ws(); if (s[i++] == '}') return m } ; @Suppress("UNREACHABLE_CODE") m }
                '[' -> { i++; val l = ArrayList<Any?>(); ws(); if (s[i] == ']') { i++; return l }
                    while (true) { l += value(d + 1); ws(); if (s[i++] == ']') return l }; @Suppress("UNREACHABLE_CODE") l }
                '"' -> str()
                't' -> { i += 4; true }; 'f' -> { i += 5; false }; 'n' -> { i += 4; null }
                else -> { val st = i; while (i < s.length && (s[i] == '-' || s[i].isDigit())) i++; s.substring(st, i).toLong() } } }
        fun str(): String { require(s[i++] == '"'); val b = StringBuilder()
            while (true) { val c = s[i++]; if (c == '"') return b.toString()
                if (c == '\\') { when (val e = s[i++]) { 'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }; 'n' -> b.append('\n'); 't' -> b.append('\t'); else -> b.append(e) } } else b.append(c) } }
    }
}
