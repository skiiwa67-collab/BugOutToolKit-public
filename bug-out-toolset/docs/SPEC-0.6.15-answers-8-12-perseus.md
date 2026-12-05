# SPEC 0.6.15, answers 8-12 (Perseus lane), BugOutToolKit
2026-10-14 7:25 AM CT. Code was read at origin/one-to-many f11fb26, read-only. Ada builds and decides.

Rules that apply to every key below:
- Every key is a starting value in the rule pack, adjustable in Settings.
- Going outside a suggested range shows a warning and is never blocked or clamped.
- Distances are shown in miles, with km as a setting.
- Everything gets retuned after real-world testing (Chris).

---
## Answer 8: Cyber stacking (2 = watch, 3+ = warning)
**Config**
```
cyber.watchAt = 2            # distinct services DOWN in area+window
cyber.warningAt = 3
cyber.criticalCombos = [[WATER,POWER],[HOSPITAL],[E911]]   # any combo fully down => WARNING at cyber.criticalComboMinCount
cyber.criticalComboMinCount = 2   # a lone HOSPITAL or E911 outage counts as 2 services
cyber.areaMi = 1.0 ; cyber.windowMin = 10 ; cyber.serviceDownConfidence = 0.6
cyber.serviceWeights = {WATER:1.0,HOSPITAL:1.0,E911:1.0,POWER:0.9,CELL:0.8,GAS:0.7,FUEL:0.6,PAYMENTS:0.5,TRAFFIC_LIGHTS:0.5,INTERNET:0.4}
cyber.mapPrivacyFloorReports = 3
```
**Data model**
- `enum Service`.
- `ServiceStatus { service, areaId, state: UP|DEGRADED|DOWN, confidence, reports:Int, sources, firstDownAt }`.
- `CyberStack { areaId, downServices:Set<Service>, level: NONE|WATCH|WARNING, reason }`.

**Behavior**
- Count only services whose confidence is at least `serviceDownConfidence` within `areaMi` and `windowMin`.
- Raise the level to WARNING if any configured critical combo is fully down.
- The cause line stays "Cause: not confirmed" unless an agency declares it (Ada §6.2). Stacking raises the level, not the cause.

**Edge cases**
- A weather polygon covering the area lowers the cyber cause weight but does not change the stacking level.
- One reporter cannot count as two services (independence rule).
- A cell with fewer reports than `mapPrivacyFloorReports` is hidden on the shared map but still counted on your own device.

**Tests**
- 2 non-critical services down gives WATCH.
- 3 down gives WARNING.
- Water and power down gives WARNING at 2.
- 911 down alone gives WARNING.
- Editing `criticalCombos` changes the result without a code change.
- A setting of 0 or 50 warns and is still accepted.

**Touches**
- New `Cyber.kt`.
- `Incident.kt` (new type GRID/INFRA group, §11).
- `Data.kt` Scenario GRID/WATER.
- `Tunables.kt`.

## Answer 9: Photos ON with one-time consent
**Config**
```
photos.shareDefault = ON ; photos.consentShown = false
photos.recipients = VERIFIED_AGENCIES      # FEMA/State/Local/Guard verified only
photos.locationBlurMi = 0.6 (see §12) ; photos.stripExif = true
photos.faceBlur = REQUIRED ; photos.plateBlur = REQUIRED ; photos.detectorMissing = HOLD
```
**Data model**
`SharedPhoto { id, localUri, blurredUri?, state: HELD|READY|SENT|OFF, faceCount, plateCount, detector: MLKIT|NONE, areaCell, takenAt }`

**Behavior**
- On first share, a one-time consent screen explains who gets the photo and what is removed. Declining sets the default to OFF.
- Every photo card has a one-tap "Don't share this one" switch.
- Pipeline: strip EXIF (GPS and device data), run on-device face detection (ML Kit face detection, bundled model, free, no server), blur every face box with padding, run on-device plate detection, snap the location to the `locationBlurMi` cell, and never attach a street address.
- **Fallback:** if a detector is unavailable or errors, set state HELD ("Held: can't blur faces on this phone"). Never send unblurred.

**Edge cases**
- Detector confidence below the threshold counts as a face (blur when unsure).
- Photo taken at home: the cell is never centered on home.
- Offline: queue in HELD/READY and send later.
- Turning sharing OFF later also cancels any queued photos.

**Tests**
- No consent: nothing is sent.
- Detector stubbed missing: HELD.
- A photo with a face produces a blurred output with no source pixels in the face box.
- EXIF GPS is absent in the output.
- Location is rounded to the cell.
- The per-photo off switch blocks the send.

**Touches**
- New `PhotoShare.kt`.
- `MainActivity.kt` (report UI).
- `FeatureMenu.kt` Report.
- Gradle (ML Kit dependency, which Ada should check for size and licence).

## Answer 10: One five-level authority system
**Level definitions** (all are priority, never exclusive; `canOverride` stays true and audited per Chris's 2026-10-13 rule)
| Level | Scope | Verification | Can declare | Can override |
|---|---|---|---|---|
| 5 NATIONAL_GUARD | Federal/state military, multi-state | Agency key list (signed), credential tier 1 | Attack cause, evacuation, closures, all-clear | Any lower level's route/closure (logged) |
| 4 FEMA | Federal incident command | Agency key list, tier 1 | Disaster declaration, cause, perimeter, all-clear | Levels 1-3 (logged); level 5 only with logged reason |
| 3 STATE | State EM, state police, DOT/511 | Agency key list; provisional = domain-email (weight only) | State emergency, road closures, cause within state | Levels 1-2 (logged) |
| 2 LOCAL | City/county EM, fire, EMS, police, local IC | Agency key list or verified credential; provisional allowed at reduced weight | Local evacuation, shelter, closures, perimeter | Level 1 routing suggestions (logged) |
| 1 FAMILY | Family root + members, and ordinary users | Family key (phone certification) | Family meet points, family routes | Own family's plans only |

- Higher levels rank first in the queue and bandwidth.
- Lower levels can still override with a logged reason, never blocked (existing rule).
- Only levels 2-5 with tier-1 verification count as an agency declaration that sets a cause (team rule).

**Mapping of every existing tier enum**
| Existing | Maps to |
|---|---|
| `AuthorityTier.FEMA_IC` (Authority.kt:10) | FEMA (4) |
| `AuthorityTier.FIRE_EMS` | LOCAL (2) |
| `AuthorityTier.CIVILIAN` | FAMILY (1) |
| `ATier.A5` incident command | FEMA (4) if federal IC, else LOCAL (2) (**ambiguous**, Q1) |
| `ATier.A4` sworn | LOCAL (2); STATE (3) if state agency |
| `ATier.A3` emergency vehicle | LOCAL (2) |
| `ATier.A2` trusted | FAMILY (1) + crowd credibility weight (not authority) |
| `ATier.A1` family | FAMILY (1) |
| `ATier.A0` individual | FAMILY (1) (**ambiguous**: an individual isn't family; Q2) |
| `FeatureMenus.isA3Plus` (FeatureMenu.kt:61; used Routing.kt:40, MainActivity.kt:151/329) | `level >= LOCAL && verified` |
| `Hotspots.Tier` (FOOT/BIKE/ENGINE/SEMI) | **Not authority** (travel mode). Rename to `TravelMode` to stop the confusion. |

**Data model**
- `enum class Authority(level:Int, label) { NATIONAL_GUARD(5), FEMA(4), STATE(3), LOCAL(2), FAMILY(1) }` plus `verification: TIER1|PROVISIONAL|NONE`.
- SyncPayload schema goes to 3, with `level` replacing `tier`. Old values A0-A5 and enum names are read through the mapping table (backward compatible).

**Tests**
- Every old value decodes to the expected level.
- `canOverride` is always true and produces an audit row.
- A provisional STATE report can't set a cause.
- The UI shows exactly 5 labels.

**Touches**
- Authority.kt (both enums).
- FeatureMenu.kt.
- Routing.kt:40.
- MainActivity.kt (myRole :255, audit calls, :834, :1068).
- Family.kt:110.
- AuthorityRoutes.kt.
- MeshMerge.kt (priority ordering).

## Answer 11: Cause split from disaster type
**Data model**
- `enum class Cause { NATURAL, ACCIDENT, ATTACK, CYBER, ARSON, UNREST, UNKNOWN }`.
- `Incident` gains `cause: Cause = UNKNOWN`, `causeSource`, `causeConfidence` (inventory §6.1).
- `IncidentType` describes damage/display group only. `WAR_ATTACK` is removed as a type.

**Cause/type mapping table**
| Today (Data.kt Scenario / IncidentType) | New type (display group) | Cause |
|---|---|---|
| GRID "Grid attack" → WAR_ATTACK (Data.kt:102) | GRID_OUTAGE | ATTACK (scenario); live: UNKNOWN until evidence |
| WATER "Water attack" → WAR_ATTACK (:103) | WATER_CONTAMINATION / WATER_OUTAGE | ATTACK (scenario) |
| EMP → WAR_ATTACK (:104) | SPACE_WEATHER_EMP (pair group) | ATTACK; a solar storm is the same group with NATURAL |
| NUCLEAR "worst case" → POWER_PLANT_FAILURE, 10 mi EPZ (:100) | RADIATION | ACCIDENT (plant); RadKind DIRTY_BOMB/NUCLEAR → ATTACK |
| POWER_PLANT_FAILURE (Incident.kt:19) | RADIATION if nuclear plant, else GRID_OUTAGE (**ambiguous**, Q3) | ACCIDENT |
| WAR_ATTACK generic | EXPLOSION / ACTIVE_THREAT by observed damage | ATTACK |
| RIOT | CIVIL_UNREST | UNREST (ATTACK if declared) |
| CHEMICAL_LEAK | CHEMICAL | ACCIDENT / ATTACK |
| WILDFIRE | WILDFIRE | NATURAL / ARSON |
| FLOOD, EARTHQUAKE, HURRICANE, TORNADO | same | NATURAL |
| Dam break (Chris 3:45: own type) | DAM_BREAK | ACCIDENT/NATURAL/ATTACK |

**Behavior**
- The chip shows the type icon plus a cause line ("Cause: attack (FEMA declared)" / "Cause: not confirmed").
- An unknown cause shows both paths, protective first.
- Encyclopedia lookup uses the type, and the cause selects the steps variant.

**Data.kt cause hard-typing intake item**
- Scenarios must no longer pass `IncidentType.WAR_ATTACK`. Each passes `(type, cause)` explicitly.
- A lint test fails if any `IncidentType` name encodes a cause.

**Tests**
- GRID/WATER/EMP scenarios produce the new type plus cause ATTACK.
- A live outage with no evidence gives UNKNOWN.
- The icon for a GRID_OUTAGE is the same whatever the cause.
- Old payloads carrying `war_attack` decode to type EXPLOSION, cause ATTACK.

**Touches**
- Incident.kt (IncidentType, Incident, IncidentChip).
- Data.kt:96-106.
- Encyclopedia.kt IDS.
- Icons/res drawables (Da Vinci: rename ic_incident_war_attack, add grid/water/EMP).
- IncidentChipTest.

## Answer 12: Location blur 0.6 mi, toggle 0.25 mi
**Config**
```
privacy.blurMi = 0.6 ; privacy.blurAltMi = 0.25 ; privacy.blurSparseWidenMi = 1.0   # sparse areas may widen, never narrow below chosen value
```
**Behavior**
- One value is used by the official feed, cyber cells, photos and ground reports. This resolves Ada Q34 (0.25 mi vs 1 km).
- The Settings toggle switches between 0.6 and 0.25 mi. Any other value warns.
- Cells use a fixed grid snap (not random jitter, which averages out over repeats).

**Tests**
- One shared value feeds all four consumers.
- The toggle changes all of them.
- Display shows "~0.6 mi" (km setting: "~1 km").
- Home is never at a cell center.

**Touches**
- Tunables.kt.
- Units.kt.
- Official feed, cyber and photo code paths.

---
## Other changes / cross-check with REVIEW-0.6.14-perseus.md
- **Review #2 (Tunables `coerceIn` clamps): resolved by "everything adjustable".** Replace each clamp with warn-out-of-range.
  - ~~The 75 mi floor and 150 mi warning (answer A) mean ...~~ **CORRECTED 7:31 AM CT (Chris): there is no storm radius minimum (no 25 or 75 mi floor). The radius is computed from storm speed, heading toward/away, the user staying or moving (and direction), and stay time.** `radNukeMi`'s 300 clamp still becomes a warning (no clip).
- **Review #1 (hardcoded constants): partly resolved.**
  - SpeedGate 10 s, ShareThrottle 30 s/150 m/10% and ALL_NEARBY_MI move to Tunables.
  - ShareThrottle 150 m becomes `share.minMoveFt = 500`, shown in miles/ft. It is family-share movement, not privacy blur, so it doesn't conflict with 0.6 mi.
- **Incident.kt:82 "Floor 1 km"** becomes a mile Param (`incident.minRadiusMi = 0.6`).
- **Review #3 (RouteGen non-atomic) and #4 (key loss message):** unaffected, still open.
- **Review #5 (pipe payload, MainActivity:313):** fold into the SyncPayload v3 bump (answer 10).
- **Living Icon hunt (tinkabot pstack/fleet audits):** about the Eve icon/relay logs, with no BugOutToolKit overlap.

## Ambiguous points for Chris (via Eve)
1. ATier A5 "incident command": always FEMA (4), or the level of the agency running it?
2. Where do ordinary individuals sit: inside FAMILY (1), or a separate level 0 (making six)?
3. POWER_PLANT_FAILURE: nuclear plant only (RADIATION), or any power plant (GRID_OUTAGE)?
4. Plate blur: there's no free on-device plate detector. Is text-region blur OK, or hold every photo with vehicles until reviewed?
5. Can a single critical service down (911 or hospital) be WARNING on its own, or does it need a second service?
