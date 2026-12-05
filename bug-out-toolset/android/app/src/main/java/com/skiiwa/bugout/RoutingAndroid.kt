package com.skiiwa.bugout

import android.content.Context
import java.io.File

/** Valhalla (valhalla-mobile AAR, on-device C++). Tiles are adb-pushed/downloaded, never in the APK. */
class ValhallaEngine private constructor(private val v: com.valhalla.valhalla.Valhalla) : RoadEngine {
    override val name = "Valhalla"
    // 0.6.13: interruptible lock. Root cause of slow/failed mode switches: cancelled (stale-mode) routing jobs kept their
    // blocking calls queued on one non-interruptible synchronized lock, so the new mode's routes waited behind them.
    // 0.6.14: InterruptedException is caught in EngineLock (cancelled caller gets null/empty, never a crash).
    // A native call already in flight still runs to completion and holds the lock; RouteGen drops its superseded result.
    private val lock = EngineLock()
    override fun route(r: RouteReq): RoadRoute? = lock.run(null) {
        runCatching { ValhallaJson.parseRoute(v.routeRaw(ValhallaJson.routeRequest(r)), r.excludes.map { it.name }, r.mode) }
            .onFailure { RouteErr.last = RouteErr.code(it); android.util.Log.w("BugOutRoute", "route failed: ${RouteErr.last}") }.getOrNull()   // vc114 E4: code only, release too
    }
    override fun routes(r: RouteReq): List<RoadRoute> = lock.run(emptyList()) {
        runCatching { ValhallaJson.parseRoutes(v.routeRaw(ValhallaJson.routeRequest(r)), r.excludes.map { it.name }, r.mode) }
            .onFailure { if (BuildConfig.DEBUG) android.util.Log.w("BugOutRoute", "routes failed: ${it.message}") }.getOrDefault(emptyList())
    }
    override fun matrix(sources: List<LatLon>, targets: List<LatLon>, mode: TravelMode, excludes: List<Hazard>, walkKmh: Double?): List<List<Double?>>? = lock.run(null) {
        runCatching { ValhallaJson.parseMatrix(v.matrixRaw(ValhallaJson.matrixRequest(sources, targets, mode, excludes, walkKmh)), sources.size, targets.size) }
            .onFailure { if (BuildConfig.DEBUG) android.util.Log.w("BugOutRoute", "matrix failed: ${it.message}") }.getOrNull()
    }
    companion object {
        fun tilesFile(ctx: Context) = File(ctx.getExternalFilesDir(null), "valhalla/tiles.tar")
        @Volatile private var inst: ValhallaEngine? = null
        @Volatile var status: String = "not loaded"; private set
        fun get(ctx: Context): ValhallaEngine? = inst ?: synchronized(this) {
            inst ?: run {
                val tar = tilesFile(ctx)
                if (!tar.exists()) { status = "tiles missing: ${tar.absolutePath}"; return null }
                runCatching {
                    val dir = tar.parentFile!!
                    val cfg = File(ctx.filesDir, "valhalla.json")
                    cfg.writeText(ctx.assets.open("valhalla.json").bufferedReader().readText().replace("__DIR__", dir.absolutePath))
                    ValhallaEngine(com.valhalla.valhalla.Valhalla(cfg.absolutePath)).also { inst = it
                        status = "Valhalla · tiles ${tar.length() / 1_000_000} MB" }
                }.onFailure { status = "engine error: ${it.message}"; if (BuildConfig.DEBUG) android.util.Log.e("BugOutRoute", "init", it) }.getOrNull()
            }
        }
    }
}

/** vc114 E4: why the last on-device route failed, as a short code only (Valhalla error_code or exception class). Never the raw
 *  engine text (it can carry coordinates), never a key. Best effort: the last failure of any caller (one engine lock). */
object RouteErr {
    enum class Kind { OFF_MAP, AVOIDED, NO_PATH, OTHER, TIMEOUT }
    @Volatile var last: String? = null
    private val CODE = Regex("""error_code\D{0,4}(\d{3})""")
    fun code(t: Throwable): String { val m = t.message.orEmpty(); if (t is Route126.Timeout) return Route126.CODE
        return CODE.find(m)?.groupValues?.get(1) ?: when { "No suitable edges" in m -> "171"; "No path could be found" in m -> "442"; else -> t.javaClass.simpleName } }
    fun kind(code: String?, hadExcludes: Boolean): Kind? = when (code) { null -> null; "171" -> Kind.OFF_MAP; Route126.CODE -> Kind.TIMEOUT; "442" -> if (hadExcludes) Kind.AVOIDED else Kind.NO_PATH; else -> Kind.OTHER }
    /** Copy proposed for Da Vinci. */
    fun text(k: Kind?) = when (k) { Kind.OFF_MAP -> "the pin is outside the offline map or far from any road"
        Kind.AVOIDED -> "every route crosses an avoided area"; Kind.TIMEOUT -> "routing took longer than 20 s, tap Retry"; else -> "no road path between these points" }
}
