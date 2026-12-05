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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.86 Da Vinci mesh device groups v1 (4b2c724a). Categories come from the device-ID database; unknown new ones are kept, never dropped. */
object MeshGroups {
    const val ROW_DP = 56; const val CLUSTER_OVER = 20; const val ALL = "All of these"
    val ORDER = listOf("Family", "Phones", "Vehicles", "Beacons", "Lights", "Switches")
    data class Dev(val id: String, val name: String?, val category: String?, val rssi: Int? = null, val emergency: Boolean = false)
    fun cat(d: Dev) = d.category?.takeIf { it.isNotBlank() } ?: "Unknown"
    fun groups(ds: List<Dev>): List<Pair<String, List<Dev>>> = ds.groupBy(::cat).toList().sortedWith(compareBy<Pair<String, List<Dev>>> { (c, _) ->
        when { c == "Unknown" -> Int.MAX_VALUE; c in ORDER -> ORDER.indexOf(c); else -> ORDER.size } }.thenBy { it.first })
    fun header(c: String, n: Int) = "$c · $n"
    fun singular(c: String) = c.removeSuffix("es").takeIf { c.endsWith("ches") } ?: c.removeSuffix("s")
    fun label(d: Dev): String { val c = cat(d); if (c == "Unknown") return "Unknown device" + (d.rssi?.let { " · $it dBm" } ?: "")
        val n = d.name; return if (n.isNullOrBlank() || n.all { it.isDigit() || it == '-' }) "${singular(c)} · ${(n ?: d.id).takeLast(4)}" else n }
    fun expandedByDefault(c: String) = c == "Family" || c == "Phones"
    fun neverHidden(d: Dev) = cat(d) == "Family" || d.emergency
    fun visible(d: Dev, on: Map<String, Boolean>) = neverHidden(d) || (on[cat(d)] ?: true)
    fun clusters(d: List<Dev>, near: Int) = near > CLUSTER_OVER && d.none(::neverHidden)
    fun chips(ds: List<Dev>) = listOf(ALL) + groups(ds).map { it.first }
}

@Composable fun MeshGroupRow(c: String, n: Int, shown: Boolean, open: Boolean, onToggle: () -> Unit, onEye: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = MeshGroups.ROW_DP.dp)
    .clickable(onClick = onToggle).padding(horizontal = 12.dp).testTag("mesh:group:$c"), verticalAlignment = Alignment.CenterVertically) {
    Text(if (open) "▾" else "▸", color = TC.ink, fontSize = 16.sp); Spacer(Modifier.width(8.dp))
    Text(MeshGroups.header(c, n), color = TC.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
    Text(if (shown) "👁" else "⊘", color = TC.ink, fontSize = 18.sp, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clickable(onClick = onEye).padding(12.dp)) }
