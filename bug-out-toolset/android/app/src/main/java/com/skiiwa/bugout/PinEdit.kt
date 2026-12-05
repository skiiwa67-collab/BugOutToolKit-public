package com.skiiwa.bugout

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

/** 0.6.82 Da Vinci pin edit sheet (hearted by Chris 2:28 CT → default ON). Notes stay on the phone; mesh code never reads Place.note. */
object PinEdit {
    const val ENABLED = true
    /** Da Vinci's secondary/meta text size (pin place line, note preview, Settings hub summary). The only sub-16sp size; V0682 checks where it is used. */
    val META_SP = 14.sp
    const val NAME_MAX = 60; const val NOTE_MAX = 1000
    const val TITLE = "Edit pin"; const val BLANK = "Name can't be blank"; const val HINT = "Gate code, dock hours, parking…"
    const val DISCARD_Q = "Discard changes?"; const val KEEP = "Keep editing"; const val DISCARD = "Discard"
    fun nameError(n: String) = if (n.isBlank()) BLANK else null
    fun counter(s: String, max: Int) = "${s.length} / $max"
    fun dirty(p: Place, name: String, note: String) = name != p.name || note != p.note
    /** Saved-row preview: first line of the note, with 📝. */
    fun preview(note: String) = note.lineSequence().firstOrNull { it.isNotBlank() }?.let { "📝 " + it.trim() }
    /** Rename/edit in place (keeps order rules of upsert; a rename drops the old entry). */
    /** 0.6.97 F60c: the sheet's photo slot (P2). [thumb] = the current app-private copy, if any. */
    class Photo(val thumb: androidx.compose.ui.graphics.ImageBitmap?, val onCamera: () -> Unit, val onGallery: () -> Unit)
    const val CAMERA = "📷 Camera"; const val GALLERY = "🖼 Gallery"
    fun apply(ps: List<Place>, old: Place, name: String, note: String): List<Place> =
        Places.upsert(ps.filterNot { it.name.equals(old.name, true) }, Place(name.trim().take(NAME_MAX), old.at, note.take(NOTE_MAX)))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PinEditSheet(p: Place, placeLine: String, onSave: (name: String, note: String) -> Unit, onClose: () -> Unit, photo: PinEdit.Photo? = null) {
    var name by remember(p) { mutableStateOf(PinDraft119.name(p)) }; var note by remember(p) { mutableStateOf(PinDraft119.note(p)) }   // vc119 C2: a closed draft comes back
    var tried by remember { mutableStateOf(false) }; var askDiscard by remember { mutableStateOf(false) }
    val err = if (tried) PinEdit.nameError(name) else null
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { v -> if (v == SheetValue.Hidden && PinEdit.dirty(p, name, note)) { askDiscard = true; false } else true })
    val scroll = rememberScrollState(); val scope = rememberCoroutineScope(); var nameY by remember { mutableStateOf(0) }
    ModalBottomSheet(onDismissRequest = { if (PinEdit.dirty(p, name, note)) askDiscard = true else onClose() }, sheetState = state,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding(); val maxH = maxHeight
            Column(Modifier.fillMaxWidth()) {
            // vc119: sticky header with the pinned close; a close keeps the draft (never discards a typed name), Save / Discard clear it
            SheetHead119(PinEdit.TITLE, MaterialTheme.colorScheme.onSurface, BottomSheetDefaults.ContainerColor, fontSize = 20.sp, startPad = 16) { PinDraft119.keep(p, name, note); onClose() }
            Column(Modifier.fillMaxWidth().heightIn(max = (maxH - top) * 0.9f - SheetClose119.TOUCH_DP.dp).imePadding().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it.replace("\n", " ").take(PinEdit.NAME_MAX) }, Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("pin:name").onGloballyPositioned { nameY = it.positionInParent().y.toInt() },
                    label = { Text("Name", fontSize = 16.sp) }, textStyle = LocalTextStyle.current.copy(fontSize = 16.sp), isError = err != null,
                    supportingText = { Text(err ?: PinEdit.counter(name, PinEdit.NAME_MAX), fontSize = 16.sp) })
                OutlinedTextField(note, { note = it.take(PinEdit.NOTE_MAX) }, Modifier.fillMaxWidth().testTag("pin:note"), minLines = 3, maxLines = 8,
                    label = { Text("Note", fontSize = 16.sp) }, placeholder = { Text(PinEdit.HINT, fontSize = 16.sp) }, textStyle = LocalTextStyle.current.copy(fontSize = 16.sp),
                    supportingText = { Text(PinEdit.counter(note, PinEdit.NOTE_MAX) + " · stays on this phone", fontSize = 16.sp) })
                photo?.let { ph -> PinPhotoRow(ph) }   // 0.6.97 F60c: Camera / Gallery (pin notes v1 P2); saved-place list Edit passes none, so it is unchanged
                Text(placeLine, fontSize = PinEdit.META_SP, color = androidx.compose.ui.graphics.Color.Gray)
                Button({ tried = true; if (PinEdit.nameError(name) == null) { PinDraft119.clear(p); onSave(name.trim(), note) } else scope.launch { scroll.animateScrollTo(nameY) } },
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("pin:save")) { Text("Save", fontSize = 16.sp) }
                TextButton({ if (PinEdit.dirty(p, name, note)) askDiscard = true else onClose() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Cancel", fontSize = 16.sp) }
            } } } }
    if (askDiscard) AlertDialog({ askDiscard = false }, properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(PinEdit.DISCARD_Q, fontSize = 18.sp) },
        confirmButton = { TextButton({ askDiscard = false; PinDraft119.clear(p); onClose() }, Modifier.heightIn(min = 48.dp)) { Text(PinEdit.DISCARD, fontSize = 16.sp) } },
        dismissButton = { TextButton({ askDiscard = false }, Modifier.heightIn(min = 48.dp)) { Text(PinEdit.KEEP, fontSize = 16.sp) } })
}

/** 0.6.97 F60c: photo row; both buttons 48dp, 16sp. */
@Composable
fun PinPhotoRow(ph: PinEdit.Photo) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        ph.thumb?.let { androidx.compose.foundation.Image(it, "Pin photo", Modifier.size(64.dp).testTag("pin:thumb"), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
        OutlinedButton(ph.onCamera, Modifier.weight(1f).heightIn(min = 48.dp).testTag("pin:camera")) { Text(PinEdit.CAMERA, fontSize = 16.sp) }
        OutlinedButton(ph.onGallery, Modifier.weight(1f).heightIn(min = 48.dp).testTag("pin:gallery")) { Text(PinEdit.GALLERY, fontSize = 16.sp) }
    }
}

/** 0.6.97 F60c: the photo slot for one pin point. Camera = TakePicturePreview (bitmap, no shared URI); Gallery = GetContent image, copied byte for byte. */
@Composable
fun rememberPinPhoto(at: LatLon, rev: Int, onChanged: () -> Unit): PinEdit.Photo {
    val c = androidx.compose.ui.platform.LocalContext.current
    val thumb = remember(at, rev) { PinPhotos.load(c, at, 256)?.asImageBitmap() }
    val cam = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview()) { b -> if (b != null && PinPhotos.save(c, at, b)) onChanged() }
    val gal = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetContent()) { u -> if (u != null && PinPhotos.copy(c, at, u)) onChanged() }
    return PinEdit.Photo(thumb, { runCatching { cam.launch(null) } }, { runCatching { gal.launch("image/*") } })
}
