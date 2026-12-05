package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * vc126c Places fix (Chris 6:34 CT: "Filter · 1", "1 of 83", Estes visits from the weekend missing).
 * Root cause: the Filter chip choice was saved with the sort (vc123 L.2 "survives restart"), so one tap on a filter (e.g. a
 * source or Within 25) stayed on in every later session, silently hiding most places, visited ones included.
 *  1. The filter now starts as none every time the list opens (sort still persists).
 *  2. Places with visit history always show under the divider, whatever the filter (search still narrows them);
 *     when the filter hides anything, a one-tap "Clear filter" row says how many.
 *  3. An active filter chip is filled in the accent blue with its own ✕ clear.
 */
object Places126 {
    const val ON_FILL = 0xFF56B4E9; const val ON_TEXT = 0xFF0B0D12
    const val RECENT = "Recent"; const val RECENT_MS = 7 * 24 * 3_600_000L
    /** Chris 6:36: visited in the last 7 days (visit history). */
    fun recent(i: Places123.Item, nowMs: Long) = i.visit.count > 0 && nowMs - i.visit.lastMs in 0..RECENT_MS
    /** Recent on: most recent first; Within 50 mi on: closest first (Chris 6:37). */
    fun sort(s: Places123.Sort, f: Places123.Filter) = when { f.recent -> Places123.Sort.LAST; f.within25 -> Places123.Sort.NEAREST; else -> s }   // Within 50 mi: closest first
    fun startPrefs(saved: Places123.Prefs) = saved.copy(filter = Places123.Filter())
    fun shown(items: List<Places123.Item>, f: Places123.Filter, q: String, me: LatLon?, nowMs: Long = System.currentTimeMillis()): List<Places123.Item> {
        val keep = Places123.filter(items, f, q, me, nowMs).toSet()
        return items.filter { it in keep || (it.visit.count > 0 && (!f.recent || recent(it, nowMs)) && Places123.matches(q, it.p.name, it.addr)) } }
    fun hidden(items: List<Places123.Item>, f: Places123.Filter, q: String, me: LatLon?, nowMs: Long = System.currentTimeMillis()) =
        if (!f.on) 0 else items.count { Places123.matches(q, it.p.name, it.addr) } - shown(items, f, q, me, nowMs).size
    fun clearText(n: Int) = "$n hidden by the filter · Clear filter"
}

@Composable
fun FilterClear126(cur: Places123.Filter, onClear: () -> Unit) { if (!cur.on) return
    Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).background(Color(Places126.ON_FILL), RoundedCornerShape(24.dp))
        .clickable(onClick = onClear).semantics { contentDescription = "Clear filter" }.testTag("places126:filterX"), contentAlignment = Alignment.Center) {
        Text("✕", color = Color(Places126.ON_TEXT), fontSize = 18.sp, fontWeight = FontWeight.Bold) } }

@Composable
fun HiddenRow126(n: Int, ink: Color, onClear: () -> Unit) { if (n <= 0) return
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).border(2.dp, Color(Places126.ON_FILL), RoundedCornerShape(12.dp)).clickable(onClick = onClear)
        .padding(horizontal = 12.dp).testTag("places126:hidden"), contentAlignment = Alignment.CenterStart) { Text(Places126.clearText(n), color = ink, fontSize = 16.sp) } }
