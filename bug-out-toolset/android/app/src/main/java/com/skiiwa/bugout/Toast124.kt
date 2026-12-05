package com.skiiwa.bugout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * vc124 (Chris 11:29): nothing about the rig stays on the nav map. "A trucker knows all that info."
 * (1) "◆ Hazmat load" chip is gone; hazmat on = a red border on the truck (ETA) button at bottom right, off = its stock border.
 * (2) "✓ None found in data" never shows; a clearance popup only for a real conflict with the entered rig (LOW / KEPT),
 *     brief, never blocks (no tap target), never changes the route.
 * (3) "Truck · 13′6″" + "posted (car)": one compact popup on trip start; a tap on the truck button re-shows it.
 * Each popup: one row, small text, at most 40% of the screen width, top start under the nav card (clear of the rose,
 * rail, ETA card and route line), ~4 s then a ~300 ms fade. No colours beyond stock chip/warn/error.
 */
object Toast124 {
    const val SHOW_MS = 4000L; const val FADE_MS = 300; const val IN_MS = 150; const val MAX_W_FRAC = 0.4f; const val SP = 13
    const val TAG_TRIP = "nav:popupTrip"; const val TAG_CLR = "nav:popupClearance"
    /** Bumped by the truck button; a change re-shows the trip popup. */
    var tap by mutableIntStateOf(0)
    fun trip(t: Truck, postedCar: Boolean): String = TruckChip.label(t, false) + if (postedCar) " · " + Dial.POSTED_CAR else ""
    /** Only a real conflict with the entered rig dimensions. NONE / NOT_CHECKED / UNKNOWN -> no popup. */
    fun conflict(c: Clearance.Caveat?): Boolean = c != null && (c.kind == Clearance.Kind.LOW || c.kind == Clearance.Kind.KEPT)
    fun clearance(c: Clearance.Caveat?): String? = c?.takeIf { conflict(it) }?.short
    /** Visible window for a popup shown at [shownAt]. */
    fun visible(shownAt: Long?, now: Long): Boolean = shownAt != null && now >= shownAt && now - shownAt < SHOW_MS
    /** Stock error red per theme for the hazmat border (M3 error: light #B3261E, dark #F2B8B5; Night Ops keeps the light-on-dark one). */
    fun hzRed(f: Fam119.F): Long = if (f == Fam119.F.LIGHT) 0xFFB3261E else 0xFFF2B8B5
    fun border(hazmat: Boolean, f: Fam119.F): Long? = if (hazmat) hzRed(f) else null
    /** Chris 11:31: on a real height/clearance conflict, a red vertical arrow along the truck icon's height; null (gone) when it passes. */
    fun arrow(semiTrip: Boolean, c: Clearance.Caveat?, f: Fam119.F): Long? = if (semiTrip && conflict(c)) hzRed(f) else null
    const val ARROW_W_FRAC = 0.45f; const val ARROW_TAG = "nav:heightArrow"; const val ARROW_CD = ", height conflict"
}

/** Red double-headed vertical arrow, as tall as the truck icon ([iconDp]). Drawing only: no input, never blocks. */
@Composable fun HeightArrow124(color: Long, iconDp: Float) {
    androidx.compose.foundation.Canvas(Modifier.padding(start = 2.dp)
        .then(Modifier.size((iconDp * Toast124.ARROW_W_FRAC).dp, iconDp.dp)).testTag(Toast124.ARROW_TAG)) {
        val c = Color(color); val x = size.width / 2f; val w = size.width * 0.45f; val st = size.width * 0.22f; val h = size.height
        drawLine(c, androidx.compose.ui.geometry.Offset(x, st), androidx.compose.ui.geometry.Offset(x, h - st), st)
        drawLine(c, androidx.compose.ui.geometry.Offset(x, st / 2f), androidx.compose.ui.geometry.Offset(x - w, w + st / 2f), st)
        drawLine(c, androidx.compose.ui.geometry.Offset(x, st / 2f), androidx.compose.ui.geometry.Offset(x + w, w + st / 2f), st)
        drawLine(c, androidx.compose.ui.geometry.Offset(x, h - st / 2f), androidx.compose.ui.geometry.Offset(x - w, h - w - st / 2f), st)
        drawLine(c, androidx.compose.ui.geometry.Offset(x, h - st / 2f), androidx.compose.ui.geometry.Offset(x + w, h - w - st / 2f), st) }
}

/** One compact popup: shows on every [trigger] change while [text] is non-null, fades after [Toast124.SHOW_MS]. Not clickable. */
@Composable fun Popup124(text: String?, trigger: Any?, warn: Boolean, tag: String) {
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(trigger, text != null) { if (text != null && trigger != null) { on = true; delay(Toast124.SHOW_MS); on = false } else on = false }
    val maxW = (LocalConfiguration.current.screenWidthDp * Toast124.MAX_W_FRAC).dp
    AnimatedVisibility(on && text != null, enter = fadeIn(tween(Toast124.IN_MS)), exit = fadeOut(tween(Toast124.FADE_MS))) {
        Text(text.orEmpty(), color = if (warn) Color(0xFF1A1A1A) else TC.chipFg, fontSize = Toast124.SP.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = maxW).background(if (warn) TruckChip.AMBER else TC.chipBg, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp).testTag(tag)) }
}

/** Nav popups (outside App()): trip popup on trip start + truck-button taps; clearance popup when a real conflict appears. */
@Composable fun NavPopups124(semiTrip: Boolean, truck: Truck, postedCar: Boolean, caveat: Clearance.Caveat?, modifier: Modifier = Modifier) {
    var tripKey by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(semiTrip) { tripKey = if (semiTrip) (tripKey ?: 0) + 1 else null }
    LaunchedEffect(Toast124.tap) { if (semiTrip && Toast124.tap > 0) tripKey = (tripKey ?: 0) + 1 }
    val clr = if (semiTrip) Toast124.clearance(caveat) else null
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Popup124(if (semiTrip) Toast124.trip(truck, postedCar) else null, tripKey, false, Toast124.TAG_TRIP)
        Popup124(clr, clr?.let { caveat?.kind }, true, Toast124.TAG_CLR) }
}
