package com.skiiwa.bugout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** vc126c day/night v1 §1: 3-segment Auto · Day · Night, each >=48dp tall / >=64dp wide, 16sp. Selected = accent fill; others outline. */
@Composable fun DayNightSeg126(k: LayersSheet.Skin) { val ctx = LocalContext.current
    Row(Modifier.testTag("layers:auto")) { DayNight126.Mode.values().forEach { m -> val sel = DayNight126.mode == m
        Box(Modifier.heightIn(min = 48.dp).widthIn(min = 64.dp).border(1.dp, Color(LayersSheet.BLUE), RoundedCornerShape(8.dp))
            .background(if (sel) Color(LayersSheet.BLUE) else Color.Transparent, RoundedCornerShape(8.dp))
            .clickable { DayNight126.set(ctx, m) }.semantics { contentDescription = "Map ${m.label}" + if (sel) ", Selected" else "" }.testTag("layers:dn:${m.name}"),
            contentAlignment = Alignment.Center) { Text(m.label, color = if (sel) Color(0xFF0B0D12) else Color(k.text), fontSize = 16.sp) } } } }
