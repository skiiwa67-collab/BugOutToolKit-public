package com.skiiwa.bugout

import com.google.crypto.tink.subtle.Ed25519Sign
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class V139M1Test {
    companion object {
        private val kp = Ed25519Sign.KeyPair.newKeyPair()
        fun body(vararg fs: Pair<String, File>) = org.json.JSONObject().put("v", 1).put("version", "t").put("files", org.json.JSONArray().apply {
            fs.forEach { (p, f) -> put(org.json.JSONObject().put("path", p).put("size", f.length()).put("sha256", WifiXfer127.sha256(f))) } }).toString().toByteArray()
        fun sig(b: ByteArray) = java.util.Base64.getEncoder().encodeToString(Ed25519Sign(kp.privateKey).sign(b))
        fun signedFor(vararg fs: Pair<String, File>): Manifest139.Signed { val b = body(*fs); return Manifest139.verify(b, sig(b), kp.publicKey)!! }
    }
    private fun f(n: String, bytes: ByteArray) = File(kotlin.io.path.createTempDirectory("m1").toFile(), n).apply { writeBytes(bytes) }

    @Test fun validSignatureAcceptsListedFile() { val a = f("starter.pmtiles", ByteArray(100) { 3 })
        assertTrue(Manifest139.allows("starter.pmtiles", a, signedFor("starter.pmtiles" to a))) }
    @Test fun tamperedFileOrWrongNameRefused() { val a = f("starter.pmtiles", ByteArray(100) { 3 }); val m = signedFor("starter.pmtiles" to a)
        val b = f("starter.pmtiles", ByteArray(100) { 4 })
        assertFalse(Manifest139.allows("starter.pmtiles", b, m)); assertFalse(Manifest139.allows("dfw.pmtiles", a, m)) }
    @Test fun badSignatureOrWrongKeyOrEditedBodyRejected() { val a = f("x.pmtiles", ByteArray(10)); val b = body("x.pmtiles" to a); val s = sig(b)
        assertNotNull(Manifest139.verify(b, s, kp.publicKey))
        assertNull(Manifest139.verify(b, s, Ed25519Sign.KeyPair.newKeyPair().publicKey))
        assertNull(Manifest139.verify(b.copyOf().also { it[it.size - 3] = '0'.code.toByte() }, s, kp.publicKey))
        assertNull(Manifest139.verify(b, "AAAA", kp.publicKey)) }
    @Test fun noManifestMeansDeny() { assertFalse(Manifest139.allows("tiles.tar", f("tiles.tar", ByteArray(10)), null)) }
    @Test fun shippedManifestVerifiesWithPinnedKey() { val d = File("src/main/assets")
        val m = Manifest139.verify(File(d, Manifest139.ASSET).readBytes(), File(d, Manifest139.SIG).readText(), Manifest139.pinned())
        assertNotNull(m); assertTrue(m!!.files.any { it.path == "valhalla/tiles.tar" && it.sha256 == "b7f0167a5b6a8e8860be7b86b6f3cf8b5fa775faa16ee300ea6066d3409dc44d" })
        assertTrue(m.files.any { it.path == "starter.pmtiles" }) }
    @Test fun privateKeyNotInRepoAndHooksWired() { val root = File("src/main"); assertFalse(root.walkTopDown().any { it.isFile && it.extension in setOf("kt","json","sig","xml","pem") && it.readText().contains("PRIVATE KEY") })
        assertTrue(File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText().contains("Manifest139.load(this); AutoLoad139.start(this)"))
        assertTrue(File("src/main/java/com/skiiwa/bugout/MapView.kt").readText().contains("Manifest139.allows(\"starter.pmtiles\", tmp)"))
        assertTrue(File("src/main/java/com/skiiwa/bugout/Import139.kt").readText().contains("Manifest139.allows(dst.name, src)")) }
}
