package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test

class V0615Test {
    // A4-A7 (tinkabot lane, drills from SPEC-alert-thresholds-tinkabot.md)
    private val base = LatLon(32.78, -96.80)
    private fun gr(id: String, key: String, t: Long = 0, at: LatLon = base, person: String? = null, origin: String = id, signer: String = key, photo: PhotoEvidence? = null, first: Long = -3_600_000L * id.hashCode().mod(50)) =
        GroundReport(id, key, person, at, t, 0.0, photo, Provenance(signer, origin), first)
    @Test fun gridDownTwoIndependentFiresTop() { val f = AlertThresholds.fuse(listOf(gr("a", "k1"), gr("b", "k2", t = 130_000)))
        assertEquals(0.75, f.c, 1e-9); assertEquals(AlertLevel.TOP, AlertThresholds.level(f, AlertMode.GRID_DOWN)); assertEquals(AlertLevel.WATCH, AlertThresholds.level(f, AlertMode.NORMAL)) }
    @Test fun sameSourceTwiceNotIndependent() { val f = AlertThresholds.fuse(listOf(gr("a", "k1"), gr("b", "k1", t = 600_000)))
        assertEquals(1, f.groups); assertNotEquals(AlertLevel.TOP, AlertThresholds.level(f, AlertMode.GRID_DOWN)) }
    @Test fun samePersonOrRepostNotIndependent() {
        assertEquals(1, AlertThresholds.fuse(listOf(gr("a", "k1", person = "p"), gr("b", "k2", t = 600_000, person = "p"))).groups)
        assertEquals(1, AlertThresholds.fuse(listOf(gr("a", "k1"), gr("b", "k2", t = 600_000, origin = "a", signer = "k1"))).groups) }
    @Test fun separationOrDefaultAndSwitch() { val near = listOf(gr("a", "k1"), gr("b", "k2", t = 30_000))   // same spot, 30 s apart
        assertEquals(2, AlertThresholds.fuse(listOf(gr("a", "k1"), gr("b", "k2", t = 130_000))).groups)
        assertEquals(1, AlertThresholds.fuse(near).groups)
        try { AlertParams.indepRequireBoth = true; assertEquals(1, AlertThresholds.fuse(listOf(gr("a", "k1"), gr("b", "k2", t = 130_000))).groups) } finally { AlertParams.indepRequireBoth = false } }
    @Test fun burstOfNewKeysIsOneSource() { val rs = (1..5).map { gr("r$it", "k$it", t = it * 200_000L, first = it * 10_000L) }
        assertEquals(1, AlertThresholds.fuse(rs).groups) }
    @Test fun singleEyewitnessD50toD54() {
        val one = AlertThresholds.fuse(listOf(gr("a", "k1"))); assertEquals(0.5, one.c, 1e-9); assertEquals(AlertLevel.WATCH, AlertThresholds.level(one, AlertMode.GRID_DOWN))
        assertEquals("Possible – 1 ground report", AlertThresholds.label(one, AlertLevel.WATCH))
        val tr = { c: Int, r: Int -> { _: String -> TrackRecord(c, r) } }
        assertEquals(AlertLevel.TOP, AlertThresholds.level(AlertThresholds.fuse(listOf(gr("a", "k1")), tr(5, 0)), AlertMode.GRID_DOWN))
        assertNotEquals(AlertLevel.TOP, AlertThresholds.level(AlertThresholds.fuse(listOf(gr("a", "k1")), tr(4, 0)), AlertMode.GRID_DOWN))
        assertTrue(AlertThresholds.strongTrack(TrackRecord(8, 1))); assertFalse(AlertThresholds.strongTrack(TrackRecord(7, 2)))
        val ph = gr("a", "k1", t = 120_000, photo = PhotoEvidence(0, 15.0, true))
        assertEquals(AlertLevel.TOP, AlertThresholds.level(AlertThresholds.fuse(listOf(ph)), AlertMode.GRID_DOWN))
        assertFalse(AlertThresholds.photoMatches(gr("a", "k1", t = 20 * 60_000L, photo = PhotoEvidence(0, 15.0, true)))) }
    @Test fun hysteresisDropsOnlyAfterHold() { val h = AlertThresholds.Hold()
        h.update(AlertThresholds.Fused(0.75, 2, false), AlertMode.GRID_DOWN, 0); assertEquals(AlertLevel.TOP, h.level)
        val low = AlertThresholds.Fused(0.6, 2, false)
        h.update(low, AlertMode.GRID_DOWN, 1_000); assertEquals(AlertLevel.TOP, h.update(low, AlertMode.GRID_DOWN, 9 * 60_000L))
        assertEquals(AlertLevel.WATCH, h.update(low, AlertMode.GRID_DOWN, 11 * 60_000L + 1_000)) }
    @Test fun unknownCauseMoreProtectiveFirst() = assertEquals(listOf("attack", "accident"),
        AlertThresholds.orderPaths(listOf("accident", "attack")) { if (it == "attack") 2.0 else 1.0 })
    @Test fun attackOpenEndedD60toD64() { val H = 3_600_000L
        var a = AttackAlerts.start(0, AlertMode.NORMAL)
        a = AttackAlerts.step(a, AttackEvent.Tick, AlertMode.NORMAL, 6 * H); assertEquals(AttackState.PROMPTING, a.state)
        a = AttackAlerts.step(a, AttackEvent.Tick, AlertMode.NORMAL, 30 * H); assertTrue(AttackAlerts.visible(a))     // never silently expires
        a = AttackAlerts.step(a, AttackEvent.Later, AlertMode.NORMAL, 30 * H); assertEquals(32 * H, a.nextPromptMs)
        assertEquals(AttackState.PROMPTING, AttackAlerts.step(a, AttackEvent.AllClear(AuthLevel.STATE), AlertMode.NORMAL, 31 * H).state)
        assertEquals(AttackState.ENDED_ALLCLEAR, AttackAlerts.step(a, AttackEvent.AllClear(AuthLevel.FEMA), AlertMode.NORMAL, 31 * H).state)
        val d = AttackAlerts.step(a, AttackEvent.Dismiss, AlertMode.NORMAL, 31 * H); assertFalse(AttackAlerts.visible(d))
        assertEquals(AttackState.ACTIVE, AttackAlerts.step(d, AttackEvent.NewEvidence(32 * H), AlertMode.NORMAL, 32 * H).state)
        val g = AttackAlerts.start(0, AlertMode.GRID_DOWN); assertEquals(AttackState.ACTIVE, AttackAlerts.step(g, AttackEvent.Tick, AlertMode.GRID_DOWN, 11 * H).state)
        assertEquals(AttackState.PROMPTING, AttackAlerts.step(g, AttackEvent.Tick, AlertMode.GRID_DOWN, 12 * H).state) }
    // A8/A9/A10/A11/A12 (Perseus lane)
    @Test fun cyberLevels() {
        assertEquals(LaneFeed.CyberLevel.NONE, LaneFeed.cyber(setOf(LaneFeed.Service.CELL)))
        assertEquals(LaneFeed.CyberLevel.WATCH, LaneFeed.cyber(setOf(LaneFeed.Service.CELL, LaneFeed.Service.PAYMENTS)))
        assertEquals(LaneFeed.CyberLevel.WARNING, LaneFeed.cyber(setOf(LaneFeed.Service.WATER, LaneFeed.Service.POWER)))
        assertEquals(LaneFeed.CyberLevel.WARNING, LaneFeed.cyber(setOf(LaneFeed.Service.HOSPITAL, LaneFeed.Service.CELL)))
        assertEquals(LaneFeed.CyberLevel.WARNING, LaneFeed.cyber(setOf(LaneFeed.Service.E911, LaneFeed.Service.GAS)))
        assertEquals(LaneFeed.CyberLevel.WARNING, LaneFeed.cyber(setOf(LaneFeed.Service.CELL, LaneFeed.Service.GAS, LaneFeed.Service.FUEL)))
        val old = LaneFeed.criticalCombos; try { LaneFeed.criticalCombos = emptyList(); assertEquals(LaneFeed.CyberLevel.WATCH, LaneFeed.cyber(setOf(LaneFeed.Service.WATER, LaneFeed.Service.POWER))) } finally { LaneFeed.criticalCombos = old } }
    @Test fun authorityFiveLevelsAndLegacyDecode() { assertEquals(5, AuthLevel.entries.size)
        assertEquals(AuthLevel.FEMA, AuthLevel.fromCode("FEMA_IC")); assertEquals(AuthLevel.LOCAL, AuthLevel.fromCode("FIRE_EMS")); assertEquals(AuthLevel.FAMILY, AuthLevel.fromCode("CIVILIAN"))
        listOf("A0", "A1", "A2").forEach { assertEquals(AuthLevel.FAMILY, AuthLevel.fromCode(it)) }; listOf("A3", "A4").forEach { assertEquals(AuthLevel.LOCAL, AuthLevel.fromCode(it)) }; assertEquals(AuthLevel.FEMA, AuthLevel.fromCode("A5"))   // 0.6.23 Q2 default
        assertTrue(AuditLog().canOverride(AuthorityTier.CIVILIAN, AuthorityTier.FEMA_IC))
        assertEquals(1, SyncPayload.decode(SyncPayload.encode("tier" to "A1"))!!["level"]) }
    @Test fun legacyWarAttackDecodes() { assertEquals(IncidentType.EXPLOSION, IncidentType.decode("war_attack")); assertEquals(Cause.ATTACK, IncidentType.legacyCause("WAR_ATTACK"))
        IncidentType.entries.forEach { assertFalse(it.name, it.name.contains("ATTACK")) } }
    @Test fun blurCellAndToggle() { val c = LaneFeed.blurCell(LatLon(32.7801, -96.8001)); assertEquals(c, LaneFeed.blurCell(LatLon(32.7802, -96.8002)))
        try { LaneFeed.blurMi = 0.3; assertTrue(Tunables.warnings.containsKey("blurMi")) } finally { LaneFeed.blurMi = 0.6 } }
    @Test fun photoPipeline() {
        PhotoShare.consentShown = false; assertEquals(PhotoState.OFF, PhotoShare.prepare("p", ByteArray(0), base, false).state)   // no consent: nothing sent
        PhotoShare.acceptConsent()
        assertEquals(PhotoState.HELD, PhotoShare.prepare("p", ByteArray(0), base, false).state)                         // detector missing
        assertEquals(PhotoState.OFF, PhotoShare.prepare("p", ByteArray(0), base, true).state)                           // per-photo off
        val ok = PhotoShare.prepare("p", ByteArray(0), base, false, object : FaceDetector { override fun faces(jpeg: ByteArray) = emptyList<IntArray>() })
        assertEquals(PhotoState.ASK, ok.state) // Chris 9:22: zero faces asks, default Hold
        val okShared = PhotoShare.answerNoFaces(ok, true, base); assertEquals(PhotoState.READY, okShared.state); assertEquals(LaneFeed.blurCell(base), okShared.cell)
        val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 0, 4, 9, 9, 0xFF.toByte(), 0xDA.toByte(), 1, 2)
        assertArrayEquals(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xDA.toByte(), 1, 2), PhotoShare.stripExif(jpg)) }
    @Test fun photosOnByDefaultAndBlur() { assertTrue(LaneFeed.PHOTOS_DEFAULT_ON); assertEquals(0.6, LaneFeed.BLUR_DEFAULT_MI, 0.0); assertEquals(0.25, LaneFeed.BLUR_SMALL_MI, 0.0) }
    @Test fun causeSeparateFromType() {
        assertEquals(IncidentType.GRID_OUTAGE, Scenario.GRID.type); assertEquals(Cause.ATTACK, Scenario.GRID.incident().cause)
        assertEquals(IncidentType.WATER_OUTAGE, Scenario.WATER.type); assertEquals(IncidentType.SPACE_WEATHER_EMP, Scenario.EMP.type)
        Scenario.entries.forEach { assertFalse(it.type?.name.orEmpty().contains("ATTACK")) }
    }
    // intake items
    @Test fun radiusPriority() {
        val q = Incident(IncidentType.EARTHQUAKE, "Earthquake", magnitude = 7.0)
        val cachedEst = IncidentRadius(99.0, RadiusSrc.EST, 0)
        assertEquals(RadiusSrc.EST, QuakeRadius.pick(q, null, cachedEst, 1)!!.src)
        assertNotEquals(99.0, QuakeRadius.pick(q, null, cachedEst, 1)!!.mi, 0.0)          // cached estimate ignored
        assertEquals(RadiusSrc.USGS, QuakeRadius.pick(q, null, IncidentRadius(40.0, RadiusSrc.USGS, 0), 1)!!.src)
        assertEquals(RadiusSrc.REPORTED, QuakeRadius.pick(q.copy(reportedMi = 12.0), 50.0, null, 1)!!.src)
        assertFalse(QuakeRadius.cacheable(cachedEst))
    }
    @Test fun mmiIsSetting() { val m = Tunables.quakeMmi; try { val a = QuakeRadius.estimateKm(7.0); Tunables.quakeMmi = 5.0; assertTrue(QuakeRadius.estimateKm(7.0) > a) } finally { Tunables.quakeMmi = m } }
    @Test fun warnNotClamp() { val w = Tunables.walkMi; try { Tunables.walkMi = 50.0; assertEquals(50.0, Tunables.walkMi, 0.0); assertTrue(Tunables.warnings.isNotEmpty()) } finally { Tunables.walkMi = w } }
    @Test fun routeGenAtomic() {
        val start = RouteGen.current; val ts = (1..8).map { Thread { repeat(1000) { RouteGen.next() } } }
        ts.forEach { it.start() }; ts.forEach { it.join() }; assertEquals(start + 8000, RouteGen.current)
    }
    @Test fun keyNeverInLoggedStackTrace() {
        val key = "TEST_DUMMY_KEY_0000"
        val e = RuntimeException("tile failed: " + Traffic.tileUrl(key).replace("{z}/{x}/{y}", "1/2/3"), java.io.IOException("GET " + Traffic.tileUrl(key)))
        val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
        assertFalse(Traffic.redact(sw.toString()).contains(key))
        assertFalse(Traffic.redact("https://x/?a=1&key=$key)").contains(key))
    }
    @Test fun noDebugIntentKeyInSource() {
        val src = java.io.File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText()
        assertFalse(src.contains("getStringExtra(\"trafficKey\")"))
    }
    @Test fun damBreakOwnType() { assertEquals("dam_break", IncidentType.DAM_BREAK.encId); assertNull(IncidentType.DAM_BREAK.icon) }
    private fun two() = AlertThresholds.fuse(listOf(gr("a", "k1"), gr("b", "k2", t = 130_000)))
    @Test fun crowdNeverPushesWhenOfficialsUp() {
        var sent = 0; val n = AlertNotifier({ false }) { sent++ }
        val fs = listOf(two(), AlertThresholds.fuse(listOf(gr("a", "k1")), { TrackRecord(9, 0) }), AlertThresholds.fuse((1..6).mapIndexed { i, _ -> gr("r$i", "k$i", t = i * 200_000L, first = -i * 3_600_000L) }))
        AlertMode.entries.forEach { m -> fs.forEach { f -> assertFalse(n.push(AlertDecision(AlertThresholds.level(f, m), "Tornado", setOf(SourceKind.CROWD), f))) } }
        AlertLevel.entries.forEach { assertFalse(n.push(AlertDecision(it, "x", setOf(SourceKind.CROWD), two()))); assertFalse(n.push(AlertDecision(it, "x", emptySet()))) }
        assertEquals(0, sent)
        assertTrue(PushGate.displayLabel(AlertDecision(AlertLevel.TOP, "Tornado", setOf(SourceKind.CROWD)), false).endsWith("Ground reports, not confirmed"))
        assertTrue(n.push(AlertDecision(AlertLevel.TOP, "Tornado", setOf(SourceKind.CROWD, SourceKind.OFFICIAL)))); assertEquals(1, sent)
        assertEquals(SourceKind.CROWD, PushGate.kindOf(AuthLevel.STATE, Verification.PROVISIONAL)); assertEquals(SourceKind.VERIFIED_OFFICIAL, PushGate.kindOf(AuthLevel.LOCAL, Verification.TIER1)) }
    @Test fun crowdPushesInGridDownOnlyWithTwoIndependentAt75() {
        var sent = 0; val n = AlertNotifier({ true }) { sent++ }
        assertTrue(n.push(AlertDecision(AlertLevel.TOP, "Tornado", setOf(SourceKind.CROWD), two())))
        assertFalse(n.push(AlertDecision(AlertLevel.TOP, "Tornado", setOf(SourceKind.CROWD), AlertThresholds.fuse(listOf(gr("a", "k1")), { TrackRecord(9, 0) }))))   // one report
        assertFalse(n.push(AlertDecision(AlertLevel.TOP, "Tornado", setOf(SourceKind.CROWD), AlertThresholds.fuse(listOf(gr("a", "k1"), gr("b", "k1", t = 600_000))))))  // same source
        assertEquals(1, sent) }
    @Test fun pendingCrowdPushDroppedWhenOfficialsReturn() {
        var down = true; var sent = 0; val n = AlertNotifier({ down }) { sent++ }
        n.enqueue(AlertDecision(AlertLevel.TOP, "Tornado", setOf(SourceKind.CROWD), two()))
        down = false; assertEquals(0, n.flush()); assertEquals(0, sent)
        down = true; n.enqueue(AlertDecision(AlertLevel.TOP, "Tornado", setOf(SourceKind.CROWD), two())); assertEquals(2, n.flush()) }   // 0.6.25: held item re-checked, not dropped
}
