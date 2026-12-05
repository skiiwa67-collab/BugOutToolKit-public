package com.skiiwa.bugout

import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * vc126b Step 0 (Da Vinci b7045b14, Saxon SOFT-PASS 9a4cb7b9): the ☰ More tab and sheet are gone; the slot is Contacts (♥).
 * Sections, top to bottom: Family (opens Settings › Contacts), People, Group (4-tab plan only), Gear. 56dp rows, 16sp caps headers (V0675 16sp floor beats the spec 14sp),
 * 4dp accent bar (theme accent until the sec_* theme tokens land; no hex literals here). Kept out of App() (N-4).
 */
object Contacts126 {
    const val ICON = "♥"; const val LABEL = "Contacts"; const val ROW_DP = 56
    data class Sec(val header: String, val glyph: String, val rows: List<Pair<String, Screen?>>)
    /** null screen = Family (opens Settings › Contacts). Group only when it is not a primary tab (S.5). */
    fun sections(primary: List<Screen>): List<Sec> = listOfNotNull(
        Sec("FAMILY", "♥", listOf("Family settings" to null)),
        Sec("PEOPLE", "☺", listOf("People" to Screen.PEOPLE)),
        Sec("GROUP", "⁂", listOf("Group" to Screen.GROUP)).takeIf { Screen.GROUP !in primary },
        Sec("GEAR", "⛭", listOf("Gear" to Screen.INVENTORY)))
    fun selected(s: Screen, primary: List<Screen>) = s == Screen.PEOPLE || s == Screen.INVENTORY || (s == Screen.GROUP && s !in primary)
}

@Composable
fun ContactsSheet126(primary: List<Screen>, onClose: () -> Unit, go: (Screen) -> Unit, family: () -> Unit) =
    androidx.compose.ui.window.Popup(alignment = Alignment.BottomCenter, onDismissRequest = onClose,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
        Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(onClick = onClose).testTag("contacts:scrim"), contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.fillMaxWidth().background(TC.panel, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).clickable(enabled = false) {}.navigationBarsPadding().testTag("contacts:sheet")) {
                SheetHead119(Contacts126.LABEL, TC.ink, TC.panel, fontSize = 18.sp, startPad = 20, onClose = onClose)
                Contacts126.sections(primary).forEach { sec ->
                    Box(Modifier.fillMaxWidth().height(1.dp).background(TC.rule))
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(20.dp).background(TC.accent)); Spacer(Modifier.width(16.dp))
                        Text("${sec.glyph}  ${sec.header}", fontSize = 16.sp, color = TC.ink2) }
                    sec.rows.forEach { (label, s) -> Row(Modifier.fillMaxWidth().heightIn(min = Contacts126.ROW_DP.dp)
                        .clickable { if (s == null) family() else go(s); onClose() }.padding(horizontal = 20.dp)
                        .semantics { contentDescription = "Contacts $label" }, verticalAlignment = Alignment.CenterVertically) {
                        Text(label, fontSize = 16.sp, color = TC.ink) } } }
                Spacer(Modifier.height(24.dp)) } } }

/** Settings › Privacy top row: Documents (▤, 56dp) opens the secure Vault (biometric unchanged). */
@Composable
fun DocsRow126(open: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = Contacts126.ROW_DP.dp).clickable(onClick = open)
    .semantics { contentDescription = "Documents" }.testTag("privacy:documents"), verticalAlignment = Alignment.CenterVertically) {
    Text("▤", fontSize = 20.sp, color = TC.chipIcon, modifier = Modifier.width(40.dp)); Text("Documents", fontSize = 16.sp, color = TC.ink) }

/** Developer options › Drills and scenarios (call site is inside `if (BuildConfig.DEBUG)`). vc139 item 6: SR rows (56dp, OpenBox136) and the
 *  SR-3 "Drill · On/Off" switch. A drill only runs the practice flow (drill = true); nothing here dials or sends a real alert (DO-4). */
@Composable
fun DevTools126(drillMode: Boolean, go: (Screen) -> Unit, drill: (Boolean) -> Unit = {}, art: () -> Unit) = Column {
    DevCard139.Row("Drill", if (drillMode) "Drill running" else "Drill off", "dev:drill") { go(Screen.DRILL) }
    DevCard139.Switch("Drill", drillMode, "dev:drillSwitch", drill)
    DevCard139.Row("Scenario", null, "dev:scenario") { go(Screen.SCENARIO) } }

/** Developer options › Other: Art (concept). */
@Composable fun DevArt139(art: () -> Unit) = DevCard139.Row("Art (concept)", null, "dev:art", art)
