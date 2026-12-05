package com.skiiwa.bugout

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc126c (Chris 6:32): the Settings "Family" card is now "Contacts" (same colour and ♥). Family is a menu item inside it. */
object ContactsCard126 {
    fun sub(n: Int, routingOn: Boolean) = "$n contact${if (n == 1) "" else "s"} · Family routing ${if (routingOn) "on" else "off"}"
    fun familyLine(n: Int, routingOn: Boolean) = "Routing ${if (routingOn) "on" else "off"} · $n member${if (n == 1) "" else "s"}"
}

@Composable fun ContactsCard126(n: Int, onPeople: () -> Unit) = Column(Modifier.fillMaxWidth()) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { open = !open }.testTag("contacts126:family"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text("Family", color = Fg, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(ContactsCard126.familyLine(n, FamilyStore.routingOn), color = Color.LightGray, fontSize = 16.sp) }
        Text(if (open) "▾" else "›", color = Fg, fontSize = 20.sp) }
    if (open) Column(Modifier.padding(start = 12.dp)) {
        Text("Family members are added and edited in People (People › Family).", color = Fg, fontSize = 16.sp)
        Text("Sharing your location with family: Settings › Privacy › Life safety.", color = Color.LightGray, fontSize = 16.sp) }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onPeople).testTag("contacts126:list"), verticalAlignment = Alignment.CenterVertically) {
        Text("Contact list", color = Fg, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text("›", color = Fg, fontSize = 20.sp) } }
