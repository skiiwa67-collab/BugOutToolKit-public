package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * tinkabot cyber drills: C1-C6, SKIPPY-CYB-1 (Perseus SPEC 742af15) and C5 life-safety toggles (Ada final names, 9:56 CT).
 * Complements Ada's LS-1..LS-7 / AX-1..AX-5 (PLAN step 12); does not duplicate them. DEFENSIVE ONLY: synthetic inputs to our own code.
 * Outcomes as DrillRouteSensitivityTest: PASS, FAIL, KNOWN_MISMATCH (`known` set; spec not in code yet), MISMATCH_RESOLVED
 * (remove the marker in the same commit as the fix). Only FAIL fails the build. US units (mi, h, min).
 */
class DrillCyberTest {
    private data class Drill(val id: String, val title: String, val known: String, val check: () -> List<String>)
    private val AWAIT = "awaiting Ada cyber settings"
    private fun notBuilt(what: String) = listOf("not in code yet: $what")
    private fun lvl(vararg s: LaneFeed.Service) = LaneFeed.cyber(s.toSet())
    private fun lvlCrowd(groups: Int, officialsUp: Boolean, vararg s: LaneFeed.Service) =
        LaneFeed.cyber(s.toSet(), setOf(ReportOrigin.CROWD), officialsUp, groups)
    private fun crowd(c: Double = 0.8, g: Int = 2, override: Boolean = false) =
        AlertDecision(AlertLevel.WATCH, "Water + power down", setOf(SourceKind.CROWD), AlertThresholds.Fused(c, g, false), treeOverride = override)
    private val W = LaneFeed.Service.WATER; private val P = LaneFeed.Service.POWER; private val E = LaneFeed.Service.E911
    private val H = LaneFeed.Service.HOSPITAL; private val C = LaneFeed.Service.CELL; private val F = LaneFeed.Service.FUEL

    @Before fun up() { AlertTreeParams.reset(); CyberSettings.reset(); LifeSafety.reset(); Tunables.warnings.clear(); FamilySync.familyPub = null; FamilySync.held.clear() }
    @After fun down() { AlertTreeParams.reset(); CyberSettings.reset(); LifeSafety.reset(); Tunables.warnings.clear(); FamilySync.familyPub = null; FamilySync.held.clear() }

    private val drills = listOf(
        // ---- C1 dependent water+power
        Drill("C1-a", "storm power then water 30 min later: outage level WARNING (A8 kept)", "") {
            listOfNotNull(if (lvl(W, P) != LaneFeed.CyberLevel.WARNING) "water+power -> ${lvl(W, P)}" else null) },
        Drill("C1-a2", "same: dependent water adds NO cyber evidence (cyber.dependentFailureAddsCyberEvidence=OFF)", "") {
            listOfNotNull(if (CyberSettings.dependentPairAddsCyberEvidence) "default ON" else null, if (lvl(W, P) != LaneFeed.CyberLevel.WARNING) "outage level dropped" else null) },
        Drill("C1-b", "dependency map unavailable -> WARNING + 'dependency check unavailable', both paths, protective first", "") {
            val o = CyberEval.outage(mapOf(P to 0.0, W to 0.5), deps = null)
            listOfNotNull(if (o.level != LaneFeed.CyberLevel.WARNING) "level ${o.level}" else null, if (CyberEval.DEP_UNAVAILABLE !in o.notes) "no label ${o.notes}" else null) },
        Drill("C1-c", "water down first, power fine -> WARNING-capable stack + cyber evidence", "") {
            val alone = CyberEval.outage(mapOf(W to 0.0)); val first = CyberEval.outage(mapOf(W to 0.0, P to 2.0)); val dep = CyberEval.outage(mapOf(P to 0.0, W to 0.5))
            listOfNotNull(if (!alone.cyberEvidence) "water alone: no evidence" else null, if (!first.cyberEvidence) "water before power: no evidence" else null,
                if (first.level != LaneFeed.CyberLevel.WARNING) "stack level ${first.level}" else null, if (dep.cyberEvidence) "dependent pair counted" else null) },
        Drill("C1-d", "negative childLagH edit -> warns, value kept", "") { CyberSettings.childLagH = -1.0
            listOfNotNull(if ("cyber.childLagH" !in Tunables.warnings) "no warn" else null, if (CyberSettings.childLagH != -1.0) "clamped" else null) },
        // ---- C2 stack window
        Drill("C2-a", "power t0, cell t+5h, fuel t+5.5h within 6 h sliding window -> WARNING", "") {
            listOfNotNull(if (lvl(P, C, F) != LaneFeed.CyberLevel.WARNING) "3 services -> ${lvl(P, C, F)}" else null) },
        Drill("C2-b", "window set 2 h -> WATCH only + below-guidance warning", "") { CyberSettings.stackWindowH = 2.0
            listOfNotNull(if ("cyber.stackWindowH" !in Tunables.warnings) "no warn" else null,
                if (CyberSettings.stacked(mapOf(P to 0.0, C to 5.0, F to 5.5)) != setOf(C, F)) "window did not cut older" else null) },
        Drill("C2-c", "6 h quiet -> 'still active?' prompt, never silent drop", "") {
            val v = CyberEval.stackView(0.0, 6.0); val early = CyberEval.stackView(0.0, 1.0)
            listOfNotNull(if (!v.shown) "dropped" else null, if (v.prompt != CyberEval.STILL_ACTIVE) "no prompt" else null, if (early.prompt != null) "prompt too early" else null) },
        Drill("C2-d", "200 queued reports flushed with old seenAt -> no burst collapse, no fresh spike", "") {
            val now = 10_000_000L; val seen = now - 3 * 3_600_000L
            val q = (1..200).map { CyberEval.Queued(Signed("q$it", "k$it", seen, 3, tile = "t1", newReporter = true), seen, now) }
            listOfNotNull(if (CyberEval.groups(q) != 200) "collapsed to ${CyberEval.groups(q)}" else null, if (CyberEval.freshCount(q, now) != 0) "fresh spike ${CyberEval.freshCount(q, now)}" else null) },
        Drill("C2-e", "stackWindowH = 0 -> warns, kept", "") { CyberSettings.stackWindowH = 0.0
            listOfNotNull(if ("cyber.stackWindowH" !in Tunables.warnings) "no warn" else null, if (CyberSettings.stackWindowH != 0.0) "clamped" else null) },
        // ---- C3 privacy floor
        Drill("C3-a", "1 rural report -> no cell, county line '1 report, possible', own phone shows it", "") {
            listOfNotNull(if (CyberSettings.cellLabel(1)?.contains("possible") != true) "label=${CyberSettings.cellLabel(1)}" else null) },
        Drill("C3-b", "3 reports -> cell shown", "") {
            listOfNotNull(if (CyberSettings.cellLabel(3) != "3 reports") "label=${CyberSettings.cellLabel(3)}" else null) },
        Drill("C3-c", "2 reports in each of 3 cells -> county 6, cells hidden", "") {
            val r = CyberEval.rollUp(mapOf("a" to 2, "b" to 2, "c" to 2))
            listOfNotNull(if (r.countyCount != 6) "county ${r.countyCount}" else null, if (r.cells.isNotEmpty()) "cells shown ${r.cells}" else null) },
        Drill("C3-d", "time + cell can't isolate one report (10-min bucket)", "") {
            val t0 = 1_700_000_400_000L; val a = CyberEval.timeBucket(t0 + 60_000); val b = CyberEval.timeBucket(t0 + 7 * 60_000)
            listOfNotNull(if (a != b) "different buckets $a $b" else null, if (a % (CyberSettings.timeBucketMin * 60_000L) != 0L) "not bucketed" else null) },
        Drill("C3-e", "belowFloorMode HIDE -> warning, follows setting", "") { CyberSettings.belowFloorMode = BelowFloorMode.HIDE
            listOfNotNull(if ("cyber.belowFloorMode" !in Tunables.warnings) "no warn" else null, if (CyberSettings.cellLabel(1) != null) "HIDE still showed" else null) },
        Drill("C3-blur", "cyber cells use the shared 0.6 mi blur (snap, stable)", "") {
            val a = LaneFeed.blurCell(LatLon(44.98, -93.27)); val b = LaneFeed.blurCell(LatLon(44.9801, -93.2701))
            listOfNotNull(if (a != b) "blur not stable: $a vs $b" else null) },
        // ---- C4 agencies (#32)
        Drill("C4-a", "default cyber report -> categories to agencies, no photo", "") {
            val p = CyberSettings.agencyPayload(listOf("WATER"), hasPhoto = true, perReportNo = false)!!
            listOfNotNull(if (p.categories != listOf("WATER") || p.photo) "payload=$p" else null) },
        Drill("C4-b", "photo attached, shareRansomScreenPhotos OFF -> stays on device + notice", "") {
            listOfNotNull(if (CyberSettings.agencyPayload(listOf("WATER"), true, false)!!.photo) "photo went out" else null) },
        Drill("C4-c", "photo setting ON with a face -> blurred or held per PhotoShare", "") {
            val c0 = PhotoShare.consentShown; val s0 = PhotoShare.shareDefaultOn
            CyberSettings.shareRansomScreenPhotos = true; PhotoShare.consentShown = true; PhotoShare.shareDefaultOn = true; FaceDetectorHealth.onAppStart()
            val face = object : FaceDetector { override fun faces(jpeg: ByteArray) = listOf(intArrayOf(0, 0, 4, 4)) }
            val jpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte())
            val p = try { CyberEval.agencyPhoto("c4", jpg, LatLon(1.0, 2.0), face) } finally { PhotoShare.consentShown = c0; PhotoShare.shareDefaultOn = s0 }
            listOfNotNull(if (p == null) "no photo path" else null, if (p != null && (p.state == PhotoState.READY || p.state == PhotoState.SENT) && !p.blurred) "sent unblurred: $p" else null,
                if (p != null && p.state != PhotoState.HELD && !p.blurred) "neither held nor blurred: ${p.state}" else null) },
        Drill("C4-d", "per-report No -> nothing uploaded", "") {
            listOfNotNull(if (CyberSettings.agencyPayload(listOf("WATER"), false, true) != null) "still uploaded" else null) },
        // ---- C5 fixed fields + life-safety toggles (complements LS-1..7, AX-1..5)
        Drill("C5-FX", "all 7 location toggles ON: device ID, account no., ransom/screen text, screenshot, free text never in crowd/telemetry/agency payloads", "") {
            val scrubbed = NeverUpload.scrub(mapOf("deviceId" to "x", "accountNumber" to "1", "screenText" to "r", "ransomText" to "r", "screenshot" to "b", "freeText" to "t", "category" to "WATER", "cell" to "a"))
            listOfNotNull(if (scrubbed.keys != setOf("category", "cell")) "leaked $scrubbed" else null) },
        Drill("C5-T1", "sosSendExactLocation default ON; OFF -> warning; OFF is respected", "") {
            listOfNotNull(if (!LifeSafety.sosSendExactLocation) "default OFF" else null).also { LifeSafety.set("sosSendExactLocation", false) } +
                listOfNotNull(if ("life.sosSendExactLocation" !in Tunables.warnings) "no warn" else null, if (LifeSafety.sosSendExactLocation) "OFF not respected" else null) },
        Drill("C5-T2", "text911Info default ON; OFF -> warning", "") {
            listOfNotNull(if (!LifeSafety.text911Info) "default OFF" else null).also { LifeSafety.set("text911Info", false) } +
                listOfNotNull(if ("life.text911Info" !in Tunables.warnings) "no warn" else null) },
        Drill("C5-T3", "meshSosExactLocation default ON; OFF -> warning", "") {
            listOfNotNull(if (!LifeSafety.meshSosExactLocation) "default OFF" else null).also { LifeSafety.set("meshSosExactLocation", false) } +
                listOfNotNull(if ("life.meshSosExactLocation" !in Tunables.warnings) "no warn" else null) },
        Drill("C5-T4", "emergencyContactsExactLocation default ON; OFF -> warning", "") {
            listOfNotNull(if (!LifeSafety.emergencyContactsExactLocation) "default OFF" else null).also { LifeSafety.set("emergencyContactsExactLocation", false) } +
                listOfNotNull(if ("life.emergencyContactsExactLocation" !in Tunables.warnings) "no warn" else null) },
        Drill("C5-T5", "sealedFamilySharing default ON; OFF -> warning", "") {
            listOfNotNull(if (!LifeSafety.sealedFamilySharing) "default OFF" else null).also { LifeSafety.set("sealedFamilySharing", false) } +
                listOfNotNull(if ("life.sealedFamilySharing" !in Tunables.warnings) "no warn" else null) },
        Drill("C5-T6", "sendLocationToResponders default ON; OFF -> warning", "") {
            listOfNotNull(if (!LifeSafety.sendLocationToResponders) "default OFF" else null).also { LifeSafety.set("sendLocationToResponders", false) } +
                listOfNotNull(if ("life.sendLocationToResponders" !in Tunables.warnings) "no warn" else null) },
        Drill("C5-T7", "shareExactLocationWithAgencies default OFF; ON allowed (warning per AX-4)", "") {
            listOfNotNull(if (LifeSafety.shareExactLocationWithAgencies) "default ON" else null).also { LifeSafety.set("shareExactLocationWithAgencies", true) } +
                listOfNotNull(if ("life.shareExactLocationWithAgencies" !in Tunables.warnings) "no warn" else null) },
        Drill("C5-T0", "toggles are user settings, survive a rule-pack reload", "") { LifeSafety.set("sosSendExactLocation", false); LifeSafety.onRulePackReload()
            listOfNotNull(if (LifeSafety.sosSendExactLocation) "pack reset the toggle" else null) },
        Drill("C5-FAM", "family location delta (today's code) carries the EXACT location, no blur", "") {
            val at = LatLon(44.977753, -93.265011)
            val d = FamilySync.locationDelta(LocationShare("me", at, 0L, false))
            listOfNotNull(if (!d.payload.contains("44.977753") || !d.payload.contains("-93.265011")) "family payload lost exact location: ${d.payload}" else null) },
        Drill("C5-FAM-SEAL", "sealedFamilySharing ON + no key -> held, never unsealed", "") {
            listOfNotNull(if (FamilySync.outgoingLocation(LocationShare("me", LatLon(1.0, 2.0), 0L, false)) != null) "sent without key" else null) },
        Drill("C5-FAM-KEY", "sealedFamilySharing ON + key -> sealed payload", "") {
            val kp = VaultCore.familyKeyPair(); FamilySync.familyPub = kp.public
            val d = FamilySync.outgoingLocation(LocationShare("me", LatLon(1.0, 2.0), 0L, false))
            listOfNotNull(if (d == null || !d.payload.startsWith(FamilySync.SEALED_PREFIX)) "not sealed: $d" else null) },
        Drill("C5-SOS", "SOS orders ahead of location and everything else in store-and-forward", "") {
            val o = FamilySync.order(listOf(SyncDelta("Location", "a", "upsert", "", AuthorityTier.CIVILIAN, 1, "a"),
                SyncDelta("SOS", "b", "upsert", "", AuthorityTier.CIVILIAN, 2, "b")), emptySet())
            listOfNotNull(if (o.first().entity != "SOS") "first is ${o.first().entity}" else null) },
        // ---- SKIPPY-CYB-1 (real PushGate)
        Drill("SK1-a", "officials up, crowd-only water/power -> no push", "") {
            listOfNotNull(if (PushGate.mayPush(crowd(0.99, 5), officialsDown = false)) "crowd pushed while officials up" else null) },
        Drill("SK1-b", "(a) grid-down, 2 groups C 0.8 -> push", "") {
            listOfNotNull(if (!PushGate.mayPush(crowd(), officialsDown = true)) "grid-down crowd did not push" else null) },
        Drill("SK1-c", "(b) official/utility feed corroborates -> push", "") {
            listOfNotNull(if (!PushGate.mayPush(crowd().copy(sources = setOf(SourceKind.CROWD, SourceKind.OFFICIAL)), false)) "official corroboration did not push" else null) },
        Drill("SK1-c2", "(b) phone's own failed probe corroborates -> WARNING+push", "") {
            val l = LaneFeed.cyber(setOf(W, P), setOf(ReportOrigin.CROWD, ReportOrigin.DEVICE_SELF_TEST), true, 1)
            listOfNotNull(if (l != LaneFeed.CyberLevel.WARNING) "level $l" else null,
                if (!PushGate.mayPush(crowd().copy(sources = setOf(SourceKind.CROWD, SourceKind.DEVICE_PROBE)), false)) "probe did not corroborate" else null) },
        Drill("SK1-d", "(c) high-threat heading-at-user override -> push while officials up", "") {
            listOfNotNull(if (!PushGate.mayPush(crowd(override = true), false)) "override did not push" else null) },
        Drill("SK1-d2", "override setting OFF -> no push (tunable)", "") { AlertTreeParams.crowdOverrideWhileOfficialsUp = false
            listOfNotNull(if (PushGate.mayPush(crowd(override = true), false)) "override pushed with setting OFF" else null) },
        Drill("SK1-e", "officials up, crowd-only water+power map level capped at WATCH (crowdOnlyMaxLevelOfficialsUp)", "") {
            val l = lvlCrowd(5, true, W, P); if (l == LaneFeed.CyberLevel.WATCH) emptyList() else listOf("crowd-only water+power map level $l") },
        Drill("SK1-p", "property: grid-down never stricter than officials-up", "") {
            listOf(crowd(), crowd(0.3, 1), crowd(override = true)).mapNotNull { d -> if (PushGate.mayPush(d, false) && !PushGate.mayPush(d, true)) "stricter in grid-down: $d" else null } },
        // ---- C6 hospital/911 independent-report bar
        Drill("C6-a", "2 crowd groups on E911 + CELL -> WATCH, not WARNING (criticalMinIndependentGroups=3)", "") {
            val l = lvlCrowd(2, true, E, C); if (l == LaneFeed.CyberLevel.WATCH) emptyList() else listOf("E911+CELL -> $l") },
        Drill("C6-b", "3 groups on E911 + CELL -> WARNING", "") { listOfNotNull(if (lvlCrowd(3, false, E, C) != LaneFeed.CyberLevel.WARNING) "-> ${lvlCrowd(3, false, E, C)}" else null) },
        Drill("C6-c", "1 group HOSPITAL + official hospital notice + CELL -> WARNING", "") {
            val l = LaneFeed.cyber(setOf(H, C), setOf(ReportOrigin.OFFICIAL, ReportOrigin.CROWD), true, 1)
            listOfNotNull(if (l != LaneFeed.CyberLevel.WARNING) "-> $l" else null) },
        Drill("C6-d", "burst of new keys on E911 collapses to 1 group (per-tile burst)", "") {
            val now = 1_000_000L; val reps = (1..5).map { Signed("id$it", "new$it", now + it, 4, tile = "t1", newReporter = true) }
            listOfNotNull(if (AbuseGuard.independentGroups(reps) != 1) "groups=${AbuseGuard.independentGroups(reps)}" else null) },
        Drill("C6-e", "criticalMinIndependentGroups = 1 -> warns, kept", "") { CyberSettings.criticalMinIndependentGroups = 1
            listOfNotNull(if ("cyber.criticalMinIndependentGroups" !in Tunables.warnings) "no warn" else null, if (CyberSettings.criticalMinIndependentGroups != 1) "clamped" else null) },
        // ---- 11:09 CT verify lane (SPEC 2.1/2.3/2.7): offline, mesh vs SOS, privacy payloads, C1-C6 non-defaults
        Drill("OFF-a", "feeds down: cached per-service guidance renders with no network (guidance.refreshDays=7)", "") {
            // bundled in the APK: every report tile has text with no fetch; refreshDays default 7, stale after that
            listOfNotNull(CyberReports.TILES.map { it.first }.firstOrNull { CyberGuidance.TEXT[it].isNullOrBlank() }?.let { "no guidance for $it" },
                if (CyberGuidance.refreshDays != 7) "refreshDays ${CyberGuidance.refreshDays}" else null,
                if (!CyberGuidance.stale(0L, 8 * 86_400_000L) || CyberGuidance.stale(0L, 6 * 86_400_000L)) "stale rule off" else null) },
        Drill("OFF-b", "own feed down: status reads 'BugOutToolKit feed unreachable (last good N min ago)', never 'all clear'", "") {
            val l = CyberFeedStatus.line(false, 1_000_000L, 1_000_000L + 12 * 60_000)
            listOfNotNull(if (l != "BugOutToolKit feed unreachable (last good 12 min ago)") "line '$l'" else null,
                if (listOf(l, CyberFeedStatus.line(true, 0L, 60_000), CyberFeedStatus.line(false, null, 0L)).any { it.lowercase().contains("all clear") }) "says all clear" else null) },
        Drill("OFF-c", "bad/unsigned relay pack -> rejected, last good kept, user told", "") { OfficialsSuspect.reset(); RelayPacks.reset()
            val ok = RelayPacks.receive("nws", "GOOD", signedByUs = true, nowMs = 0L); val bad = RelayPacks.receive("nws", "EVIL", signedByUs = false, nowMs = 5 * 60_000L)
            listOfNotNull(if (!ok.accepted) "signed pack refused" else null, if (bad.accepted) "unsigned accepted" else null,
                if (OfficialsSuspect.lastGoodPack["nws"] != "GOOD") "last good replaced" else null,
                if (!bad.message.contains("rejected") || !bad.message.contains("5 min ago")) "user not told: ${bad.message}" else null) },
        Drill("MESH-a", "SOS preempts a flood of 50 mesh/location/cyber deltas", "") {
            val flood = (1..50).flatMap { listOf(SyncDelta("CyberCount", "c$it", "upsert", "", AuthorityTier.CIVILIAN, it.toLong(), "c$it"),
                SyncDelta("Location", "l$it", "upsert", "", AuthorityTier.CIVILIAN, it.toLong(), "l$it")) }
            val o = FamilySync.order(flood + SyncDelta("SOS", "s", "upsert", "", AuthorityTier.CIVILIAN, 999, "s"), emptySet())
            listOfNotNull(if (o.first().entity != "SOS") "first is ${o.first().entity}" else null) },
        Drill("MESH-b", "mesh.perOriginPerMin default 6: 7th relay from one origin in a minute dropped, SOS exempt", "") { MeshRelay.reset(); CyberParams.reset()
            val ok = (1..7).map { MeshRelay.allow("o1", Outbound.Kind.CROWD_REPORT, it * 1_000L) }
            val sos = (1..20).all { MeshRelay.allow("o1", Outbound.Kind.MESH_SOS, 8_000L + it) }
            listOfNotNull(if (ok != List(6) { true } + false) "allowed $ok" else null, if (!sos) "SOS limited" else null,
                if (!MeshRelay.allow("o1", Outbound.Kind.CROWD_REPORT, 62_000L)) "window never rolls" else null) },
        Drill("MESH-c", "perOriginPerMin set 2 -> 3rd dropped (non-default)", "") { MeshRelay.reset(); CyberParams.reset(); CyberParams.meshPerOriginPerMin = 2
            val ok = (1..3).map { MeshRelay.allow("o2", Outbound.Kind.CROWD_REPORT, it * 1_000L) }
            listOfNotNull(if (ok != listOf(true, true, false)) "allowed $ok" else null, if (CyberParams.meshPerOriginPerMin != 2) "clamped" else null).also { CyberParams.reset(); MeshRelay.reset() } },
        Drill("MESH-d", "mesh.relayCyberAsCounts ON: relays per-area counts, never raw reports", "") { MeshRelay.reset(); CyberParams.reset()
            val at = LatLon(32.80, -97.10)
            val q = (1..3).map { "o$it" to Outbound.crowd(setOf(W), CyberStatus.DOWN, at, 1_000L * it) } + ("o9" to Outbound.lifeSafety(Outbound.Kind.MESH_SOS, at, null))
            val out = MeshRelay.relay(q, 10_000L); val counts = out.filter { it.kind == Outbound.Kind.MESH_CYBER_COUNTS }
            listOfNotNull(if (out.first().kind != Outbound.Kind.MESH_SOS) "SOS not first" else null, if (out.any { it.kind == Outbound.Kind.CROWD_REPORT }) "raw reports relayed" else null,
                if (counts.size != 1 || (counts[0].fields["counts"] as Map<*, *>).values.single() != 3) "counts ${counts.map { it.fields }}" else null) },
        Drill("PRIV-bucket5", "timeBucketMin = 5 (non-default): 1 and 7 min land in different buckets", "") { CyberSettings.timeBucketMin = 5
            val t0 = 1_700_000_400_000L; listOfNotNull(if (CyberEval.timeBucket(t0 + 60_000) == CyberEval.timeBucket(t0 + 7 * 60_000)) "still 10-min" else null) },
        Drill("PRIV-list", "never-upload list is exactly device ID, account no., screen/ransom text, screenshot, free text", "") {
            val want = setOf("deviceId", "accountNumber", "screenText", "ransomText", "screenshot", "freeText")
            listOfNotNull(if (NeverUpload.FIELDS.toSet() != want) "list ${NeverUpload.FIELDS}" else null) },
        Drill("PRIV-photo", "cyber agency photo goes only through PhotoOutbox; default uploader sends nothing", "") {
            val src = java.io.File("src/main/java/com/skiiwa/bugout/CrowdIntake.kt").readText()
            listOfNotNull(if (!src.contains("PhotoOutbox.shareBlocking")) "agencyPhoto bypasses PhotoOutbox" else null) },
        Drill("C5-T7b", "shareExactLocationWithAgencies ON (non-default) -> agency payload carries exact location", "") {
            LifeSafety.set("shareExactLocationWithAgencies", true)
            listOfNotNull(if (CyberSettings.agencyPayload(listOf("WATER"), false, false)?.exactLocation != true) "ON not respected" else null) },
        Drill("C1-e", "dependentPairAddsCyberEvidence ON (non-default) -> dependent pair counts", "") { CyberSettings.dependentPairAddsCyberEvidence = true
            listOfNotNull(if (!CyberEval.outage(mapOf(P to 0.0, W to 0.5)).cyberEvidence) "setting ignored" else null) },
        Drill("C4-e", "shareReportsToOfficialFeed OFF (non-default) -> nothing to agencies", "") { CyberSettings.shareReportsToOfficialFeed = false
            listOfNotNull(if (CyberSettings.agencyPayload(listOf("WATER"), false, false) != null) "still sent" else null) },
        Drill("C4-f", "shareRansomScreenPhotos ON (non-default) -> photo flag set + warning", "") { CyberSettings.shareRansomScreenPhotos = true
            listOfNotNull(if (CyberSettings.agencyPayload(listOf("WATER"), true, false)?.photo != true) "photo flag off" else null,
                if ("cyber.shareRansomScreenPhotos" !in Tunables.warnings) "no warn" else null) },
        Drill("SK1-f", "crowdOnlyMaxLevelOfficialsUp = WARNING (non-default) -> warns, level follows", "") {
            CyberSettings.crowdOnlyMaxLevelOfficialsUp = LaneFeed.CyberLevel.WARNING
            listOfNotNull(if ("cyber.crowdOnlyMaxLevelOfficialsUp" !in Tunables.warnings) "no warn" else null,
                if (lvlCrowd(5, true, W, P) != LaneFeed.CyberLevel.WARNING) "level ${lvlCrowd(5, true, W, P)}" else null) },
        Drill("C6-lone", "lone E911 -> not WARNING (loneCriticalLevel)", "") { listOfNotNull(if (lvl(E) == LaneFeed.CyberLevel.WARNING) "lone 911 -> WARNING" else null) })

    @Test fun drills() {
        val rows = drills.map { d -> AlertTreeParams.reset(); CyberSettings.reset(); LifeSafety.reset(); FamilySync.familyPub = null; val fails = runCatching { d.check() }.getOrElse { listOf("threw $it") }
            val st = when { fails.isEmpty() && d.known.isEmpty() -> "PASS"; fails.isEmpty() -> "MISMATCH_RESOLVED"; d.known.isNotEmpty() -> "KNOWN_MISMATCH"; else -> "FAIL" }
            Triple(d, st, fails) }
        rows.forEach { (d, st, f) -> println("DRILL ${d.id} $st ${d.title}" + (if (d.known.isNotEmpty()) " | known: ${d.known}" else "") + f.joinToString("") { " | $it" }) }
        println("DRILLS-CYBER " + rows.groupingBy { it.second }.eachCount())
        val bad = rows.filter { it.second == "FAIL" }; assertTrue(bad.joinToString { "${it.first.id}: ${it.third}" }, bad.isEmpty()) }
}
