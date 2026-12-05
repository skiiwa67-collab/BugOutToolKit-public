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

/** 0.6.86 Da Vinci dev GPS scale + power meter v1 (09e5c5b7). Debug only. Battery hours are ESTIMATES from measured drain; never invented. */
object DevGpsScale {
    const val MEASURING = "Measuring… (needs 10 min)"; const val MIN_MS = 10 * 60_000L; const val BANDS = "Speed bands on"
    /** Ada's mapping table: 0 → every 10 s, 100 → every 0.5 s (log scale). */
    fun intervalMs(v: Int): Long { val x = v.coerceIn(0, 100) / 100.0; return Math.round(10_000 * Math.pow(0.05, x)) }
    fun intervalText(v: Int) = "every %.1f s".format(java.util.Locale.US, intervalMs(v) / 1000.0)
    val TABLE = (0..100 step 10).map { it to intervalText(it) }
    fun step(v: Int, d: Int) = (v + d).coerceIn(0, 100)
    /** pct dropped over span at that setting → "≈ X h battery", or MEASURING if under 10 min / no drain seen. */
    fun hours(batteryPct: Int, droppedPct: Double?, spanMs: Long): String { if (droppedPct == null || spanMs < MIN_MS || droppedPct <= 0) return MEASURING
        val perH = droppedPct / (spanMs / 3_600_000.0); return "≈ %.1f h battery".format(java.util.Locale.US, batteryPct / perH) }
    fun csvRow(value: Int, drain: Double?, device: String, atMs: Long) = listOf(value, intervalMs(value), drain?.let { "%.2f".format(java.util.Locale.US, it) } ?: "", device.replace(",", " "), atMs).joinToString(",")
    const val CSV_HEAD = "value,interval_ms,drain_pct_per_h,device,time_ms"
}

@Composable fun PowerBar(label: String, frac: Float, text: String, current: Boolean) = Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    Text("$label · $text", color = TC.ink, fontSize = 16.sp)
    Box(Modifier.fillMaxWidth().height(16.dp).border(if (current) 2.dp else 1.dp, if (current) TC.ink else TC.ink2, RoundedCornerShape(8.dp))  /* outlined even at 0 (Saver) */) {
        if (frac > 0f) Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().background(Color(0xFF56B4E9), RoundedCornerShape(8.dp))) } }
