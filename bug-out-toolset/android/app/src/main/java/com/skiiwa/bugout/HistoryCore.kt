package com.skiiwa.bugout

import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 0.6.67 travel history v1.2.2a (Da Vinci HANDOFF a66257ec). Pure logic, JVM-tested; the SQLCipher/Keystore side is HistoryAndroid.kt.
 * Chris 12:07: nothing ever auto-deletes. The only deletions are per-entry delete, Clear all, and items the user ticks in the size picker.
 * Never log a place name, address, coordinate, label or trip time from here (S2-4).
 */
data class HPlace(val id: Long, val name: String, val address: String?, val lat5: Int, val lng5: Int, val label: String? = null, val pinned: Boolean = false, val pinOrder: Int = 0) {
    val at get() = LatLon(lat5 / 1e5, lng5 / 1e5)
}
/** No origin coordinates are ever stored (S3-10: the app never infers Home). */
data class HTrip(val id: Long, val placeId: Long, val startUtcMs: Long, val startZone: String, val endUtcMs: Long, val distanceM: Int, val tookS: Int)
data class HRoute(val id: Long, val name: String, val stopsJson: String, val choiceJson: String)

class HistoryLocked : Exception("device locked")
class HistoryKeyLost : Exception("history key lost")

/** One encrypted store (SQLCipher on the phone, an in-memory fake in tests). */
interface HStore {
    fun places(): List<HPlace>
    fun trips(): List<HTrip>
    fun routes(): List<HRoute>
    fun putPlace(p: HPlace): Long
    fun putTrip(t: HTrip): Long
    fun putRoute(r: HRoute): Long
    fun deleteTrips(ids: Collection<Long>)
    fun deletePlace(id: Long)
    fun search(q: String): List<HPlace>
    fun tripCount(): Long
    fun sizeBytes(): Long
    fun monthCounts(): Map<Int, Int>
    fun snooze(placeId: Long, untilMs: Long)
    fun snoozes(): Map<Long, Long>
    fun ftsOptimize()
    fun close()
}

/** Keystore + files. passphrase() throws HistoryLocked while the phone is locked, HistoryKeyLost if the key is gone or invalidated. */
interface HBackend {
    var currentAlias: String?
    fun newKey(): String
    fun passphrase(alias: String): ByteArray
    fun destroyKey(alias: String)
    fun open(alias: String, pass: ByteArray): HStore
    fun deleteFiles(alias: String)   // DB + WAL + SHM
}

/** 0.6.97 6g-b E12: one-shot "open the Clear dialog" intent from Settings › Privacy › Clear history; taken once by HistoryScreen. */
object HistoryIntent {
    @Volatile var clear = false
    fun take(): Boolean { val c = clear; clear = false; return c }
}

object HistoryText {
    const val LOCKED = "Unlock phone to see recent places"
    const val KEY_LOST = "Your history could not be unlocked after a security change on this phone. A fresh history has been started."
    const val CLEAR_FAILED = "Clear all failed; nothing was deleted."
    /** 0.6.97 item 5: Settings › Privacy chip that opens Screen.HISTORY. */
    const val PRIVACY_CHIP = "Travel history ›"
    /** 0.6.97 6g-b E12: Settings › Privacy row that opens Screen.HISTORY straight into its Clear-all dialog. */
    const val CLEAR_ROW = "Clear history"
    const val KEPT = "History is kept until you delete it. Nothing is ever deleted automatically."
    const val HIDDEN = "Quick picks hidden"
    const val PAUSED = "History paused"
    const val ALSO_PINS = "Also clear pins & saved routes"
    const val FIRST_RUN = "Kept until you delete it."
    const val CANCEL_ROUTE = "Cancel route"
}

object HistoryTokens {
    const val STAR_PINNED = "★"     // filled shape
    const val STAR_UNPINNED = "☆"   // outline shape: filled vs outline, never colour-only (S3-4)
    const val PIN_ON_DARK = 0xFFCC00FF; const val PIN_ON_LIGHT = 0xFFBC00EB
    const val LIGHT_CARD = "#2A2E38"; const val FIELD_MAP_CARD = "#E6E0C2"
    const val LIGHT_OUTLINE_DP = 1
    /** history-v1.1.json `card`: explicit per theme, no runtime derivation. */
    fun card(themeId: String?, bg2: String?): String = when (themeId) { "stock_light", "light" -> LIGHT_CARD; "stock_field_map", "field-map" -> FIELD_MAP_CARD; else -> bg2 ?: "#131B21" }
    fun outlineDp(themeId: String?): Int = if (themeId == "stock_light" || themeId == "light") LIGHT_OUTLINE_DP else 0
    fun isLightSurface(hex: String): Boolean { val v = hex.removePrefix("#").toLong(16); val r = (v shr 16 and 255) / 255.0; val g = (v shr 8 and 255) / 255.0; val b = (v and 255) / 255.0
        return 0.2126 * r + 0.7152 * g + 0.0722 * b > 0.5 }
    fun pinColor(cardHex: String) = if (isLightSurface(cardHex)) PIN_ON_LIGHT else PIN_ON_DARK
    fun star(pinned: Boolean) = if (pinned) STAR_PINNED else STAR_UNPINNED
}

sealed class QuickPick {
    data class Hidden(val text: String = HistoryText.HIDDEN) : QuickPick()
    data class Locked(val text: String = HistoryText.LOCKED) : QuickPick()
    data class Items(val pinned: List<HPlace>, val recent: List<HPlace>, val paused: Boolean) : QuickPick()
}

data class SizeBucket(val key: String, val label: String, val tripIds: List<Long>, val bytes: Long)

object History {
    const val PROMPT_BYTES = 500L * 1024 * 1024
    const val PROMPT_TRIPS = 100_000L
    const val NOT_NOW_MS = 90L * 24 * 3600 * 1000
    const val SNOOZE_MS = 30L * 24 * 3600 * 1000
    const val UNDO_MS = 5_000L
    const val SUGGEST_TRIPS = 5; const val SUGGEST_DAYS = 14; const val HOME_SKIP_M = 150.0
    const val MIN_TRIP_S = 30

    fun e5(d: Double) = (d * 1e5).roundToInt()

    /** Screenshot/share mode and the locked phone show no places at all; never a cached copy. */
    fun quickPick(shot: Boolean, locked: Boolean, paused: Boolean, places: List<HPlace>, trips: List<HTrip>): QuickPick = when {
        shot -> QuickPick.Hidden()
        locked -> QuickPick.Locked()
        else -> { val pins = places.filter { it.pinned }.sortedBy { it.pinOrder }; val byId = places.associateBy { it.id }
            val rec = trips.sortedByDescending { it.startUtcMs }.mapNotNull { byId[it.placeId] }.filter { !it.pinned }.distinctBy { it.id }.take(3)
            QuickPick.Items(pins, rec, paused) }
    }
    /** History autocomplete under the search box. Screenshot mode and the locked phone: none. */
    fun autocomplete(q: String, shot: Boolean, locked: Boolean, search: (String) -> List<HPlace>): List<HPlace> =
        if (shot || locked || q.isBlank()) emptyList() else search(q.trim()).take(5)

    fun shouldPrompt(bytes: Long, trips: Long, nowMs: Long, nextAfterMs: Long) = (bytes > PROMPT_BYTES || trips > PROMPT_TRIPS) && nowMs >= nextAfterMs
    fun notNow(nowMs: Long) = nowMs + NOT_NOW_MS
    fun removeLabel(n: Int) = "Remove $n item" + if (n == 1) "" else "s"
    fun removeEnabled(n: Int) = n > 0
    /** Picker rows: one per year span and the top places. Nothing pre-selected (the UI starts with an empty set). */
    fun buckets(places: List<HPlace>, trips: List<HTrip>, bytes: Long, top: Int = 5): List<SizeBucket> {
        val per = if (trips.isEmpty()) 0L else bytes / trips.size
        val years = trips.groupBy { ZonedDateTime.ofInstant(Instant.ofEpochMilli(it.startUtcMs), zone(it.startZone)).year }.toSortedMap()
            .map { (y, ts) -> SizeBucket("y$y", "$y · ${ts.size} trip${if (ts.size == 1) "" else "s"}", ts.map { it.id }, per * ts.size) }
        val names = places.associateBy { it.id }
        val tops = trips.groupBy { it.placeId }.entries.sortedByDescending { it.value.size }.take(top)
            .map { (pid, ts) -> SizeBucket("p$pid", "${names[pid]?.name ?: "Place"} · ${ts.size} trip${if (ts.size == 1) "" else "s"}", ts.map { it.id }, per * ts.size) }
        return years + tops
    }

    /** Frequent-place card: ≥5 trips in 14 days to one unpinned place. Never Home, nothing within 150 m of Home, off while paused, snoozed 30 days by Not now. */
    fun suggestion(places: List<HPlace>, trips: List<HTrip>, nowMs: Long, home: LatLon?, paused: Boolean, snoozes: Map<Long, Long>): HPlace? {
        if (paused) return null
        val since = nowMs - SUGGEST_DAYS * 24L * 3600 * 1000
        val byId = places.associateBy { it.id }
        return trips.filter { it.startUtcMs >= since }.groupBy { it.placeId }.filter { it.value.size >= SUGGEST_TRIPS }.keys
            .mapNotNull { byId[it] }.filter { !it.pinned && it.label != "Home" && (snoozes[it.id] ?: 0) <= nowMs }
            .filter { home == null || haversineKm(it.at, home) * 1000 > HOME_SKIP_M }.firstOrNull()
    }

    // ---- Clear all (v1.2.1 security, 5 steps) ----
    sealed class ClearResult { object Ok : ClearResult(); data class Failed(val why: String = HistoryText.CLEAR_FAILED) : ClearResult() }

    fun canonical(places: List<HPlace>, routes: List<HRoute>): String =
        places.sortedBy { it.id }.joinToString("\n") { "${it.id}|${it.name}|${it.address}|${it.lat5}|${it.lng5}|${it.label}|${it.pinned}|${it.pinOrder}" } + "\n--\n" +
            routes.sortedBy { it.id }.joinToString("\n") { "${it.id}|${it.name}|${it.stopsJson}|${it.choiceJson}" }
    fun hash(places: List<HPlace>, routes: List<HRoute>): String =
        MessageDigest.getInstance("SHA-256").digest(canonical(places, routes).toByteArray()).joinToString("") { "%02x".format(it) }

    /**
     * (1) open old DB under the old key; (2) new DB under a new key; (3) copy pins + saved routes (unless alsoPins);
     * (4) verify row counts AND content hash; (5) only then destroy the old key and delete old DB+WAL+SHM.
     * Verify failure: abort, drop the NEW db/key, keep the old ones.
     */
    fun clearAll(b: HBackend, old: HStore, alsoPins: Boolean): Pair<ClearResult, HStore> {
        val oldAlias = b.currentAlias ?: return ClearResult.Failed() to old
        val keepP = if (alsoPins) emptyList() else old.places().filter { it.pinned }
        val keepR = if (alsoPins) emptyList() else old.routes()
        val newAlias = b.newKey()
        val ns = runCatching { b.open(newAlias, b.passphrase(newAlias)) }.getOrElse { b.destroyKey(newAlias); b.deleteFiles(newAlias); return ClearResult.Failed() to old }
        val ok = runCatching {
            keepP.forEach { ns.putPlace(it) }; keepR.forEach { ns.putRoute(it) }
            val gotP = ns.places(); val gotR = ns.routes()
            gotP.size == keepP.size && gotR.size == keepR.size && hash(gotP, gotR) == hash(keepP, keepR)
        }.getOrDefault(false)
        if (!ok) { runCatching { ns.close() }; b.destroyKey(newAlias); b.deleteFiles(newAlias); return ClearResult.Failed() to old }
        b.currentAlias = newAlias
        runCatching { old.close() }
        b.destroyKey(oldAlias); b.deleteFiles(oldAlias)
        ns.ftsOptimize()
        return ClearResult.Ok to ns
    }

    /** Per-entry / picker delete: trips, then any unpinned place left with no trips; FTS optimize after every delete. */
    fun deleteTrips(s: HStore, ids: Collection<Long>) {
        if (ids.isEmpty()) return
        s.deleteTrips(ids)
        val used = s.trips().map { it.placeId }.toSet()
        s.places().filter { !it.pinned && it.id !in used }.forEach { s.deletePlace(it.id) }
        s.ftsOptimize()
    }

    /** Open the current store. Key missing/invalidated: explain, fresh encrypted DB, no plaintext fallback, no retry loop. */
    data class Opened(val store: HStore, val notice: String?)
    fun open(b: HBackend): Opened {
        val a = b.currentAlias
        if (a != null) try { return Opened(b.open(a, b.passphrase(a)), null) } catch (e: HistoryLocked) { throw e } catch (_: Exception) { b.deleteFiles(a); b.destroyKey(a) }
        val n = b.newKey(); b.currentAlias = n
        return Opened(b.open(n, b.passphrase(n)), if (a != null) HistoryText.KEY_LOST else null)
    }

    /** Record one finished trip (destination only). Not while paused/off, not in screenshot mode, not for short trips. */
    fun record(s: HStore, on: Boolean, paused: Boolean, shot: Boolean, name: String, at: LatLon, label: String?, startMs: Long, zoneId: String, endMs: Long, distanceM: Int): Boolean {
        if (!on || paused || shot) return false
        val took = ((endMs - startMs) / 1000).toInt(); if (took < MIN_TRIP_S) return false
        val la = e5(at.lat); val ln = e5(at.lng)
        val p = s.places().firstOrNull { it.lat5 == la && it.lng5 == ln && it.name == name } ?: HPlace(0, name, null, la, ln, label).let { it.copy(id = s.putPlace(it)) }
        s.putTrip(HTrip(0, p.id, startMs, zoneId, endMs, distanceM, took)); return true
    }

    // ---- formatting (S3-9, S4-1) ----
    fun zone(id: String): ZoneId = runCatching { ZoneId.of(id) }.getOrDefault(ZoneId.of("UTC"))
    /** mi; ft under 0.1 mi; never km. */
    fun dist(m: Int): String = Us.miFt(m)
    fun took(s: Int) = "took ${maxOf(1, (s / 60.0).roundToInt())} min"
    fun whenText(t: HTrip, device: ZoneId, today: LocalDate, h24: Boolean): String {
        val z = ZonedDateTime.ofInstant(Instant.ofEpochMilli(t.startUtcMs), zone(t.startZone))
        val d = z.withZoneSameInstant(device).toLocalDate()
        val day = when (d) { today -> "Today"; today.minusDays(1) -> "Yesterday"
            else -> if (d.year == today.year) z.format(DateTimeFormatter.ofPattern("MMM d", Locale.US)) else z.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)) }
        val tm = z.format(DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a", Locale.US))
        val ambiguous = z.zone.rules.getValidOffsets(z.toLocalDateTime()).size > 1   // fall-back hour
        val abbr = if (zone(t.startZone).normalized() != device.normalized() || ambiguous)
            " " + java.util.TimeZone.getTimeZone(z.zone).getDisplayName(z.zone.rules.isDaylightSavings(z.toInstant()), java.util.TimeZone.SHORT, Locale.US) else ""
        return "$day $tm$abbr"
    }
    /** Group by the device's local date (never "now - 24h"). */
    fun groups(trips: List<HTrip>, device: ZoneId): List<Pair<LocalDate, List<HTrip>>> =
        trips.sortedByDescending { it.startUtcMs }.groupBy { Instant.ofEpochMilli(it.startUtcMs).atZone(device).toLocalDate() }.toList()
}
