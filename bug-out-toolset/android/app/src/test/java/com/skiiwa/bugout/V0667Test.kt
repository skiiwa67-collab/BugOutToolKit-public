package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** 0.6.67 travel history v1.2.2a. Fault injection lives here in the test fakes only; production has no test hooks. */
class V0667Test {
    class FakeStore(val name: String, val log: MutableList<String>, val dropRoutes: Boolean = false) : HStore {
        val p = linkedMapOf<Long, HPlace>(); val t = linkedMapOf<Long, HTrip>(); val r = linkedMapOf<Long, HRoute>(); var next = 1L; var optimized = 0; var closed = false
        override fun places() = p.values.toList(); override fun trips() = t.values.sortedByDescending { it.startUtcMs }; override fun routes() = r.values.toList()
        override fun putPlace(x: HPlace): Long { val id = if (x.id > 0) x.id else next++; p[id] = x.copy(id = id); return id }
        override fun putTrip(x: HTrip): Long { val id = if (x.id > 0) x.id else next++; t[id] = x.copy(id = id); return id }
        override fun putRoute(x: HRoute): Long { if (dropRoutes) return x.id; r[x.id] = x; return x.id }
        override fun deleteTrips(ids: Collection<Long>) { ids.forEach { t.remove(it) } }
        override fun deletePlace(id: Long) { p.remove(id) }
        override fun search(q: String) = p.values.filter { it.name.contains(q, true) }
        override fun tripCount() = t.size.toLong(); override fun sizeBytes() = 0L; override fun monthCounts() = emptyMap<Int, Int>()
        override fun snooze(placeId: Long, untilMs: Long) {}; override fun snoozes() = emptyMap<Long, Long>()
        override fun ftsOptimize() { optimized++; log += "optimize:$name" }
        override fun close() { closed = true; log += "close:$name" }
    }
    class FakeBackend(var faulty: Boolean = false) : HBackend {
        val log = mutableListOf<String>(); val keys = mutableSetOf<String>(); val files = mutableMapOf<String, FakeStore>(); var n = 0; var locked = false
        override var currentAlias: String? = null
        override fun newKey(): String { val a = "k${++n}"; keys += a; log += "newKey:$a"; return a }
        override fun passphrase(alias: String): ByteArray { if (locked) throw HistoryLocked(); if (alias !in keys) throw HistoryKeyLost(); return byteArrayOf(1) }
        override fun destroyKey(alias: String) { keys -= alias; log += "destroyKey:$alias" }
        override fun open(alias: String, pass: ByteArray): HStore = files.getOrPut(alias) { FakeStore(alias, log, dropRoutes = faulty && alias != "k1") }.also { log += "open:$alias" }
        override fun deleteFiles(alias: String) { files.remove(alias); log += "deleteFiles:$alias" }
    }
    private fun seeded(b: FakeBackend): HStore { val s = History.open(b).store
        s.putPlace(HPlace(1, "Terminal A (TEST)", "1 Main", 3275000, -9733000, pinned = true)); s.putPlace(HPlace(2, "Clinic (TEST)", null, 3275100, -9733100))
        s.putTrip(HTrip(0, 1, 1_000, "America/Chicago", 2_000, 100, 60)); s.putTrip(HTrip(0, 2, 3_000, "America/Chicago", 4_000, 100, 60))
        s.putRoute(HRoute(7, "Yard loop (TEST)", "[]", "{}")); return s }

    @Test fun screenshotModeShowsNoHistoryAutocomplete() {
        var called = false
        assertTrue(History.autocomplete("Term", shot = true, locked = false) { called = true; listOf(HPlace(1, "Terminal A (TEST)", null, 0, 0)) }.isEmpty())
        assertFalse("screenshot mode must not even query the DB", called)
        assertEquals(QuickPick.Hidden(), History.quickPick(true, false, false, listOf(HPlace(1, "x", null, 0, 0, pinned = true)), emptyList()))
        assertEquals("Quick picks hidden", HistoryText.HIDDEN)
        assertEquals(1, History.autocomplete("Term", false, false) { listOf(HPlace(1, "Terminal A (TEST)", null, 0, 0)) }.size)
    }
    @Test fun lockedShowsOnlyUnlockText() {
        assertEquals("Unlock phone to see recent places", HistoryText.LOCKED)
        val q = History.quickPick(false, true, false, listOf(HPlace(1, "Home", null, 0, 0, "Home", true)), emptyList())
        assertEquals(QuickPick.Locked("Unlock phone to see recent places"), q)
        assertTrue(History.autocomplete("Ho", false, true) { fail("no read while locked"); emptyList() }.isEmpty())
        val b = FakeBackend(); History.open(b); b.locked = true
        assertThrows(HistoryLocked::class.java) { History.open(b) }   // no plaintext fallback, no fresh DB while locked
        assertEquals(listOf("k1"), b.keys.toList())
    }
    @Test fun noUnencryptedRecentsCache() { val src = mainSrc("HistoryAndroid.kt") + mainSrc("HistoryUi.kt") + mainSrc("HistoryCore.kt")
        assertFalse(src.contains("recents", true)); assertFalse(src.contains("putStringSet")); assertFalse(Regex("putString\\(\"(name|place|recent)").containsMatchIn(src)) }
    @Test fun removeZeroItemsDisabled() {
        assertEquals("Remove 0 items", History.removeLabel(0)); assertFalse(History.removeEnabled(0))
        assertEquals("Remove 1 item", History.removeLabel(1)); assertTrue(History.removeEnabled(1))
        assertTrue(mainSrc("HistoryUi.kt").contains("enabled = History.removeEnabled(sel.size)"))
        assertTrue(mainSrc("HistoryUi.kt").contains("var sel by remember { mutableStateOf(emptySet<String>()) }"))   // nothing pre-selected
    }
    @Test fun sizePromptOnlyWhenVeryLarge() {
        assertFalse(History.shouldPrompt(10_000_000, 99_999, 5, 0)); assertTrue(History.shouldPrompt(0, 100_001, 5, 0)); assertTrue(History.shouldPrompt(501L * 1024 * 1024, 0, 5, 0))
        val after = History.notNow(1_000); assertEquals(1_000 + 90L * 86_400_000, after); assertFalse(History.shouldPrompt(0, 200_000, after - 1, after))
    }
    @Test fun clearAllCopiesVerifiesThenDestroysOldKey() {
        val b = FakeBackend(); val old = seeded(b) as FakeStore
        val (r, ns) = History.clearAll(b, old, alsoPins = false)
        assertEquals(History.ClearResult.Ok, r); assertEquals("k2", b.currentAlias)
        assertEquals(listOf("Terminal A (TEST)"), ns.places().map { it.name }); assertEquals(1, ns.routes().size); assertTrue(ns.trips().isEmpty())
        val l = b.log; val newK = l.indexOf("newKey:k2"); val openNew = l.indexOf("open:k2"); val destroy = l.indexOf("destroyKey:k1"); val del = l.indexOf("deleteFiles:k1")
        assertTrue(newK in 0 until openNew); assertTrue(openNew < destroy); assertTrue(destroy < del); assertTrue(l.indexOf("close:k1") < destroy)
        assertTrue(l.last() == "optimize:k2"); assertFalse("k1" in b.keys)
    }
    @Test fun clearAllVerifyFailureKeepsOldDbAndKey() {
        val b = FakeBackend(faulty = true); val old = seeded(b)
        val (r, s) = History.clearAll(b, old, alsoPins = false)
        assertTrue(r is History.ClearResult.Failed); assertSame(old, s); assertEquals("k1", b.currentAlias); assertTrue("k1" in b.keys)
        assertFalse(b.log.contains("destroyKey:k1")); assertFalse(b.log.contains("deleteFiles:k1")); assertTrue(b.log.contains("destroyKey:k2"))
        assertEquals(2, old.trips().size); assertEquals("Clear all failed; nothing was deleted.", (r as History.ClearResult.Failed).why)
    }
    @Test fun clearAllAlsoPins() { val b = FakeBackend(); val (r, ns) = History.clearAll(b, seeded(b), alsoPins = true)
        assertEquals(History.ClearResult.Ok, r); assertTrue(ns.places().isEmpty() && ns.routes().isEmpty()); assertEquals("Also clear pins & saved routes", HistoryText.ALSO_PINS) }
    @Test fun hashCatchesContentChange() { val p = listOf(HPlace(1, "A", null, 1, 2, pinned = true)); assertNotEquals(History.hash(p, emptyList()), History.hash(listOf(p[0].copy(lat5 = 3)), emptyList())) }
    @Test fun keyLostStartsFreshWithNotice() { val b = FakeBackend(); seeded(b); b.keys.clear()
        val o = History.open(b); assertEquals(HistoryText.KEY_LOST, o.notice); assertEquals("k2", b.currentAlias); assertTrue(o.store.trips().isEmpty()); assertTrue(b.log.contains("deleteFiles:k1")) }
    @Test fun deleteOptimizesFtsAndDropsOrphanPlace() { val b = FakeBackend(); val s = seeded(b) as FakeStore
        History.deleteTrips(s, s.trips().map { it.id }); assertEquals(1, s.optimized); assertEquals(listOf(1L), s.places().map { it.id })
        History.deleteTrips(s, emptyList()); assertEquals(1, s.optimized) }
    @Test fun nothingAutoDeletes() { val src = mainSrc("HistoryCore.kt") + mainSrc("HistoryAndroid.kt") + mainSrc("HistoryUi.kt")
        listOf("retention", "WorkManager", "PeriodicWork", "AlarmManager", "expire", "purge").forEach { assertFalse(it, src.contains(it, true)) }
        assertFalse(Regex("DELETE FROM trip WHERE start").containsMatchIn(src)) }
    @Test fun noMutateHooksNoLogs() { val src = mainSrc("HistoryCore.kt") + mainSrc("HistoryAndroid.kt") + mainSrc("HistoryUi.kt")
        assertFalse(src.contains("mutate")); assertFalse(src.contains("fail_verify")); assertFalse(src.contains("failVerify"))
        listOf("Log.", "println(", "printStackTrace", "HttpURLConnection", "okhttp").forEach { assertFalse(it, src.contains(it)) } }
    @Test fun starShapesDiffer() { assertNotEquals(HistoryTokens.STAR_PINNED, HistoryTokens.STAR_UNPINNED); assertEquals("★", HistoryTokens.star(true)); assertEquals("☆", HistoryTokens.star(false)) }
    @Test fun pinColours() { assertEquals(0xFFCC00FF, HistoryTokens.pinColor("#2A2E38")); assertEquals(0xFFBC00EB, HistoryTokens.pinColor("#E6E0C2")) }
    @Test fun lightCardsGetOutline() { assertEquals(1, HistoryTokens.outlineDp("stock_light")); assertEquals(0, HistoryTokens.outlineDp("stock_dark"))
        assertEquals("#2A2E38", HistoryTokens.card("stock_light", "#DADBDF")); assertEquals("#E6E0C2", HistoryTokens.card("stock_field_map", "#BDB58A")); assertEquals("#131B21", HistoryTokens.card("stock_dark", "#131B21")) }
    @Test fun unitsNeverKm() { assertEquals("420 ft", History.dist(128)); assertEquals("18.4 mi", History.dist(29_612)); assertEquals("took 26 min", History.took(26 * 60)); assertFalse(History.dist(50_000).contains("km")) }
    @Test fun suggestionNeverHomeNeverNear() { val now = 100L * 86_400_000; val home = LatLon(32.75, -97.33)
        val near = HPlace(1, "Near (TEST)", null, 3275001, -9733001); val far = HPlace(2, "Far (TEST)", null, 3280000, -9733000)
        val ts = (1..5).flatMap { i -> listOf(HTrip(0, 1, now - i * 3_600_000L, "UTC", now, 1, 60), HTrip(0, 2, now - i * 3_600_000L, "UTC", now, 1, 60)) }
        assertEquals(far, History.suggestion(listOf(near, far), ts, now, home, false, emptyMap()))
        assertNull(History.suggestion(listOf(near, far), ts, now, home, true, emptyMap()))
        assertNull(History.suggestion(listOf(far.copy(label = "Home")), ts, now, null, false, emptyMap())) }
    @Test fun recordSkipsShotPausedAndShort() { val b = FakeBackend(); val s = History.open(b).store; val at = LatLon(32.75, -97.33)
        assertFalse(History.record(s, true, false, true, "x", at, null, 0, "UTC", 600_000, 1)); assertFalse(History.record(s, true, true, false, "x", at, null, 0, "UTC", 600_000, 1))
        assertFalse(History.record(s, false, false, false, "x", at, null, 0, "UTC", 600_000, 1)); assertFalse(History.record(s, true, false, false, "x", at, null, 0, "UTC", 10_000, 1))
        assertTrue(History.record(s, true, false, false, "x", at, null, 0, "UTC", 600_000, 1)); assertEquals(3275000, s.places().single().lat5) }
    @Test fun dayLabelsUseLocalDate() { val z = ZoneId.of("America/Chicago"); val today = LocalDate.of(2026, 10, 21)
        val t = HTrip(1, 1, ZonedDateTime.of(2026, 10, 21, 11, 20, 0, 0, z).toInstant().toEpochMilli(), "America/Chicago", 0, 0, 0)
        assertEquals("Today 11:20 AM", History.whenText(t, z, today, false))
        assertEquals("Yesterday 4:40 PM", History.whenText(t.copy(startUtcMs = ZonedDateTime.of(2026, 10, 20, 16, 40, 0, 0, z).toInstant().toEpochMilli()), z, today, false))
        assertTrue(History.whenText(t.copy(startZone = "America/Denver"), z, today, false).endsWith("MDT")) }
    @Test fun shotFixtureIsTestOnly() { org.junit.Assume.assumeTrue(BuildConfig.DEBUG)
        val was = ShotOverride.on; ShotOverride.on = true
        try { val (ps, ts) = ShotOverride.historyFixture(System.currentTimeMillis())!!; assertTrue(ps.all { it.name.endsWith("(TEST)") }); assertEquals(6, ts.size) } finally { ShotOverride.on = was }
        assertNull(ShotOverride.historyFixture(0)) }
    @Test fun releaseHasNoFixture() { assertTrue(File("src/release/java/com/skiiwa/bugout/ShotOverride.kt").readText().contains("fun historyFixture(nowMs: Long): Pair<List<HPlace>, List<HTrip>>? = null")) }
    // 0.6.96 (Sentinel 4iii): checks the real protection (the counted HISTORY hold in every build + secure dialogs), not a comment
    @Test fun historyScreensSecureInRelease() { val h = mainSrc("HistoryUi.kt"); assertTrue(h.contains("SecureHold.hold(act, SecureHold.HISTORY)"))
        assertFalse("no debug exemption", h.substringAfter("fun SecureWindow()").substringBefore("@Composable").contains("BuildConfig.DEBUG"))
        assertEquals(2, Regex("properties = ShotPolicy\\.SECURE_DIALOG").findAll(h).count()); assertTrue(mainSrc("HistoryAndroid.kt").contains("setUnlockedDeviceRequired(true)"))
        assertFalse(mainSrc("HistoryAndroid.kt").contains("setUserAuthenticationRequired")) }
    @Test fun keptText() { assertEquals("History is kept until you delete it. Nothing is ever deleted automatically.", HistoryText.KEPT) }
    private fun mainSrc(f: String) = File("src/main/java/com/skiiwa/bugout/$f").readText()
}
