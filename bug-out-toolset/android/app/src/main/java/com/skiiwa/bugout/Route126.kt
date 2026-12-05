package com.skiiwa.bugout

/**
 * vc126c (5): the route request never hangs on "routing…". After [TIMEOUT_MS] it fails as a normal route error
 * (navErr -> the NoRoute sheet with Retry, which bumps navRetry). Kept out of App() (JVM method size).
 */
object Route126 {
    const val TIMEOUT_MS = 20_000L; const val CODE = "TIMEOUT"
    class Timeout : Exception(CODE)
    suspend fun <T> io(block: () -> T): T = try { kotlinx.coroutines.withTimeout(TIMEOUT_MS) { kotlinx.coroutines.runInterruptible(kotlinx.coroutines.Dispatchers.IO, block) } }
        catch (e: kotlinx.coroutines.TimeoutCancellationException) { throw Timeout() }   // not a CancellationException: App()'s catch turns it into a route error
}
