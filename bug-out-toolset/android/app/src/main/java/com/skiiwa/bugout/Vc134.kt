package com.skiiwa.bugout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** vc134 item 2 (davinci-alt-routes-camera-v1): an alt card tap fits THAT route into the clear area between the banner and the sheet.
 *  AR-3: read-only on GpsHub/heading; the camera never writes back. Pure pads/clamps here (App() size). */
object AltCam134 {
    const val EDGE_DP = 24f; const val RIGHT_EXTRA_DP = 16f; const val CONTROL_COL_DP = 72f
    const val MIN_ZOOM = 4.0; const val MAX_ZOOM = 17.0; const val MIN_CLEAR_DP = 120f; const val EASE_MS = 450
    /** Measured top banner bottom (dp) and the Alt sheet height (dp); re-fit when the sheet snaps. */
    var topDp by mutableFloatStateOf(0f); var sheetDp by mutableFloatStateOf(0f)
    data class Pads(val l: Float, val t: Float, val r: Float, val b: Float)
    fun pads(bannerDp: Float, sheetH: Float, screenWDp: Float, screenHDp: Float): Pads {
        val p = Pads(EDGE_DP, bannerDp + EDGE_DP, CONTROL_COL_DP + RIGHT_EXTRA_DP, sheetH + EDGE_DP)
        val clearH = screenHDp - p.t - p.b; val clearW = screenWDp - p.l - p.r
        return if (clearH < MIN_CLEAR_DP || clearW < MIN_CLEAR_DP) Pads(p.l / 2, p.t / 2, p.r / 2, p.b / 2) else p
    }
    /** Clamp 4..17 and never closer than the follow zoom. */
    fun zoom(fit: Double, followZoom: Double?): Double = fit.coerceIn(MIN_ZOOM, minOf(MAX_ZOOM, followZoom ?: MAX_ZOOM).coerceAtLeast(MIN_ZOOM))
    /** Fitting is north-up and flat; the follow restores pitch/bearing when the preview is dismissed. */
    const val FIT_PITCH = 0.0; const val FIT_BEARING = 0.0
    fun sheetKey() = (sheetDp / 8f).toInt()
}

/** vc134 item 3: app relaunch mid-nav resumes the follow (FOCUS zoom), not the whole-route overview (was stuck at the 50 mi scale). */
object Resume134 {
    const val PREF = "resume134"; const val KEY = "navKey"
    /** Only a hash of the destination key is stored, never coordinates. */
    fun hash(pinKey: String) = pinKey.hashCode().toString(16)
    fun isResume(stored: String?, now: String) = stored != null && stored == now
    var pending by mutableStateOf(false)
    /** One-shot: MapView skips the per-destination nav fit on a resume. */
    var skipFit = false
    /** Called when guidance turns on. Returns true when this is the same trip resumed after a relaunch. */
    fun begin(ctx: android.content.Context, pinKey: String): Boolean { val p = ctx.getSharedPreferences(PREF, 0); val h = hash(pinKey)
        val r = isResume(p.getString(KEY, null), h) && !started; started = true; p.edit().putString(KEY, h).apply()
        if (r) { pending = true; skipFit = true }; return r }
    /** Process-local: a trip already begun in this process is never a "resume". */
    var started = false
    fun clear(ctx: android.content.Context) { started = false; ctx.getSharedPreferences(PREF, 0).edit().remove(KEY).apply() }
}

/** vc134 item 4: the 3D sky band (opaque gradient behind the banner) is gone; the map draws full-screen under the chrome; camera padding does the framing. */
object Sky134 { const val DRAW_BAND = false }

/** vc134 item 1: steeper default 3D tilt (Chris: "default 3d view is almost exactly what the 2d view is"). MapLibre max pitch is 60. */
object Tilt134 { const val LOW = 30.0; const val HIGH = 60.0 }

/** vc134 item 7 (ME-1/MU-2): Settings › Map › Data "Allow online satellite streaming". Off = no online imagery requests; a saved satellite
 *  pack (pmtiles in the app's files dir) still renders; with no pack the vector map shows (never blank). */
object SatData134 {
    const val PREF = "satdata134"; const val KEY = "stream"
    const val LABEL = "Allow online satellite streaming"
    const val HELPER = "Off saves data. Satellite uses saved tiles when offline."
    var stream by mutableStateOf(true); private set
    fun load(c: android.content.Context) { stream = c.getSharedPreferences(PREF, 0).getBoolean(KEY, true) }
    fun set(c: android.content.Context, v: Boolean) { stream = v; c.getSharedPreferences(PREF, 0).edit().putBoolean(KEY, v).apply() }
    enum class Use { ONLINE, PACK, BASE }
    fun use(stream: Boolean, hasPack: Boolean) = when { stream -> Use.ONLINE; hasPack -> Use.PACK; else -> Use.BASE }
    fun isPackName(n: String) = n.endsWith(".pmtiles") && n.contains("sat", ignoreCase = true)
    fun pack(c: android.content.Context): java.io.File? = listOfNotNull(c.getExternalFilesDir(null), c.filesDir).flatMap { d -> d.listFiles()?.toList().orEmpty() }
        .firstOrNull { it.isFile && it.length() > 0 && isPackName(it.name) }
}
