package com.skiiwa.bugout

/** 0.6.59 debug-only map frame timing (`--ez frameStats true`): MapLibre's per-frame encode/render times, summarised every [WINDOW] frames to logcat tag BugOutFrame. */
object FrameStats {
    const val WINDOW = 240
    @Volatile var on = false
    private val enc = ArrayList<Double>(); private val ren = ArrayList<Double>()
    fun pct(xs: List<Double>, p: Double): Double = xs.sorted().let { if (it.isEmpty()) 0.0 else it[((it.size - 1) * p).toInt()] }
    /** MapLibre reports seconds; kept and logged in milliseconds. */
    @Synchronized fun add(eSec: Double, rSec: Double) { enc += eSec * 1000; ren += rSec * 1000
        if (ren.size >= WINDOW) { android.util.Log.i("BugOutFrame", summary(enc, ren, Outline.on)); enc.clear(); ren.clear() } }
    fun summary(e: List<Double>, r: List<Double>, outlines: Boolean) = "outlines=${if (outlines) "on" else "off"} n=${r.size} " +
        "render ms p50=%.2f p90=%.2f p99=%.2f mean=%.2f encode ms p50=%.2f p90=%.2f".format(java.util.Locale.US, pct(r, .5), pct(r, .9), pct(r, .99), r.average(), pct(e, .5), pct(e, .9))
}
