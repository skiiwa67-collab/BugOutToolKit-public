# Perseus review: Bug-Out 0.6.14 (26), diff 4d59e3f..e82062b (2026-10-13 3:46 PM CT)
I reviewed the diff with read-only git commands. Ada's checkout was not touched, and no key value is quoted here.

## 0.6.13 fixes: all 5 landed
1. **TomTom key out of APK: done.** The build.gradle.kts key read is gone. TrafficKey.kt stores the key with AES-GCM under a non-exportable AndroidKeyStore key and shows it masked. A scan of the tree and full git history found no key value.
2. **InterruptedException: done.** EngineLock (V0614.kt) catches it, restores the interrupt flag and returns a default. RouteGen drops stale results.
3. **ETA no longer pipe-delimited: done.** EtaPayload v2 is versioned JSON and still reads the old v1 "lat,lng" format.
4. **Stale speed guarded: done.** SpeedGate only shows live speed from a fix under 10 s old, otherwise "—".
5. **Offline traffic label: done.** There are now separate OFFLINE and OFFLINE_CACHED ("offline (cached) · age") states.

## New findings (none block, ordered by priority)
1. **Hardcoded absolutes are still in code** (rule: every limit is an adjustable default):
   - `SpeedGate.MAX_AGE_MS = 10_000`
   - the `ShareThrottle` defaults (30 s / 150 m / 10%), which are also metric
   - `Tunables.ALL_NEARBY_MI = 5.0`
   - `LOW_RANK`
   - `Traffic.OPACITY`

   None of these are in Tunables or Settings.
2. **Tunables setters silently clamp values** with `coerceIn`: maxMin 15–600, walkMi 0.1–10, radNukeMi 1–300, radDirtyMi 0.5–100, lowCap 10–500. That is a hidden ceiling, and it conflicts with the agreed "out-of-range values warn, never block". Use a warning instead of a clamp.
3. **`RouteGen.next()` is `++current` on a @Volatile**, which isn't atomic. Two routes requested at the same time can get the same generation. Use AtomicLong.
4. **The traffic key can fail silently.** If the Keystore key is lost (backup/restore or a device reset), `TrafficKey.get` returns "" and caches it, so the app shows "no key". A plain "re-enter key" message would be clearer.
5. **Pipe-delimited strings remain in venue staff alert payloads** (MainActivity:313 `substringAfterLast('|')`). This isn't the ETA, but it's the same fragility. Move it to the shared JSON encoder later.
6. **Logging change in Traffic.kt:** stack traces now go to logcat through `redact()`. That's fine only if redact covers the tile URL query. Add a test that the key never appears in a logged stack trace.
7. **Not checked here:** six of the ten encyclopedia entries still need a source check (Ada's note). I didn't rerun the tests (Ada reported 142 passing, 1 skipped).

## Verdict
The 0.6.13 issues are closed. Items 1–3 above are worth putting in 0.6.15. Ada decides.
