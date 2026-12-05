package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class Remote127Test {
    @Test fun mp3_relayUiHidden() { assertFalse(Remote127.showRemoteUi()); assertFalse(Remote127.showAlwaysRelayToggle()); assertFalse(Remote127.Settings().alwaysRelay) }
    @Test fun mp4_offByDefault() { val s = Remote127.Settings(); assertFalse(s.remoteReach); assertTrue(s.locationOptIn.isEmpty())
        assertSame(Remote127.Share.Off, Remote127.shareStep(s, "Ana", true)) }
    @Test fun mp4_disclosureThenConfirmThenOneShot() {
        var s = Remote127.Settings(locationOptIn = setOf("Ana"))
        val d = Remote127.shareStep(s, "Ana", true) as Remote127.Share.NeedsDisclosure
        assertEquals("Encrypted end to end. Sent directly to Ana when possible; if a direct link fails, it passes through our relay, which can't read it and deletes it after delivery or 72h. To connect, your phone and Ana's phone see each other's internet address.", d.text)
        s = s.copy(disclosed = setOf("Ana"))
        assertTrue(Remote127.shareStep(s, "Ana", false) is Remote127.Share.NeedsConfirm)
        val st = Remote127.shareStep(s, "Ana", true); assertTrue(st is Remote127.Share.Sending)
        assertEquals("Sharing location once with Ana", Remote127.indicator(st))
    }
    @Test fun unpairWipesKeysAndOptIn() { var stored: ByteArray? = byteArrayOf(1)
        val k = E2eKeys127(object : KeyWrap { override fun wrap(b: ByteArray) = b; override fun unwrap(b: ByteArray) = b }, { stored }, { stored = it })
        val s = Remote127.unpair(Remote127.Settings(locationOptIn = setOf("Ana"), disclosed = setOf("Ana")), "Ana", k)
        assertNull(stored); assertTrue(s.locationOptIn.isEmpty() && s.disclosed.isEmpty()) }
    @Test fun deleteAllChats() { val d = Files.createTempDirectory("chats").toFile(); d.resolve("a.json").writeText("x"); d.resolve("b").mkdir()
        assertEquals(2, Remote127.deleteAllChats(d)); assertEquals(0, d.listFiles()!!.size) }
    @Test fun logsCarryNoPayload() { val l = Remote127.logLine("sent", "abcdef0123456789", 42); assertFalse(l.contains("0123456789")); assertFalse(Regex("-?\\d+\\.\\d{3,}").containsMatchIn(l)) }
    @Test fun noUiWordsSafeOrDemo() { for (t in listOf(Remote127.FIRST_SHARE_DISCLOSURE, "Sharing location once with")) assertFalse(Regex("\\b(safe|demo)\\b", RegexOption.IGNORE_CASE).containsMatchIn(t)) }
}
