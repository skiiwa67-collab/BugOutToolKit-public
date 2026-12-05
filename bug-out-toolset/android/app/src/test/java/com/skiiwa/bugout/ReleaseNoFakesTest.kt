package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 0.6.87 no-fakes audit: release with Demo off never runs a sample/stand-in (mock-data-hunt 2026-10-24 RISK items 1-6). */
class ReleaseNoFakesTest {
    private fun src(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
    private val ma by lazy { src("MainActivity.kt") }
    private val me = LatLon(10.0, 10.0)   // synthetic point, not a real place
    private val eng = object : RoadEngine { override val name = "stub"
        override fun route(r: RouteReq): RoadRoute? = null
        override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?): List<List<Double?>>? = null }

    @Test fun gateNeedsDebugAndDemo() {
        assertFalse(Fakes.on(debug = false, demo = true)); assertFalse(Fakes.on(debug = false, demo = false))
        assertFalse(Fakes.on(debug = true, demo = false)); assertTrue(Fakes.on(debug = true, demo = true))
    }
    // #1 the seeded sample profile is gone (0.6.97 H0-1): Destination.profile is the real Home / Work in every build
    @Test fun item1_realHomeWins_noSampleInRelease() {
        val h = LatLon(10.001, 10.001)
        val p = Destination.profile(h, null)
        assertEquals(h, p.home); assertNull(p.work)
        val d = DemoMode.on; try { DemoMode.on = true; Destination.profile(null, null).let { assertNull(it.home); assertNull(it.work) } } finally { DemoMode.on = d }   // sample-data switch on, no saved home
        assertTrue(ma.contains("Destination.choose(engine, fromK, tier, profile,"))
    }
    @Test fun item1_noHome_skipsHomeAndJob_andPrompts() {
        val p = Destination.profile(null, null)
        assertEquals(listOf(Destination.Kind.FAMILY_MEET, Destination.Kind.SAFE_OUTSIDE, Destination.Kind.NEAREST_SAFE), Destination.kinds(p))
        assertNull(Destination.choose(eng, me, TravelMode.SEMI, p, emptyList(), emptyList(), emptyList(), false, forced = Destination.Kind.HOME))
        assertNull(Destination.choose(eng, me, TravelMode.SEMI, p, emptyList(), emptyList(), emptyList(), false, forced = Destination.Kind.JOB_SITE))
        assertTrue(ma.contains("if (profile.home == null) Text(Fakes.HOME_UNSET"))
        assertTrue(ma.contains("Destination.kinds(profile)"))
    }
    @Test fun item1_realHomeNearby_choosesHome() {
        val p = Destination.profile(me, null)
        val c = Destination.choose(eng, me, TravelMode.ENGINE, p, emptyList(), emptyList(), emptyList(), false)
        assertEquals(Destination.Kind.HOME, c?.kind); assertEquals(me, c?.target?.at)
    }
    // #2 sample authority routes
    @Test fun item2_sampleAuthorityRoutesGated() {
        assertTrue(ma.contains("LaunchedEffect(Unit) { if (Fakes.on()) SeedRepository.routes().filter { it.id != \"D\" }"))
        assertTrue(ma.contains("if (authDefaults.isNotEmpty()) Text(if (Fakes.on()) \"Authority defaults (signed, SAMPLE key)\""))
    }
    // #3 seed gear inventory (feeds hasFuel)
    @Test fun item3_seedInventoryGated() { assertTrue(ma.contains("apply { if (Fakes.on()) SeedRepository.items().filter { it.owner == \"me\" }")) }
    // #4 seed gear clusters on the map
    @Test fun item4_mapClustersGated() { assertTrue(src("MapView.kt").contains("FeatureCollection.fromFeatures((if (Fakes.on()) repo.items() else emptyList())")) }
    // #5 demo relay + fake inbound reply
    @Test fun item5_demoRelayGated() {
        assertTrue(ma.contains("if (Fakes.on() && th.msgs.isNotEmpty()) Row("))
        val i = ma.indexOf("\"OK, heading to meet point\""); val g = ma.lastIndexOf("Fakes.on()", i)
        assertTrue(i > 0 && g > 0 && i - g < 1500)
    }
    // #6 sample family key in the vault
    @Test fun item6_sampleFamilyKeyGated() { val v = src("VaultUi.kt")
        assertTrue(v.contains("if (sealFamily && Fakes.on()) familyPub() else null"))
        assertTrue(v.contains("if (Fakes.on()) Row(verticalAlignment = Alignment.CenterVertically) { T(\"Also seal backup to Dad (Tom)'s family key (SAMPLE key)\""))
        assertTrue(v.contains("else T(Fakes.FAMILY_KEY_UNSET"))
    }
    @Test fun gateIsDebugAndDemo_inSource() { val f = src("NoFakes.kt"); assertTrue(f.contains("BuildConfig.DEBUG") && f.contains("DemoMode.on") && f.contains("debug && demo")) }
}
