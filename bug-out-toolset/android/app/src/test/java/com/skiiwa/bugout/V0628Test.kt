package com.skiiwa.bugout

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** 0.6.28: Da Vinci REVIEW v0627 #1-#7, Saxon notes, crowd-report receiver + photo share action. DEFENSIVE ONLY. */
class V0628Test {
    @Before fun up() { AlertTreeParams.reset(); AbuseParams.reset(); CyberSettings.reset(); GridDownArea.reset(); CrowdIntake.reset(); CrowdReceiver.reset()
        MyPinIdleRoute.reset(); Tunables.warnings.clear(); AlertMapLayer.items.clear() }
    @After fun down() = up()
    private fun src(n: String) = java.io.File("src/main/java/com/skiiwa/bugout/$n").readText()
    private fun res(n: String) = java.io.File("src/main/res/drawable/$n").readText()
    private fun md5(f: java.io.File) = java.security.MessageDigest.getInstance("MD5").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
    private val me = LatLon(44.98, -93.27)

    // Da Vinci #1: nuclear flash red-orange, not amber
    @Test fun d1_radiationFlashRedOrange() { val x = res("enc_10_branch_radiation_blast.xml")
        listOf("blast_flash", "blast_rays").forEach { n -> assertTrue(n, Regex("name=\"$n\" android:fillColor=\"#D55E00\"").containsMatchIn(x)) }
        assertFalse(Regex("name=\"blast_[a-z]+\" android:fillColor=\"#E69F00\"").containsMatchIn(x)) }
    // Da Vinci #2: amber hazard-only for selected tab + disclaimer
    @Test fun d2_noAmberOnTabOrDisclaimer() { val m = src("MainActivity.kt")
        assertTrue(m.contains("color = if (sel) TC.accent else TC.ink2"))   // 0.6.60: themed tab; no theme accent is the hazard amber
        java.io.File("src/main/assets/themes").listFiles()!!.filter { it.name != "functional-locked.json" }.forEach { f ->
            assertNotEquals(f.name, UiInk.HAZARD_AMBER.uppercase(), org.json.JSONObject(f.readText()).getJSONObject("colors").getString("accent").uppercase()) }
        assertTrue(m.contains("Text(book.disclaimer, color = Color(android.graphics.Color.parseColor(UiInk.DISCLAIMER))"))
        assertNotEquals(UiInk.HAZARD_AMBER, UiInk.SELECTED_TAB); assertNotEquals(UiInk.HAZARD_AMBER, UiInk.DISCLAIMER)
        assertFalse(m.contains("Text(book.disclaimer, color = Color(0xFF")) }
    // Da Vinci #3: sheets get bottom padding = nav height
    @Test fun d3_sheetsClearNav() { val m = src("MainActivity.kt")
        assertTrue(m.contains("heightIn(min = Declutter.TAB_MIN_DP.dp)")); assertEquals(48, NavBar.HEIGHT_DP)   // 0.6.78: bar no longer mins on its own height
        assertTrue(Regex("NavBar\\.HEIGHT").findAll(m).count() >= 8); assertTrue(src("MyPlansScreen.kt").contains("bottom = 16.dp + NavBar.HEIGHT")) }
    // Da Vinci #4: distinct figures, the dog is a dog
    @Test fun d4_familyFigures() { val s = LegendKey.familySamples()
        assertEquals(listOf("adult", "kid", "dog", "adult-cant"), s.map { (m, c) -> Icons.avatarKey(m, c).removePrefix("avatar-") })
        assertTrue(s[2].first.isDog)
        val dir = java.io.File("src/main/res/drawable-nodpi"); assertNotEquals(md5(java.io.File(dir, "avatar_dog.png")), md5(java.io.File(dir, "avatar_adult.png"))) }
    // Da Vinci #5: crosswind cue + caption de-dup
    @Test fun d5_crosswindAndDedup() { val x = res("enc_10_escape.xml")
        assertFalse(x.contains("crosswind_wind_ref") || x.contains("crosswind_right_angle"))   // 0.6.29: removed (LIFE-SAFETY, Da Vinci)
        assertEquals("Go deep · Fallout", CaptionDedup.join(listOf("Go deep", "Fallout", "go deep ", "")))
        assertTrue(src("Art.kt").contains("CaptionDedup.join(")) }
    // Da Vinci #6: badges on a sample icon
    @Test fun d6_badgesOnSample() { val m = src("MainActivity.kt"); assertTrue(m.contains("neutral plain circle, not the trefoil")); assertFalse(m.contains("painterResource(LegendBadges.SAMPLE_BASE)")) }
    // Da Vinci #7: scenario icons wired, md5 verified
    @Test fun d7_scenarioIconsMd5() {
        mapOf("ic_scenario_earthquake.xml" to "c8c3db9d", "ic_scenario_nuclear.xml" to "966237f6", "ic_scenario_riots.xml" to "d1f47a16").forEach { (f, p) ->
            assertTrue(f, md5(java.io.File("src/main/res/drawable/$f")).startsWith(p)) }
        assertEquals(R.drawable.ic_scenario_earthquake, ScenarioIcons.icon(Scenario.EARTHQUAKE)); assertEquals(R.drawable.ic_scenario_nuclear, ScenarioIcons.icon(Scenario.NUCLEAR))
        assertEquals(R.drawable.ic_scenario_riots, ScenarioIcons.icon(Scenario.RIOTS)); assertEquals(R.drawable.ic_disaster_pandemic, ScenarioIcons.icon(Scenario.PANDEMIC)) }

    // Saxon
    @Test fun s1_routeSheetFooter() { val m = src("MainActivity.kt")
        assertTrue(m.contains("RouteSheet.footer(")); assertFalse(m.contains("Screen.ROUTE -> ListScreen(listOf(\"Engine:"))
        assertEquals("Engine: ok · offline · excludes: 2 verified closures", RouteSheet.footer("ok", 2)) }
    @Test fun s2_scaleBarInset() { assertTrue(ScaleBarInset.START_DP >= 16); assertTrue(src("MapView.kt").contains("ScaleBarInset.START_DP.dp")) }
    @Test fun s3_myPinIdleRouteDefaultOff() { val road = RoadRoute(listOf(me, LatLon(45.0, -93.2)), 5.0, 8.0, emptyList(), "Valhalla", emptyList(), false)
        assertFalse(MyPinIdleRoute.show); assertNull(MyPinIdleRoute.overlay(true, me, road))
        MyPinIdleRoute.show = true; assertNotNull(MyPinIdleRoute.overlay(true, me, road))
        assertNull(MyPinIdleRoute.overlay(false, me, road)); assertNull(MyPinIdleRoute.overlay(true, null, road)); assertNull(MyPinIdleRoute.overlay(true, me, null))
        assertTrue(MyPinIdleRoute.overlay(true, me, road)!!.dashed) }

    // Perseus: crowd-report receiver -> CrowdIntake
    private fun wire(id: String = "w1", rep: String = "k1", ts: Long = 1_000_000L, sev: Int = 5, lat: Double = 44.98, lng: Double = -93.27, extra: String = "") =
        """{"id":"$id","reporter":"$rep","tsMs":$ts,"severity":$sev,"lat":$lat,"lng":$lng,"text":"Tornado","hazardKind":"tornado"$extra}"""
    private fun hub(sent: MutableList<AlertDecision>) = AlertHub(FeedMode()) { sent += it }
    @Test fun r1_malformedAndTooBigRejected() { val h = hub(mutableListOf())
        assertEquals(CrowdReceiver.Rejected.MALFORMED, CrowdReceiver.receive("not json", me, 1_000_000L, h).rejected)
        assertEquals(CrowdReceiver.Rejected.MALFORMED, CrowdReceiver.receive(wire(sev = 9), me, 1_000_000L, h).rejected)
        assertEquals(CrowdReceiver.Rejected.MALFORMED, CrowdReceiver.receive(wire(lat = 123.0), me, 1_000_000L, h).rejected)
        CrowdReceiver.maxPayloadBytes = 100
        assertEquals(CrowdReceiver.Rejected.TOO_BIG, CrowdReceiver.receive(wire(), me, 1_000_000L, h).rejected)
        assertTrue(Tunables.warnings.containsKey("crowd.maxPayloadBytes")); assertEquals(100, CrowdReceiver.maxPayloadBytes) }   // warns, not clamped
    @Test fun r2_wireCannotClaimTrust() { val sent = mutableListOf<AlertDecision>(); GridDownArea.markSuspect(me)
        val v = CrowdReceiver.receive(wire(extra = ""","record":{"confirmed":99},"reporterLevel":"FEMA","verification":"TIER1","highThreat":true"""), me, 1_000_000L, hub(sent))
        assertNull(v.rejected); assertNotEquals(CrowdIntake.Verdict.PUSHED, v.verdict); assertTrue(sent.isEmpty()) }
    @Test fun r3_revokedAndReplayGoThroughIntake() { val h = hub(mutableListOf())
        CrowdReceiver.revoked += "bad"
        assertEquals(CrowdIntake.Verdict.NOT_ALLOWED, CrowdReceiver.receive(wire(id = "x", rep = "bad"), me, 1_000_000L, h).verdict)
        CrowdReceiver.records["k1"] = TrackRecord(10, 0)
        val first = CrowdReceiver.receive(wire(id = "d"), me, 1_000_000L, h).verdict
        assertNotEquals(CrowdIntake.Verdict.REPLAY, first)
        assertEquals(CrowdIntake.Verdict.REPLAY, CrowdReceiver.receive(wire(id = "d"), me, 1_000_001L, h).verdict)
        assertTrue(CrowdIntake.log.any { it.startsWith("x bad") }) }
    @Test fun r4_localTrustPushesInGridDown() { val sent = mutableListOf<AlertDecision>(); GridDownArea.markSuspect(me)
        CrowdReceiver.records["k1"] = TrackRecord(10, 0); CrowdReceiver.history["k1"] = (1..5).map { AbuseGuard.Confirm("c$it", 1.0, true) }
        val v = CrowdReceiver.receive(wire(id = "ok28"), me, 1_000_000L, hub(sent)).verdict
        assertTrue(v == CrowdIntake.Verdict.SHOWN || v == CrowdIntake.Verdict.PUSHED || v == CrowdIntake.Verdict.NO_ALERT) }
    @Test fun r5_noTransportYet() { assertFalse(CrowdReceiver.start { me }); var n = 0
        CrowdReceiver.transport = CrowdReceiver.Transport { cb -> n++; cb(wire(id = "t")) }; assertTrue(CrowdReceiver.start { me }); assertEquals(1, n)
        assertTrue(CrowdIntake.log.any { it.startsWith("t ") }) }
    @Test fun r6_onlyReceiverCallsIntakeFromWire() { val m = src("CrowdReceiver.kt"); assertTrue(m.contains("CrowdIntake.intake(r, me, nowMs, hub)"))
        assertFalse(m.contains("AlertLogicTree.run(")); assertFalse(m.contains("pushThreat(")) }

    // Perseus: photo share action through the single path
    @Test fun p1_actionUsesOutboxOnly() { val v = src("CrowdReceiver.kt"); val body = v.substringAfter("object PhotoShareAction").substringBefore("\n}\n")
        assertTrue(body.contains("PhotoOutbox.share(")); assertFalse(body.contains("PhotoShare.prepare")); assertFalse(body.contains(".upload("))
        assertFalse(v.contains("uploader")); assertTrue(src("MainActivity.kt").contains("PhotoShareAction.fromUri(")) }
    @Test fun p2_actionNeverSendsWithoutConsent() = kotlinx.coroutines.runBlocking { val c0 = PhotoShare.consentShown
        try { PhotoShare.consentShown = false
            assertEquals(PhotoState.OFF, PhotoShareAction.share(byteArrayOf(0xFF.toByte(), 0xD8.toByte()), me, false, "a").state)
            assertEquals(PhotoState.OFF, PhotoShareAction.share(byteArrayOf(0xFF.toByte(), 0xD8.toByte()), me, true, "b").state)
        } finally { PhotoShare.consentShown = c0 } }
    @Test fun p3_statusIsHonest() { assertTrue(PhotoShareAction.status(SharedPhoto("x", PhotoState.SENT)).contains("stayed on this phone"))
        assertTrue(PhotoShareAction.status(SharedPhoto("x", PhotoState.HELD)).contains("Nothing was shared")) }
}
