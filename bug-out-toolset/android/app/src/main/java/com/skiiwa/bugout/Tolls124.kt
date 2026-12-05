package com.skiiwa.bugout

/**
 * vc124 (Chris 11:21): Settings › Route options "No tolls" read backwards; the row is now "Tolls".
 * ON = tolls are acceptable (the toll routes stand; no separate avoid-tolls run). OFF = avoid tolls (Alt Routes also runs the
 * No tolls option, use_tolls=0). Stored as "tolls_ok" in the "alt120" prefs; the first load migrates the old "opts" value so the
 * current choice keeps its meaning: old No tolls ON (asked for a no-toll route) -> Tolls OFF; old No tolls OFF -> Tolls ON.
 */
object Tolls124 {
    const val LABEL = "Tolls"; const val PREF = "tolls_ok"
    /** Old "opts" (null = never saved = DEFAULT, which ran No tolls) -> tolls_ok. */
    fun migrate(opts: String?): Boolean = Alt120.Kind.NO_TOLLS !in Alt120.decode(opts)
    fun ok(ks: List<Alt120.Kind>) = Alt120.Kind.NO_TOLLS !in ks
    /** The options a tap runs for a given Tolls switch: OFF adds No tolls, ON drops it. */
    fun apply(ks: List<Alt120.Kind>, tollsOk: Boolean): List<Alt120.Kind> =
        Alt120.Kind.values().filter { if (it == Alt120.Kind.NO_TOLLS) !tollsOk else it in ks }
    fun load(p: android.content.SharedPreferences): List<Alt120.Kind> { val opts = p.getString("opts", null)
        if (!p.contains(PREF)) p.edit().putBoolean(PREF, migrate(opts)).apply()   // one-time, keeps the meaning
        return apply(Alt120.decode(opts), p.getBoolean(PREF, migrate(opts))) }
    fun save(ctx: android.content.Context, tollsOk: Boolean) { ctx.getSharedPreferences("alt120", 0).edit().putBoolean(PREF, tollsOk).apply()
        Alt120.save(ctx, apply(Alt120.enabled, tollsOk)) }
}
