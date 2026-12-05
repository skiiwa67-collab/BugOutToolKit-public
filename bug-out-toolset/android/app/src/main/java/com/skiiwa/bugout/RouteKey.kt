package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc113 item 1 (Da Vinci v1 B1.2-B1.4; Saxon MF1.1): the map's "Routes ▸" legend is gone; its rows live in Layers › Routes.
 *  The pick is hoisted to MainActivity (rememberSaveable, survives rotation) and read/written by the map through [Sel]. */
object RouteKey {
    /** Exactly the old MapView legend row expression (rid, colour, label): family lines first, then context routes (MF4). */
    fun rows(familyPaths: List<Ov>, ctxLines: List<Ov>): List<Triple<String, String, String>> =
        familyPaths.withIndex().filter { it.value.path.size > 1 }.map { (i, o) -> Triple(RouteLayers.rid(o.style(), "$i"), o.color, o.label.ifBlank { o.member ?: "Route ${i + 1}" }) } + CtxPick.rows(ctxLines)
    const val ACTIVE = "#2E7D32"
    /** Same toggle rule the legend's LegRow used. */
    fun toggle(sel: String?, rid: String): String? = if (sel == rid) null else rid
    /** Hoisted selection: the caller's value + callback when given, else the map's own local state (other callers). */
    class Sel(private val src: State<String?>, private val cb: State<((String?) -> Unit)?>) : MutableState<String?> {
        private val local = mutableStateOf<String?>(null)
        override var value: String?
            get() = if (cb.value == null) local.value else src.value
            set(v) { cb.value?.invoke(v) ?: run { local.value = v } }
        override fun component1(): String? = value
        override fun component2(): (String?) -> Unit = { value = it }
    }
}

/** Layers › Routes section (above Family lines). Hidden with no rows. 48dp rows, 16sp, swatch in the route's own colour. */
@Composable
fun RoutesLayersSection(rows: List<Triple<String, String, String>>, navOn: Boolean, sel: String?, onSel: (String?) -> Unit) {
    if (rows.isEmpty()) return
    val k = layersSkin(); val txt = Color(k.text)
    Outline143.Sheet(txt, Color(k.surf), 1f) { Column(Modifier.fillMaxWidth().testTag("layers:routes")) {   // vc143: route legend readable via outline/auto colour only
        Text("Routes", color = txt, fontSize = 16.sp, modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 12.dp).semantics { heading() })
        @Composable fun Swatch(c: String) = Text("━━", color = runCatching { Color(android.graphics.Color.parseColor(c)) }.getOrDefault(txt), fontSize = 16.sp)
        if (navOn) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            Swatch(RouteKey.ACTIVE); Text("  Active route", color = txt, fontSize = 16.sp, maxLines = 2, modifier = Modifier.weight(1f)) }
        rows.forEach { (rid, c, t) -> val on = sel == rid
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onSel(RouteKey.toggle(sel, rid)) }
                .background(if (on) Color(0x3356B4E9) else Color.Transparent).padding(horizontal = 8.dp)
                .semantics(mergeDescendants = true) { contentDescription = "Route: $t, ${if (on) "selected" else "not selected"}" }.testTag("layers:route:$rid"),
                verticalAlignment = Alignment.CenterVertically) {
                Swatch(c); Text("  $t", color = txt, fontSize = 16.sp, maxLines = 2, modifier = Modifier.weight(1f)) } }
    } }
}
