package com.skiiwa.bugout

import androidx.compose.runtime.Composable

/**
 * vc131 item 1: App() was 64453 bytes of JVM bytecode (limit 65535). These non-inline composable hosts move the
 * 3D sky/fog block and the map sheet cascade out of App() into their own lambda methods. No behaviour change:
 * the content is the same code, the same order, in the same scope (outer receivers are still captured).
 * Guarded by V131AppSizeTest (App() <= 61440 bytes).
 */
@Composable fun Nav3dSky131(content: @Composable () -> Unit) = content()
@Composable fun MapSheets131(content: @Composable () -> Unit) = content()
@Composable fun MapHost131(content: @Composable () -> Unit) = content()
@Composable fun PeekBars131(content: @Composable () -> Unit) = content()
