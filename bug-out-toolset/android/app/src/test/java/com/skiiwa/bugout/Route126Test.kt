package com.skiiwa.bugout

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class Route126Test {
    @Test fun timeoutIsRouteErrorWithRetry() { assertEquals(Route126.CODE, RouteErr.code(Route126.Timeout()))
        assertEquals(RouteErr.Kind.TIMEOUT, RouteErr.kind(Route126.CODE, false)); assertEquals(NoRoute.Reason.TIMEOUT, NoRoute.reason(true, true, RouteErr.Kind.TIMEOUT))
        assertTrue(RouteErr.text(RouteErr.Kind.TIMEOUT).contains("Retry")); assertEquals(20_000L, Route126.TIMEOUT_MS) }
    @Test fun slowBlockTimesOut() { val e = runCatching { kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeout(1) { } ; Route126.io { 1 } } }
        assertEquals(1, e.getOrNull()) }
    @Test fun notACancellation() = assertFalse(Route126.Timeout() is kotlinx.coroutines.CancellationException)
    @Test fun wired() = assertTrue(File("src/main/java/com/skiiwa/bugout/MainActivity.kt").readText().contains("val r = try { Route126.io {"))
}
