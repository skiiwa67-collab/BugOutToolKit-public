package com.skiiwa.bugout

import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf

/**
 * vc126c: live traffic defaults ON (fresh install and upgrade) unless the user explicitly turned it off.
 * Root cause of "off": App() held it in `remember { mutableStateOf(false) }` - default OFF and never saved,
 * so every restart (and each new App() composition) came back off. Now the choice is kept in prefs "traffic126".
 */
object LiveTraffic126 {
    const val PREFS = "traffic126"; const val KEY = "on"
    /** No saved choice -> ON. */
    fun initial(saved: Boolean?): Boolean = saved ?: true
    fun load(ctx: Context): Boolean { val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE); return initial(if (p.contains(KEY)) p.getBoolean(KEY, true) else null) }
    fun save(ctx: Context, on: Boolean) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
    /** Compose state that writes every user change through to prefs. */
    fun state(ctx: Context): MutableState<Boolean> = Saved(mutableStateOf(load(ctx))) { save(ctx, it) }
    private class Saved(private val s: MutableState<Boolean>, private val put: (Boolean) -> Unit) : MutableState<Boolean> by s {
        override var value: Boolean get() = s.value; set(v) { if (v != s.value) put(v); s.value = v } }
}
