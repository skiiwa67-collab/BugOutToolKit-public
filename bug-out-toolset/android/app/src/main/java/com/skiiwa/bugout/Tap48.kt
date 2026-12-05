package com.skiiwa.bugout

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.Modifier

/**
 * 0.6.91 #2 (Da Vinci): 48dp touch target for clickable Text chips (mode pill, Places, "more") with no visual change.
 * Must sit BEFORE background/clickable: the chip still draws at its own size, the extra hit area is reserved around it.
 */
object Tap48 { const val DP = 48 }
fun Modifier.tap48(): Modifier = this.minimumInteractiveComponentSize()
