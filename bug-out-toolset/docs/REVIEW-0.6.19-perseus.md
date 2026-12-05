# Perseus review: BugOutToolKit 0.6.19 (vc31, 9b899d9), diff e82062b (0.6.14)..9b899d9 (2026-10-14 CT)
Read-only review in a /tmp worktree; Ada's checkout untouched. Cyber items skipped (parked). Known items B2 and ML Kit adapter not re-filed (root cause for B2 given as a note only).
Paths relative to `bug-out-toolset/android/app/src/main/java/com/skiiwa/bugout/`.

## HIGH
1. **Walk/Bike straight-line ETA uses driving speed.** `StormSpeed.kt:128-129` `straightLineEta` = dist / max(current, `assumedTravelMph`=45). `MyPlans.kt:48` ignores the Plans travel mode, so with no road engine a 5 mi walk shows ~7 min (real ~1 h+). This understates exposure time in the storm check, so it's unsafe.
   Fix: pass `mode` into `pinValue(...)` and use the mode's speed (`TravelMode.kmh` or `Walk.ADULT_KMH`) times `ROAD_FACTOR`; keep `assumedTravelMph` for Drive only.
2. **Photo READY state sends without blurring.** `PhotoShare.kt:26`: when a detector returns faces, the state becomes READY with `faceCount`, but no blur is applied to the bytes. Once the ML Kit adapter lands, `canSend` (line 27) would pass unblurred faces.
   Fix: add a `blurFaces(clean, faces)` step and set READY only on the blurred output. If the blur fails, HOLD. Add a test that READY bytes differ from the input when faces > 0.
3. **The computed storm radius isn't used anywhere in the UI.** `LaneStorm.watchRadius`/`checkInterval` (`StormSpeed.kt:86`) have no call site outside tests. Plans only shows the horizon (`MyPlansScreen.kt:75-77`, "no storm outline data yet"), so the speed/heading/movement/stay-time radius from Chris's rule isn't live.
   Fix: wire `watchRadius(speedUsed(...), closingSpeed(...), r.horizon.hours, ...)` into the incident/map layer, and show "est. watch radius ~X mi" in Plans.
4. **The push gate isn't wired to any notification path.** There's no `NotificationManager`/`notify(` anywhere, and `AlertNotifier` (`PushGate.kt:34`) is never constructed. The gate logic is right: officials up blocks crowd-only, grid-down allows 2+ independent at C>=0.75, hospital status never pushes, and the gate is re-checked at send. But nothing enforces it yet.
   Fix: when push is added, make `AlertNotifier` the only sink, feed it `FeedMode.officialsDown`, and add a lint/test that no other code calls `notify`.

## MEDIUM
5. **Grid-down is global, not per-area.** `FeedHealth.kt:24-38` keeps one `FeedMode`, but the comment and rule say per-area. One region's outage would let crowd pushes fire everywhere, or a single far-away fresh feed would block grid-down locally.
   Fix: key `FeedMode` by area (cell/county) and look up the user's area in `officialsDown`.
6. **The 0.25 mi blur toggle isn't in Settings.** `LaneFeed.blurMi` (`LaneConfig.kt:39`) is never set from the UI (no references outside LaneConfig/PhotoShare).
   Fix: add a Settings chip "Privacy blur: 0.6 mi / 0.25 mi", persisted, shown via `Us.approxMi`.
7. **Photo consent isn't persisted.** `PhotoShare.consentShown`/`shareDefaultOn` (`PhotoShare.kt:16-19`) live only in memory, so consent and a decline reset on every launch. Before consent every photo is OFF, and a decline gets re-asked.
   Fix: store both in SharedPreferences.
8. **The Departure field resets while typing.** `MyPlansScreen.kt:55` derives the field value from `departMs - now`, and `now` changes each recomposition. `NumField`'s `remember(v)` (line 40) re-keys, so the text jumps or rewrites (e.g. "10" becomes "9.9").
   Fix: store the minutes typed (or departMs) and display the countdown separately; key `remember` on `p.departMs`, not the derived minutes.
9. **Hardcoded absolutes added since 0.6.14 (no-absolutes rule).** These aren't in Tunables/Settings:
   - `MyPlans.ASSUMED_STAY_H=6` (`MyPlans.kt:26`)
   - `STAY_CHIPS` (`:27`)
   - `LaneStorm.ROLLING_H=24` (`StormSpeed.kt:114`)
   - `NORMAL_WARN_LOW/HIGH` (`:21`)
   - `LaneFeed.PHOTOS_DEFAULT_ON` (`LaneConfig.kt:34`)
   - the 15 s last-known poll (`MyPlansScreen.kt:26`)
   - `FeedParams.TABLE_STALE_MIN` is a `val` map (`FeedHealth.kt:17`)
   - `AuthLevel` levels are enum constants (`Authority.kt:14-16`)

   Older ones still hardcoded: `Walk.ADULT_KMH` and `TravelMode` speeds (`Hotspots.kt:13`), `Declutter` consts (`Declutter.kt:48`), `Location.STALE_MS`, `ROAD_FACTOR`.
   Fix: move these to Tunables vars with warnRange, and extend `NoAbsolutesTest`.
10. **Legacy authority decode loses information.** `Authority.kt:21-23`: A4 (sworn/state) maps to LOCAL and A5 (incident command) maps to LOCAL. A5 should decode at least as high as the old FEMA_IC tier, or an IC report gets demoted below FEMA. This is pending my Q1. Until Chris answers, decode A5 to FEMA (the higher level, protective) rather than LOCAL.

## LOW / UI (screenshots 01-08)
11. **Splash and menu say "Bug-Out", not "BugOutToolKit"** (`MainActivity.kt:78`, `:459`; screenshot 01). This breaks the one-name rule. Fix: use the string resource "BugOutToolKit".
12. **The "Destination" header is cut off under the floating "Close · My plans" pill** (screenshots 03/04/05). Fix: add top content padding about the pill's height, or anchor the pill outside the scroll area.
13. **"Active route: none" while the map shows a dashed route** (screenshots 05/06 vs 03). Either label that route (family/egress overlay, not the active route) or pass it as activeRoute.
14. **Number fields aren't locale-safe.** `MyPlansScreen.kt:40` formats with the default locale ("%.1f" gives "0,0" in comma locales), then `toDoubleOrNull` fails. Fix: use `Locale.US` or a NumberFormat parse. Negative typed distance/stay values are also accepted silently; add a warn.
15. **The Plans mode can be Drive while the Map chip shows Walk 3 mph** (screenshots 03 vs 06). This is by design (0.6.18 B1), but there's no cue. Show "Map mode: walking" next to the Plans chips.

## Note on known B2 (root cause, not a new item)
`MyPlansScreen.kt:69-71`: the `?: L(MyPlans.destStatus(p, null))` elvis attaches to the `r.dest?.let { ... }` block, whose last expression is `d.pinNote?.let { ... }`. When pinNote is null the block returns null, so destStatus(pin set) prints NEEDS_LOCATION *under* "Using: ... ~5 mi". That matches screenshots 03/04/08. Fix: `val d = r.dest; if (d != null) { ... } else L(MyPlans.destStatus(p, null))`.

## Verified OK
- **AuthLevel:** 5 levels match the spec. Settings lists them (`MainActivity.kt:692`, `:1097`).
- **Cause/type split:** `WAR_ATTACK` is gone as a type and decodes to EXPLOSION plus `Cause.ATTACK` (`Incident.kt:22-39`).
- **TravelMode chips:** Drive/Walk/Bike work.
- **Photo hold:** photos are held when the detector is missing or errors (`PhotoShare.kt:25`).
- **Blur:** defaults are 0.6 mi and 0.25 mi with grid snap; any other value warns rather than clamps.
- **Storm radius:** no fixed minimum, and 150 mi is a label only.
- **Units:** miles by default, km via `Us.metric`, and Plans converts typed values.
- **Secrets:** no TomTom key value or NDA.doc in the tree (NDA mentioned only as "excluded" in AI-SOURCE-EXTRACTS.md).
