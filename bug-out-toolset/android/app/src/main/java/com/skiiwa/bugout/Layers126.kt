package com.skiiwa.bugout

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc126c Layers sheet (Chris 6:47): map type is one cycle button (Default -> Satellite -> Terrain), thin dividers between sections. */
object Layers126 {
    fun next(t: LayersSheet.MapType): LayersSheet.MapType { val v = LayersSheet.MapType.values(); return v[(t.ordinal + 1) % v.size] }
    fun says(t: LayersSheet.MapType) = "Map type, ${t.label}. Tap for ${next(t).label}."
}

@Composable fun MapTypeCycle126(type: LayersSheet.MapType, k: LayersSheet.Skin, txt: Color, onType: (LayersSheet.MapType) -> Unit) {
    val sh = RoundedCornerShape(24.dp)
    Box(Modifier.heightIn(min = 48.dp).widthIn(min = 120.dp).border(1.dp, Color(LayersSheet.BLUE), sh).clickable { onType(Layers126.next(type)) }
        .semantics { contentDescription = Layers126.says(type) }.padding(horizontal = 16.dp).testTag("layers:mapType"), contentAlignment = Alignment.Center) {
        Text("${type.label}  ⟳", color = txt, fontSize = 16.sp, maxLines = 1) } }

@Composable fun Div126(k: LayersSheet.Skin) = HorizontalDivider(Modifier.padding(vertical = 4.dp).testTag("layers:div"), thickness = 1.dp, color = Color(k.off))
