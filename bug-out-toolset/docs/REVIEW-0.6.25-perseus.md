# Perseus review: BugOutToolKit 0.6.25 (vc37, c35ed3a), 2026-10-14 ~10:20 CT
I checked that the fixes Ada accepted from REVIEW-0.6.19 and REVIEW-alert-logic-0.6.22 are wired into the **live** app, not only into tests.
- Read-only review in a /tmp worktree. Paths are relative to `android/app/src/main/java/com/skiiwa/bugout/`.
- I didn't build or run the tests.
- Cyber is in scope as defensive only.

## Missing or broken (ranked)
1. **HIGH: the per-area grid-down setting does nothing.**
   - `AlertTreeParams.gridDownScope` defaults to PER_AREA and has a Settings chip ("Per area (app-wide fallback)"; `AlertLogicTree.kt:74`, `:327`).
   - No code reads it outside AlertLogicTree. Every live caller still uses the single app-wide `AppAlerts.hub.feedMode.officialsDown()` (`MainActivity.kt:413`, `:416`); `PushGate.kt:7` says APP-WIDE.
   - So the UI promises behavior the app doesn't have.
   - Fix: key FeedMode by area (county/cell) and look up the user's area. Until that exists, label the chip "Per area (not built yet; app-wide in use)" or hide it.
2. **HIGH: reporter rights from 9:07 aren't wired.**
   - `allowed(t, revoked, newReporter)` (`AlertLogicTree.kt:110-111`) has no caller.
   - `newReporterOptIn`, `reporterBlockFloor` and revocation have no effect on live reports. Crowd ground reports never enter the tree in the live path; only StormWatch inputs do (`StormWatch.kt:59`, `:75`).
   - Fix: run crowd reports through `allowed()`, then through `AlertLogicTree.run`, at report intake. Add a test that a revoked reporter's report never reaches the hub.
3. **HIGH: the photo hold and blur pipeline isn't reachable from the UI.**
   - `PhotoShare.prepare`/`prepareAsync` (`PhotoShare.kt:115`, `:142`) have no caller outside PhotoShare.
   - Only `load` and FaceDetectorHealth run at startup (`MainActivity.kt:74`).
   - The hold, blur and ML Kit logic is tested but not exercised by any share flow.
   - Fix: route every photo share (report/feed) through `prepareAsync` and gate on `canSend`. Add a grep test that no other path uploads a JPEG.
4. **MEDIUM: "official never downgraded" is only half live.**
   - The tree floor (`AlertLogicTree.kt:246`, `officialCoversUser`) is never set by any live caller.
   - Official feeds push through `FeedWiring.kt:58` (`hub.pushOnce` for TOP/WATCH), bypassing the tree. Covered officials do still push, so this isn't a safety hole.
   - But an official at POSSIBLE level covering the user is dropped there, and the tree's floor is dead code in production.
   - Fix: send official items through the tree with `officialCoversUser = polygon.contains(me)`, or document FeedWiring as the official path and delete nothing.
5. **MEDIUM: slider ranges are hidden ceilings (no-absolutes rule).**
   - `Sl("No-track radius (mi)", …, 0.0..10.0)` (`AlertLogicTree.kt:335`) and the high-threat severity slider `1.0..5.0` (`:334`; 1-5 is a scale, so that one is fine).
   - The UI can't enter values beyond the slider end, although the setter only warns.
   - Fix: add a numeric field next to each distance or time slider (as Plans Advanced does), or let the slider range grow when the value is at its end.
6. **MEDIUM: #12 pill padding probably still overlaps.**
   - `MyPlansScreen.kt:38` adds `end = 72.dp` to headers. The Close pill is *centered* at the top (0.6.19 screenshots 03-05), so end padding doesn't clear it.
   - Fix: top content padding of about 56 dp under the pill, or move the pill out of the scroll area. Da Vinci should check on the device.
7. **LOW: `resetDefaults` sets `crowdOverrideWhileOfficialsUp` twice** (false, then true; `AlertLogicTree.kt:96-97`). The result is ON, which is correct. Fix: remove the `false` write so a future reorder can't flip it.
8. **LOW: `localTrust` is clamped, not warned-and-kept** (`AlertLogicTree.kt:221-222`). It does warn. Trust is a 0-1 identity range, so I accept the clamp; I'm noting it only for the record.

## Verified landed and live
- **Per-mode travel speeds:** `Tunables.floorMph(mode)` (Tunables:45) → `straightLineEta(…, mode)` (StormSpeed:161), used by `MyPlans.kt:60`/`:80`.
- **Storm radius in the UI:** `StormWatch.evaluate` is shown in Plans (`MyPlansScreen.kt:82-83`) and in the live alert path (`MainActivity.kt:400-416`).
- **PushGate to notifier:** tree → `AppAlerts.hub` → notifier → PushGate → the only `.notify(` (`AppAlerts.kt:43`), with a grep test. 0.6.25 adds a flush re-check.
- **High-threat override ON:** `crowdOverrideWhileOfficialsUp = true`, loaded with default true (`AlertLogicTree.kt:42`, `:78`). It applies in both modes (`:271`). Zero-trust needs severity, margin and heading (`:258`).
- **Grid-down never stricter:**
  - Official/verified push the same way in both modes (`:269`).
  - The override applies in both (`:271`).
  - Grid-down only adds branches (`:274-275`).
  - Holds by inspection, but see #1 for scope.
- **Dial-back and Q4:**
  - `alertSensitivity` is a setting.
  - `allowDialBackSilenceCritical = false` by default, in load and reset (`:72`, `:79`, `:94`).
  - Critical alerts are silenced only when it's ON (`:262`, `:268`).
- **Q1 to Q3:**
  - `a5MapsToFema = true`.
  - `highThreatBy = KINDS` with the kinds list.
  - The sev-2 map-only rule (`pushMinSev = 3`).
- **A4:** a reporter can't raise cone severity (`:238`).
- **B4:** low-danger kinds give NO_ALERT (`:265`).
- **Trust validation:** `trustWeight` is validated on set (`:35-36`), the index 0 weight is 0 per 9:07, and `officialTrust` is a setting.
- **Hardcoded values to settings:** watchLevelSev, officialTrust, noTrackMaxSev, the zeroTrust* values and the earlier #9 list are vars that warn.
- **#15 unit test:** "Map tab" is covered in `V0623Test.kt`.

## Cyber spec 742af15
- Merged cleanly: it's an ancestor of c35ed3a, and `docs/SPEC-cyber-attack-v1-perseus.md` is unchanged.
- No cyber code exists yet, so nothing conflicts with existing code.
- Alignment notes for Ada's build:
  - My spec's `alerts.userMinSeverity` is already covered by `alertSensitivity` plus `sensitivityRaise`, so use the existing names.
  - `gridDownScope` (#1 above) is the hook the spec's "officials suspect → grid-down for that area" needs, so it has to be built per area first.
- Scope check: no offensive content in code or docs. Defensive only, as required.
