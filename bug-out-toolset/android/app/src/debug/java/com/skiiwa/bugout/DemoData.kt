package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 0.6.89 #9 (no-fakes): DEBUG SOURCE SET ONLY. Every sample string/list the debug shot hook and Demo mode show lives here; the release
 *  twin (src/release/.../DemoData.kt) is empty, so none of it (and no "DEBUG demo data" label) is in a release APK. Shown only with
 *  the visible [Marker] (gate 0.6.88: sample data never shown as if real). */
object DemoData {
    const val MARKER = "DEBUG demo data"
    val RECENTS = listOf(SearchScreen.Recent("City Library", "100 Main St", 4), SearchScreen.Recent("Sample Truck Stop", "Exit 12 · Sample Hwy", 3), SearchScreen.Recent("Riverside Park", "Park Rd", 2), SearchScreen.Recent("Sample Truck Terminal", "Industrial Way", 1, terminal = true))
    val LISTS = listOf(SearchScreen.SavedList("Fuel stops", 4, true, "6 PM"), SearchScreen.SavedList("Rest areas", 3), SearchScreen.SavedList("Truck washes", 2, false))
    val LAYERS = mapOf("traffic" to true, "bld3d" to true, "mesh" to true, "alerts" to false, "hazmat" to true, "weather" to false, "ev" to false, "truckstops" to true, "rest" to true, "labels" to true, "history" to false, "family" to true)
    const val PARKED = "Parked here · Sample Garage, level 2"
    val CHIPS = listOf("City Library" to 12.0, "Riverside Park" to 18.0)
    val MESH = listOf(MeshGroups.Dev("f1", "Alex", "Family"), MeshGroups.Dev("p1", "Pixel 8", "Phones"), MeshGroups.Dev("p2", "Moto G", "Phones")) +
        (1..24).map { MeshGroups.Dev("l$it", "${4300 + it}", "Lights") } + listOf(MeshGroups.Dev("s1", "0007", "Switches"), MeshGroups.Dev("b1", "Trail beacon", "Beacons", emergency = true), MeshGroups.Dev("u1", null, null, -71))
    val HAZ = Hazmat.Trip("32.776700,-96.797000", on = true)
    val GROUP = listOf("Demo: Members: me, Sam", "Demo: Start (6,5) → Dest (36,26)", "Demo: Authority: Engine 12 (fire), A3")
    @Composable fun Marker(show: Boolean, m: Modifier = Modifier) { if (show) Text(MARKER, color = Color(0xFFE69F00), fontSize = 16.sp, fontWeight = FontWeight.Bold,
        modifier = m.background(Color(0xCC000000), RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp).testTag("debug:demoMarker")) }
}
