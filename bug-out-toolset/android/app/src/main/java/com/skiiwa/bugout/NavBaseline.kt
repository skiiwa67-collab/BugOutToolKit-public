package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
 * 0.6.86 Da Vinci gmaps baseline v1.2 (23bb2f20), P0: compact speed pill replaces the dial in nav (overrides the 14% sign).
 * Nothing removed: the truck caveat and the content slot (HUD distance, Places) stay next to the pill.
 * REACH is the feature-location map; a test checks every feature is <= 2 taps and safety surfaces are never hidden.
 */
object NavBaseline {
    const val ROSE_DP = 150; fun roseRatio(pitchDeg: Double) = Math.cos(Math.toRadians(pitchDeg)).toFloat().coerceIn(0.2f, 1f)
    const val PILL_DP = 56; const val SIGN_DP = 40; const val SPEED_SP = 20; const val TAB_SP = 16; const val AMBER = 0xFFE69F00; const val NO_FIX = "No GPS fix · showing last known"
    fun speedText(mph: Double?) = mph?.let { Math.round(it).toString() } ?: "–"
    fun over(mph: Double?, limit: Int?) = mph != null && limit != null && Math.round(mph) > limit
    fun tab(mph: Double?, limit: Int?) = if (over(mph, limit)) "+${Math.round(mph!!) - limit!!} over" else null
    /** Bottom bar: End, minutes, then "miles · arrival". */
    fun barText(min: Double, km: Double, arrive: String) = listOf(Eta.fmt(min), "${Us.dist(km)} · $arrive")

    enum class Where { ALWAYS, RIGHT_STACK, TOP_END, BOTTOM_BAR, BAR_SHEET, TRUCK_CHIP, SHEET_MORE }
    data class Spot(val where: Where, val taps: Int, val safety: Boolean = false)
    /** Data-driven so later layers (vehicle/AI, sensor feeds, emergency routing, mesh hazards) add a row, not a redesign. */
    val REACH: Map<String, Spot> = linkedMapOf(
        "speed" to Spot(Where.ALWAYS, 0, true), "maneuver" to Spot(Where.ALWAYS, 0), "lowBridge" to Spot(Where.ALWAYS, 0, true),
        "gpsAge" to Spot(Where.ALWAYS, 0, true), "alertsBanner" to Spot(Where.ALWAYS, 0, true), "truckCaveat" to Spot(Where.ALWAYS, 0, true),
        "3d" to Spot(Where.RIGHT_STACK, 1), "search" to Spot(Where.RIGHT_STACK, 1), "mesh" to Spot(Where.RIGHT_STACK, 1),
        "layers" to Spot(Where.RIGHT_STACK, 1), "themes" to Spot(Where.RIGHT_STACK, 2), "end" to Spot(Where.BOTTOM_BAR, 1),
        "hazmat" to Spot(Where.TRUCK_CHIP, 1), "routeOptions" to Spot(Where.BAR_SHEET, 1), "report" to Spot(Where.BAR_SHEET, 1),
        "mute" to Spot(Where.BAR_SHEET, 1), "alertsList" to Spot(Where.BAR_SHEET, 1), "history" to Spot(Where.RIGHT_STACK, 2) /* 0.6.97 N3: ◫ › Travel history */,
        "family" to Spot(Where.SHEET_MORE, 2), "places" to Spot(Where.SHEET_MORE, 2), "settings" to Spot(Where.SHEET_MORE, 2),
        "debug" to Spot(Where.SHEET_MORE, 2))
}

@Composable
fun SpeedPill(mph: Double?, limit: Int?, onFoot: Boolean, truckWarn: String?, truckWarnNeutral: Boolean = true, noFix: Boolean = false, heading: String? = null, rose3d: Boolean = false, roseDeg: Double? = null, pitch: Double = 55.0,
              modifier: Modifier = Modifier, extra: @Composable () -> Unit = {}) {
    val amber = Color(NavBaseline.AMBER); val over = NavBaseline.over(mph, limit)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (noFix) Text(NavBaseline.NO_FIX, color = Color.White, fontSize = 16.sp, modifier = Modifier.background(Color(0xE60E1116), RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp).testTag("nav:nofix"))
        truckWarn?.let { Text(it, color = if (truckWarnNeutral) Color.White else Color.Black, fontSize = 16.sp, modifier = Modifier.background(if (truckWarnNeutral) Color(0xE60E1116) else amber, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 6.dp).testTag("nav:truckWarn")) }
        extra()
        Row(verticalAlignment = if (rose3d) Alignment.Top else Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {   // batch-3: rose anchored to the pill's center
            Row(Modifier.heightIn(min = NavBaseline.PILL_DP.dp).background(Color(0xF20E1116), RoundedCornerShape(28.dp)).padding(horizontal = 8.dp, vertical = 8.dp)
                .testTag("nav:speedPill").semantics { contentDescription = "Speed ${NavBaseline.speedText(mph)}" + (limit?.let { ", limit $it" } ?: "") },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!onFoot && limit != null) Box(Modifier.heightIn(min = NavBaseline.SIGN_DP.dp).widthIn(min = 34.dp).background(Color.White, RoundedCornerShape(6.dp))
                    .border(2.dp, Color.Black, RoundedCornerShape(6.dp)).padding(horizontal = 4.dp), contentAlignment = Alignment.Center) {
                    Text("$limit", color = Color.Black, fontSize = 18.sp, fontWeight = FontWeight.Black) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(NavBaseline.speedText(mph), color = if (over) amber else Color.White, fontSize = NavBaseline.SPEED_SP.sp, fontWeight = FontWeight.Black)
                    heading?.let { Text(it, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, modifier = Modifier.testTag("nav:heading")) } }   // v1.4 heading readout, kept inside the P0 pill
                Text("mph", color = Color(0xFFB8C0CC), fontSize = 16.sp) }
            if (rose3d) TiltedRose(roseDeg, pitch) }   // v1.4: 3D only, the pill's base; never in 2D
            NavBaseline.tab(mph, limit)?.let { Text(it, color = Color.Black, fontSize = NavBaseline.TAB_SP.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.background(amber, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 4.dp).testTag("nav:overTab")) } }
    }
}
/** v1.4 tilted compass rose (3D only): ellipse with b/a = cos(pitch), ticks every 30°, N in red, rotated so the heading points up. */
@Composable fun TiltedRose(headingDeg: Double?, pitchDeg: Double, modifier: Modifier = Modifier) {
    val ratio = NavBaseline.roseRatio(pitchDeg)
    androidx.compose.foundation.Canvas(modifier.width(NavBaseline.ROSE_DP.dp).height((NavBaseline.ROSE_DP * ratio).dp).testTag("nav:rose3d")) {
        val a = size.width / 2f; val b = size.height / 2f; val cx = a; val cy = b; val ink = Color(0xE6FFFFFF)
        drawOval(Color(0x990E1116)); drawOval(ink, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
        val h = headingDeg ?: 0.0
        for (i in 0 until 12) { val ang = Math.toRadians(i * 30.0 - h - 90.0); val c = Math.cos(ang).toFloat(); val s = Math.sin(ang).toFloat(); val k = if (i % 3 == 0) 0.72f else 0.84f
            drawLine(if (i == 0) Color(0xFFE53935) else ink, androidx.compose.ui.geometry.Offset(cx + a * k * c, cy + b * k * s), androidx.compose.ui.geometry.Offset(cx + a * 0.97f * c, cy + b * 0.97f * s), strokeWidth = (if (i == 0) 4 else 2).dp.toPx()) } } }

