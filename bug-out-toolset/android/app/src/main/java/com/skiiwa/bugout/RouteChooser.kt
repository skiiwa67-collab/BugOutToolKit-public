package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.57 (Da Vinci v2.1): a tap on 2+ route buffers lists them; rows >= 64 dp; never auto-picks one. */
object RouteChooserText { const val TITLE = "Which route?"; const val ROW_MIN_DP = 64 }

@Composable
fun RouteChooser(hits: List<RouteHit>, onPick: (RouteHit) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismiss, confirmButton = {}, dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        title = { Text(RouteChooserText.TITLE) },
        text = { Column(Modifier.testTag("route:chooser")) { hits.forEach { h ->
            Row(Modifier.fillMaxWidth().heightIn(min = RouteChooserText.ROW_MIN_DP.dp).clickable { onPick(h) }.padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val c = runCatching { Color(android.graphics.Color.parseColor(h.color)) }.getOrDefault(Color.Gray)
                Box(Modifier.size(width = 28.dp, height = 8.dp).background(c, RoundedCornerShape(4.dp)))
                Box(Modifier.size(28.dp).background(Color(0xFF0E1116), RoundedCornerShape(6.dp)).border(2.dp, Color.White, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                    Text(h.badge, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                Text(h.name, fontSize = 18.sp, modifier = Modifier.weight(1f)) } } } })
}
