package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class E2e127Test {
    private val now = 1_800_000_000_000L
    private val b = E2e127.newAgreementKey()
    @Test fun roundTrip() { val e = E2e127.seal(b.pub, "hi".toByteArray(), now)
        assertEquals("hi", String(E2e127.open(b, e, now, Replay127()).plain)) }
    @Test fun ciphertextHidesPlain() { val e = E2e127.seal(b.pub, "MEETATBRIDGE".toByteArray(), now); assertFalse(String(e, Charsets.ISO_8859_1).contains("MEETATBRIDGE")) }
    @Test fun tamperFails() { val e = E2e127.seal(b.pub, "hi".toByteArray(), now); e[e.size - 1] = (e[e.size - 1] + 1).toByte()
        assertTrue(runCatching { E2e127.open(b, e, now, Replay127()) }.isFailure) }
    @Test fun headerTamperFails() { val e = E2e127.seal(b.pub, "hi".toByteArray(), now); e[40] = (e[40] + 1).toByte()
        assertTrue(runCatching { E2e127.open(b, e, now, Replay127()) }.isFailure) }
    @Test fun wrongKeyFails() { val e = E2e127.seal(b.pub, "hi".toByteArray(), now)
        assertTrue(runCatching { E2e127.open(E2e127.newAgreementKey(), e, now, Replay127()) }.isFailure) }
    @Test fun replayRejected() { val r = Replay127(); val e = E2e127.seal(b.pub, "hi".toByteArray(), now)
        E2e127.open(b, e, now, r); assertTrue(runCatching { E2e127.open(b, e, now + 1, r) }.isFailure) }
    @Test fun expiredRejected() { val e = E2e127.seal(b.pub, "hi".toByteArray(), now)
        assertTrue(runCatching { E2e127.open(b, e, now + E2e127.MAX_AGE_MS + 1, Replay127()) }.isFailure)
        assertTrue(runCatching { E2e127.open(b, E2e127.seal(b.pub, "x".toByteArray(), now + 3_600_000), now, Replay127()) }.isFailure) }
    @Test fun keysWrappedAndSeparateAndWipe() {
        var stored: ByteArray? = null
        val fake = object : KeyWrap { override fun wrap(b: ByteArray) = b.map { (it.toInt() xor 0x5a).toByte() }.toByteArray(); override fun unwrap(b: ByteArray) = wrap(b) }
        val ks = E2eKeys127(fake, { stored }, { stored = it }); val k1 = ks.get()
        assertFalse(stored!!.contentEquals(k1.priv)); assertArrayEquals(k1.pub, ks.get().pub)
        ks.wipe(); assertNull(stored); assertFalse(k1.pub.contentEquals(ks.get().pub))
        val src = java.io.File("src/main/java/com/skiiwa/bugout/E2e127.kt").readText()
        assertFalse(src.contains("Ed25519")  && src.contains("import org.bouncycastle"))
    }
}
