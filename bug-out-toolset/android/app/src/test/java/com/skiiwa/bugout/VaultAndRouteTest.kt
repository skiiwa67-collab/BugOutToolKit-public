package com.skiiwa.bugout
import org.junit.Assert.*
import org.junit.Test

class VaultTest {
    private val words = javaClass.classLoader!!.getResourceAsStream("bip39-english.txt")!!.bufferedReader().readLines().map { it.trim() }.filter { it.isNotEmpty() }
    private val fast = VaultCore.KdfParams(memKiB = 1024, iterations = 1, parallelism = 1)
    @Test fun documentRoundtripAndTamperFails() {
        val vmk = VaultCore.random(32); val d = VaultCore.addDoc(vmk, VaultCore.Plain("passport.jpg", "image/jpeg", "PIXELS".toByteArray()))
        assertEquals("PIXELS", String(VaultCore.readDoc(vmk, d).bytes)); assertEquals("passport.jpg", VaultCore.readDoc(vmk, d).name)
        assertTrue(runCatching { VaultCore.readDoc(VaultCore.random(32), d) }.isFailure)
        val bad = d.copy(blob = d.blob.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() })
        assertTrue(runCatching { VaultCore.readDoc(vmk, bad) }.isFailure)
    }
    private val SEED = 121L
    @Test fun phraseIs24WordsWithChecksum() {
        assertEquals(2048, words.size)
        // vc121 #5: seeded entropy (a random swap passes the 8-bit checksum 1 time in 256, which made this flaky); this seed's swap fails it.
        val e = ByteArray(32).also { java.util.Random(SEED).nextBytes(it) }; val p = VaultCore.phrase(e, words)
        assertEquals(24, p.size); assertArrayEquals(e, VaultCore.entropy(p, words))
        val swapped = p.toMutableList().also { it[0] = if (it[0] == words[0]) words[1] else words[0] }
        assertNull(VaultCore.entropy(swapped, words))
    }
    @Test fun backupRestoresOnlyWithRightPhrase() {
        val vmk = VaultCore.random(32); val e = VaultCore.random(32)
        val docs = listOf(VaultCore.addDoc(vmk, VaultCore.Plain("deed.pdf", "application/pdf", "DEED".toByteArray())))
        val b = VaultCore.fromJson(VaultCore.toJson(VaultCore.makeBackup(vmk, e, docs, kdf = fast)))
        val got = VaultCore.restoreVmk(b, VaultCore.phrase(e, words), words)!!
        assertEquals("DEED", String(VaultCore.readDoc(got, b.docs[0]).bytes))
        assertNull(VaultCore.restoreVmk(b, VaultCore.phrase(VaultCore.random(32), words), words))
    }
    @Test fun familySealRoundtrip() {
        val kp = VaultCore.familyKeyPair(); val s = VaultCore.random(32)
        assertArrayEquals(s, VaultCore.openFrom(kp.private, VaultCore.sealTo(kp.public, s)))
        assertTrue(runCatching { VaultCore.openFrom(VaultCore.familyKeyPair().private, VaultCore.sealTo(kp.public, s)) }.isFailure)
    }
    @Test fun autoLockAfterTwoMinutesOrBackground() {
        assertEquals(120_000L, VaultLock.IDLE_MS)
        assertFalse(VaultLock.shouldLock(0, 119_000, true)); assertTrue(VaultLock.shouldLock(0, 120_000, true)); assertTrue(VaultLock.shouldLock(0, 1, false))
    }
}

class VaultAddFlowTest {
    @Test fun pickerGraceSuspendsBackgroundLockForMax3Min() {
        val g = VaultLock.graceFrom(1_000)
        assertFalse(VaultLock.shouldLock(1_000, 60_000, inForeground = false, graceUntil = g))      // camera up: no lock
        assertFalse(VaultLock.shouldLock(1_000, 1_000 + 179_000, false, g))
        assertTrue(VaultLock.shouldLock(1_000, 1_000 + 180_000, false, g))                          // 3 min max
        assertTrue(VaultLock.shouldLock(1_000, 2_000, false, 0))                                    // no grace: background locks
        assertTrue(VaultLock.shouldLock(0, 120_000, true, 0))                                       // 2-min idle unchanged
    }
    @Test fun inboxHoldsUntilKeyThenEncryptsAndZeroizes() {
        val box = VaultInbox(); val bytes = "PDFDATA".toByteArray(); box.put(VaultCore.Plain("x.pdf", "application/pdf", bytes))
        assertEquals(1, box.size)                         // locked: held, not dropped
        val vmk = VaultCore.random(32); val saved = mutableListOf<VaultCore.Doc>()
        val (ok, errs) = box.drain(vmk) { saved += it }
        assertEquals(1, ok); assertTrue(errs.isEmpty()); assertEquals(0, box.size)
        assertTrue(bytes.all { it == 0.toByte() })        // plaintext zeroized
        assertEquals("PDFDATA", String(VaultCore.readDoc(vmk, saved[0]).bytes))
    }
    @Test fun failedSaveKeepsItemAndReportsError() {
        val box = VaultInbox(); box.put(VaultCore.Plain("p", "image/jpeg", byteArrayOf(1, 2, 3)))
        val (ok, errs) = box.drain(VaultCore.random(32)) { throw java.io.IOException("disk full") }
        assertEquals(0, ok); assertEquals("disk full", errs.single().message); assertEquals(1, box.size)
    }
    @Test fun cameraTempIsOverwrittenAndDeleted() {
        val f = java.io.File.createTempFile("cap", ".jpg"); f.writeBytes(ByteArray(20000) { 7 })
        assertTrue(secureDelete(f)); assertFalse(f.exists())
    }
}

class AuthorityRouteTest {
    private val kp = VaultCore.familyKeyPair(); private val trusted = mapOf("k" to kp.public)
    private val path = listOf(LatLon(32.77, -96.81), LatLon(32.76, -96.85))
    private fun r(id: String, tier: Int, wall: Long, exp: Long = wall + 6 * 3_600_000L, area: String = "DFW-A", juris: Set<String> = setOf("DFW-A"), sign: Boolean = true) =
        AuthRoute(id, area, tier, "test", juris, path, Hlc(wall, 0, "n"), exp, "k").let { if (sign) AuthSig.sign(kp.private, it) else it }
    private val t0 = 1_000_000_000L
    @Test fun signatureCoversContent() {
        val a = r("A", 2, t0); assertTrue(AuthSig.verify(trusted, a))
        assertFalse(AuthSig.verify(trusted, a.copy(tierRank = 5))); assertFalse(AuthSig.verify(trusted, r("A", 2, t0, sign = false)))
    }
    @Test fun onlyVerifiedEqualOrHigherTierSameJurisdictionReplaces() {
        val cur = DefaultRoute(r("A", 3, t0), t0)
        assertEquals(RouteDefaults.Outcome.UNSIGNED, RouteDefaults.offer(cur, r("X", 5, t0 + 1, sign = false), trusted, t0 + 2).first)
        assertEquals(RouteDefaults.Outcome.LOWER_TIER, RouteDefaults.offer(cur, r("X", 2, t0 + 1), trusted, t0 + 2).first)
        assertEquals(RouteDefaults.Outcome.NO_JURISDICTION, RouteDefaults.offer(cur, r("X", 3, t0 + 1, juris = setOf("DFW-B")), trusted, t0 + 2).first)
        assertEquals(RouteDefaults.Outcome.OLDER, RouteDefaults.offer(cur, r("X", 3, t0 - 1), trusted, t0 + 2).first)
        assertEquals(RouteDefaults.Outcome.EXPIRED, RouteDefaults.offer(cur, r("X", 3, t0 + 1, exp = t0 + 2), trusted, t0 + 3).first)
        val (o, d) = RouteDefaults.offer(cur, r("X", 3, t0 + 1), trusted, t0 + 2)
        assertEquals(RouteDefaults.Outcome.REPLACED, o); assertEquals("X", d!!.route.id)
        assertSame(cur, RouteDefaults.offer(cur, r("X", 1, t0 + 1), trusted, t0 + 2).second)
    }
    @Test fun ttlIs30MinNearFrontAnd2hOtherwise() {
        val d = DefaultRoute(r("A", 2, t0), t0)
        assertFalse(RouteDefaults.status(d, t0 + 119 * 60_000L, emptyList()).stale)
        assertTrue(RouteDefaults.status(d, t0 + 121 * 60_000L, emptyList()).stale)
        val front = Hazard("Fire front", LatLon(32.79, -96.81), 0.5, t0 - 1)   // ~2.2 km from path, inside 2 km + radius
        assertTrue(RouteDefaults.status(d, t0 + 31 * 60_000L, listOf(front)).stale)
        val crossing = Hazard("Closure", path[0], 0.2, t0 + 60_000L)
        assertTrue(RouteDefaults.status(d, t0 + 2 * 60_000L, listOf(crossing)).stale)
    }
    @Test fun expiredRouteIsStillDrawn() {
        val ri = RouteInfo("C", RouteState.GO_VETTED, "x", "", path, stale = true, staleLabel = "STALE · last verified 09:15")
        val s = RouteRender.styles(listOf(ri)).single()
        assertTrue(s.stale); assertEquals(2, s.path.size); assertTrue(s.opacity > 0f); assertTrue(s.label.startsWith("STALE · last verified"))
    }
    @Test fun hlcIsMonotonic() {
        val a = HlcClock.next(null, 100, "n"); val b = HlcClock.next(a, 50, "n"); assertTrue(b > a)
        assertTrue(HlcClock.receive(b, Hlc(500, 3, "m"), 10, "n") > Hlc(500, 3, "m"))
    }
}

class DestLabelTest {
    @Test fun pinAndBarUseUsUnits() {
        Us.metric = false
        assertEquals("MEET MOM · Sycamore Rec Ctr", DestLabel.pin("Meet Mom at Sycamore Rec Ctr"))
        assertEquals("HOME", DestLabel.pin("Home"))
        val b = DestLabel.bar("Meet Mom at Sycamore Rec Ctr", 6.6, 77.0, false)
        assertTrue(b, b.startsWith("To: Meet Mom · Sycamore Rec Ctr · ") && b.contains(" mi") && b.endsWith("green 77 min"))
        assertFalse(b.contains("km"))
    }
}

class RerouteNoticeTest {
    @Test fun noticeNamesTheMode() {
        assertEquals("Rerouting for Semi… please wait a moment, don't close the app.", RerouteNotice.working("Semi (55 mph)"))
        assertTrue(RerouteNotice.failed("Bike (9 mph)").startsWith("Couldn't reroute for Bike in 60 s."))
    }
}

class ClosedPolicyTest {
    private val closed = Hotspot("shelter", "Dottie Lynn Recreation Center (cap 100, CLOSED)", LatLon(32.75, -97.2), "osm")
    private val open = Hotspot("shelter", "Sycamore Recreation Center", LatLon(32.73, -97.3), "osm")
    private val pick: (List<Hotspot>) -> Destination.Choice? = { h -> h.firstOrNull()?.let { Destination.Choice(Destination.Kind.FAMILY_MEET, Plans.Target("Meet Mia at ${it.name}", it.at, true), "x") } }
    @Test fun closedPlaceIsKeptForEveryoneWithWarning() {
        val r = ClosedPolicy.apply(listOf(closed, open), pick)      // no tier input at all: same for tier 0, family, Fire/EMS, FEMA
        assertEquals("Meet Mia at Dottie Lynn Recreation Center (cap 100, CLOSED)", r.choice!!.target.label)
        assertEquals("CLOSED: Dottie Lynn Recreation Center — destination kept; check before you go", r.warning)
        assertEquals("⚠ CLOSED · MEET MIA · Dottie Lynn Recreation Center (cap 100, CLOSED)", DestLabel.pin(r.choice!!.target.label))
    }
    @Test fun openPlaceHasNoWarning() {
        assertNull(ClosedPolicy.apply(listOf(open), pick).warning)
        assertFalse(ClosedPolicy.isClosed("Closed Loop Rd Park"))
    }
}

class CapacityTest {
    @Test fun capParsedFromFeedElseUnknown() {
        assertEquals(100, Hotspot("shelter", "Dottie Lynn Recreation Center (cap 100, CLOSED)", LatLon(0.0, 0.0), "osm").maxOccupancy)
        assertNull(Hotspot("shelter", "Martin Luther King Community Center (cap ?, CLOSED)", LatLon(0.0, 0.0), "osm").maxOccupancy)
        assertNull(Capacity.maxOccupancy("Sycamore Recreation Center"))
    }
    @Test fun labelsAndPolicyNeverBlocks() {
        assertEquals("cap 100 · 2 assigned", Capacity.label(100, 2)); assertEquals("cap unknown · 1 assigned", Capacity.label(null, 1))
        assertEquals("Over capacity: 113/100", Capacity.overText(100, 113))
        assertEquals("Approaching cap: 82/100, 15 more incoming", Capacity.approachingText(100, 82, 15))
        assertEquals(Capacity.Action.OK, Capacity.policy(100, 79, 80)); assertEquals(Capacity.Action.APPROACHING, Capacity.policy(100, 80, 80))
        assertEquals(Capacity.Action.APPROACHING, Capacity.policy(100, 100, 80)); assertEquals(Capacity.Action.OVER, Capacity.policy(100, 101, 80))
        assertEquals(Capacity.Action.APPROACHING, Capacity.policy(100, 70, 70))           // threshold is configurable
        assertEquals(Capacity.Action.OK, Capacity.policy(null, 999))
        assertEquals(setOf("OK", "APPROACHING", "OVER"), Capacity.Action.values().map { it.name }.toSet())   // no BLOCK/SKIP state exists
    }
    @Test fun overCapNeverChangesDestination() {
        val full = Hotspot("shelter", "Sycamore Recreation Center (cap 100)", LatLon(32.73, -97.3), "osm")
        val other = Hotspot("shelter", "Other Center (cap 500)", LatLon(32.7, -97.2), "osm")
        val pick: (List<Hotspot>) -> Destination.Choice? = { h -> h.firstOrNull()?.let { Destination.Choice(Destination.Kind.NEAREST_SAFE, Plans.Target(it.name, it.at), "x") } }
        val r = ClosedPolicy.apply(listOf(full, other), pick)
        assertEquals(full.name, r.choice!!.target.label); assertNull(r.warning)
    }
    @Test fun staffAlertEarlyThenOverThenUpdatesWithoutStacking() {
        val a = StaffAlerts(); val sf = StoreForward(); val v = "Sycamore Recreation Center"
        assertNull(a.update(v, 100, 50, 10, 1, "me", false, 80))                                 // 60%: nothing
        val e = a.update(v, 100, 67, 15, 2, "me", false, 80)!!                                   // 82%: early warning
        assertEquals("Approaching cap: 82/100, 15 more incoming", SyncPayload.decode(e.payload)!!["text"]); assertEquals(AuthorityTier.FIRE_EMS, e.authority); sf.upsert(e)
        assertNull(a.update(v, 100, 67, 15, 3, "me", false, 80))                                 // unchanged: no spam
        sf.upsert(a.update(v, 100, 90, 23, 4, "me", false, 80)!!)                                // 113: over
        assertEquals(1, sf.queued); assertEquals("Heads up: 13 more people incoming with nowhere else to go.", SyncPayload.decode(sf.pending().single().payload)!!["text"])
        assertEquals("Heads up: 13 more people incoming with nowhere else to go.", a.current[v])
    }
    @Test fun raisedCapSendsBelowUpdate() {
        val a = StaffAlerts(); a.update("V", 100, 90, 23, 1, "me", false, 80)
        val d = a.update("V", 150, 90, 23, 2, "me", false, 80)!!
        assertTrue(d.payload.contains("below the early-warning level")); assertNull(a.current["V"])
    }
}
