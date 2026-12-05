package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** vc124 (Chris 11:23): key entry out of Map & Routing, read-only status line, Dev Options "Keys & services"; no part of a key in UI or logs. */
class V124KeysTest {
    private fun f(p: String) = File("src/main/java/com/skiiwa/bugout/$p").readText()
    private val fake = "Zq7Hk2Lm9Np4Rs6Tv8Wx1Yz3Ab5Cd0Ef"   // 32 chars, like a TomTom key
    @After fun tearDown() = Key124.reset()
    private fun ui(key: String): List<String> { val out = ArrayList<String>(); val now = 1_000_000L
        listOf(null, Key124.Check("Search", 200, "ok", now - 60_000), Key124.Check("Search", 403, Key124.scrub("Forbidden key=$key"), now), Key124.Check("Search", null, "SocketTimeoutException", now),
            Key124.Check("Search", 429, Key124.scrub("Too Many Requests $key"), now)).forEach { c -> listOf(true, false).forEach { h ->
            out += Key124.statusLine(h, c); Key124.Source.values().forEach { s -> Key124.rows(s, h, c, now, c).forEach { (l, v) -> out += "$l: $v" } } } }
        return out }
    private fun noPart(key: String, s: List<String>) { assertTrue(key.length >= 8)
        listOf(key, key.takeLast(4), key.take(4), key.takeLast(6)).forEach { p -> assertFalse("key part in UI", s.any { it.contains(p) }) } }

    @Test fun keyNeverInUiStrings() { noPart(fake, ui(fake)); val k = BuildConfig.TOMTOM_KEY; if (k.length >= 8) noPart(k, ui(k)) }   // the real debug key too (value never printed)
    @Test fun recordScrubsKeysFromMessages() { Key124.record(Key124.SEARCH, 403, "https://api.tomtom.com/x.json?q=a&key=$fake")
        assertFalse(Key124.last!!.msg.contains(fake)); assertFalse(Key124.lastErr!!.msg.contains(fake.takeLast(4)))
        Key124.record(Key124.SEARCH, 401, "Invalid $fake"); assertFalse(Key124.last!!.msg.contains(fake)) }
    @Test fun states() { assertEquals(Key124.State.MISSING, Key124.state(false, null)); assertEquals(Key124.State.PRESENT, Key124.state(true, null))
        assertEquals(Key124.State.REJECTED, Key124.state(true, Key124.Check("s", 403, "", 0))); assertEquals(Key124.State.QUOTA, Key124.state(true, Key124.Check("s", 429, "", 0)))
        assertEquals(Key124.State.NETWORK, Key124.state(true, Key124.Check("s", null, "", 0)))
        assertEquals("Live traffic: active", Key124.statusLine(true, null)); assertEquals("Live traffic: off", Key124.statusLine(false, null))
        assertEquals("Live traffic: off", Key124.statusLine(true, Key124.Check("s", 403, "", 0)))
        assertEquals(Key124.Source.USER, Key124.source("a", "b")); assertEquals(Key124.Source.BUILD, Key124.source("", "b")); assertEquals(Key124.Source.NONE, Key124.source("", ""))
        Key124.record(Key124.SEARCH, 403, "Forbidden", 5L); Key124.record(Key124.TRAFFIC, 200, "tiles loaded", 6L)   // a later OK keeps the last error
        assertEquals(403, Key124.lastErr!!.code); assertEquals(200, Key124.last!!.code) }
    @Test fun entryMovedToDevOptionsOnly() { val m = f("MainActivity.kt")
        assertFalse(m.contains("Live traffic key (TomTom)")); assertFalse(m.contains("TrafficKey.masked(")); assertFalse(m.contains("TrafficKey.set("))
        assertTrue(m.contains("KeyStatus124(trafficKey)")); assertTrue(m.contains("if (BuildConfig.DEBUG) KeysDev124(trafficKey)"))
        val k = f("Key124.kt"); assertTrue(k.contains("SubHead(\"Keys & services\")")); assertTrue(k.contains("PasswordVisualTransformation()"))
        assertFalse(Regex("Text\\(\\s*(key|keyIn)\\b|\\\$key\\b|\\\$keyIn\\b|\\{key\\}").containsMatchIn(k)) }
    @Test fun keyNeverLogged() { listOf("Key124.kt", "Tolls124.kt").forEach { p -> assertFalse(p, Regex("Log\\.|BLog|println|printStackTrace").containsMatchIn(f(p))) }
        val s = f("Search122.kt"); assertTrue(s.contains("Key124.record(Key124.SEARCH, code, if (code == 200) \"ok\" else c.responseMessage)"))
        assertTrue(s.contains("Key124.record(Key124.SEARCH, null, t.javaClass.simpleName)"))
        assertFalse(Regex("Key124\\.record\\([^)]*(url|key\\b|tomtomUrl)").containsMatchIn(s + f("MainActivity.kt"))) }
}
