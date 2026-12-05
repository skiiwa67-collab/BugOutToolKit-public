package com.skiiwa.bugout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * vc124 (Chris 11:21 / 11:23): API keys.
 * - One slot: search, speed limit and hazmat already read TrafficKey (Keystore) then BuildConfig.TOMTOM_KEY (debug only, from the
 *   untracked local config / TOMTOM_API_KEY secret; release = ""). The Settings row and live traffic read the Keystore slot only,
 *   so the debug build said "no key" while search said "Powered by TomTom". [live] is now the one read for all of them.
 * - End users never have a key: normal Settings shows one read-only line per key ([statusLine]); entry and the
 *   "Keys & services" panel live in Settings › Debug build only (Dev Options), BuildConfig.DEBUG.
 * - State comes from the real search and traffic calls ([record]); no polling. Nothing here ever shows or logs any part of a key.
 * The app uses one API key (TomTom: traffic tiles, search, speed limit, hazmat). Valhalla and Nominatim need none.
 */
object Key124 {
    fun live(ctx: android.content.Context): String = pick(stored(ctx), BuildConfig.TOMTOM_KEY)
    fun pick(stored: String, build: String) = stored.ifEmpty { build }
    private fun stored(ctx: android.content.Context) = runCatching { TrafficKey.get(ctx) }.getOrDefault("")

    enum class Source(val label: String) { BUILD("build config"), USER("user-entered"), NONE("none") }
    enum class State(val label: String) { PRESENT("present"), MISSING("missing"), REJECTED("rejected"), NETWORK("network error"), QUOTA("quota") }
    fun source(stored: String, build: String) = when { stored.isNotEmpty() -> Source.USER; build.isNotEmpty() -> Source.BUILD; else -> Source.NONE }

    /** The last real call: service, HTTP code (null = no response), short message, when. Never the key or the URL. */
    data class Check(val service: String, val code: Int?, val msg: String, val at: Long)
    @Volatile var last: Check? = null; private set
    @Volatile var lastErr: Check? = null; private set
    const val SEARCH = "Search"; const val TRAFFIC = "Live traffic"
    /** From the existing calls only. [msg] is cut and scrubbed of any key=… query value. */
    fun record(service: String, code: Int?, msg: String?, at: Long = System.currentTimeMillis()) {
        val c = Check(service, code, scrub(msg), at); last = c; if (code != 200) lastErr = c }
    fun reset() { last = null; lastErr = null }
    fun scrub(msg: String?): String = Traffic.redact(msg).replace(Regex("[A-Za-z0-9]{24,}"), "***").take(80)
    fun state(hasKey: Boolean, c: Check?): State = when {
        !hasKey -> State.MISSING; c == null || c.code == 200 -> State.PRESENT
        c.code == 401 || c.code == 403 -> State.REJECTED; c.code == 429 -> State.QUOTA; c.code == null -> State.NETWORK; else -> State.PRESENT }

    /** Normal Settings: one read-only line per key. */
    fun statusLine(hasKey: Boolean, c: Check?): String = "Live traffic: " + if (state(hasKey, c) == State.PRESENT) "active" else "off"
    /** Dev Options › Keys & services rows (label to value). */
    fun rows(src: Source, hasKey: Boolean, c: Check?, now: Long, err: Check? = lastErr): List<Pair<String, String>> = listOf(
        "Key" to "TomTom (traffic, search, speed limit, hazmat)", "Source" to src.label, "State" to state(hasKey, c).label,
        "Last check" to (c?.let { "${it.service} · " + DataAge.of(it.at, now) } ?: "none yet"),
        "Last error" to (err?.let { (it.code?.let { k -> "HTTP $k" } ?: "no response") + " · " + it.msg + " · " + it.service + " · " + DataAge.of(it.at, now) } ?: "none"))
}

/** Settings › Map & Routing: the read-only key status (replaces the key field and Save). */
@Composable fun KeyStatus124(key: String) = Text(Key124.statusLine(key.isNotEmpty(), Key124.last), color = Color(0xFFB8B8B8), fontSize = 16.sp,
    modifier = Modifier.testTag("settings:keyStatus"))

/** Settings › Debug build only: key entry (moved from Map & Routing) and the Keys & services panel. */
@Composable fun KeysDev124(key: String, onKey: (String) -> Unit) { val ctx = LocalContext.current; var keyIn by remember { mutableStateOf("") }
    SubHead("Keys & services")
    Key124.rows(Key124.source(runCatching { TrafficKey.get(ctx) }.getOrDefault(""), BuildConfig.TOMTOM_KEY), key.isNotEmpty(), Key124.last, System.currentTimeMillis())
        .forEach { (l, v) -> Text("$l: $v", color = Fg, fontSize = 16.sp) }
    if (TrafficKey.needsReentry(ctx)) Text(TrafficKey.REENTER, color = Color(0xFFFFB300), fontSize = 16.sp)   // 0.6.15 item 18
    OutlinedTextField(keyIn, { keyIn = it.trim() }, Modifier.fillMaxWidth().testTag("dev:keyIn"), label = { Text("TomTom key") }, singleLine = true,
        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password, autoCorrectEnabled = false))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton({ if (keyIn.isNotEmpty()) { TrafficKey.set(ctx, keyIn); keyIn = ""; onKey(Key124.live(ctx)) } }, Modifier.heightIn(min = 48.dp)) { Text("Save") }
        if (runCatching { TrafficKey.get(ctx) }.getOrDefault("").isNotEmpty()) TextButton({ TrafficKey.clear(ctx); onKey(Key124.live(ctx)) }, Modifier.heightIn(min = 48.dp)) { Text("Clear") } }
    Text("Stored encrypted on this phone (Android Keystore). Never in the app file, never shared.", color = Color.Gray, fontSize = 16.sp) }
