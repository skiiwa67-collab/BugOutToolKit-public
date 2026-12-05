package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/**
 * vc121 F-2 warn-and-confirm (Chris 9:10/9:11 CT: "Keep switching optional"): Da Vinci v1-d 2742a40a behaviour + ATs D.1-D.4,
 * copy from davinci-alt-routes-f2-confirm-v1 f292f7bd (wins over v1-d's copy), Saxon gate a760280c (E-1..E-4).
 * Restricted / unchecked alternates are drawn and choosable with an amber tag; "Use" on a tagged card asks once.
 * Pure rules here; Alt120 (AltRoutes120.kt) only stores the tag on the card and calls [F2Confirm121Dialog]. Never in App().
 */
object F2 {
    /** Tag classes, worst first. text = card line (black on amber, 16sp); body = the dialog's one line. */
    enum class Tag(val text: String, val body: String) {
        HAZMAT("⚠ Not checked for hazmat", "Hazmat limits may apply."),
        TRUCK("⚠ Not checked for truck limits", "Truck limits may apply."),          // E-4
        NO_SIZE("⚠ Car route · no truck size", "Truck limits not checked.") }
    const val TITLE = "Not checked for your load. Use anyway?"; const val CANCEL = "Cancel"; const val USE = "Use"
    const val SET_TRUCK = "Set truck size"; const val CAR_TRUCKER = "Trucker (car route)"   // E-2
    const val AMBER = 0xFFE69F00; const val TAG_INK = 0xFF000000; const val LIGHT_OUTLINE = 0xFFB5762A   // E-1 (existing Night YOU edge)
    const val TAG_SP = 16; const val TITLE_SP = 18; const val BODY_SP = 16; const val BTN_MIN_DP = 48f; const val OUTLINE_DP = 2f
    const val TAG_MIN_CR = 9.29; const val OUTLINE_MIN_CR = 3.0

    /** Worse of two tags (merged cards keep the strongest warning; never drops one). */
    fun worse(a: Tag?, b: Tag?): Tag? = listOfNotNull(a, b).minByOrNull { it.ordinal }
    /**
     * The tag for option [k]'s route. A FLAGGED/HIDDEN route always gets one (never an untagged card for a tagged class):
     * hazmat restriction or a verified-hazmat main -> HAZMAT, a truck-limit break -> TRUCK, else by the trip (hazmat on -> HAZMAT, else TRUCK).
     * No tolls on a hazmat trip -> HAZMAT. Trucker run as a car (no saved profile) -> NO_SIZE.
     */
    fun tag(k: Alt120.Kind, hazmatOn: Boolean, carTrucker: Boolean, restricted: Boolean, hazmatHit: Boolean, truckHit: Boolean): Tag? = when {
        hazmatHit -> Tag.HAZMAT
        truckHit -> Tag.TRUCK
        restricted -> if (hazmatOn) Tag.HAZMAT else Tag.TRUCK
        k == Alt120.Kind.NO_TOLLS && hazmatOn -> Tag.HAZMAT
        carTrucker -> if (hazmatOn) Tag.HAZMAT else Tag.NO_SIZE   // a car route on a hazmat load: the hazmat warning wins (link still shown)
        else -> null }
    /** E-1: the Use pill outline. Light #B5762A; Dark, M3 and Night #E69F00; any surface where amber is under 3:1 also gets #B5762A. */
    fun outline(f: Fam119.F, surf: Long): Long = if (f == Fam119.F.LIGHT || SheetClose119.cr(AMBER, surf) < OUTLINE_MIN_CR) LIGHT_OUTLINE else AMBER
}

/** The card's amber tag line (under the deltas; TalkBack reads it after them). */
@Composable fun F2Tag121(t: F2.Tag) = Text(t.text, color = Color(F2.TAG_INK), fontSize = F2.TAG_SP.sp, fontWeight = FontWeight.Bold,
    modifier = Modifier.padding(top = 4.dp).background(Color(F2.AMBER), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp).testTag("alt120:tag"))

/** "Set truck size" link on the car-route Trucker card (48dp target). */
@Composable fun F2TruckLink121(onClick: () -> Unit) = Box(Modifier.heightIn(min = F2.BTN_MIN_DP.dp).widthIn(min = F2.BTN_MIN_DP.dp).clickable(onClick = onClick)
    .semantics { role = Role.Button }.padding(horizontal = 8.dp).testTag("alt120:setTruck"), contentAlignment = Alignment.Center) {
    Text(F2.SET_TRUCK, color = TC.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) }

/** One confirm (D3 / f292f7bd §2): Cancel left with default focus, Back cancels, Use right as an amber-outlined pill. No timer, no typing. */
@Composable fun F2Confirm121Dialog(t: F2.Tag, onCancel: () -> Unit, onUse: () -> Unit) {
    val k = layersSkin(); val fam = Fam119.current(); val ink = Color(k.text); val pill = RoundedCornerShape(24.dp); val focus = remember { FocusRequester() }
    Dialog(onDismissRequest = onCancel) {
        Column(Modifier.background(Color(k.surf), RoundedCornerShape(16.dp)).padding(20.dp).testTag("alt120:confirm"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(F2.TITLE, color = ink, fontSize = F2.TITLE_SP.sp, fontWeight = FontWeight.Bold)
            Text(t.body, color = ink, fontSize = F2.BODY_SP.sp)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.heightIn(min = F2.BTN_MIN_DP.dp).widthIn(min = F2.BTN_MIN_DP.dp).focusRequester(focus).focusable().clickable(onClick = onCancel)
                    .semantics { role = Role.Button }.padding(horizontal = 12.dp).testTag("alt120:confirm:cancel"), contentAlignment = Alignment.Center) {
                    Text(F2.CANCEL, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                Box(Modifier.heightIn(min = F2.BTN_MIN_DP.dp).widthIn(min = F2.BTN_MIN_DP.dp).border(F2.OUTLINE_DP.dp, Color(F2.outline(fam, k.surf)), pill)
                    .clickable(onClick = onUse).semantics { role = Role.Button }.padding(horizontal = 24.dp).testTag("alt120:confirm:use"), contentAlignment = Alignment.Center) {
                    Text(F2.USE, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) } } } }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/** vc122 K-1 (Saxon gate f3ff4d01): when a car-route Trucker (no truck profile) is the same route as Fastest, it folds into a slim
 *  "Same as Fastest · Set truck size" row instead of tagging Fastest NO_SIZE. Only the NO_SIZE case folds: a hazmat load keeps the merge (worse-wins). */
object K1 {
    fun fold(car: Boolean, tag: F2.Tag?, dupKinds: List<Alt120.Kind>) = car && tag == F2.Tag.NO_SIZE && Alt120.Kind.FASTEST in dupKinds
}
