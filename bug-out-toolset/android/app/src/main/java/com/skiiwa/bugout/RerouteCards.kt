package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Reroute suggestion cards (moved out of App() unchanged in 0.6.90: the JVM 64 KB method limit). Never applied without Accept. */
@Composable fun FamAdviceCard(famAdvice: List<RouteAdvice.Item>, onAccept: () -> Unit, onKeep: () -> Unit) { val urgent = famAdvice.any { it.urgent }
    Column(Modifier.fillMaxWidth().background(if (urgent) Red else Color(0xFF5D4037)).padding(6.dp)) {
        Text(if (urgent) "⚠ URGENT: a current route is blocked" else "Reroute suggested", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
        famAdvice.forEach { a -> Text("• ${a.what}: ${a.reason}" + (if (a.deltaMin.isNaN()) "" else " · new route %+.0f min".format(a.deltaMin)), color = Color.White, fontSize = 16.sp) }
        Row { Button(onAccept) { Text("Accept") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onKeep) { Text("Keep current", color = Color.White) } } } }

@Composable fun AdviceCard(a: RerouteAdvice.Suggestion, onAccept: () -> Unit, onKeep: () -> Unit) = Column(Modifier.fillMaxWidth().background(if (a.urgent) Red else Color(0xFF5D4037)).padding(6.dp)) {
    Text((if (a.urgent) "⚠ URGENT: " else "Reroute suggested: ") + a.reason + " · new route %+.0f min".format(a.deltaMin), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    Row { Button(onAccept) { Text("Accept") }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onKeep) { Text("Keep current", color = Color.White) } } }
