package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class Cleanup126Test {
    private fun src(n: String) = File("src/main/java/com/skiiwa/bugout/$n").readText()
    @Test fun threeTapsReturn() { VoiceMode.entries.forEach { m -> assertEquals(m, VoiceCycle126.next(VoiceCycle126.next(VoiceCycle126.next(m)))) }
        assertEquals(VoiceMode.TURNS, VoiceCycle126.next(VoiceMode.FULL)); assertEquals(VoiceMode.OFF, VoiceCycle126.next(VoiceMode.TURNS)) }
    @Test fun pipMuteUnchanged() { assertTrue(src("Pip.kt").contains("Pip.ACT_MUTE -> { if (NavVoice.muted) NavVoice.setMode(c, PipFeed.unmuteTo) else { PipFeed.unmuteTo = NavVoice.mode; NavVoice.setMode(c, VoiceMode.OFF) } }")) }
    @Test fun onlyParentEdits() { assertTrue(Fam126.canEdit("Parent")); assertFalse(Fam126.canEdit("Sibling")) }
    @Test fun oldRowsGetDefaults() { val m = FamilyStore.decode("""[{"name":"Ann","type":"FRIEND"}]""").single()
        assertEquals(3, Fam126.trust(m)); assertEquals("Friend", Fam126.rel(m)); assertEquals(25, Fam126.maxMi(m)) }
    @Test fun whoToAskByTrust() { val a = StoredMember("A", MemberType.FRIEND, trust = 2); val b = StoredMember("B", MemberType.SPOUSE, trust = 5); val k = StoredMember("K", MemberType.SON, trust = 5)
        assertEquals(listOf("B", "A"), Fam126.whoToAsk(listOf(a, b, k), null).map { it.name }) }
    @Test fun sendsOnlyViaConfirmedChooser() { val s = src("Cleanup126.kt")
        assertTrue(s.contains("fam126:confirm")); assertFalse(s.contains("SmsManager")); assertTrue(s.contains("Intent.createChooser")) }
    @Test fun devRowsDebugOnly() { assertTrue(src("MainActivity.kt").contains("if (BuildConfig.DEBUG) DevCard139(DevCard139.VOICE) { DevVoice139() }")) }
    @Test fun satelliteNotWired() { val s = src("Cleanup126.kt").substringAfter("object Dev126"); assertFalse(s.contains("http")); assertFalse(src("MapView.kt").contains("Dev126")) }
    @Test fun familyNoBackup() { assertTrue(File("src/main/AndroidManifest.xml").readText().contains("android:allowBackup=\"false\"")) }
}
