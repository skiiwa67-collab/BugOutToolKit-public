package com.skiiwa.bugout

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.*
import java.util.Locale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp

/** 0.6.76 (Chris 0b): voice is OFF by default. Settings: Off / Turns only (one short prompt just before each turn) / Full (half a
 *  mile out and again just before). V1: prompts use USAGE_ASSISTANCE_NAVIGATION_GUIDANCE and take transient audio focus with
 *  ducking, so music / car Bluetooth dips instead of swallowing them. V2/V3: the engine lives here (application context), not
 *  in the Activity, so rotation keeps it; a prompt asked for before init finishes is queued and spoken once ready. */
enum class VoiceMode(val label: String, val note: String) {
    OFF("Off", "Turns are shown, not spoken."),
    TURNS("Turns only", "One short prompt just before each turn."),
    FULL("Full", "Spoken about half a mile out and again just before each turn.") }
object NavVoice {
    const val FAR_KM = VoicePlan.FAR_KM; const val NEAR_KM = VoicePlan.NEAR_KM; const val PREF = "voiceMode"
    var mode by mutableStateOf(VoiceMode.OFF)
    val muted get() = mode == VoiceMode.OFF
    private var tts: TextToSpeech? = null; @Volatile private var ready = false; @Volatile private var pending: String? = null
    private var am: android.media.AudioManager? = null; private var focus: android.media.AudioFocusRequest? = null
    private val attrs = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build()
    /** Old 0.6.75 "voiceMuted" is ignored on purpose: 0.6.76 starts everyone at Off (Chris never uses voice). */
    fun load(c: Context) { mode = parse(c.getSharedPreferences("general", 0).getString(PREF, null)) }
    fun parse(v: String?) = VoiceMode.entries.firstOrNull { it.name == v } ?: VoiceMode.OFF
    fun setMode(c: Context, m: VoiceMode) { mode = m; c.getSharedPreferences("general", 0).edit().putString(PREF, m.name).apply(); if (m == VoiceMode.OFF) runCatching { tts?.stop(); release() } }
    /** 0 = nothing to say, 1 = far prompt, 2 = near prompt. Turns-only never gives the far prompt. Pure. */
    fun due(toNextKm: Double, saidFar: Boolean, saidNear: Boolean, m: VoiceMode = VoiceMode.FULL): Int = VoicePlan.due(toNextKm, saidFar, saidNear, m)
    fun phrase(dist: String, step: String, near: Boolean) = VoicePlan.phrase(dist, step, near)
    fun init(c: Context) { if (tts != null || muted) return
        val app = c.applicationContext; am = app.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
        tts = TextToSpeech(app) { st -> ready = st == TextToSpeech.SUCCESS
            if (ready) runCatching { tts?.language = Locale.US; tts?.setAudioAttributes(attrs)
                tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { release() }
                    @Deprecated("old API") override fun onError(id: String?) { release() } })
                pending?.let { pending = null; speak(it) } } } }
    private fun grab() { val a = am ?: return
        val f = focus ?: android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attrs).build().also { focus = it }
        runCatching { a.requestAudioFocus(f) } }
    private fun release() { val a = am ?: return; focus?.let { runCatching { a.abandonAudioFocusRequest(it) } } }
    fun speak(text: String) { if (muted) return; if (!ready) { pending = text; return }
        grab(); runCatching { tts?.setAudioAttributes(attrs); tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav") } }
    /** 0.6.88: stop anything speaking and drop a queued prompt (reroute, alternate picked, off route). */
    /** 0.6.90 #3: last words ("You have arrived") survive the nav-end shutdown for [FAREWELL_MS]. */
    const val FAREWELL_MS = 5_000L; @Volatile var farewellUntil = 0L
    fun farewelling(now: Long = System.currentTimeMillis()) = now < farewellUntil
    fun farewell(text: String) { if (muted) return; farewellUntil = System.currentTimeMillis() + FAREWELL_MS; speak(text) }
    fun cancel() { pending = null; runCatching { tts?.stop() }; release() }
    fun shutdown() { runCatching { tts?.stop(); tts?.shutdown() }; release(); tts = null; ready = false; pending = null }
}

/** Speaks the next turn while navigating (plan: [VoicePlan]). The engine is shut down when navigation ends, not on rotation. */
@Composable
fun NavVoiceEffect(active: Boolean, r: RoadRoute?, p: Nav.Progress?, off: Boolean = false) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(active, NavVoice.mode) { NavVoice.load(ctx); if (active && !NavVoice.muted) NavVoice.init(ctx) else { kotlinx.coroutines.delay((NavVoice.farewellUntil - System.currentTimeMillis()).coerceAtLeast(0)); NavVoice.shutdown() } }
    var vs by remember { mutableStateOf(VoicePlan.State()) }
    LaunchedEffect(active, r, p, off) {   // 0.6.88: active route only; reroute/alternate cancels; silent while off route
        if (!active || NavVoice.muted) { if (vs.key != 0 && !NavVoice.farewelling()) NavVoice.cancel(); vs = VoicePlan.State(); return@LaunchedEffect }
        val o = VoicePlan.next(vs, r, p, off, NavVoice.mode); vs = o.state
        if (o.cancel) NavVoice.cancel(); o.say?.let { NavVoice.speak(it) } }
}

/** 0.6.75 (FULL-PASS P0-1, short-term fix): the screen stays on while navigating so GPS and the banner keep updating. */
@Composable
fun KeepScreenOnWhile(on: Boolean) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    DisposableEffect(on) { val w = (ctx as? android.app.Activity)?.window
        if (on) w?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { w?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } }
}

/** Settings: voice prompts. Off (default) / Turns only / Full. */
@Composable
fun VoiceSettingsBlock() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { NavVoice.load(ctx) }
    androidx.compose.material3.Text("Voice (spoken turns)", color = Fg, fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp))
    VoiceMode.entries.forEach { m -> androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { NavVoice.setMode(ctx, m) },
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        androidx.compose.material3.RadioButton(NavVoice.mode == m, { NavVoice.setMode(ctx, m) })
        androidx.compose.material3.Text(m.label, color = Fg, fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp)) } }
    androidx.compose.material3.Text(NavVoice.mode.note, color = androidx.compose.ui.graphics.Color.LightGray, fontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp))
}
