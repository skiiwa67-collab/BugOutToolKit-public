package com.skiiwa.bugout

import android.content.Context
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.*
import kotlin.math.cos

/** Always-saved area (0.6.14: radius adjustable, default 10 mi). Centers on saved home; until a home exists, the DFW demo extract.
 *  Local PMTiles win over the online style (no online pack is made when the extract is present). Packs are keyed by style + app version. */
object OfflineArea {
    /** 0.6.81 #11: default save radius around home is 75 mi; the pref key moved so the new default applies once (Settings can still change it). */
    const val DEFAULT_MI = 75.0; const val MAX_MI = 75f; const val PREF = "offlineMi81"
    @Volatile var miles = DEFAULT_MI
    /** Skippy (c): an update keeps the user's radius (pre-0.6.81 key "offlineMi"); only a fresh install gets 75 mi. */
    const val OLD_PREF = "offlineMi"; const val OLD_DEFAULT = 10.0
    fun pickMiles(new: Float?, old: Float?) = (new ?: old)?.toDouble() ?: DEFAULT_MI
    fun loadMiles(p: android.content.SharedPreferences) = pickMiles(if (p.contains(PREF)) p.getFloat(PREF, 0f) else null, if (p.contains(OLD_PREF)) p.getFloat(OLD_PREF, 0f) else null)
    /** Helios 11: grow past the radius already saved only on unmetered Wi-Fi; otherwise keep the existing pack's radius. Old packs are never deleted. */
    /** 0.6.82 (Skippy F-P2-5): a fresh install (no saved pack) also gets the full radius only on unmetered Wi-Fi; on cellular it starts at [OLD_DEFAULT]. */
    fun effectiveMiles(want: Double, have: Double?, unmetered: Boolean): Double { val base = have ?: minOf(want, OLD_DEFAULT); return if (want <= base || unmetered) want else base }
    fun unmetered(ctx: Context): Boolean { val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
        val nc = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED) && nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) }
    const val OLD_DAYS = 30
    fun key(label: String, c: LatLon, mi: Double, style: String, ver: String) = "%s:%.4f,%.4f:r%.0f:%s:%s".format(label, c.lat, c.lng, mi, style, ver)
    /** Per-pack status line: MB, build date, amber when older than 30 days. */
    data class PackStatus(val text: String, val old: Boolean)
    fun packStatus(sizeBytes: Long, builtMs: Long, now: Long, name: String): PackStatus { val days = ((now - builtMs) / 86_400_000L).toInt()
        return PackStatus("$name · ${sizeBytes / 1_000_000} MB · built ${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(builtMs))}" +
            (if (days > OLD_DAYS) " · $days days old, update when online" else ""), days > OLD_DAYS) }
    /** Tiles z8..14 for the saved square around [c] plus 20% headroom (tile-edge overlap). */
    fun tiles(c: LatLon, mi: Double, zMin: Int = 8, zMax: Int = 14): Long { val dLat = mi * 1.609 / 111.0; val dLng = dLat / cos(Math.toRadians(c.lat))
        fun tx(lng: Double, z: Int) = Math.floor((lng + 180) / 360 * (1 shl z)).toLong()
        fun ty(lat: Double, z: Int) = Math.floor((1 - Math.log(Math.tan(Math.toRadians(lat)) + 1 / Math.cos(Math.toRadians(lat))) / Math.PI) / 2 * (1 shl z)).toLong()
        return (zMin..zMax).sumOf { z -> (tx(c.lng + dLng, z) - tx(c.lng - dLng, z) + 1) * (ty(c.lat - dLat, z) - ty(c.lat + dLat, z) + 1) } }
    fun tileCap(c: LatLon, mi: Double) = maxOf(6000L, (tiles(c, mi) * 1.2).toLong())
    fun tileLimitText(limit: Long) = "Offline area too big: hit the $limit-tile limit. Make the saved area smaller in Settings."
    fun bounds(c: LatLon, MILES: Double = miles): LatLngBounds {
        val dLat = MILES * 1.609 / 111.0; val dLng = dLat / cos(Math.toRadians(c.lat))
        return LatLngBounds.from(c.lat + dLat, c.lng + dLng, c.lat - dLat, c.lng - dLng)
    }
    /** vc139 (Skippy P1-1): typed result instead of matching status strings. Everything but [Progress] is terminal. */
    sealed class Ev(val text: String) { class Progress(t: String) : Ev(t); class Done(t: String) : Ev(t); class Local(t: String) : Ev(t); class Failed(t: String) : Ev(t)
        val terminal get() = this !is Progress }
    /** vc139 (Skippy P1-2): exactly one in-flight region. A new run stops and deletes the unfinished one first; stale observers are ignored by generation. */
    private var region: OfflineRegion? = null; private var gen = 0
    internal fun stopInFlight() { region?.let { r -> runCatching { r.setDownloadState(OfflineRegion.STATE_INACTIVE)
        r.delete(object : OfflineRegion.OfflineRegionDeleteCallback { override fun onDelete() {}; override fun onError(error: String) {} }) } }; region = null }
    /** Error policy: the first error of a region is its one failure; the region is set INACTIVE so it stops (terminal), later errors are dropped. */
    class Once { private var hit = false; fun first(): Boolean = !hit.also { hit = true } }
    fun ensure(ctx: Context, center: LatLon, label: String, force: Boolean = false, onStatus: (String) -> Unit) = ensureEv(ctx, center, label, force) { onStatus(it.text) }
    fun ensureEv(ctx: Context, center: LatLon, label: String, force: Boolean = false, onEv: (Ev) -> Unit) {   // vc137: force = Settings Re-download
        val pm = java.io.File(ctx.getExternalFilesDir(null), PMTILES_NAME)
        if (pm.exists()) { onEv(Ev.Local(packStatus(pm.length(), pm.lastModified(), System.currentTimeMillis(), "Local map $PMTILES_NAME (used instead of online)").text)); return }
        val prefs = ctx.getSharedPreferences("bugout", Context.MODE_PRIVATE)
        val have = prefs.getFloat("offline_mi_saved", -1f).takeIf { it > 0 }?.toDouble() ?: prefs.getString("offline_key", null)?.let { ctx.getSharedPreferences("general", 0).getFloat(OLD_PREF, OLD_DEFAULT.toFloat()).toDouble() }
        val mi = effectiveMiles(miles, have, unmetered(ctx))
        val key = key(label, center, mi, STYLE_URL, BuildConfig.VERSION_NAME)
        if (!force && prefs.getString("offline_key", null) == key) { onEv(Ev.Done("Saved area: $label (cached)")); return }
        stopInFlight(); val my = ++gen
        val def = OfflineTilePyramidRegionDefinition(STYLE_URL, bounds(center, mi), 8.0, 14.0,
            ctx.resources.displayMetrics.density)
        // 0.6.81 #11: 75 mi at z8-14 is ~18k tiles (default cap 6000), so the cap follows the area.
        OfflineManager.getInstance(ctx).setOfflineMapboxTileCountLimit(tileCap(center, mi))
        OfflineManager.getInstance(ctx).createOfflineRegion(def, key.toByteArray(),
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    if (my != gen) { runCatching { offlineRegion.delete(object : OfflineRegion.OfflineRegionDeleteCallback { override fun onDelete() {}; override fun onError(error: String) {} }) }; return }
                    region = offlineRegion; val once = Once()
                    fun end(ev: Ev) { if (my == gen && once.first()) { runCatching { offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE) }; if (ev is Ev.Done) region = null; onEv(ev) } }
                    offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                        override fun onStatusChanged(s: OfflineRegionStatus) { if (my != gen) return
                            OfflineMap137.lastBytes = s.completedResourceSize
                            if (s.isComplete) { prefs.edit().putString("offline_key", key).putFloat("offline_mi_saved", maxOf(mi, have ?: 0.0).toFloat()).putLong(OfflineMap137.SAVED_MS, System.currentTimeMillis()).putLong(OfflineMap137.SAVED_BYTES, s.completedResourceSize).apply(); end(Ev.Done("Saved area: $label (complete)")) }
                            else onEv(Ev.Progress("Saving ${Us.dist(mi / Us.MI_PER_KM)} $label: ${s.completedResourceCount}/${s.requiredResourceCount} · ${MapTiles.Status.mb(s.completedResourceSize)}"))
                        }
                        override fun onError(error: OfflineRegionError) { end(Ev.Failed("Offline save error: ${error.message}")) }
                        override fun mapboxTileCountLimitExceeded(limit: Long) { end(Ev.Failed(tileLimitText(limit))) }
                    })
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }
                override fun onError(error: String) { if (my == gen) onEv(Ev.Failed("Offline save error: $error")) }
            })
    }
}
