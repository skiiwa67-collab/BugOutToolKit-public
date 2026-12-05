package com.skiiwa.bugout
import org.junit.Assert.assertEquals
import org.junit.Test
class DataTest {
    @Test fun sixSeedItemsFormThreeClusters() {
        assertEquals(6, SeedRepository.items().size)
        assertEquals(listOf(2, 2, 2), SeedRepository.clusters().map { it.items.size })
    }
    @Test fun simulated911ReachesBugOut() {
        assertEquals(Phase.BUG_OUT, next(next(Phase.NORMAL, true), true))
    }
    @Test fun centerPrefersGpsThenHomeThenDfw() {
        val g = LatLon(1.0, 2.0); val h = LatLon(3.0, 4.0)
        assertEquals(g, mapCenter(g, h)); assertEquals(h, mapCenter(null, h)); assertEquals(Dfw.CENTER, mapCenter(null, null))
    }
}
class ReachTest {
    @Test fun terrellNotReachableOnFootFromLoop820() {
        val loop820 = LatLon(32.7555, -97.2100); val terrell = Hotspot("fire", "Terrell", LatLon(32.7360, -96.2750), "t")
        assertEquals(false, reach(loop820, terrell, TravelMode.FOOT).ok)
        assertEquals(true, reach(loop820, Hotspot("x", "near", LatLon(32.76, -97.20), "t"), TravelMode.FOOT).ok)
    }
}
class InventoryParseTest {
    @Test fun jugAndChips() {
        assertEquals(listOf(InvItem("jug of water", 1), InvItem("potato chips", 1)), parseInventory("a jug of water and some potato chips"))
        assertEquals(listOf(InvItem("batteries", 4)), parseInventory("4 batteries"))
        assertEquals(listOf(InvItem("thing", 1)), parseInventory("thing"))
    }
}
class FeatureMenuTest {
    @Test fun bridgeMenuAndReports() {
        val p = com.google.gson.JsonObject().apply { addProperty("is_bridge", true); addProperty("name", "Margaret Hunt Hill Bridge") }
        val m = FeatureMenus.match(listOf(p), LatLon(32.78, -96.82))!!
        assertEquals("Bridge: Margaret Hunt Hill Bridge", m.title); assertEquals(listOf("Down", "Damaged", "Clear"), m.options)
        val down = Report(m.target, "Down", "me", "A0", 1, m.at); val clear = down.copy(status = "Clear", timeMs = 2)
        assertEquals(1, FeatureMenus.activeHazards(listOf(down)).size); assertEquals(0, FeatureMenus.activeHazards(listOf(down, clear)).size)
    }
}
class PresenceTest {
    @Test fun fireStationPresence() {
        val p = com.google.gson.JsonObject().apply { addProperty("hotspot", "1"); addProperty("cat", "fire"); addProperty("name", "Station 4"); addProperty("lat", 32.78); addProperty("lng", -96.80) }
        val m = FeatureMenus.match(listOf(p), LatLon(0.0, 0.0))!!
        assertEquals("hotspot", m.kind); assertEquals("Firefighters present", staffLabelFor(m.cat))
        assertEquals(1, autoPhonesNear(m.at, LatLon(32.7801, -96.8001))); assertEquals(0, autoPhonesNear(m.at, null))
        val r = Report(m.target, PRESENCE, "me", "A0", System.currentTimeMillis(), m.at, 3, 0, "Firefighters present", "")
        assertEquals(null, r.hazard)
        val sum = presenceSummary(r); assert(sum.contains("Firefighters present: 0") && !sum.lowercase().contains("abandon"))
    }
}
class UnitsTest {
    @Test fun usCustomary() {
        assertEquals("water 1.06 qt (0.26 gal)", Us.convertText("water liter"))
        assertEquals("rice 4.41 lb", Us.convertText("rice 2 kg"))
        assertEquals("98.6 °F", Us.convertText("37 °C"))
        assertEquals("Water 5.28 gal", Us.convertText("Water 20L"))
        assertEquals("1.0 mi", Us.dist(1.609)); assertEquals("328 ft", Us.dist(0.1))
        assertEquals(listOf(InvItem("jug of water 1.06 qt (0.26 gal)", 1)), parseInventory("a jug of water 1 liter"))
    }
}
class AuthorityTest {
    @Test fun neverHardLockedAndAudited() {
        val log = AuditLog()
        for (a in AuthorityTier.entries) for (t in AuthorityTier.entries) assertEquals(true, log.canOverride(a, t))
        val o = log.override("Lee", AuthorityTier.CIVILIAN, "Route A GO", AuthorityTier.FEMA_IC, LatLon(32.7, -96.8), "bridge visibly down", 1000L)
        assertEquals(1, log.all.size); assertEquals("Lee", o.who); assertEquals(AuthorityTier.FEMA_IC, o.overriddenAuthority)
        assertEquals("bridge visibly down", o.reason); assertEquals(1000L, o.timeMs)
    }
    @Test fun priorityOrdersQueueButNeverExclusive() {
        val d = listOf(SyncDelta("Report", "1", "upsert", "", AuthorityTier.CIVILIAN, 1, "a"),
            SyncDelta("Report", "2", "upsert", "", AuthorityTier.FEMA_IC, 2, "b"),
            SyncDelta("Report", "3", "upsert", "", AuthorityTier.FIRE_EMS, 3, "c"))
        assertEquals(listOf("2", "3", "1"), SyncQueue.order(d).map { it.entityId })
        val sh = SyncQueue.bandwidthShares(d)
        assertEquals(1.0, sh.values.sum(), 1e-9)
        assert(sh.values.all { it >= 0.15 && it < 1.0 }); assert(sh[AuthorityTier.FEMA_IC]!! > sh[AuthorityTier.CIVILIAN]!!)
    }
    @Test fun reportAndDeltaCarryTierAndPriority() {
        val r = Report("Bridge: X", "Down", "Engine 12", "A3", 5, LatLon(0.0, 0.0), authority = AuthorityTier.FIRE_EMS)
        assertEquals(2, r.priority)
        val dl = SyncQueue.fromReport(r, "phone"); assertEquals(AuthorityTier.FIRE_EMS, dl.authority); assertEquals(2, dl.priority)
    }
}
class ReunionTest {
    private val a = LatLon(32.7767, -96.7970); private val b = LatLon(32.7767, -96.8500)
    private val bridge = Hazard("Bridge: Commerce St (Down)", LatLon(32.7767, -96.8230), 0.3)
    @Test fun blockedSaysWhy() {
        val r = Reunion.check(a, b, TravelMode.BIKE, listOf(bridge), hasFuel = true)
        assertEquals(false, r.ok); assertEquals(listOf("Bridge down: Commerce St"), r.reasons)
        val road = Reunion.check(a, b, TravelMode.BIKE, listOf(Hazard("I-30/I-35E Mixmaster (sample: quake damage)", LatLon(32.7767, -96.8230), 0.3)), true)
        assertEquals("Road damaged: I-30/I-35E Mixmaster", road.reasons.single())
    }
    @Test fun footAndFuel() {
        val far = SampleFamily.members.first { it.name.startsWith("Noah") }.at
        val foot = Reunion.check(Dfw.SUNDANCE, far, TravelMode.FOOT, emptyList(), hasFuel = false)
        assert(foot.reasons.single().startsWith("Not reachable on foot"))
        val eng = Reunion.check(a, LatLon(32.80, -96.80), TravelMode.ENGINE, emptyList(), hasFuel = false)
        assertEquals(listOf("No fuel"), eng.reasons); assert(eng.alternative!!.startsWith("Go by bike"))
    }
    @Test fun meetPointAvoidsHazard() {
        val hot = listOf(Hotspot("community", "Across bridge", LatLon(32.7767, -96.8230), "t"), Hotspot("fire", "Station north", LatLon(32.7900, -96.8235), "t"))
        val r = Reunion.check(a, b, TravelMode.BIKE, listOf(bridge), true, hot)
        assertEquals("Station north", r.meetPoint?.name)
    }
    @Test fun reunionOverrideIsLogged() {
        val log = AuditLog()
        log.override("me", AuthorityTier.CIVILIAN, "Reunion route to Mia overrides authority routing", AuthorityTier.FEMA_IC, a, "parent reunion priority")
        assertEquals(AuthorityTier.FEMA_IC, log.all.single().overriddenAuthority)
    }
    @Test fun familyLinesDefaultOnForLoggedIn() { assert(SampleFamily.members.all { it.loggedIn }); assertEquals(5, SampleFamily.members.map { it.place }.distinct().size); assert(SampleFamily.members.any { it.isDog }) }
}

class FamilyMapTest {
    @Test fun rerouteAroundBlock() {
        val a = LatLon(32.7767, -96.7970); val h = LatLon(32.7767, -96.8500); val z = Hazard("Bridge: Commerce St (Down)", LatLon(32.7767, -96.8230), 0.3)
        var seen: RouteReq? = null
        val eng = object : RoadEngine {   // stand-in for Valhalla: records the request, returns a road path
            override val name = "Valhalla"
            override fun route(r: RouteReq): RoadRoute { seen = r; return RoadRoute(listOf(a, LatLon(32.79, -96.82), h), 6.0, 20.0, listOf(Step("Bike north", 6.0, 20.0)), "Valhalla", r.excludes.map { it.name }, false) }
            override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) = null
        }
        val r = Router.home(a, h, TravelMode.BIKE, listOf(z), eng)
        assertEquals(listOf(z), seen!!.excludes); assertEquals(listOf("Commerce St"), r.rerouted); assert(!r.estimate)
        assert(r.path.zipWithNext().none { (p, q) -> crossesHazard(p, q, z) })
        assert(r.status().startsWith("En route · rerouted around Commerce St"))
    }
    @Test fun modeChangesTime() {
        val a = LatLon(32.7767, -96.7970); val h = LatLon(32.90, -96.80)
        assert(Router.home(a, h, TravelMode.FOOT, emptyList()).min > Router.home(a, h, TravelMode.ENGINE, emptyList()).min)
        assertEquals(false, Router.home(Dfw.SUNDANCE, LatLon(33.045, -96.728), TravelMode.FOOT, emptyList()).makesIt)
    }
    @Test fun twoWayAndLocationFirstKidsFirst() {
        val all = listOf(ME_ID) + SampleFamily.members.map { it.name }
        assert(ME_ID in FamilySync.visibleTo("Mia (child)", all))
        val msg = SyncDelta("Message", "1", "append", "hi", AuthorityTier.FEMA_IC, 1, ME_ID)
        val lee = FamilySync.locationDelta(LocationShare("Mom (Ruth)", Dfw.SUNDANCE, 2, false))
        val mia = FamilySync.locationDelta(LocationShare("Mia (child)", Dfw.CENTER, 3, true))
        assertEquals(listOf("Mia (child)", "Mom (Ruth)", "1"), FamilySync.order(listOf(msg, lee, mia), setOf("Mia (child)")).map { it.entityId })
        assertEquals("Mia (child)", SampleFamily.ordered(SampleFamily.members).first().name)
    }
    @Test fun storeForward() {
        val sf = StoreForward(); sf.enqueue(SyncDelta("Message", "1", "append", "x", AuthorityTier.CIVILIAN, 1, ME_ID))
        assert(sf.status().startsWith("Last check-in: never · 1 waiting to send"))
        assertEquals(1, sf.contact("mesh", now = 0).size); assertEquals(1, sf.queued); assert(sf.status().contains("via mesh"))
    }
}
class HotspotFilterTest {
    @Test fun onlyNearRoutes() {
        val route = listOf(LatLon(32.7767, -96.80), LatLon(32.7767, -96.70))
        val near = Hotspot("fire", "near", LatLon(32.7800, -96.75), "t")          // ~0.23 mi off
        val far = Hotspot("fire", "Forest Hill", LatLon(32.6720, -97.2690), "t")   // not on the way
        val edge = Hotspot("fire", "edge", LatLon(32.7767 + 0.0080, -96.75), "t")  // ~0.55 mi off
        assertEquals(listOf("near"), HotspotFilter.nearRoutes(listOf(near, far, edge), listOf(route)).map { it.name })
        assertEquals(0, HotspotFilter.nearRoutes(listOf(near), emptyList()).size)
        assertEquals(2, HotspotFilter.nearRoutes(listOf(near, edge), listOf(route), maxKm = 1.0).size)
    }
}
class V3ArtTest {
    @Test fun aTierLabelsAndPalette() {
        assertEquals("A3 emergency vehicle", ATier.label("A3")); assertEquals("A5 incident command", ATier.label("A5"))
        assertEquals(15, Palette.P.size); assert(Hotspots.LABELS.keys.all { Palette.CAT.containsKey(it) })
        assertEquals("avatar-kid-cant", Icons.avatarKey(SampleFamily.members[0], true))
    }
}
class PresenceFilterTest {
    private val route = listOf(LatLon(32.78, -96.80), LatLon(32.78, -96.70))
    private val onSt = Hotspot("fire", "Station On", LatLon(32.781, -96.75), "t")
    private val offSt = Hotspot("fire", "Station Off", LatLon(32.90, -96.75), "t")
    private val offEmpty = Hotspot("fire", "Station Off2", LatLon(32.91, -96.75), "t")
    private val other = Hotspot("school", "School On", LatLon(32.7805, -96.74), "t")
    private fun pres(t: String, n: Int, ms: Long) = Report(t, PRESENCE, "ping", "A4", ms, LatLon(0.0, 0.0), staffing = n)
    @Test fun offRouteStaffedStationShows() {
        val on = HotspotFilter.nearRoutes(listOf(onSt, offSt, offEmpty, other), listOf(route))
        val r = HotspotFilter.withPresence(listOf(onSt, offSt, offEmpty, other), on, listOf(pres("Station Off", 3, 2), pres("Station Off2", 0, 2), pres("Station Off2", 2, 1)))
        assert(offSt in r); assert(offEmpty !in r)   // latest report wins
    }
    @Test fun onRouteEmptyStationDemotedNotHidden() {
        val on = HotspotFilter.nearRoutes(listOf(onSt, other), listOf(route))
        val r = HotspotFilter.withPresence(listOf(onSt, other), on, listOf(pres("Station On", 0, 5)))
        assertEquals(listOf(other, onSt), r)
    }
}
class AgeBadgeTest {
    @Test fun oldBadgesKeepAge() {
        assertEquals("3m", ageLabel(0, 3 * 60_000L)); assertEquals("1h", ageLabel(0, 60 * 60_000L)); assertEquals("5h", ageLabel(0, 5 * 3_600_000L))
    }
}
class FamilyMessageTest {
    @Test fun queuedThenRelayedThenReplied() {
        val sf = StoreForward(); val th = MessageThread("Mom (Ruth)")
        val m = th.send("Where are you?", sf, 1000)
        assertEquals(MsgStatus.QUEUED, th.msgs.single().status); assertEquals(1, sf.queued)   // offline: waits in the shared queue
        th.relayed(sf.contact("fire truck", now = 2000), "fire truck")
        assertEquals(MsgStatus.RELAYED, th.msgs.first { it.id == m.id }.status); assertEquals("fire truck", th.msgs.first().via); assertEquals(1, sf.queued)   // kept until end-to-end ack
        th.receive("At Lake Rd, OK", m.id, sf, 3000); assertEquals(0, sf.queued)
        assertEquals(MsgStatus.REPLIED, th.msgs.first { it.id == m.id }.status); assertEquals(2, th.msgs.size)
    }
    @Test fun noRelayStaysQueuedAndSharesQueueWithLocation() {
        val sf = StoreForward(); val th = MessageThread("Mom")
        sf.enqueue(FamilySync.locationDelta(LocationShare(ME_ID, LatLon(0.0, 0.0), 1, false)))
        th.send("hi", sf, 5); th.receive("early?", null, sf, 6)
        assertEquals(MsgStatus.QUEUED, th.msgs.first().status); assertEquals(2, sf.queued)
        assertEquals("Location", sf.contact("phone").first().entity)   // location still goes first
    }
}
class LastUpdatedTest {
    @Test fun stampUsesLatestLocationOrMessage() {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val m = FamilyMember("Mom", FamilyRole.PARENT, LatLon(0.0, 0.0), "x", lastSeenMs = 10 * 3_600_000L + 24 * 60_000L)
        assertEquals("10:24", clockLabel(lastUpdatedMs(m, null), utc))
        val th = MessageThread("Mom"); th.receive("ok", null, null, 11 * 3_600_000L + 5 * 60_000L)
        assertEquals("11:05", clockLabel(lastUpdatedMs(m, th), utc))
    }
}

class AuditFixesTest {
    private val now = 10_000_000L
    private fun rep(src: String, tier: String) = Report("Bridge $src$tier", "Down", src, tier, now, LatLon(32.78, -96.80))
    @Test fun ignoreMyReportsDropsOnlyMineNeverA3Plus() {   // audit #3
        val all = listOf(rep("me", "A0"), rep("me", "A3"), rep("neighbor", "A0"), rep("fire", "A4"), rep("ic", "A5"))
        val kept = FeatureMenus.withoutMyReports(all).map { it.target }
        assertEquals(listOf("Bridge meA3", "Bridge neighborA0", "Bridge fireA4", "Bridge icA5"), kept)
        assertEquals(4, FeatureMenus.activeHazards(FeatureMenus.withoutMyReports(all)).size)
    }
    @Test fun relayHandoffKeepsUntilAckAndRetries() {   // audit #5
        val sf = StoreForward(); val th = MessageThread("Mia (child)"); val m = th.send("hi", sf, 1)
        sf.contact("phone"); sf.contact("fire truck")      // relay died mid-handoff, retried
        assertEquals(1, sf.queued); assertEquals(2, sf.attempts(m.id))
        th.acked(m.id, sf); assertEquals(0, sf.queued); assertEquals(MsgStatus.DELIVERED, th.msgs.single().status)
    }
    @Test fun repliedOnlyViaInReplyTo() {   // audit #6
        val sf = StoreForward(); val th = MessageThread("Mom (Ruth)")
        val a = th.send("Where?", sf, 1); val b = th.send("Bring water", sf, 2); th.relayed(sf.contact("phone"), "phone")
        th.receive("unrelated hello", null, sf, 3)
        assertEquals(listOf(MsgStatus.RELAYED, MsgStatus.RELAYED), th.msgs.filter { it.from == ME_ID }.map { it.status })
        th.receive("At Lake Rd", a.id, sf, 4)
        assertEquals(MsgStatus.REPLIED, th.msgs.first { it.id == a.id }.status); assertEquals(MsgStatus.RELAYED, th.msgs.first { it.id == b.id }.status)
    }
    @Test fun uuidsAndSosOutranksLocation() {   // audit #8
        val sf = StoreForward(); val th = MessageThread("x")
        val ids = (1..200).map { th.send("m", sf, 5).id }.toSet(); assertEquals(200, ids.size)
        val loc = FamilySync.locationDelta(LocationShare("Mia (child)", LatLon(0.0, 0.0), 1, true))
        val sos = SyncDelta("SOS", newId(), "append", "help", AuthorityTier.CIVILIAN, 9, ME_ID)
        assertEquals(listOf("SOS", "Location"), FamilySync.order(listOf(loc, sos), setOf("Mia (child)")).map { it.entity })
        val log = AuditLog(); assert(log.override("a", AuthorityTier.CIVILIAN, "x").id != log.override("a", AuthorityTier.CIVILIAN, "x").id)
    }
    @Test fun canOverrideEveryPairIsAcceptedAndLogged() {
        val log = AuditLog()
        for (actor in AuthorityTier.entries) for (target in AuthorityTier.entries) {
            assertEquals(true, log.canOverride(actor, target))
            val o = log.override("p-$actor", actor, "route change", target, LatLon(1.0, 2.0), "reason", 7)
            assertEquals(actor, o.authority); assertEquals(target, o.overriddenAuthority); assertEquals("reason", o.reason)
        }
        assertEquals(9, log.all.size); assertEquals(9, log.all.map { it.id }.toSet().size)   // never rejected, every one recorded, unique ids
        assertEquals(AuthorityTier.FEMA_IC, log.all.first { it.authority == AuthorityTier.CIVILIAN && it.overriddenAuthority == AuthorityTier.FEMA_IC }.overriddenAuthority)
    }
}
class FreshnessTest {
    @Test fun compactAndOldest() {
        assertEquals("now", DataAge.compact(30_000)); assertEquals("5m", DataAge.compact(5 * 60_000L)); assertEquals("2h", DataAge.compact(2 * 3_600_000L)); assertEquals("3d", DataAge.compact(3 * 86_400_000L))
        assertEquals("10m", DataAge.oldest(listOf(null, 99 * 60_000L, 90 * 60_000L), 100 * 60_000L)); assertEquals("—", DataAge.oldest(emptyList()))
    }
    @Test fun rankingAndLowPower() {
        val h = listOf(Hotspot("church", "c", LatLon(0.0, 0.0), "t"), Hotspot("water", "w", LatLon(0.0, 0.0), "t"), Hotspot("hospital", "h", LatLon(0.0, 0.0), "t"))
        assertEquals(listOf("h", "w", "c"), LayerRank.rank(h).map { it.name })
        assert(PowerPlan.auto(15, false)); assert(!PowerPlan.auto(80, false)); assert(PowerPlan.auto(80, true))
        assert(PowerPlan.LOW.gpsIntervalMs > PowerPlan.NORMAL.gpsIntervalMs && PowerPlan.LOW.maxFps < PowerPlan.NORMAL.maxFps)
        assertEquals(60, PowerPlan.LOW.cap(List(500) { h[0] }).size)
    }
}
class LogicHolesTest {
    private val now = 100 * 60_000L
    private val at = LatLon(32.7874, -96.8232)
    @Test fun lowerTierClearCannotEraseHigherTierDown() {
        val down = Report("Bridge: X", "Down", "fire", "A4", now - 10 * 60_000L, at)
        val clear = Report("Bridge: X", "Clear", "kid", "A0", now - 60_000L, at)
        assertEquals(1, FeatureMenus.activeHazards(listOf(down, clear), now).size)
        assert(FeatureMenus.conflicts(listOf(down, clear), now).single().contains("kept Down"))
        val clearA5 = Report("Bridge: X", "Clear", "ic", "A5", now - 60_000L, at)
        assertEquals(0, FeatureMenus.activeHazards(listOf(down, clearA5), now).size)
    }
    @Test fun futureTimestampIsNotFresh() {
        val down = Report("Bridge: X", "Down", "fire", "A2", now - 10 * 60_000L, at)
        val skewed = Report("Bridge: X", "Clear", "kid", "A2", now + 2 * 3_600_000L, at)   // phone 2 h fast
        assertEquals(1, FeatureMenus.activeHazards(listOf(down, skewed), now).size)
        assert(FeatureMenus.conflicts(listOf(down, skewed), now).single().contains("clock skew"))
        assertEquals(0, skewed.ageMin(now))
    }
    @Test fun routeStateIsComputed() {
        val a = SeedRepository.routes().first { it.id == "A" }
        assertEquals(RouteState.GO_VETTED, RouteVetting.evaluate(a, emptyList()).state)
        val onA = Hazard("Collapse", a.path[2], 0.4, now)
        assertEquals(RouteState.BLOCKED, RouteVetting.evaluate(a, listOf(onA)).state)
        val c = SeedRepository.routes().first { it.id == "C" }
        assertEquals(RouteState.BLOCKED, RouteVetting.evaluate(c, emptyList()).state)   // a ground BLOCKED is never upgraded
    }
    @Test fun fallbackRouteIsLabeledEstimateAndStillCrosses() {
        val from = LatLon(32.70, -96.90); val home = LatLon(32.70, -96.70)
        val r = Router.home(from, home, TravelMode.ENGINE, listOf(Hazard("Z1", LatLon(32.70, -96.80), 1.0)))
        assert(r.estimate); assert(!r.clear); assert(!r.makesIt); assert(r.status().contains("ESTIMATE"))
    }
    @Test fun suggestionsSpreadAcrossDevices() {
        val rs = (1..3).map { Reach(Hotspot("rec", "S$it", LatLon(0.0, 0.0), "t"), it.toDouble(), it * 5.0, true) }
        val picks = (1..60).map { Hotspots.spread(rs, "device-$it")!!.h.name }.toSet()
        assertEquals(setOf("S1", "S2", "S3"), picks)
        assertEquals(null, Hotspots.spread(emptyList(), "x"))
    }
    @Test fun sewageNotWaterAndGasMaskNotFuel() {
        assertEquals("sewage", Hotspots.recat("water", "Bachman Lift Station")); assertEquals("sewage", Hotspots.recat("water", "Wastewater pump"))
        assertEquals("water", Hotspots.recat("water", "East Side Pump Station"))
        assert(!isFuel("Gas mask")); assert(!isFuel("gas masks (2)")); assert(isFuel("Gas can 5 gal")); assert(isFuel("Gasoline")); assert(isFuel("diesel")); assert(isFuel("gas"))
    }
    @Test fun staleGpsAndDrillScope() {
        val f = GpsFix(LatLon(0.0, 0.0), 0); assert(f.stale(GpsFix.STALE_MS + 1)); assert(!f.stale(60_000))
        val real = Report("Bridge: X", "Down", "me", "A0", now, at); val drill = real.copy(drill = true)
        assertEquals(listOf(real), FeatureMenus.scoped(listOf(real, drill), false)); assertEquals(listOf(drill), FeatureMenus.scoped(listOf(real, drill), true))
        assertEquals(true, SyncQueue.fromReport(drill, "me").drill)
    }
}

class RoadRoutingTest {
    private fun proof(name: String) = java.io.File("src/test/resources/$name").readText()
    @Test fun parsesValhallaProofRoute() {
        val r = ValhallaJson.parseRoute(proof("proof_pedestrian.json"), listOf("X"))!!
        assertEquals(52.0, r.km, 0.1); assertEquals(613.0, r.min, 1.0)
        assert(r.path.size > 100); assert(r.steps.first().text.startsWith("Walk west"))
        val first = r.path.first(); assertEquals(32.7767, first.lat, 0.01); assertEquals(-96.797, first.lng, 0.01)
        assert(!r.estimate); assertEquals("Valhalla", r.engine)
    }
    @Test fun requestCarriesModeExcludesAndThrough() {
        val req = org.json.JSONObject(ValhallaJson.routeRequest(RouteReq(listOf(LatLon(32.7, -96.8), LatLon(32.72, -96.9), LatLon(32.75, -97.3)), TravelMode.ENGINE,
            listOf(Hazard("Bridge down", LatLon(32.78, -96.82), 0.35)))))
        assertEquals("auto", req.getString("costing"))
        assertEquals("through", req.getJSONArray("locations").getJSONObject(1).getString("type"))
        val ring = req.getJSONArray("exclude_polygons").getJSONArray(0); assertEquals(13, ring.length())
        assertEquals(ring.getJSONArray(0).getDouble(0), ring.getJSONArray(12).getDouble(0), 1e-9)   // closed ring, lon first
        assertEquals("pedestrian", ValhallaJson.costing(TravelMode.FOOT)); assertEquals("bicycle", ValhallaJson.costing(TravelMode.BIKE))
        val kid = org.json.JSONObject(ValhallaJson.routeRequest(RouteReq(listOf(LatLon(0.0, 0.0), LatLon(0.0, 0.1)), TravelMode.FOOT, walkKmh = Walk.KID_KMH)))
        assertEquals(Walk.KID_KMH, kid.getJSONObject("costing_options").getJSONObject("pedestrian").getDouble("walking_speed"), 1e-9)
    }
    @Test fun matrixParseAndUnverifiedNeverHardBlock() {
        val m = ValhallaJson.parseMatrix("""{"sources_to_targets":[[{"time":60.0,"distance":1.0},{"time":null,"distance":null}]]}""", 1, 2)
        assertEquals(listOf(60.0, null), m[0])
        val a0 = Report("Bridge: Y", "Down", "me", "A0", 1, LatLon(32.7, -96.8)); val a4 = a0.copy(target = "Bridge: Z", tier = "A4", source = "fire")
        assertEquals(listOf("Bridge: Z (Down)"), Closures.hard(emptyList(), listOf(a0, a4), 2).map { it.name })
        assertEquals(listOf("Bridge: Y (Down)"), Closures.soft(listOf(a0, a4), 2).map { it.name })
    }
    @Test fun bikeCostingPinnedAndAlternatesRequested() {
        val o = org.json.JSONObject(ValhallaJson.routeRequest(RouteReq(listOf(LatLon(32.7, -96.8), LatLon(32.8, -96.9)), TravelMode.BIKE, alternates = 2)))
        val b = o.getJSONObject("costing_options").getJSONObject("bicycle")
        assertEquals(0.75, b.getDouble("use_roads"), 1e-9); assertEquals("Hybrid", b.getString("bicycle_type")); assertEquals(2, o.getInt("alternates"))
        assertEquals(Confidence.BIKE, ValhallaJson.parseRoute(proof("proof_pedestrian.json"), emptyList(), TravelMode.BIKE)!!.confidence, 1e-9)
    }
    @Test fun planGivesThreeDistinctRoutesBestFirstAndFallsBackToSafePoint() {
        val a = LatLon(32.70, -96.80); val b = LatLon(32.75, -96.85)
        val eng = object : RoadEngine {
            override val name = "Valhalla"
            override fun route(r: RouteReq) = RoadRoute(listOf(a, LatLon(32.72, -96.82 + r.excludes.size * 0.01), b), 8.0 + r.excludes.size, 30.0 + r.excludes.size * 5, emptyList(), name, r.excludes.map { it.name })
            override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) = listOf(targets.map { if (it == b) null else 600.0 })
        }
        val r = Plans.three(eng, a, b, TravelMode.FOOT, emptyList())
        assertEquals(3, r.size); assert(r.zipWithNext().all { (x, y) -> x.min <= y.min }); assertEquals(3, r.map { it.km }.distinct().size)
        val t = Plans.target(eng, a, listOf("Dad (Tom)" to b), listOf(Hotspot("fire", "Station 4", LatLon(32.71, -96.81), "osm")), TravelMode.FOOT, emptyList())
        assertEquals("Station 4", t!!.label)   // family member unreachable -> nearest staffed station
        assert(Plans.three(StraightLineFallback, a, b, TravelMode.FOOT, emptyList()).single().estimate)
    }
    @Test fun destinationSelectorRules() {
        val eng = object : RoadEngine { override val name = "Valhalla"
            override fun route(r: RouteReq) = RoadRoute(r.stops, 1.0, 1.0, emptyList(), name, emptyList())
            override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) = sources.map { targets.map { 60.0 } } }
        val at = LatLon(32.78, -96.80); val p = Profile(LatLon(at.lat + 0.05, at.lng), LatLon(at.lat + 0.06, at.lng), Places.WORK)   // 0.6.97 H0-1: test-local points (offsets from this test's own point)
        val far = listOf("Mom (Ruth)" to LatLon(39.74, -104.99))   // Denver = out of state
        val shelter = Hotspot("nss_shelter", "Shelter X", LatLon(33.10, -96.70), "osm")
        assertEquals(Destination.Kind.HOME, Destination.choose(eng, p.home!!, TravelMode.FOOT, p, far, listOf(shelter), emptyList(), false)!!.kind)
        assert(Destination.choose(eng, p.home!!, TravelMode.FOOT, p, far, emptyList(), emptyList(), false)!!.reason.contains("out of state"))
        assertEquals(Destination.Kind.JOB_SITE, Destination.choose(eng, p.work!!, TravelMode.SEMI, p, far, listOf(shelter), emptyList(), false)!!.kind)
        assertEquals(Destination.Kind.SAFE_OUTSIDE, Destination.choose(eng, LatLon(32.78, -96.80), TravelMode.FOOT, p, far, listOf(shelter), emptyList(), false)!!.kind)
        val nearFam = listOf("Dad (Tom)" to LatLon(32.80, -96.80))
        assertEquals(Destination.Kind.FAMILY_MEET, Destination.choose(eng, p.home!!, TravelMode.FOOT, p, nearFam, listOf(shelter), emptyList(), true)!!.kind)
        val o = Destination.choose(eng, p.home!!, TravelMode.FOOT, p, nearFam, listOf(shelter), emptyList(), true, Destination.Kind.JOB_SITE)!!
        assertEquals(Destination.Kind.JOB_SITE, o.kind); assert(o.reason.contains("override"))
    }
    @Test fun engineChosenPerModeFromConfig() {
        fun fake(n: String) = object : RoadEngine { override val name = n
            override fun route(r: RouteReq) = RoadRoute(r.stops, 1.0, 1.0, emptyList(), n, emptyList())
            override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) = null }
        val r = ModeRouter(mapOf("Valhalla" to fake("Valhalla"), "GraphHopper" to fake("GraphHopper")), mapOf(TravelMode.BIKE to "GraphHopper"))
        assertEquals("GraphHopper", r.route(RouteReq(listOf(LatLon(0.0, 0.0), LatLon(0.0, 1.0)), TravelMode.BIKE))!!.engine)
        assertEquals("Valhalla", r.route(RouteReq(listOf(LatLon(0.0, 0.0), LatLon(0.0, 1.0)), TravelMode.FOOT))!!.engine)
        assert(EngineConfig.DEFAULT.values.all { it == "Valhalla" })
    }
    @Test fun truckCostingAndRerouteNeedsAccept() {
        ValhallaJson.truckSet = false   // 0.6.66: unset profile = car costing (UI says "Truck profile not set — car routing")
        assertEquals("auto", org.json.JSONObject(ValhallaJson.routeRequest(RouteReq(listOf(LatLon(32.7, -96.8), LatLon(32.8, -96.9)), TravelMode.SEMI))).getString("costing"))
        ValhallaJson.truckSet = true
        run { val o = org.json.JSONObject(ValhallaJson.routeRequest(RouteReq(listOf(LatLon(32.7, -96.8), LatLon(32.8, -96.9)), TravelMode.SEMI)))
            assertEquals("truck", o.getString("costing")); val k = o.getJSONObject("costing_options").getJSONObject("truck")
            assertEquals(4.11, k.getDouble("height"), 0.01); assertEquals(36.29, k.getDouble("weight"), 0.01); assertEquals(5, k.getInt("axle_count"))
            assertEquals(0.0, k.getDouble("use_living_streets"), 1e-9)
        }
        ValhallaJson.truckSet = false
        assertEquals("auto", ValhallaJson.costing(TravelMode.ENGINE)); assertEquals(Confidence.MOTOR, Confidence.of(TravelMode.ENGINE), 1e-9)
        val a = LatLon(32.70, -96.80); val b = LatLon(32.70, -96.70)
        val cur = RoadRoute(listOf(a, LatLon(32.70, -96.75), b), 10.0, 20.0, emptyList(), "Valhalla", emptyList())
        val alt = RoadRoute(listOf(a, LatLon(32.75, -96.75), b), 13.0, 27.0, emptyList(), "Valhalla", emptyList())
        val s1 = RerouteAdvice.check(cur, alt, listOf(Hazard("Bridge: Q (Down)", LatLon(32.70, -96.75), 0.3)))!!
        assert(s1.urgent); assertEquals(7.0, s1.deltaMin, 1e-9); assert(s1.reason.contains("BLOCKED by Bridge: Q"))
        assert(!RerouteAdvice.check(cur, alt, listOf(Hazard("Fire", LatLon(33.5, -97.5), 0.3)))!!.urgent)
    }
    @Test fun semiNoGoTrustAndExpiry() {
        val now = 10 * 86_400_000L; val at = LatLon(32.78, -96.80)
        fun r(who: String, t: Long = now - 60_000, tier: String = "A0") = NoGo(newId(), at, "Elm St", "NB", "Low clearance", who, tier, timeMs = t)
        val one = listOf(r("d1"))
        assertEquals(NoGoTrust.State.REPORTED, NoGoTrust.groups(one, now).single().state)
        assert(NoGoTrust.groups(one, now).single().label(now).startsWith("reported (1 driver)"))
        assert(NoGoTrust.hard(one, now).isEmpty()); assertEquals(1, NoGoTrust.soft(one, now).size)
        assert(NoGoTrust.hard(one + r("d1"), now).isEmpty())
        assertEquals(1, NoGoTrust.hard(one + r("d2"), now).size)                // 2nd independent driver
        assertEquals(1, NoGoTrust.hard(listOf(r("cop", tier = "A2")), now).size) // trusted tier
        assert(NoGoTrust.groups(listOf(r("d1", t = now - NoGoTrust.EXPIRE_MS - 1)), now).isEmpty())  // expired
        assert(NoGoTrust.groups(listOf(r("d1").copy(cleared = true)), now).isEmpty())                 // undo
    }
    @Test fun softObstacleIsPenaltyNotBlock() {
        val a = LatLon(32.70, -96.80); val b = LatLon(32.70, -96.70); val tree = Hazard("Tree", LatLon(32.70, -96.75), 0.2)
        fun eng(detourMin: Double) = object : RoadEngine { override val name = "Valhalla"
            override fun route(r: RouteReq) = if (r.excludes.isEmpty()) RoadRoute(listOf(a, LatLon(32.70, -96.75), b), 10.0, 20.0, emptyList(), name, emptyList())
                else RoadRoute(listOf(a, LatLon(32.73, -96.75), b), 12.0, 20.0 + detourMin, emptyList(), name, emptyList())
            override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?) = null }
        val req = RouteReq(listOf(a, b), TravelMode.SEMI)
        assertEquals(12.0, SoftPenalty.prefer(eng(5.0), eng(5.0).route(req), req, listOf(tree))!!.km, 1e-9)   // small detour: go around
        assertEquals(null, SoftPenalty.prefer(eng(30.0), eng(30.0).route(req), req, listOf(tree)))           // big detour: drive through
    }
}

class FinalCardTest {
    @Test fun predictsFromRecentDrainAndFallsBack() {
        val d = BatteryDrain(); val t0 = 1_000_000L
        d.record(10, t0); assertEquals(null, d.minutesLeft(10, t0))
        assertEquals(FinalCardTrigger.Level.NONE, FinalCardTrigger.level(10, null))
        assertEquals(FinalCardTrigger.Level.FINAL, FinalCardTrigger.level(2, null))     // no drain data: 2%
        assertEquals(FinalCardTrigger.Level.FINAL, FinalCardTrigger.level(1, null))     // kept up at 1%
        d.record(9, t0 + 7 * 60000); d.record(8, t0 + 14 * 60000)                      // 7 min per %
        assertEquals(7.0, d.minPerPct()!!, 1e-9); assertEquals(56.0, d.minutesLeft(8, t0 + 14 * 60000)!!, 1e-9)
        d.record(7, t0 + 16 * 60000); d.record(6, t0 + 18 * 60000); d.record(5, t0 + 20 * 60000)   // drain speeds up: 2 min per %
        assertEquals(2.0, d.minPerPct()!!, 1e-9)
        val left = d.minutesLeft(5, t0 + 20 * 60000)!!; assertEquals(10.0, left, 1e-9)
        assertEquals(FinalCardTrigger.Level.EARLY, FinalCardTrigger.level(5, left))     // 5% early warning
        d.record(3, t0 + 23 * 60000)
        assertEquals(FinalCardTrigger.Level.FINAL, FinalCardTrigger.level(3, d.minutesLeft(3, t0 + 23 * 60000)))   // ~5-6 min left
        d.record(50, t0 + 30 * 60000); assertEquals(null, d.minPerPct())               // charging resets
    }
    @Test fun cardContentsAndCompass() {
        assertEquals("E", Compass.point(Compass.bearing(LatLon(32.7, -96.8), LatLon(32.7, -96.7))))
        assertEquals("N", Compass.point(Compass.bearing(LatLon(32.7, -96.8), LatLon(32.8, -96.8))))
        val r = RoadRoute(listOf(LatLon(32.7, -96.8), LatLon(32.8, -96.8)), 12.0, 30.0, listOf(Step("Walk north on Main St.", 1.0, 12.0), Step("Turn right onto Elm St.", 2.0, 20.0)), "Valhalla", emptyList())
        val d = FinalCards.build(LatLon(32.7, -96.8), SampleFamily.members, { it.lastSeenMs }, "Home", LatLon(32.8, -96.8), r, Plans.Target("Station 4", LatLon(32.71, -96.8)))
        assert(d.dest.contains("heading N")); assertEquals(2, d.waypoints.size); assert(d.waypoints[1].startsWith("2. Turn right onto Elm"))
        assert(d.nearestSafe.startsWith("Station 4")); assertEquals(SampleFamily.members.size, d.family.size)
    }
    @Test fun blockedWithNoAlternativeIsStillUrgent() {
        val cur = RoadRoute(listOf(LatLon(32.70, -96.80), LatLon(32.70, -96.75)), 5.0, 10.0, emptyList(), "Valhalla", emptyList())
        val a = RouteAdvice.compare(mapOf("Mom's route home" to cur), mapOf("Mom's route home" to null), listOf(Hazard("Road X (Down)", LatLon(32.70, -96.75), 0.25))).single()
        assert(a.urgent); assert(a.deltaMin.isNaN())
    }
}

class UnitToggleTest {
    /** Fails on any hard-coded distance/speed/temperature unit in a UI string outside the one formatter (Units.kt). */
    @Test fun noHardCodedUnitStrings() {
        val lit = Regex("\"(?:[^\"\\\\\\n]|\\\\.)*\"")
        val bad = Regex("(?:\\d|\\}|%[\\d.,]*f|\\$\\w+)\\s?(?:km/h|kph|km|kilometers?|kilometres?|meters?|metres?|mi|miles?|ft|feet|mph|°\\s?[CF])\\b")
        val hits = java.io.File("src/main/java/com/skiiwa/bugout").listFiles()!!.filter { it.name.endsWith(".kt") && it.name != "Units.kt" }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, l -> lit.findAll(l).firstOrNull { bad.containsMatchIn(it.value) }?.let { "${f.name}:${i + 1} ${it.value}" } } }
        assertEquals(emptyList<String>(), hits)
    }
    @Test fun toggleSwitchesEveryFormatter() {
        try {
            Us.metric = false
            assertEquals("3.1 mi", Us.dist(5.0)); assertEquals("328 ft", Us.dist(0.1)); assertEquals("31 mph", Us.speed(50.0)); assertEquals("68 °F", Us.temp(20.0)); assertEquals("miles", Us.engineUnits)
            Us.metric = true
            assertEquals("5.0 km", Us.dist(5.0)); assertEquals("100 m", Us.dist(0.1)); assertEquals("50 km/h", Us.speed(50.0)); assertEquals("20 °C", Us.temp(20.0)); assertEquals("kilometers", Us.engineUnits)
        } finally { Us.metric = false }
        assertEquals("miles", org.json.JSONObject(ValhallaJson.routeRequest(RouteReq(listOf(LatLon(0.0, 0.0), LatLon(0.0, 1.0)), TravelMode.FOOT))).getJSONObject("directions_options").getString("units"))
    }
}

class MeshMergeTest {
    private fun r(id: String, tier: Int, verified: Boolean = true, jur: Set<String> = setOf("DFW-W"), v: Int = Schema.CURRENT) =
        AreaRoute(id, "DFW-W", tier, verified, jur, listOf(LatLon(32.7, -97.3), LatLon(32.8, -97.2)), 0L, v)
    @Test fun oneMainHighestVerifiedTierWithJurisdiction() {
        val res = MeshMerge.merge("DFW-W", listOf(r("b", 3), r("a", 4, verified = false), r("c", 5, jur = setOf("DFW-E")), r("d", 3)))
        assertEquals("b", res.main!!.id)                                  // a unverified, c out of jurisdiction, b<d by id
        assertEquals(listOf("a", "c", "d"), res.alternates.map { it.id })  // losers kept, never deleted
        assert(res.audit.contains("main=b"))
    }
    @Test fun deterministicRegardlessOfArrivalOrder() {
        val rs = listOf(r("x9", 4), r("x1", 4), r("x5", 4))
        assertEquals(setOf("x1"), listOf(rs, rs.reversed(), rs.shuffled(java.util.Random(7))).map { MeshMerge.merge("DFW-W", it).main!!.id }.toSet())
    }
    @Test fun noEligibleKeepsAllAsAlternates() {
        val res = MeshMerge.merge("DFW-W", listOf(r("a", 4, verified = false), r("b", 5, v = Schema.CURRENT + 1)))
        assertEquals(null, res.main); assertEquals(2, res.alternates.size)
    }
}

class SchemaVersionTest {
    @Test fun newerFormatIsReadOnlyAndRelayedUnchanged() {
        val d = SyncDelta("Hazard", "id1", "upsert", "{\"future\":true}", AuthorityTier.CIVILIAN, 1L, "x", schemaVersion = Schema.CURRENT + 1)
        assertEquals("Newer format, update app", Schema.display(d)); assert(!Schema.editable(d))
        val sf = StoreForward(); sf.enqueue(Schema.relay(d))
        assertEquals(d.payload, sf.contact("sat").single().payload); assertEquals(Schema.CURRENT + 1, sf.contact("sat").single().schemaVersion)
        val ok = d.copy(schemaVersion = Schema.CURRENT); assertEquals(ok.payload, Schema.display(ok)); assert(Schema.editable(ok))
    }
}
