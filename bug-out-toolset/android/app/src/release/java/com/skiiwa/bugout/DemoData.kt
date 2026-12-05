package com.skiiwa.bugout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** 0.6.89 #9 release twin: no sample data, no debug label. */
object DemoData {
    val RECENTS = emptyList<SearchScreen.Recent>()
    val LISTS = emptyList<SearchScreen.SavedList>()
    val LAYERS = emptyMap<String, Boolean>()
    const val PARKED = ""
    val CHIPS = emptyList<Pair<String, Double>>()
    val MESH = emptyList<MeshGroups.Dev>()
    val HAZ = Hazmat.Trip("")
    val GROUP = emptyList<String>()
    @Composable fun Marker(show: Boolean, m: Modifier = Modifier) {}
}
