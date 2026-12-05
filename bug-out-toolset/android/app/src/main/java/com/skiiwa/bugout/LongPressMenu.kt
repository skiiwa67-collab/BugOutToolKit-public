package com.skiiwa.bugout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc113 item 3 (Da Vinci v1 B3.1, v1-d Q3, Saxon MF3.1/MF3.4/MF3.5): one long-press menu, anywhere on the map.
 *  Drop pin never starts guidance; Navigate here does. Home/Work go only through MainActivity's setHome/setWork (the home store stays single-writer). */
object LongPressMenu {
    const val TAG = "map:lpmenu"; const val A11Y_ACTION = "Place actions"; const val YOU = "Your location"
    /** Set by the map's long-click listener just before it calls onLongPress (MF3.4). */
    @Volatile var lastYou = false
    const val DROP = "📍 Drop pin here"; const val NAV = "🧭 Navigate here"; const val CANCEL = "Cancel"
    /** MF3.4: the press is "Your location" when within YOU_KEEPOUT_DP of the me-dot (the same box as its a11y node). */
    fun isYou(dxPx: Float, dyPx: Float, density: Float): Boolean = Math.hypot(dxPx.toDouble(), dyPx.toDouble()) <= MapLabelKit.YOU_KEEPOUT_DP * density
    fun title(ll: LatLon, you: Boolean) = if (you) YOU else Places.rounded(ll)
    fun rows(homeSet: Boolean, workSet: Boolean) = listOf(DROP, NAV, HomeWork.homeLabel(homeSet), HomeWork.workLabel(workSet), CANCEL)
    /** The pending press: rotation-safe as a Place (name = "you" or ""). */
    fun pending(ll: LatLon, you: Boolean) = Place(if (you) "you" else "", ll)
}

@Composable
fun androidx.compose.foundation.layout.BoxScope.LongPressMenuSheet(p: Place, compact: Boolean, homeSet: Boolean, workSet: Boolean,
                  onDrop: () -> Unit, onNavigate: () -> Unit, onHome: () -> Unit, onWork: () -> Unit, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    val ink = TC.ink; val muted = TC.ink2
    Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(onClick = onCancel).testTag("$LP_TAG:scrim"))
    Column(sideOrBottom(compact, 0.dp).then(if (compact) Modifier.fillMaxHeight() else Modifier.fillMaxWidth()).background(TC.panel, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).clickable(enabled = false) {}
        .navigationBarsPadding().verticalScroll(rememberScrollState()).testTag(LongPressMenu.TAG)) {
        Text(LongPressMenu.title(p.at, p.name == "you"), color = muted, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp).semantics { heading() })
        val acts = listOf(onDrop, onNavigate, onHome, onWork, onCancel)
        LongPressMenu.rows(homeSet, workSet).forEachIndexed { i, label ->
            Text(label, color = ink, fontSize = 16.sp, maxLines = 2, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { acts[i]() }
                .padding(horizontal = 20.dp, vertical = 12.dp).testTag("$LP_TAG:$i")) }
    }
}
private const val LP_TAG = LongPressMenu.TAG

/** vc113 B3.4: the no-route notice stays at least 4 s. */
object PinNotice { const val MS = 4000L
    // vc114 E5 / E6: proposed copy, Da Vinci to finalize.
    const val YOU_HERE = "You're here. Drop a pin somewhere else to navigate."
    const val REPLACE_TITLE = "Replace current trip?"
    const val REPLACE_BODY = "Dropping a pin here ends guidance to your current destination."
    const val REPLACE_OK = "Replace trip"; const val REPLACE_NO = "Keep trip" }

/** vc113 B3.4: never silent. A Navigate-here pin with no route while a sheet (or pin mode) is open gets a 4 s notice instead of the sheet.
 *  Own composable (moved out of App(), which is at the JVM 64 KB method limit); same text, timing and place as the inline version. */
@Composable
fun androidx.compose.foundation.layout.BoxScope.PinNoRouteNote(active: Boolean, reason: NoRoute.Reason?, blocked: Boolean) {
    val noRouteMsg = if (active) androidx.compose.ui.res.stringResource(NoRoute.subRes(reason)) else null
    var noRouteNote by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(noRouteMsg != null && blocked) { if (noRouteMsg != null && blocked) { noRouteNote = "No route to this pin. $noRouteMsg"; kotlinx.coroutines.delay(PinNotice.MS); noRouteNote = null } }
    noRouteNote?.let { t -> Text(t, color = TC.ink, fontSize = 16.sp, modifier = Modifier.align(androidx.compose.ui.Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)
        .background(TC.panel, RoundedCornerShape(12.dp)).padding(12.dp).testTag("pin:noroute-note")) }
}

/** vc113 items 1 + 3: the pin hold / Navigate-here keys, the chosen road end, the long-press menu and the Layers › Routes pick in ONE
 *  rememberSaveable (App() is at the JVM 64 KB method limit). Survives rotation; Bundle-safe (Strings + Doubles only). */
class PinKeys {
    val held = androidx.compose.runtime.mutableStateOf(""); val nav = androidx.compose.runtime.mutableStateOf("")
    val via = androidx.compose.runtime.mutableStateOf<Place?>(null); val menu = androidx.compose.runtime.mutableStateOf<Place?>(null)
    val routeSel = androidx.compose.runtime.mutableStateOf<String?>(null)
    /** vc114 E6: "Drop pin here" during guidance waits here for Replace / Keep (not saved: a rotation closes the dialog). */
    val dropAsk = androidx.compose.runtime.mutableStateOf<LatLon?>(null)
    companion object {
        private fun put(l: ArrayList<Any>, p: Place?) { l.add(p?.name ?: ""); l.add(p?.at?.lat ?: Double.NaN); l.add(p?.at?.lng ?: Double.NaN); l.add(if (p == null) 0 else 1) }
        private fun get(l: List<*>, i: Int): Place? = if ((l[i + 3] as Int) == 0) null else Place(l[i] as String, LatLon(l[i + 1] as Double, l[i + 2] as Double))
        fun save(k: PinKeys): ArrayList<Any> = arrayListOf<Any>(k.held.value, k.nav.value, k.routeSel.value ?: "", if (k.routeSel.value == null) 0 else 1).also { put(it, k.via.value); put(it, k.menu.value) }
        fun restore(l: List<*>): PinKeys? = if (l.size != 12) null else PinKeys().also { k -> k.held.value = l[0] as String; k.nav.value = l[1] as String
            k.routeSel.value = if ((l[3] as Int) == 0) null else l[2] as String; k.via.value = get(l, 4); k.menu.value = get(l, 8) }
        val SAVER: androidx.compose.runtime.saveable.Saver<PinKeys, Any> = androidx.compose.runtime.saveable.Saver({ save(it) }, { (it as? List<*>)?.let { l -> restore(l) } })
    }
}

/** vc114 H6 (Saxon MF2): the PinKeys saveable, with the held key loaded from prefs on a cold start and saved on every change,
 *  so a held pin restored from MyPlans never starts guidance by itself. Own composable (App() is at the JVM 64 KB method limit). */
@Composable
fun rememberPinKeys(ctx: android.content.Context): PinKeys {
    val k = androidx.compose.runtime.saveable.rememberSaveable(saver = PinKeys.SAVER) { PinKeys().also { it.held.value = PinReach.loadHeld(ctx) } }
    androidx.compose.runtime.LaunchedEffect(k.held.value) { PinReach.saveHeld(ctx, k.held.value) }
    return k
}

/** vc114 E5 / E6 (Saxon MF2: out of App()). E5: "Navigate here" on your own spot is a notice, never a trip that arrives at once.
 *  E6: "Drop pin here" while guiding asks first (Replace ends the trip, then drops the held pin; Keep changes nothing). */
object PinMenu {
    fun isYou(p: Place) = p.name == "you"
    fun navigate(ctx: android.content.Context, p: Place, go: (LatLon) -> Unit) {
        if (isYou(p)) android.widget.Toast.makeText(ctx, PinNotice.YOU_HERE, android.widget.Toast.LENGTH_SHORT).show() else go(p.at) }
    /** True = ask first (the dialog shows [ll]); false = drop now. */
    fun asks(navActive: Boolean, confirmed: Boolean) = navActive && !confirmed
}

@Composable
fun DropAskDialog(k: PinKeys, onReplace: (LatLon) -> Unit) { val ll = k.dropAsk.value ?: return
    androidx.compose.material3.AlertDialog(onDismissRequest = { k.dropAsk.value = null },   // vc114 E6 (copy: Da Vinci)
        confirmButton = { androidx.compose.material3.TextButton({ k.dropAsk.value = null; onReplace(ll) }, Modifier.testTag("drop:replace")) { Text(PinNotice.REPLACE_OK) } },
        dismissButton = { androidx.compose.material3.TextButton({ k.dropAsk.value = null }, Modifier.testTag("drop:keep")) { Text(PinNotice.REPLACE_NO) } },
        title = { Text(PinNotice.REPLACE_TITLE) }, text = { Text(PinNotice.REPLACE_BODY) })
}
