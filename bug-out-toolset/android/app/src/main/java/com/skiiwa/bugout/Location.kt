package com.skiiwa.bugout

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import androidx.core.location.LocationManagerCompat
import androidx.core.content.ContextCompat

object HomeStore {
    private fun p(c: Context) = c.getSharedPreferences("bugout", Context.MODE_PRIVATE)
    fun get(c: Context): LatLon? = p(c).run {
        if (contains("home_lat")) LatLon(getFloat("home_lat", 0f).toDouble(), getFloat("home_lng", 0f).toDouble()) else null
    }
    fun set(c: Context, h: LatLon) = p(c).edit().putFloat("home_lat", h.lat.toFloat()).putFloat("home_lng", h.lng.toFloat()).apply()
    fun clear(c: Context) = p(c).edit().remove("home_lat").remove("home_lng").apply()
}

/** One-shot current fix (falls back to last known). Caller must hold location permission. */
@SuppressLint("MissingPermission")
/** A GPS fix with its timestamp. Older than STALE_MS = stale: shown with its age, never treated as live. */
data class GpsFix(val at: LatLon, val timeMs: Long, val speedMps: Double? = null, val accM: Double? = null, val speedAccOk: Boolean = false) {
    fun stale(now: Long = System.currentTimeMillis()) = now - timeMs > STALE_MS
    companion object { /** 0.6.22 (Perseus #9): Setting. */ @JvmStatic var STALE_MS = 5 * 60_000L
        set(v) { field = v; Tunables.warnRange("gpsStaleMs", v.toDouble(), 30_000.0, 1_800_000.0) } }
}
/** 0.6.14: one clock. Fix time = wall now minus the fix's age on the monotonic elapsed-realtime clock; carries accuracy. */
fun android.location.Location.toFix(): GpsFix {
    val ageMs = ((android.os.SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos) / 1_000_000).coerceAtLeast(0)
    return GpsFix(LatLon(latitude, longitude), System.currentTimeMillis() - ageMs, if (hasSpeed()) speed.toDouble() else null,
        if (hasAccuracy()) accuracy.toDouble() else null, android.os.Build.VERSION.SDK_INT >= 26 && hasSpeedAccuracy()) }
fun currentFixTimed(c: Context, cb: (GpsFix?) -> Unit) {
    val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val last = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    last?.let { cb(it.toFix()) }
    val prov = if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
    runCatching {
        LocationManagerCompat.getCurrentLocation(lm, prov, null as android.os.CancellationSignal?, ContextCompat.getMainExecutor(c), androidx.core.util.Consumer<android.location.Location?> { loc ->
            if (loc != null) cb(loc.toFix()) else if (last == null) cb(null)
        })
    }.onFailure { if (last == null) cb(null) }
}
fun currentFix(c: Context, cb: (LatLon?) -> Unit) {
    val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val last = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    last?.let { cb(LatLon(it.latitude, it.longitude)) }
    val prov = if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
    runCatching {
        LocationManagerCompat.getCurrentLocation(lm, prov, null as android.os.CancellationSignal?, ContextCompat.getMainExecutor(c), androidx.core.util.Consumer<android.location.Location?> { loc ->
            if (loc != null) cb(LatLon(loc.latitude, loc.longitude)) else if (last == null) cb(null)
        })
    }.onFailure { if (last == null) cb(null) }
}

/** 0.6.66 (Skippy): the pin toast shows 3 decimals (~100 m), not 5. */
fun fmt3(l: LatLon) = "%.3f, %.3f".format(l.lat, l.lng)
fun fmt(l: LatLon?) = l?.let { "%.5f, %.5f".format(it.lat, it.lng) } ?: "not set"

/** 0.6.18: last known location (GPS or network), null if none or no permission. Never waits. */
fun lastKnownFix(c: Context): GpsFix? = runCatching { val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }?.toFix() }.getOrNull()
