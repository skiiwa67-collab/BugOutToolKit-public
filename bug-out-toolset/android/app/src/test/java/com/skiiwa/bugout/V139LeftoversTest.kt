package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** vc139: Skippy vc130/132 leftovers (Debounce131 drop, Brightness Auto guard) + P3-4. */
class V139LeftoversTest {
    @Test fun debounceFlushRunsLastPickOnceInsteadOfDropping() { val sc = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)
        val d = Debounce131(sc, 200); val ran = AtomicInteger(); var last = ""
        d.post { ran.incrementAndGet(); last = "a" }; d.post { ran.incrementAndGet(); last = "b" }; d.flush()
        assertEquals(1, ran.get()); assertEquals("b", last); Thread.sleep(400); assertEquals("no late second run", 1, ran.get())
        d.flush(); assertEquals("flush with nothing pending is a no-op", 1, ran.get()) }
    @Test fun debounceNormalPathStillRunsOnce() { val d = Debounce131(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default), 50); val ran = AtomicInteger()
        d.post { ran.incrementAndGet() }; Thread.sleep(300); d.flush(); assertEquals(1, ran.get()) }
    @Test fun debounceFlushedOnSheetDispose() { assertTrue(File("src/main/java/com/skiiwa/bugout/LayersTheme130.kt").readText().contains("onDispose { d.flush() }")) }
    @Test fun brightnessTapIgnoredInAuto() { assertFalse(Brightness.touchAllowed(Brightness.AUTO)); assertTrue(Brightness.touchAllowed(0.5f))
        assertTrue(File("src/main/java/com/skiiwa/bugout/Brightness118.kt").readText().contains("if (!Brightness.touchAllowed(stored)) return@detectTapGestures")) }
    @Test fun oneDemoCenterLiteral_P3_4() { val n = File("src/main/java/com/skiiwa/bugout").listFiles()!!.sumOf { f -> Regex("""LatLon\(32\.7767, -96\.7970\)""").findAll(f.readText()).count() }
        assertEquals("only Dfw.CENTER holds the demo point", 1, n) }
}
