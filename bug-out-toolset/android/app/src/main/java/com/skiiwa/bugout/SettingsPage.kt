package com.skiiwa.bugout

import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 0.6.55 (Chris, Da Vinci S1/S2): Settings is its own full-screen page. Grouped sections in a fixed order, each with a sticky,
 * collapsible header; a filter box and Back at the top. Content and defaults are the same composables as before (moved, not changed).
 */
object SettingsGroups {
    // 0.6.82 Settings v2: 8 areas (Da Vinci SPEC). Hub rows open one sub-screen each.
    // 0.6.97 W3 (e6f §2 / e6f-a): Routing + Map are one "Map & Routing" card; Cyber card removed; Drill/Debug is "Dev Options" (route kept).
    const val ROUTING = "Map & Routing"; const val MESH = "Mesh"; const val FAMILY = "Contacts"; const val ALERTS = "Alerts"; const val MAP = "Map"
    const val PRIVACY = "Privacy"; const val DEBUG = "Dev Options"
    val ORDER = Area.values().map { it.title }
    /** 0.6.97 (e6f F4): the Dev Options area exists only in developer builds. W3: Map has no card of its own (it opens inside Map & Routing).
     *  Hub: release 5 cards, debug 6. */
    fun visible(area: Area, debug: Boolean = BuildConfig.DEBUG) = when (area) { Area.Map -> false; Area.Debug -> debug; else -> true }
    /** Areas whose sections one hub card opens, in order. */
    fun members(area: Area): List<Area> = if (area == Area.Routing) listOf(Area.Routing, Area.Map) else listOf(area)
    /** Search words per area (labels of the settings inside), so the filter finds an area by any setting name. */
    val KEYWORDS = mapOf(
        ROUTING to "routing semi truck rig height weight trailer axles units miles metric voice spoken turns traffic tomtom key my pin idle route spot time limit hotspots schools worship safe places rank routing engine clearance",
        MESH to "mesh bluetooth wi-fi direct radio diagnostics animate traffic show all devices transfer history retention clear dim battery lora meshtastic low-battery mode power gps interval comms ladder demo mode sample data fake-gps fake gps spoof check",
        FAMILY to "contacts family routing pets meet-up include pets people members",
        ALERTS to "official feeds nws usgs ipaws hospital refresh timeout quake mmi stale alert logic sensitivity crowd zero-trust severity push venue early warning cap storm watch reduced radiation nuclear dirty bomb fallback hospital 911 groups grid-down reports outage status",
        MAP to "theme themes light dark night ops field map da vinci saxon ada colors authority levels legend home location gps coordinates offline saved area map pack tiles data sources attribution openstreetmap fema eia shelters counts carrier terminals estes",
        PRIVACY to "photo sharing levels consent life safety sos exact location 911 emergency contacts family sealed responders agencies location blur share default travel history clear history outage reports agencies photos with outage reports never uploaded your servers report server photo server",
        DEBUG to "drill debug sim simulate final card warning hazard assigned verified pass unsigned lower-tier force sample heading developer dev options outage tuning lag cell water one report can clear all clear")
    fun matches(section: String, q: String): Boolean { val t = q.trim().lowercase(); if (t.isEmpty()) return true
        val words = Area.values().firstOrNull { it.title == section }?.let { a -> members(a).joinToString(" ") { m -> m.title + " " + (KEYWORDS[m.title] ?: "") } }
        val hay = (section + " " + (words ?: KEYWORDS[section] ?: "")).lowercase(); return t.split(Regex("\\s+")).all { hay.contains(it) } }
}

/** HANDOFF-ADA navigation: one route per area. State-driven (no navigation-compose dependency added). */
/** 0.6.97 W3 M5: one-shot start route, so More › Dev Options opens the same screen as the hub card. */
object SettingsNav { var next: String? = null
    fun take(): SettingsRoute { val r = next; next = null; return r?.let { SettingsRoute.of(it) } ?: SettingsRoute.Hub } }

sealed class SettingsRoute(val route: String) {
    object Hub : SettingsRoute("settings")
    class Sub(val area: Area) : SettingsRoute(area.route)
    companion object { fun of(route: String): SettingsRoute = Area.values().firstOrNull { it.route == route }?.let { Sub(if (it == Area.Map) Area.Routing else it) } ?: Hub }
}

class SettingsSection(val title: String, val summary: String = "", val content: @Composable ColumnScope.() -> Unit)

@Composable
fun SettingsPage(sections: List<SettingsSection>, warnings: List<String>, onBack: () -> Unit) {
    var route by remember { mutableStateOf(SettingsNav.take()) }
    androidx.activity.compose.BackHandler { if (route is SettingsRoute.Sub) route = SettingsRoute.Hub else onBack() }
    val night = SettingsColors.night(Themes.current?.file)
    val r = route
    if (r is SettingsRoute.Sub) { val secs = SettingsGroups.members(r.area).mapNotNull { a -> sections.firstOrNull { it.title == a.title && SettingsGroups.visible(r.area) } }
        SettingsSubScreen(r.area, night, { route = SettingsRoute.Hub }, onBack) { secs.forEach { it.content.invoke(this) } }; return }
    var q by remember { mutableStateOf("") }
    val ordered = Area.values().filter { SettingsGroups.visible(it) }.mapNotNull { a -> sections.firstOrNull { it.title == a.title }?.let { a to it } }.filter { SettingsGroups.matches(it.first.title, q) }
    Column(Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.safeDrawing).testTag("settings:page")) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onBack, Modifier.heightIn(min = 48.dp).testTag("settings:back")) { Text("‹ Back", color = Fg, fontSize = 16.sp) }
            Text("Settings", color = Fg, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            SheetClose("Settings", Fg, Bg, onClose = onBack) }   // vc119: pinned close
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("settings:filter").noAutofill126(), singleLine = true,
            // 0.6.66 (Saxon): no blinking text cursor in screenshot mode
            colors = if (ShotOverride.on) OutlinedTextFieldDefaults.colors(cursorColor = androidx.compose.ui.graphics.Color.Transparent) else OutlinedTextFieldDefaults.colors(),
            placeholder = { Text("Find a setting (e.g. battery, home, mesh)", fontSize = 18.sp) },
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 18.sp, color = Fg),
            trailingIcon = { if (q.isNotEmpty()) TextButton({ q = "" }) { Text("Clear") } })
        if (ordered.isEmpty()) Text("No setting matches \"$q\".", color = Color.LightGray, fontSize = 18.sp, modifier = Modifier.padding(16.dp))
        val hubList = androidx.compose.foundation.lazy.rememberLazyListState()   // 0.6.97 scroll cue on the hub
        LazyColumn(Modifier.fillMaxSize().scrollCue(hubList, Bg, Fg), state = hubList, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // warn, never clamp: every out-of-range value is listed at the top
            if (warnings.isNotEmpty()) item { Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) { warnings.forEach { w -> Text("⚠ $w", color = Color(0xFFFFB300), fontSize = 16.sp) } } }
            ordered.forEach { (a, s) -> item(key = "h:" + a.title) { SettingsHubRow(a, s.summary, night) { route = SettingsRoute.Sub(a) } } }
            item(key = "h:version") { VersionTag() }   // 0.6.83 #1: version in normal flow at the end of the hub
        }
    }
}

@Composable
fun SettingsHubRow(area: Area, summary: String, night: Boolean, onClick: () -> Unit) = SettingsRow136(area, summary, night, onClick)   // vc136 SR-1..SR-5

@Composable
fun SettingsSubScreen(area: Area, night: Boolean, onBack: () -> Unit, onClose: () -> Unit = onBack, content: @Composable ColumnScope.() -> Unit) {
    val tile = area.tile(night); val on = area.glyphOn(night)
    Column(Modifier.fillMaxSize().background(Bg).windowInsetsPadding(WindowInsets.safeDrawing).imePadding().testTag("settings:sub:" + area.title)) {
        Row(Modifier.fillMaxWidth().background(tile).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("settings:subBack")) { Text("←", color = on, fontSize = 22.sp) }
            Text(area.title, color = on, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
            SheetClose("Settings", on, tile, onClose = onClose) }   // vc119: pinned close (closes Settings; ← goes back to the hub)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable fun SubHead(t: String) = Text(t, color = Fg, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
