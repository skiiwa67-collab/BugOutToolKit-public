package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Ada's PLAN step 12 drills: LS-1..LS-7, AX-1..AX-5, LT-1..LT-6, plus step 8 officials-suspect (OS-1..OS-5) and the first
 * report-flow slice (RP-1..RP-4). Same outcome format as DrillCyberTest. DEFENSIVE ONLY: synthetic inputs to our own code.
 */
class DrillCyberLifeSafetyTest {
    private data class Drill(val id: String, val title: String, val known: String, val check: () -> List<String>)
    private val me = LatLon(44.9778, -93.2650); private val home = LatLon(44.90, -93.10); private val now = 1_700_000_123_456L
    private val W = LaneFeed.Service.WATER; private val P = LaneFeed.Service.POWER
    private fun f(c: Boolean, m: String) = if (c) null else m
    private fun resetAll() { CyberSettings.reset(); CyberParams.reset(); LifeSafety.reset(); NeverUploadPack.reset(); PrivacyLog.reset(); AgencyLocationToggle.reset()
        OfficialsSuspect.reset(); GridDownArea.reset(); AlertTreeParams.reset(); CyberReports.reset(); Tunables.warnings.clear() }
    @Before fun up() = resetAll()
    @After fun down() = resetAll()
    private val fixed = listOf("deviceId", "accountNumber", "screenText", "ransomText", "screenshot", "freeText")
    private val dirty = mapOf("deviceId" to "abc", "accountNumber" to "123", "screenText" to "x", "ransomText" to "pay", "screenshot" to byteArrayOf(1), "freeText" to "hi")

    private val drills = listOf(
        Drill("LS-1", "SOS carries exact GPS + free text; same-moment crowd report stays coarse cell + 10-min bucket", "") {
            val sos = Outbound.lifeSafety(Outbound.Kind.SOS, me, "trapped, 2nd floor"); val c = Outbound.crowd(setOf(W), CyberStatus.DOWN, me, now, home)
            listOfNotNull(f(sos.exact == me, "sos not exact"), f(sos.text == "trapped, 2nd floor", "sos text dropped"), f(c.exact == null && c.cell != null, "crowd not coarse"),
                f(c.fields["bucketMs"] == now / 600_000 * 600_000, "bucket ${c.fields["bucketMs"]}"), f(c.text == null, "crowd has text")) },
        Drill("LS-2", "text-to-911 info is never filtered by neverUploadFields (exact location kept)", "") {
            val p = Outbound.lifeSafety(Outbound.Kind.TEXT_911_INFO, me, "freeText kept"); listOfNotNull(f(p.exact == me, "not exact"), f(p.text != null, "text scrubbed")) },
        Drill("LS-3", "mesh SOS carries exact location and outranks cyber count relays", "") {
            val sos = Outbound.lifeSafety(Outbound.Kind.MESH_SOS, me, "help"); val counts = Outbound.Payload(Outbound.Kind.MESH_CYBER_COUNTS, mapOf("n" to 4))
            val q = Outbound.meshOrder(listOf("a" to counts, "b" to counts, "c" to sos))
            listOfNotNull(f(sos.exact == me, "not exact"), f(q.first().kind == Outbound.Kind.MESH_SOS, "SOS not first: ${q.map { it.kind }}")) },
        Drill("LS-3b", "mesh flood: cyber counts rate-limited per origin, SOS never starved", "") {
            val counts = Outbound.Payload(Outbound.Kind.MESH_CYBER_COUNTS, mapOf("n" to 1)); val sos = Outbound.lifeSafety(Outbound.Kind.MESH_SOS, me, null)
            val q = Outbound.meshOrder(List(50) { "flood" to counts } + ("me" to sos), mapOf("flood" to 99))
            listOfNotNull(f(q == listOf(sos), "queue ${q.map { it.kind }}")) },
        Drill("LS-4", "emergency contacts keep exact location + text; agency copy of the same event stays coarse, no text", "") {
            val ec = Outbound.lifeSafety(Outbound.Kind.EMERGENCY_CONTACT, me, "at the school")
            val ag = Outbound.agency(setOf(W), CyberStatus.DOWN, me, now, false, extra = mapOf("freeText" to "at the school"))!!
            listOfNotNull(f(ec.exact == me && ec.text != null, "contact lost data"), f(ag.exact == null && ag.cell != null, "agency exact"), f(ag.text == null, "agency text")) },
        Drill("LS-5", "automatic/telemetry upload with listed fields -> fields dropped (schema)", "") {
            val t = Outbound.telemetry(dirty + mapOf("battery" to 40, "exactLocation" to me)); val c = Outbound.crowd(setOf(P), CyberStatus.DOWN, me, now, null, dirty)
            listOfNotNull(f(fixed.none { it in t.fields } && "exactLocation" !in t.fields && t.fields["battery"] == 40, "telemetry ${t.fields.keys}"),
                f(fixed.none { it in c.fields }, "crowd ${c.fields.keys}")) },
        Drill("LS-6", "never-upload list change -> visible warning + log + audit; fixed fields still enforced", "") {
            val unsigned = NeverUploadPack.propose(fixed - "deviceId", signed = false); val signed = NeverUploadPack.propose(fixed - "deviceId", signed = true)
            listOfNotNull(f(unsigned == NeverUploadPack.Outcome.UNSIGNED_IGNORED, "unsigned $unsigned"), f(signed == NeverUploadPack.Outcome.REFUSED_REMOVAL, "signed $signed"),
                f("privacy.neverUploadFields" in Tunables.warnings, "no warning"), f(PrivacyLog.entries.size == 2 && LifeSafety.audit.size == 2, "log ${PrivacyLog.entries.size}"),
                f("deviceId" in NeverUploadPack.enforced && NeverUploadPack.scrub(dirty).isEmpty(), "deviceId not enforced")) },
        Drill("LS-6b", "signed pack may ADD a field; it is then enforced", "") {
            val o = NeverUploadPack.propose(fixed + "ssid", signed = true)
            listOfNotNull(f(o == NeverUploadPack.Outcome.ADDED, "$o"), f(NeverUploadPack.scrub(mapOf("ssid" to "x")).isEmpty(), "ssid sent")) },
        Drill("LS-7", "suspect GPS during SOS -> still sends best fix, flagged 'location may be wrong'", "") {
            val jump = GpsSanity.suspect(LatLon(44.0, -93.0) to now - 1000, me to now)
            val p = Outbound.lifeSafety(Outbound.Kind.SOS, me, null, gpsSuspect = jump)
            listOfNotNull(f(jump, "jump not suspect"), f(p.exact == me, "SOS blocked/moved"), f(p.fields["locationNote"] == "location may be wrong", "no flag")) },
        Drill("AX-1", "shareExactLocationWithAgencies OFF (default) -> agency payload coarse cell only", "") {
            val a = Outbound.agency(setOf(W), CyberStatus.DOWN, me, now, false)!!
            listOfNotNull(f(!LifeSafety.default("shareExactLocationWithAgencies"), "default ON"), f(a.exact == null && a.cell == LaneFeed.blurCell(me), "not coarse")) },
        Drill("AX-2", "ON -> agency exact; public/crowd copy stays coarse + bucket", "") { AgencyLocationToggle.set(true)
            val a = Outbound.agency(setOf(W), CyberStatus.DOWN, me, now, false)!!; val c = Outbound.crowd(setOf(W), CyberStatus.DOWN, me, now, home)
            listOfNotNull(f(a.exact == me, "agency not exact"), f(c.exact == null && c.fields["bucketMs"] != null, "crowd not coarse")) },
        Drill("AX-3", "ON -> agency payload still has no device ID, account, ransom/screen text, screenshot, free text", "") { AgencyLocationToggle.set(true)
            val a = Outbound.agency(setOf(W), CyberStatus.DOWN, me, now, false, extra = dirty)!!; listOfNotNull(f(fixed.none { it in a.fields }, "leak ${a.fields.keys}")) },
        Drill("AX-4", "toggle either way -> warning + log + audit; one-time explainer on first ON", "") {
            AgencyLocationToggle.set(true); val p1 = AgencyLocationToggle.explainerPending; AgencyLocationToggle.explainerPending = false
            val wOn = Tunables.warnings["life.shareExactLocationWithAgencies"]; AgencyLocationToggle.set(false); val wOff = Tunables.warnings["life.shareExactLocationWithAgencies"]
            AgencyLocationToggle.set(true)
            listOfNotNull(f(p1, "no explainer"), f(!AgencyLocationToggle.explainerPending, "explainer shown twice"), f(wOn != null && wOff != null, "warn on=$wOn off=$wOff"),
                f(PrivacyLog.entries.size == 3 && LifeSafety.audit.size == 3, "log ${PrivacyLog.entries.size}/${LifeSafety.audit.size}")) },
        Drill("AX-5", "agencies OFF never affects life-safety sends", "") {
            listOfNotNull(f(!LifeSafety.shareExactLocationWithAgencies && Outbound.lifeSafety(Outbound.Kind.SOS, me, null).exact == me, "SOS not exact")) },
    ) + listOf("sosSendExactLocation" to Outbound.Kind.SOS, "text911Info" to Outbound.Kind.TEXT_911_INFO, "meshSosExactLocation" to Outbound.Kind.MESH_SOS,
        "emergencyContactsExactLocation" to Outbound.Kind.EMERGENCY_CONTACT, "sealedFamilySharing" to null, "sendLocationToResponders" to Outbound.Kind.RESPONDER)
        .mapIndexed { i, (n, k) -> Drill("LT-${i + 1}", "$n defaults ON; OFF warns + logs (and is respected)", "") {
            val d = LifeSafety.default(n); LifeSafety.set(n, false)
            listOfNotNull(f(d, "default OFF"), f("life.$n" in Tunables.warnings, "no warning"), f(LifeSafety.audit.lastOrNull() == "$n=OFF", "no audit"),
                k?.let { f(Outbound.lifeSafety(it, me, null).exact == null, "OFF ignored") }) } } + listOf(
        Drill("OS-1", "one suspect feed does NOT flip the area to grid-down", "") { OfficialsSuspect.mark("nws", me, true, now)
            listOfNotNull(f(!GridDownArea.officialsDown(false, me), "flipped on one")) },
        Drill("OS-2", "two suspect feeds flip only that area; clearing one flips back", "") {
            OfficialsSuspect.mark("nws", me, true, now); OfficialsSuspect.mark("ipaws", me, true, now); val down = GridDownArea.officialsDown(false, me)
            val other = GridDownArea.officialsDown(false, LatLon(32.78, -96.80)); OfficialsSuspect.mark("ipaws", me, false, now)
            listOfNotNull(f(down, "not down"), f(!other, "other area down"), f(!GridDownArea.officialsDown(false, me), "stuck down")) },
        Drill("OS-3", "spoofed relayed alert (unsigned) -> unverified, not accepted; last good pack kept", "") {
            val ok = OfficialsSuspect.acceptPack("nws", "good", OfficialsSuspect.verify(OfficialsSuspect.Path.RELAYED, true, true))
            val bad = OfficialsSuspect.acceptPack("nws", "spoof", OfficialsSuspect.verify(OfficialsSuspect.Path.MESH, true, false))
            listOfNotNull(f(ok && !bad, "ok=$ok bad=$bad"), f(OfficialsSuspect.lastGoodPack["nws"] == "good", "pack replaced")) },
        Drill("OS-4", "direct TLS feed (NWS/IPAWS/USGS) is verified without our signature", "") {
            listOfNotNull(f(OfficialsSuspect.verify(OfficialsSuspect.Path.DIRECT_TLS, true, false) == OfficialsSuspect.Verdict.VERIFIED, "TLS feed blocked")) },
        Drill("OS-5", "officialsSuspectMinFeeds = 1 warns, kept (not clamped)", "") { CyberParams.officialsSuspectMinFeeds = 1
            listOfNotNull(f("cyber.officialsSuspectMinFeeds" in Tunables.warnings && CyberParams.officialsSuspectMinFeeds == 1, "clamped or silent")) },
        Drill("RP-1", "report from the home cell is rolled up to the area, never the home cell", "") {
            val c = Outbound.crowd(setOf(W), CyberStatus.DOWN, home, now, home); listOfNotNull(f(c.cell == null && c.fields["area"] != null, "home cell sent ${c.fields}")) },
        Drill("RP-2", "report payload = services/status/area/bucket only", "") {
            val c = Outbound.crowd(setOf(W, P), CyberStatus.DOWN, me, now, home); listOfNotNull(f(c.fields.keys == setOf("services", "status", "bucketMs", "cell"), "${c.fields.keys}")) },
        Drill("RP-3", "per-report No -> no agency copy; own report still kept on the phone (C3)", "") {
            val s = CyberReports.submit(setOf(W), CyberStatus.DOWN, me, now, home, perReportNoAgencies = true, officialsUp = true)!!
            listOfNotNull(f(s.agency == null, "agency sent"), f(CyberReports.mine.size == 1, "own report lost")) },
        Drill("RP-4", "officials up, own water+power -> WATCH cap (SKIPPY-CYB-1); grid-down >= officials-up", "") {
            CyberReports.submit(setOf(W, P), CyberStatus.DOWN, me, now, home, false, true)
            val up = CyberReports.localLevel(true, now); val down = CyberReports.localLevel(false, now)
            listOfNotNull(f(up == LaneFeed.CyberLevel.WATCH, "up=$up"), f(down.ordinal >= up.ordinal, "grid-down stricter: $down < $up")) },
        Drill("SET-1", "every new cyber setting at default, and out-of-range warns without clamping", "") {
            val d = listOf(CyberParams.serviceDownConfidence == 0.6, CyberParams.confirmMinCells == 3, CyberParams.confirmSpanMin == 10.0, !CyberParams.requirePhoneSelfTest,
                !CyberParams.smsFallback, CyberParams.gpsSuspectFixDetection, CyberParams.reportStatusDefault == CyberStatus.DOWN, CyberParams.declarationOnlyLevel == DeclarationLevel.ADVISORY,
                CyberParams.loneCriticalLevel == LaneFeed.CyberLevel.WATCH, CyberParams.officialsSuspectMinFeeds == 2, CyberParams.serviceWeights[W] == 1.0)
            CyberParams.serviceDownConfidence = 0.1; CyberParams.confirmSpanMin = 0.0
            listOfNotNull(f(d.all { it }, "defaults $d"), f(CyberParams.serviceDownConfidence == 0.1 && CyberParams.confirmSpanMin == 0.0, "clamped"),
                f("cyber.serviceDownConfidence" in Tunables.warnings && "cyber.confirmSpanMin" in Tunables.warnings, "no warn")) },
        Drill("SET-2", "gps check OFF and self-test required each warn (release defaults; Dev Options only)", "") { CyberParams.gpsSuspectFixDetection = false; CyberParams.requirePhoneSelfTest = true
            listOfNotNull(f("gps.suspectFixDetection" in Tunables.warnings && "cyber.requirePhoneSelfTest" in Tunables.warnings, "silent")) })

    @Test fun drills() {
        val rows = drills.map { d -> resetAll(); val fails = runCatching { d.check() }.getOrElse { listOf("threw $it") }
            val st = when { fails.isEmpty() && d.known.isEmpty() -> "PASS"; fails.isEmpty() -> "MISMATCH_RESOLVED"; d.known.isNotEmpty() -> "KNOWN_MISMATCH"; else -> "FAIL" }
            Triple(d, st, fails) }
        rows.forEach { (d, st, f) -> println("DRILL ${d.id} $st ${d.title}" + f.joinToString("") { " | $it" }) }
        println("DRILLS-CYBER-LS " + rows.groupingBy { it.second }.eachCount())
        val bad = rows.filter { it.second == "FAIL" }; assertTrue(bad.joinToString { "${it.first.id}: ${it.third}" }, bad.isEmpty()) }
}
