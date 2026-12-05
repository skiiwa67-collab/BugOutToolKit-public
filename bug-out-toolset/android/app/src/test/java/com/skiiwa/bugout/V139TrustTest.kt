package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/** vc139 Sentinel trust design: default deny, in-person SAS pairing, pinned keys, persisted setTrust. */
class V139TrustTest {
    private lateinit var f: File
    private val a = PeerId("peerA"); private val ka = ByteArray(32) { 1 }; private val kb = ByteArray(32) { 2 }
    @Before fun up() { f = File(kotlin.io.path.createTempDirectory("t139").toFile(), "trust139.json"); Trust139.init(f) }

    @Test fun unknownIsDeniedEverything() { Trust139.observe(a, ka)
        assertEquals(TrustState.UNKNOWN, Trust139.state(a)); assertFalse(Trust139.canSend(a)); assertFalse(Trust139.canReceiveFrom(a))
        assertTrue(Trust139.sendTargets(listOf(a)).isEmpty()); assertNull(Trust139.confirmLine(a)) }
    @Test fun trustedOnlyAfterSasOnBothPhones() { Trust139.observe(a, ka)
        assertFalse(Trust139.pair(a, ka, "Razr", sasBothConfirmed = false)); assertFalse(Trust139.canSend(a))
        assertFalse("setTrust can't promote without pairing", MeshHooks.setTrust(a, TrustState.TRUSTED)); assertFalse(Trust139.canSend(a))
        assertTrue(Trust139.pair(a, ka, "Razr", sasBothConfirmed = true)); assertTrue(Trust139.canSend(a))
        assertTrue(Trust139.confirmLine(a)!!.startsWith("Send to Razr · ")); assertEquals(listOf(a), Trust139.sendTargets(listOf(a))) }
    @Test fun blockedIsDroppedAndPersists() { Trust139.pair(a, ka, "Razr", true); assertTrue(MeshHooks.setTrust(a, TrustState.BLOCKED))
        Trust139.init(f); assertEquals(TrustState.BLOCKED, Trust139.state(a)); assertTrue(Trust139.dropSilently(a)); assertFalse(Trust139.canSend(a)) }
    @Test fun trustPersistsAcrossRestart() { Trust139.pair(a, ka, "Razr", true); Trust139.init(f); assertTrue(Trust139.canSend(a)) }
    @Test fun keyChangeDropsToUnknownWithRepairAndNoSilentRetrust() { Trust139.pair(a, ka, "Razr", true); Trust139.observe(a, kb)
        assertEquals(TrustState.UNKNOWN, Trust139.state(a)); assertTrue(Trust139.needsRepair(a)); assertFalse(MeshHooks.setTrust(a, TrustState.TRUSTED))
        Trust139.observe(a, ka); assertFalse("switching back doesn't silently re-trust", Trust139.canSend(a))
        Trust139.init(f); assertTrue(Trust139.needsRepair(a))
        assertTrue(Trust139.pair(a, kb, "Razr", true)); assertFalse(Trust139.needsRepair(a)); assertTrue(Trust139.canSend(a)) }
    @Test fun keyedByPublicKeyNotName() { Trust139.pair(a, ka, "Razr", true); val b = PeerId("other"); Trust139.observe(b, kb)
        assertFalse(Trust139.canSend(b)); assertEquals(TrustState.TRUSTED, Trust139.stateOfKey(ka)); assertEquals(TrustState.UNKNOWN, Trust139.stateOfKey(kb)) }
    @Test fun pairingIsRateLimited() { repeat(Trust139.MAX_PAIR_TRIES) { assertTrue(Trust139.pairAllowed(1000L + it)) }
        assertFalse(Trust139.pairAllowed(2000)); assertTrue(Trust139.pairAllowed(2000 + Trust139.PAIR_WINDOW_MS + 1000)) }
    @Test fun fingerprintIsShortAndStable() { assertEquals(Trust139.fingerprint(ka), Trust139.fingerprint(ka)); assertTrue(Trust139.fingerprint(ka).matches(Regex("[0-9A-F]{4}-[0-9A-F]{4}"))) }
}
