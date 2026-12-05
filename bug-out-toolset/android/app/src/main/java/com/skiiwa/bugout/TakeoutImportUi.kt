@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.skiiwa.bugout

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 0.6.82 Da Vinci "Import saved places" (Places › Saved). SAF picker → off-main read capped at 20 MB → counts-only preview → save.
 *  Home/Work: only when the switch is ON (default OFF) AND the user confirms "Use as Home?" / "Use as Work?". Never auto-set from a label. */
object ImportUi {
    const val BUTTON = "Import saved places"; const val SWITCH = "Let me set Home/Work from this file"
    val MIMES = arrayOf("application/zip", "application/json", "application/geo+json", "text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream")
    /** Reads at most MAX_BYTES+1 then stops (never loads a larger file). */
    fun readCapped(input: java.io.InputStream, max: Long = TakeoutImport.MAX_BYTES): ByteArray { val out = java.io.ByteArrayOutputStream(); val b = ByteArray(8192); var total = 0L
        input.use { while (true) { val r = it.read(b); if (r < 0) break; total += r; if (total > max) throw TakeoutImport.Bad("File too big (max 20 MB)"); out.write(b, 0, r) } }
        return out.toByteArray() }
    fun isZip(bytes: ByteArray) = bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
    fun files(name: String, bytes: ByteArray): Map<String, String> = if (isZip(bytes)) TakeoutImport.unzip(bytes)
        else mapOf((if (name.endsWith(".csv", true)) "list.csv" else "Saved Places.json") to bytes.toString(Charsets.UTF_8))
    fun preview(r: TakeoutImport.Result) = r.error ?: "${TakeoutImport.toSave(r).size} places to add · ${r.dupes} duplicates · ${r.skipped} skipped" +
        TakeoutImport.needsConfirm(r).size.let { if (it > 0) " · $it labeled Home/Work" else "" }
    // ---- vc121 #4d: coloured result line (counts only, never names or coordinates) ----
    enum class Tone { ADDED, SOME_SKIPPED, FAILED }
    /** The Places sheet the importer sits on (MainActivity Sheet background). */
    const val SHEET_BG = 0xFF1A1F27L
    /** Each tone has a variant for dark and for light surfaces; the one with more contrast on [bg] is used (4.5:1+ on every theme). */
    private val TONES = mapOf(Tone.ADDED to (0xFFA5D6A7L to 0xFF1B5E20L), Tone.SOME_SKIPPED to (0xFFFFD166L to 0xFF7A4F00L), Tone.FAILED to (0xFFFF8A80L to 0xFFB3261EL))
    fun argb(t: Tone, bg: Long = SHEET_BG): Long { val (d, l) = TONES.getValue(t); return if (SheetClose119.cr(d, bg) >= SheetClose119.cr(l, bg)) d else l }
    fun reasons(r: TakeoutImport.Result) = listOfNotNull(r.noLocation.takeIf { it > 0 }?.let { "$it no location" }, r.dupes.takeIf { it > 0 }?.let { "$it duplicate" },
        r.notList.takeIf { it > 0 }?.let { "$it not a saved list" }, r.noName.takeIf { it > 0 }?.let { "$it no name" })
    fun tone(r: TakeoutImport.Result) = when { r.error != null -> Tone.FAILED; reasons(r).isNotEmpty() || TakeoutImport.toSave(r).isEmpty() -> Tone.SOME_SKIPPED; else -> Tone.ADDED }
    /** [added] false = the preview before saving, true = the line after "Add". */
    fun status(r: TakeoutImport.Result, added: Boolean): String { r.error?.let { return "Import failed: $it" }
        val n = TakeoutImport.toSave(r).size; val why = reasons(r)
        val head = if (added) "$n ${if (n == 1) "place" else "places"} added" else "$n ${if (n == 1) "place" else "places"} to add"
        val skip = if (why.isEmpty()) "" else " · skipped ${r.skipped + r.dupes + r.notList}: ${why.joinToString(", ")}"
        val hw = TakeoutImport.needsConfirm(r).size.let { if (it > 0) " · $it labeled Home/Work" else "" }
        return head + skip + hw }
    /** Places saved by Import: Home/Work-labeled items are never saved under the reserved names. */
    fun merged(saved: List<Place>, r: TakeoutImport.Result) = TakeoutImport.toSave(r).fold(saved) { acc, i -> Places.upsert(acc, Place(i.name, i.at, i.note)) }
}

@Composable
fun ImportSavedPlaces(saved: List<Place>, onSaved: (List<Place>) -> Unit, setHome: (LatLon) -> Unit, setWork: (LatLon) -> Unit) {
    if (!TakeoutImport.ENABLED) return
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var res by remember { mutableStateOf<TakeoutImport.Result?>(null) }; var busy by remember { mutableStateOf(false) }
    var hw by remember { mutableStateOf(false) }; var ask by remember { mutableStateOf<TakeoutImport.Item?>(null) }; var done by remember { mutableStateOf<TakeoutImport.Result?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? -> if (u != null) { busy = true; done = null
        scope.launch { res = withContext(Dispatchers.IO) { try {
            val name = u.lastPathSegment.orEmpty()
            val bytes = ImportUi.readCapped(ctx.contentResolver.openInputStream(u) ?: throw TakeoutImport.Bad("Couldn't open that file"))
            TakeoutImport.import(ImportUi.files(name, bytes), saved, inZip = ImportUi.isZip(bytes))
        } catch (e: TakeoutImport.Bad) { TakeoutImport.Result(emptyList(), 0, 0, e.message) } catch (e: Throwable) { TakeoutImport.Result(emptyList(), 0, 0, "Couldn't read that file") } }
            busy = false } } }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton({ pick.launch(ImportUi.MIMES) }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("place:import"), enabled = !busy) {
            Text(if (busy) "Reading…" else ImportUi.BUTTON, fontSize = 16.sp) }
        Text("Google Takeout Saved Places (.json, .csv or .zip). Read on this phone only; nothing is sent.", color = Color.Gray, fontSize = 16.sp)
        done?.let { d -> Text(ImportUi.status(d, true), color = Color(ImportUi.argb(ImportUi.tone(d))), fontSize = 16.sp, modifier = Modifier.testTag("import:result")) }
        res?.let { r -> Text(ImportUi.status(r, false), color = Color(ImportUi.argb(ImportUi.tone(r))), fontSize = 16.sp, modifier = Modifier.testTag("import:preview"))
            if (r.error == null) {
                if (TakeoutImport.needsConfirm(r).isNotEmpty()) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ImportUi.SWITCH, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f)); Switch(hw, { hw = it }, Modifier.testTag("import:hw")) }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ Added126.remember(r); onSaved(ImportUi.merged(saved, r)); done = r; if (!hw) res = null else ask = TakeoutImport.needsConfirm(r).firstOrNull()
                        if (ask == null) res = null }, Modifier.heightIn(min = 48.dp).testTag("import:save")) { Text("Add ${TakeoutImport.toSave(r).size} places", fontSize = 16.sp) }
                    TextButton({ res = null }, Modifier.heightIn(min = 48.dp)) { Text("Cancel", fontSize = 16.sp) } } } } }
    ask?.let { i -> val home = i.looksHome; val rest = res?.let { TakeoutImport.needsConfirm(it) }.orEmpty().dropWhile { it != i }.drop(1)
        fun next() { ask = rest.firstOrNull(); if (ask == null) res = null }
        AlertDialog({ next() }, title = { Text(if (home) "Use as Home?" else "Use as Work?", fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = { Text("From the file: \"${i.name}\" ${Places.rounded(i.at)}", fontSize = 16.sp) },
            confirmButton = { TextButton({ if (home) setHome(i.at) else setWork(i.at); next() }, Modifier.heightIn(min = 48.dp)) { Text(if (home) "Use as Home" else "Use as Work", fontSize = 16.sp) } },
            dismissButton = { TextButton({ next() }, Modifier.heightIn(min = 48.dp)) { Text("Skip", fontSize = 16.sp) } }) }
}
