package com.skiiwa.bugout

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File

/** vc139 item 5: Send composer. A photo, text and a location in any combination, as one small message file that goes over the
 *  existing Wi-Fi transfer (code + 4-digit in-person check on both screens, Sentinel H1), so it also reaches your own tablet.
 *  Opened from the peer card (Send and ⋮), a pin's flyout, and the Places ⋮ "Send" row. Nothing is sent in the background. */
object Compose139 {
    const val TITLE = "Send"; const val MSG_PATH = "msg/outbox.btkmsg"; const val INBOX = "inbox139"; const val OUTBOX = "outbox139"
    const val TEXT_MAX = 2000; const val PHOTO_MAX = 3L shl 20; const val FILE_MAX = 5L shl 20
    const val HOW = "Sends over Wi-Fi with a code and a 4-digit check on both screens. Works for your own tablet too."
    const val EMPTY = "Add a photo, some text or a location."
    const val UNTRUSTED = "Not paired in person yet. Sending still needs the code and the 4-digit check on both screens."
    data class Draft(val text: String = "", val photo: File? = null, val at: LatLon? = null, val placeName: String? = null) {
        val valid get() = text.isNotBlank() || photo != null || at != null }
    data class Msg(val text: String, val at: LatLon?, val placeName: String?, val photo: ByteArray?, val timeMs: Long, val from: String? = null)
    /** Who the composer was opened for (null = no particular peer). */
    data class For(val peer: PeerId? = null, val name: String? = null, val draft: Draft = Draft())
    var open by mutableStateOf<For?>(null)
    var sending by mutableStateOf<File?>(null)

    fun encode(d: Draft, now: Long = System.currentTimeMillis(), from: String? = null): ByteArray {
        require(d.valid); val o = org.json.JSONObject().put("v", 1).put("t", now).put("text", d.text.take(TEXT_MAX)); from?.let { o.put("from", it.take(60)) }
        d.at?.let { o.put("lat", it.lat).put("lng", it.lng) }; d.placeName?.let { o.put("place", it.take(120)) }
        d.photo?.let { require(it.length() in 1..PHOTO_MAX); o.put("photo", java.util.Base64.getEncoder().encodeToString(it.readBytes())) }
        return o.toString().toByteArray() }
    /** Strict read of a received message: anything malformed, oversized or out of range is null (never shown, never imported). */
    fun decode(b: ByteArray): Msg? = runCatching { if (b.size > FILE_MAX) return null
        val o = org.json.JSONObject(String(b, Charsets.UTF_8)); if (o.optInt("v") != 1) return null
        val text = o.optString("text", "").take(TEXT_MAX)
        val at = if (o.has("lat")) { val la = o.getDouble("lat"); val ln = o.getDouble("lng"); if (la !in -90.0..90.0 || ln !in -180.0..180.0) return null; LatLon(la, ln) } else null
        val ph = o.optString("photo", "").takeIf { it.isNotEmpty() }?.let { java.util.Base64.getDecoder().decode(it) }?.also { if (it.size > PHOTO_MAX) return null }
        if (text.isBlank() && at == null && ph == null) return null
        Msg(text, at, o.optString("place", "").takeIf { it.isNotBlank() }, ph, o.optLong("t"), o.optString("from", "").takeIf { it.isNotBlank() }) }.getOrNull()
    fun read(f: File): Msg? = if (!f.isFile || f.length() > FILE_MAX) null else decode(f.readBytes())
    fun writeOutbox(ctx: Context, d: Draft): File { val dir = File(ctx.filesDir, OUTBOX).also { it.mkdirs() }; val f = File(dir, "outbox.btkmsg")
        val tmp = File(dir, "outbox.tmp"); tmp.writeBytes(encode(d, from = myName(ctx))); if (!tmp.renameTo(f)) { tmp.copyTo(f, true); tmp.delete() }; return f }
    /** The phone's own device name (Settings › About), shown to the receiver as the sender. No permission needed. */
    fun myName(ctx: Context): String? = runCatching { android.provider.Settings.Global.getString(ctx.contentResolver, "device_name") }.getOrNull()?.takeIf { it.isNotBlank() } ?: android.os.Build.MODEL
    fun inboxFile(ctx: Context, now: Long = System.currentTimeMillis()) = File(File(ctx.filesDir, INBOX), "m$now.btkmsg")
    fun inbox(ctx: Context): List<Pair<File, Msg>> = (File(ctx.filesDir, INBOX).listFiles { f -> f.name.endsWith(".btkmsg") } ?: emptyArray())
        .sortedByDescending { it.name }.mapNotNull { f -> read(f)?.let { f to it } }
    /** Peer-card line: the pinned-key confirm line for a TRUSTED peer, else the in-person note. */
    fun targetLine(f: For?): String = f?.peer?.let { Trust139.confirmLine(it) } ?: if (f?.peer != null) UNTRUSTED else HOW
    fun summary(m: Msg) = listOfNotNull(m.from?.let { "From $it" }, m.text.takeIf { it.isNotBlank() }, m.at?.let { (m.placeName?.let { n -> "$n · " } ?: "") + "%.5f, %.5f".format(java.util.Locale.US, it.lat, it.lng) },
        if (m.photo != null) "Photo" else null).joinToString(" · ")
}

/** Mounted once at the app root: the composer dialog and, after Send, the Wi-Fi transfer for just the message. */
@Composable fun Composer139Host() {
    Compose139.sending?.let { f -> Dialog({ Compose139.sending = null }, DialogProperties(usePlatformDefaultWidth = false)) { XferScreen128(message = f) { Compose139.sending = null } } }
    val o = Compose139.open ?: return
    Dialog({ Compose139.open = null }, DialogProperties(usePlatformDefaultWidth = false)) { ComposerSheet139(o) { Compose139.open = null } }
}

@Composable fun ComposerSheet139(o: Compose139.For, onClose: () -> Unit) {
    val ctx = LocalContext.current; val txt = Color(0xFFE0E0E0); val sub = Color(0xFFB0B4BA)
    var text by remember { mutableStateOf(o.draft.text) }; var photo by remember { mutableStateOf(o.draft.photo) }
    val loc = o.draft.at ?: GpsHub.fix?.at; var withLoc by remember { mutableStateOf(o.draft.at != null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri ?: return@rememberLauncherForActivityResult
        runCatching { val f = File(ctx.cacheDir, "compose139.jpg"); ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
            photo = if (f.length() in 1..Compose139.PHOTO_MAX) f else null } }
    val draft = Compose139.Draft(text, photo, if (withLoc) loc else null, if (withLoc) o.draft.placeName else null)
    Column(Modifier.fillMaxSize().background(Color(0xFF121212)).verticalScroll(rememberScrollState()).padding(16.dp).testTag("compose:sheet"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { TextButton(onClose, Modifier.heightIn(min = 48.dp)) { Text("‹ Back", color = txt, fontSize = 16.sp) }
            Text(Compose139.TITLE + (o.name?.let { " to $it" } ?: ""), color = txt, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        Text(Compose139.targetLine(o), color = sub, fontSize = 16.sp, modifier = Modifier.testTag("compose:target"))
        OutlinedTextField(text, { text = it.take(Compose139.TEXT_MAX) }, Modifier.fillMaxWidth().testTag("compose:text"), label = { Text("Message", fontSize = 16.sp) }, minLines = 2)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val bmp = remember(photo) { photo?.let { runCatching { android.graphics.BitmapFactory.decodeFile(it.absolutePath, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 })?.asImageBitmap() }.getOrNull() } }
            bmp?.let { Image(it, "Photo to send", Modifier.size(64.dp), contentScale = ContentScale.Crop) }
            OutlinedButton({ pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.heightIn(min = 48.dp).testTag("compose:photo")) { Text(if (photo == null) "Add photo" else "Change photo", fontSize = 16.sp) }
            if (photo != null) TextButton({ photo = null }, Modifier.heightIn(min = 48.dp).testTag("compose:photoOff")) { Text("Remove", fontSize = 16.sp) } }
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(withLoc && loc != null, { withLoc = it }, Modifier.testTag("compose:loc"), enabled = loc != null)
            Text(when { loc == null -> "Location (no GPS fix yet)"; o.draft.placeName != null -> "Include ${o.draft.placeName}"; o.draft.at != null -> "Include this spot"; else -> "Include my location" }, color = txt, fontSize = 16.sp) }
        if (!draft.valid) Text(Compose139.EMPTY, color = sub, fontSize = 16.sp)
        Button({ Compose139.sending = Compose139.writeOutbox(ctx, draft); onClose() }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("compose:send").semantics { contentDescription = "Send" },
            enabled = draft.valid) { Text("Send", fontSize = 16.sp) }
        val got = remember { Compose139.inbox(ctx) }
        if (got.isNotEmpty()) { HorizontalDivider(); Text("Received", color = txt, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            got.take(20).forEach { (_, m) -> Column(Modifier.fillMaxWidth().background(Color(0xFF1A1F24), RoundedCornerShape(10.dp)).padding(8.dp).testTag("compose:got")) {
                Text(Compose139.summary(m), color = txt, fontSize = 16.sp)
                m.photo?.let { b -> val im = remember(m) { runCatching { android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() }.getOrNull() }
                    im?.let { Image(it, "Received photo", Modifier.fillMaxWidth().heightIn(max = 240.dp), contentScale = ContentScale.Fit) } } } } }
    }
}
