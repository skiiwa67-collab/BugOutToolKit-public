# Release checklist (Android)

## PiP v1 / gate-screenshot toggle (Sentinel addendum, 0.6.88) — must find NOTHING in the release APK
Build the release APK, then:

1. Manifest: `aapt2 dump xmltree --file AndroidManifest.xml app-release.apk`
   - no `PipDebugReceiver`, no `ENTER_PIP`, no `GATE_SHOTS`, no `android.permission.DUMP` receiver.
   - `PipActionReceiver` is present with `exported=false` (that one is expected).
2. Dex: decompile (`apkanalyzer dex packages app-release.apk`, or jadx/baksmali) and grep:
   - `allowGateShots` (the toggle key) — must find nothing.
   - `PipDebugReceiver`, `SCREENSHOTS ON`, `debug.ENTER_PIP` — must find nothing.
   - `clearFlags(FLAG_SECURE)` / `clearFlags(8192)` reachable from a setting, menu, intent extra or saved preference — must find nothing.
     Note: release does contain three `clearFlags(FLAG_SECURE)` calls that only *restore* the window when a secure screen closes
     (VaultUi dispose, HistoryUi dispose, and Pip.secure on leaving PiP). None of them is reachable from a toggle; list them
     to Sentinel on each pass rather than reporting the grep as empty.
3. Release keeps FLAG_SECURE in PiP: `PipHooks.allowShots` is the release stub `get() = false`.
4. No TomTom key in the APK (keyless backup builds use `-PnoTomTomKey`); print only a true/false check, never the value.
