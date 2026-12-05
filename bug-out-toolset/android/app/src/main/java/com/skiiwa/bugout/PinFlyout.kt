package com.skiiwa.bugout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** 0.6.97 F60d (pin notes v1-c): tap 1 flyout. Thumb + name + note (3 lines, then …) + Edit (48dp). Back closes it. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PinFlyout(rec: PinTap.Rec, ctx: android.content.Context, modifier: Modifier, onEdit: () -> Unit, onClose: () -> Unit, onNavigate: (() -> Unit)? = null, sub: String? = null, onSend: (() -> Unit)? = { Compose139.open = Compose139.For(draft = Compose139.Draft(at = rec.t.at, placeName = rec.name)) }) {
    BackHandler(onBack = onClose)
    val thumb = remember(rec) { if (rec.photo) PinPhotos.load(ctx, rec.t.at, 256)?.asImageBitmap() else null }
    Column(modifier.background(Color(0xF014171C), RoundedCornerShape(12.dp)).padding(12.dp).testTag("pin:flyout"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            thumb?.let { Image(it, "Pin photo", Modifier.size(48.dp), contentScale = ContentScale.Crop) }
            Text(rec.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        sub?.let { Text(it, color = Color(0xFFB0B4BA), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }   // vc113: "Road ends X from pin", secondary ink
        if (rec.note.isNotBlank()) Text(rec.note, color = Color(0xFFE0E0E0), fontSize = 16.sp, maxLines = PinTap.NOTE_LINES, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Spacer(Modifier.weight(1f, fill = false))
        androidx.compose.foundation.layout.FlowRow { TextButton(onEdit, Modifier.heightIn(min = 48.dp).testTag("pin:flyout-edit")) { Text("✎ Edit", fontSize = 16.sp) }
            onNavigate?.let { f -> TextButton(f, Modifier.heightIn(min = 48.dp).testTag("pin:flyout-nav")) { Text(LongPressMenu.NAV, fontSize = 16.sp, maxLines = 1) } }
            onSend?.let { f -> TextButton({ onClose(); f() }, Modifier.heightIn(min = 48.dp).testTag("pin:flyout-send")) { Text("➤ Send", fontSize = 16.sp, maxLines = 1) } } }
    }
}

/** 0.6.97 F60d (P-C4): tap 2 full view. Full-screen dialog; Back and Edit are 48dp. Lethal alerts are notifications, so they still fire over it. */
@Composable
fun PinFullView(rec: PinTap.Rec, ctx: android.content.Context, onEdit: () -> Unit, onClose: () -> Unit, onNavigate: (() -> Unit)? = null, sub: String? = null) {
    val photo = remember(rec) { if (rec.photo) PinPhotos.load(ctx, rec.t.at, 1600)?.asImageBitmap() else null }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().testTag("pin:full"), color = Color(0xFF0E1116)) {
            Column(Modifier.fillMaxSize()) {
                // vc119: sticky header (outside the scroll) with the pinned close
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    TextButton(onClose, Modifier.heightIn(min = 48.dp).testTag("pin:full-back")) { Text("← Back", fontSize = 16.sp) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onEdit, Modifier.heightIn(min = 48.dp).testTag("pin:full-edit")) { Text("✎ Edit", fontSize = 16.sp) }
                    SheetClose("Pin", Color.White, Color(0xFF0E1116), onClose = onClose) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(rec.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(Places.rounded(rec.t.at), color = Color(0xFFB0B4BA), fontSize = 16.sp)
                sub?.let { Text(it, color = Color(0xFFB0B4BA), fontSize = 16.sp) }   // vc113: "Road ends X from pin"
                onNavigate?.let { f -> TextButton(f, Modifier.heightIn(min = 48.dp).testTag("pin:full-nav")) { Text(LongPressMenu.NAV, fontSize = 16.sp) } }   // vc113 B3.4b: held MY PIN only
                photo?.let { Image(it, "Pin photo", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
                if (rec.note.isNotBlank()) Text(rec.note, color = Color(0xFFE0E0E0), fontSize = 16.sp)
            } }
        }
    }
}

/** vc113 B3.4b: the card's "Navigate here" shows only on MY PIN (PinNotes.Target.Mine) while it is held (the caller passes null otherwise). */
object PinNav { fun of(rec: PinTap.Rec, onNav: (() -> Unit)?): (() -> Unit)? = if (rec.t is PinNotes.Target.Mine) onNav else null
    /** vc114 H1: a fresh held MY PIN has no note/photo, but it must still open the flyout that carries Navigate. */
    fun opensFlyout(rec: PinTap.Rec, onNav: (() -> Unit)?) = rec.hasData || of(rec, onNav) != null }
