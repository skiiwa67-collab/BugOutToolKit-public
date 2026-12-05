# SPEC: BugOutToolKit alert-threshold logic (tinkabot lane, 0.6.15)
tinkabot, 2026-10-14 7:40 AM CT; **rev 2, 7:35 AM CT** (see Changelog at the end). Covers Chris's answers 4-7 (relayed by Eve 2026-10-14) plus his later answers (75 mi floor / 150 mi warning, cyber 2 = watch / 3 = warning, one five-level authority system), and the interface for the storm-speed work (answers 1-3, co-owned with Helios).
Sources read: OPEN-QUESTIONS-FOR-CHRIS.md (Q7, Q9-11, Q18-19, Q29, Q65), PROPOSAL v0.3 §4.2, §6.2-6.3, §7.1, §12, §12.2, §12.4, cyber draft; RECONCILE v0.3; code at commit f11fb26 (branch one-to-many). **No code was changed.** Ada decides and codes; these are suggestions.

Ground rules carried through every section:
- Every number is a `Param` (named, default, soft range). Values outside the soft range are **accepted and warned**, never clipped. No hard caps, no silent skips.
- US units in all user-facing values (mi, ft, mph, min/h). Internal math may use km, but each Param's stored unit is shown.
- Fusion is always `C = 1 − Π(1 − wᵢ)` over **independent** reports only (§1.2). Dependent reports are merged, never multiplied in.
- **Push rule (Chris 7:32 + 7:33 CT):** when official sources are UP, crowd reports never trigger a push alert on their own; they inform the map/in-app feed (labeled "ground reports") and raise confidence in an alert that has an official or other non-crowd trigger. **Exception: GRID_DOWN** (official sources down: EMP, grid failure, officials unable to alert). Then ground reports alone CAN push and become the priority input (§1.0).
- Official alerts are never lowered, cancelled or hidden by crowd or counter-reports (Q11 invariant).
- Effect-based steps (shelter, power down, plume) fire from EFFECT state at once. They never wait on cause (H2).

---
## 0. Shared types (new file `AlertThresholds.kt`, package `com.skiiwa.bugout`)
```kotlin
/** Adjustable starting value. Never clamps; out-of-soft-range values return a warning. */
data class Param<T : Comparable<T>>(val key: String, val default: T, val softMin: T, val softMax: T, val unit: String) {
    fun check(v: T): ParamWarning? = if (v < softMin || v > softMax) ParamWarning(key, v.toString(), "$softMin..$softMax $unit") else null
}
data class ParamWarning(val key: String, val value: String, val usualRange: String)  // shown in Settings + data-age strip

enum class Mode { NORMAL, GRID_DOWN }
enum class AlertLevel { NONE, POSSIBLE, WATCH, WARNING, TOP }    // TOP = top alert (sound/vibrate per Q4 setting)

data class GroundReport(
    val id: String, val hazard: String, val deviceKey: String /*Ed25519 pub*/, val personId: String?,  // person→accounts link
    val at: LatLon, val timeMs: Long, val bearingDeg: Double?, val photo: PhotoEvidence?,
    val provenance: Provenance, val tier: AuthLevel, val drill: Boolean)
data class Provenance(val originSigner: String, val originReportId: String, val repostOf: String?, val hopSigners: List<String>)
data class PhotoEvidence(val takenMs: Long, val bearingDeg: Double?, val at: LatLon?, val onDeviceCapture: Boolean)
data class TrackRecord(val confirmed: Int, val refuted: Int)       // graded only when officials return (LSR/surveys)

data class Fused(val c: Double, val groups: List<List<GroundReport>>, val reasons: List<String>)  // groups = independent sources
```

---
## 1. Answer 4 (as revised 7:32/7:33 CT): crowd push only in GRID_DOWN
### 1.0 Mode from official-feed health (new)
Mode is computed, not toggled by crowd data. Each official feed (NWS/IPAWS CAP, WEA relay, SWPC, state/county EM, agency L4-L5 signed feed, hospital diversion feeds §5.4) has a health record `FeedHealth(feedId, lastGoodMs, expectedIntervalMin, reachable)`.
- A feed is **stale** when `now − lastGoodMs > feedStaleFactor × expectedIntervalMin` (per-feed Param; default factor 3) or it is unreachable after `feedRetryCount` tries.
- **Enter GRID_DOWN** when every *alerting-capable* official feed covering the user's area is stale for `gridDownEnterMin` (default 10 min), OR power/cell outage is confirmed (H3 radar/outage state) AND alerting feeds are stale, OR a signed official notice says officials can't alert. Crowd reports alone can **not** put the app into GRID_DOWN (else spoofers could unlock crowd push).
- **Exit GRID_DOWN** only with hysteresis: at least one alerting-capable feed fresh for `gridDownExitFreshMin` (default 15 min) AND `gridDownExitScans` (3) consecutive good polls. A single good poll doesn't exit. Crowd-pushed alerts already sent stay up (they are never silently withdrawn); on exit they're relabeled "ground reports, now cross-check with official" and further escalation needs a non-crowd trigger.
- Partial outage (some feeds fresh): NORMAL rules, with a "some official sources offline: {list}" strip.
```kotlin
data class FeedHealth(val feedId: String, val lastGoodMs: Long, val expectedIntervalMin: Double, val alerting: Boolean, val reachable: Boolean)
fun stale(f: FeedHealth, p: ThresholdParams, nowMs: Long): Boolean
fun nextMode(cur: Mode, feeds: List<FeedHealth>, outage: Boolean, officialCantAlert: Boolean, p: ThresholdParams, nowMs: Long): Mode
```
### 1.1 Rule
**NORMAL (officials up):** crowd-only C maps to in-app/map display only: POSSIBLE / "Ground reports: likely" / "Ground reports: strong" (same thresholds below), never a push. A push needs a non-crowd trigger (official alert, sensor/radar feed, L4+ signed report); crowd C may then raise that alert's displayed confidence or level, never create it. `normalTopC` 0.85 now means "strong ground reports" display, not push.
**GRID_DOWN:** restored answer 4:
`TOP` in GRID_DOWN when `C ≥ gridDownTopC − boundaryTolerance` **and** `independentCount ≥ gridDownMinIndependent`.
With default lone weight 0.5, two independent default reports give exactly `1 − 0.5·0.5 = 0.75`; ε makes the float compare reliable (`0.7499999 ≥ 0.749`).
- `independentCount` is a **default**, not a gate in the sense of Perseus's F2: answer 5's upgrade path (track record or photo) lets one report reach TOP. When `singleReportCanTop` is true (it is, via §2), a single upgraded report with `w ≥ gridDownTopC − ε` counts as meeting the count. See §2.
- Thresholds are per hazard (`Param` per HazardType in the rule pack, §7.1 #5). The defaults below are the pack's fallback row.
- The push in GRID_DOWN is labeled "Ground reports (official sources down)".

### 1.2 Independence (definition)
Two reports `a`, `b` are **independent** when ALL of these hold:
1. **Different source:** `a.deviceKey ≠ b.deviceKey` AND (`a.personId`, `b.personId` both null or different). A person with several accounts or devices is one source (person→accounts, §4.2).
2. **Not the same Sybil cluster:** not both inside one burst (≥ `burstNewKeys` keys first seen within `burstWindowMin`, collapsed to one source labeled "unusual burst", §6.3).
3. **No shared origin:** `a.provenance.originReportId ≠ b.provenance.originReportId`, neither is `repostOf` the other (transitively), and neither's `originSigner` appears in the other's chain. A mesh relay or repost carries the original signer, so it **adds no weight**; it only spreads the original (relay ≠ witness).
4. **Separated in space or time:** `distMi(a,b) ≥ indepMinMi` (default 0.3 mi, the existing Sybil distance) OR `|Δt| ≥ indepMinGapSec` (default 120 s). Controlled by `indepRequireBoth` (default **false** = OR).
   *Reasoning:* two real neighbors watching one tornado will be close together AND report seconds apart. Requiring both would block exactly the true case Chris cares about. A cheater with two phones in one spot is caught by rules 1-3 (person link, burst, attestation/proof-of-presence), not by distance. Whether Chris meant AND is in Needs Chris (N1).
5. **Proof of presence:** each report's location matches its own device's recent track (§6.3). A failing report is kept, listed, flagged "location doesn't match", and gets weight × `spoofPenalty`. It is never dropped silently.

Dependent reports are grouped with union-find. Each group contributes **one** weight: the max wᵢ in the group, not the sum (the §4.3 independence-group rule).

```kotlin
fun independent(a: GroundReport, b: GroundReport, p: ThresholdParams): Boolean
fun groupIndependent(rs: List<GroundReport>, p: ThresholdParams): List<List<GroundReport>>   // union-find over !independent
fun fuse(rs: List<GroundReport>, tr: (String) -> TrackRecord?, p: ThresholdParams, nowMs: Long): Fused {
    // C = 1 − Π over groups (1 − max_{i∈g} wEff(i) · decay(age_i))
}
fun decay(ageMin: Double, halfLifeMin: Double) = Math.pow(0.5, ageMin / halfLifeMin)
```
Counter-reports ("I don't see it") lower only a crowd-only C: `C' = C · Π(1 − counterW·decay)`. Never applied to official items.

### 1.3 States and hysteresis
`NONE → POSSIBLE` (C ≥ `possibleC`) `→ WATCH` (C ≥ `areaAlertC`) `→ TOP` (rule 1.1).
Exit: drop one level only when C < (enter level − `exitHysteresisC`) continuously for `exitHoldMin`. A new independent report resets the hold. Leaving GRID_DOWN itself needs `gridDownExitScans` consecutive fresh radar scans (H3), not a timer.

### 1.4 Params (answer 4)
| key | default | soft range | note |
|---|---|---|---|
| gridDownTopC | 0.75 | 0.6–0.95 | Chris Q7 |
| normalTopC | 0.85 | 0.7–0.98 | Q8 |
| boundaryTolerance (ε) | 0.001 | 0–0.01 | warns if large |
| gridDownMinIndependent | 2 | 1–5 | 1 = user lowered (answer 5) |
| areaAlertC | 0.5 | 0.3–0.8 | WATCH |
| possibleC | 0.2 | 0.05–0.5 | POSSIBLE |
| loneWeight | 0.5 | 0.2–0.8 | |
| trainedWeight | 0.6 | 0.4–0.9 | |
| indepMinMi | 0.3 mi | 0.05–2 mi | |
| indepMinGapSec | 120 s | 0–900 s | |
| indepRequireBoth | false | — | N1 |
| burstNewKeys / burstWindowMin | 5 / 3 min | 3–20 / 1–15 | |
| spoofPenalty | 0.3 | 0–1 | |
| reportHalfLifeMin | 20 min | 5–120 | per hazard in pack |
| counterW | 0.3 | 0–0.6 | crowd-only |
| exitHysteresisC | 0.10 | 0.02–0.3 | |
| exitHoldMin | 10 min | 2–60 | |
| gridDownExitScans | 3 | 1–10 | Q12, also good feed polls |
| feedStaleFactor | 3× interval | 1.5–10 | per feed |
| feedRetryCount | 3 | 1–10 | |
| gridDownEnterMin | 10 min | 2–60 | |
| gridDownExitFreshMin | 15 min | 5–120 | exit hysteresis |

### 1.5 Drills
- **D41** GRID_DOWN: 2 default reports, different keys, 1.2 mi apart, 40 s apart → C = 0.75 → TOP push (ε test).
- **D41a (exception, officials up)** NORMAL, all feeds fresh: same 2 reports → C 0.75 → map/feed "Ground reports: likely", **no push**. Then an NWS warning arrives → push from NWS, confidence strip shows +2 ground reports.
- **D41b (exception, officials down)** All alerting feeds stale 10 min + outage → GRID_DOWN → same 2 reports push TOP "Ground reports (official sources down)".
- **D41c** 50 spoofed reports while feeds are fresh → no push, no mode change.
- **D41d** GRID_DOWN, one feed returns for 1 poll → stays GRID_DOWN; fresh 15 min + 3 polls → NORMAL, earlier crowd alert stays shown, relabeled.
- **D42** same 2 but same personId (2 phones) → 1 group, C = 0.5 → WATCH, reason "same person".
- **D43** report + its mesh relay (same originReportId, different hop signer) → C = 0.5, reason "relay of same report".
- **D44** repost chain A→B→C (repostOf transitive) → 1 group.
- **D45** GRID_DOWN: 2 different people 1.0 mi apart, 10 s apart (meets the 0.3 mi distance minimum, not the 120 s time minimum), `indepRequireBoth=false` (OR) → independent → TOP push; with `true` (AND) → 1 group → WATCH, and the Settings line explains why. (Corrected: the earlier 0.1 mi / 10 s example was below both minimums.)
- **D46** 6 new keys in 2 min at one spot → 1 group, label "unusual burst".
- **D47** C = 0.80 TOP, then decays to 0.68 → stays TOP (0.68 ≥ 0.75 − 0.10 − ε); at 0.64 for 10 min → WATCH; a new report at minute 9 resets the hold.
- **D48** NWS warning active + 4 counter-reports → warning unchanged, counters shown only on crowd items.
- **D49** set gridDownTopC = 0.99 → accepted, warning "outside usual 0.6–0.95".

---
## 2. Answer 5: single eyewitness = "possible, 1 ground report" by default
### 2.1 Rule
Upgrades below reach a TOP **push only in GRID_DOWN**; in NORMAL they raise the in-app label/weight only.

One independent group with default weight → C = 0.5 → shown **"Possible – 1 ground report"** (WATCH styling, labeled end-user report). It is upgraded when any of these holds:
- **(a) Track record.** `wTrack` replaces loneWeight when the reporter has `graded ≥ trackMinGraded` AND Beta mean `(confirmed+1)/(graded+2) ≥ trackMinRate`; then `wTrack = trackWeight`.
  *Reasoning:* Beta(1,1) smoothing stops 1-for-1 newcomers from scoring 100%. With defaults (5 graded, 0.8), a reporter needs at least 5 confirmed and 0 refuted, or 8 of 9; one lucky hit isn't enough. Grading only happens when officials return (LSR/surveys, 48 h window per Q15), so the record can't be farmed in real time. `trackWeight` defaults to 0.75 so a proven reporter alone reaches exactly the grid-down top threshold. That is what "strong track record" upgrades to. Refuted reports cost the same as confirmed ones help, so people who cry wolf drop back to lone weight.
- **(b) Matching photo.** On-device capture, `|photo.takenMs − report.timeMs| ≤ photoMaxGapMin`, bearing within `photoBearingTolDeg` of the report's bearing, location matching the device track. Combined as a second piece of evidence from the same source: `w' = 1 − (1 − w)(1 − photoWeight)`. Default 0.5 → a lone report with a match = 0.75 = TOP threshold. A gallery upload or a mismatched photo gets no boost and is labeled "photo not matched".
- **(c) User setting.** `gridDownMinIndependent = 1` (user lowers it) → a single report at C ≥ 0.75 − ε, or with a lowered `gridDownTopC`, can fire TOP. A warning shows on the Settings line.
- Official tier: a single report from authority level ≥ `soloTopMinLevel` (default L4, full-tier, Q9) fires TOP for **existence only** (non-crowd trigger, so allowed in both modes), never cause (§7.1 #2).
```kotlin
fun effectiveWeight(r: GroundReport, tr: TrackRecord?, p: ThresholdParams): Pair<Double, List<String>>  // weight + reasons shown
fun singleReportLabel(f: Fused): String   // "Possible – 1 ground report" | "... · strong track record" | "... · photo matched"
```
### 2.2 Params
| key | default | range |
|---|---|---|
| trackMinGraded | 5 | 2–30 |
| trackMinRate | 0.8 | 0.6–0.99 |
| trackWeight | 0.75 | 0.6–0.9 |
| photoWeight | 0.5 | 0.2–0.8 |
| photoMaxGapMin | 3 min | 1–15 |
| photoBearingTolDeg | 30° | 10–60 |
| soloTopMinLevel | L4 | L3–L5 |
### 2.3 Drills
- **D50** 1 default report → C 0.5, label "Possible – 1 ground report", no TOP.
- **D51** (THRESH-3, Chris's answer 9:01 CT) Alert strength = severity (1-5, from the person's position in the threat's cone of influence) × reporter trust. GRID_DOWN: 1 trusted report (track 5/0 → w 0.75) with life-threatening severity (5) inside the cone → TOP push with no hesitation; no second report needed. Variants: same report at low/no-danger severity (1-2) → no alert; storm tracking toward the person inside the cone → fire; person at the opposite end of the track → zero; far end of the track → no alert; just inside the cone edge → TOP push; just outside → no alert.
- **D52** track 4/0 (graded 4 < 5) → stays possible.
- **D53** track 8/1 → 9/11 = 0.818 → upgrade. Track 7/2 → 8/11 = 0.727 → none.
- **D54** (THRESH-3, Chris 9:01 CT) GRID_DOWN: lone report + matching photo (2 min, 15° off → 0.75) with severity 5 inside the cone → TOP push, no second report needed. Severity 1 → no alert; opposite end of track → zero; just inside / just outside the cone edge → push / no alert. Photo 20 min old → no boost, "photo not matched".
- **D55** user sets min independent = 1 → single 0.5 report stays possible (C < 0.75). With trackWeight → TOP (GRID_DOWN only) plus a settings warning.
- **D56** L3 provisional official alone → WATCH. L4 → TOP existence, cause unchanged.

---
- **D51/D54 -up variants** (THRESH-3b, Chris 9:07 CT): every D51/D54 variant is repeated with officials UP and a high-threat event (tornado, life), since the rule now applies in both modes.

### 2.4 THRESH-3b: officials up, high-threat events (Chris's answer 9:07 CT)
- The 7:33 rule stands: while officials are up, crowd reports only support an alert.
- EXCEPT during high-threat events (tornado, fire, other threats to life or property): pushes are location-based for people in the path. Even a zero-trust or unknown reporter showing a threat heading toward a user fires on that user's phone, for life and property threats alike. Users elsewhere get nothing from that report.
- The trigger is tunable, warn never clamp, because it can fire on the wrong side of the storm or wind. Ada (9:07): three tunables, `zeroTrustMinSeverity`, `zeroTrustConeMarginMi`, `zeroTrustHeadingMaxDeg` (names are drill placeholders until Ada's code lands).
- Reporters who post nonsense lose reporting rights (decided from the track record, per Ada). New reporters count only if the settings checkbox `newReporterOptIn` is on. Users get `alertSensitivity` to cut noise.
- Drills (file 26, all KNOWN_MISMATCH "awaiting Ada logic tree" via `applyThreat`): D80 low-threat trusted → support only; D81 tornado/fire zero-trust/unknown toward u1 → push u1 only; D82 opposite side of track / upwind → no push; D83 per tunable: in / out / at threshold / out-of-range → warning and value kept; D84 property-only in path → push; D85 revoked reporter ignored; D86 new reporter opt-in off ignored, on counts; D87 `alertSensitivity` low cuts support-level noise but never a high-threat in-path push (**assumption, confirm with Ada**).

## 3. Answer 6: unknown cause shows both paths, more protective first
### 3.1 Rule
The cause is "unknown" when no hypothesis has p ≥ `causeDecisionLevel` (pack, default 0.6), or the top two are within `causeTieMargin` (0.15). The UI then shows:
1. a "Do now" block with the safe-under-all set (D5: computed from harmIfWrong plus a per-pair override),
2. **both** paths, ordered by protectiveness `= Σ_h p_h · harmIfIgnored(path, h)`, highest first, each labeled with its probability ("possible, not confirmed" for ATTACK below the attack ceiling, D6).
Attack precautions show from p ≥ `attackPrecautionLevel` 0.3 (Q23, pending Chris). Cause labels use hysteresis (H2): enter at level + `causeMargin` held `causeHoldMin`, exit below level − margin held.
```kotlin
data class PathView(val cause: Cause, val p: Double, val protectiveScore: Double, val wording: String, val steps: List<Step>)
fun ambiguous(h: List<Hypothesis>, p: ThresholdParams): Boolean
fun orderPaths(h: List<Hypothesis>, pack: RulePack): List<PathView>   // protectiveScore desc, ties → higher p first
```
Params: causeDecisionLevel 0.6 (0.4–0.9), causeTieMargin 0.15 (0.05–0.3), causeMargin 0.05, causeHoldMin 5 min, attackPrecautionLevel 0.3, attackCeiling[mode] 0.5 (D6).
### 3.2 Drills
- **D57** grid out, no SWPC alert cached, p(cyber)=0.35, p(weather)=0.4 → both shown, cyber precautions first (higher harm if ignored), "possible, not confirmed".
- **D58** SWPC G4 active → space-weather p 0.8 → single path. The EMP path is listed under "other possibilities".
- **D59** p oscillates 0.58↔0.62 every minute → label holds (hysteresis), steps unchanged.

---
## 4. Answer 7: attack alert is open-ended
### 4.1 States
`ACTIVE → PROMPTING → ACTIVE` (user says still active, or new evidence) · `ACTIVE|PROMPTING → ENDED_ALLCLEAR` (agency all-clear, L5 or a signed agency feed) · `ACTIVE|PROMPTING → DISMISSED` (user). There is **no timeout transition**: an unanswered prompt leaves the alert ACTIVE, and the prompt repeats each quiet period.
`DISMISSED` stays in history and returns to `ACTIVE` when new evidence arrives after the dismissal (new independent report, official item, or stack growth), labeled "back: new reports".
- Quiet = no new independent evidence that raises p(attack) or the effect state.
- **Default `attackQuietPromptH` = 6 h.** *Reasoning:* the prompt never ends anything, so the cost of a short value is only one tap, while a long value leaves stale precautions up for a day. The old `attackHoldHours` 24 is retired (Chris: open-ended). 6 h matches the cyber `stackWindowH` (failures more than 6 h apart are no longer stacked), so "quiet longer than the stacking window" is the natural point to ask. In grid-down, `attackQuietPromptH[GRID_DOWN]` defaults to 12 h, because quiet is expected when feeds are down (H1) and repeated prompts drain the battery.
- The prompt text: "Attack alert from {time} · no new reports for 6 h. Still active? [Still active] [End it] [Ask later]". "Ask later" = snooze `attackPromptSnoozeH` (2 h).
```kotlin
enum class AttackAlertState { ACTIVE, PROMPTING, DISMISSED, ENDED_ALLCLEAR }
data class AttackAlert(val id: String, val state: AttackAlertState, val lastEvidenceMs: Long, val nextPromptMs: Long, val history: List<String>)
fun step(a: AttackAlert, ev: AttackEvent, mode: Mode, p: ThresholdParams, nowMs: Long): AttackAlert
sealed interface AttackEvent { object Tick; object UserStillActive; object UserDismiss; object UserLater; data class AllClear(val level: AuthLevel); data class NewEvidence(val atMs: Long) }
```
Lower-level "all clear" (below `allClearMinLevel`, default L5) shows "reported all clear (not official)" and triggers the prompt early. It does not end the alert.
### 4.2 Drills
- **D60** no evidence 6 h → PROMPTING. No answer for 24 h → still shown (never silently expires), re-prompted every 6 h.
- **D61** L5 all-clear → ENDED_ALLCLEAR, logged.
- **D62** dismiss → hidden, in history. New report → ACTIVE, "back: new reports".
- **D63** L3 says all clear → stays ACTIVE + early prompt.
- **D64** grid-down: first prompt at 12 h.

---
## 5. Chris's later answers
### 5.1 Radius: no hardcoded minimum; 150 mi is a warning (Chris correction 2026-10-14)
There is **no fixed minimum** (neither 25 nor 75 mi). The watch radius is computed from: storm speed, storm heading relative to the user (toward vs away), whether the user is staying or moving and in which direction, and planned stay time. Sketch for Helios/Ada: closing speed `v_c = stormMph·cos(θ_storm→user) − userMph·cos(θ_user→storm)` component along the storm-user line; `radiusMi = max(0, v_c) × (stayH + leadH) + bufferMi`, where an approaching storm uses the full closing speed and a receding storm (v_c ≤ 0) shrinks toward the user's local area. Above `radiusWarnMi` 150 it **warns** ("watch area 210 mi: more data and battery"), never clips. `noSpeedFallbackMi` is retired as a radius; when speed is unknown the radius is "unknown speed" and the app shows the official watch area plus a labeled note (fallback behavior → Needs Chris N6). Opt-in battery radius (Q67) stays separate and labeled.
### 5.2 Cyber stacking (**PARKED** by Chris 7:31 CT until he starts the cyber project; kept as-is, do not code or raise)
`stackCount` = unrelated systems Down within `stackWindowH` (6 h). `≥ cyberWatchCount` (2) → WATCH, `≥ cyberWarnCount` (3) → WARNING. Critical-pair escalation (water+power, hospital/911) at 2: Chris said yes (Q68); further cyber review parked. Hysteresis: a level drops only when the count is below it for `cyberExitHoldMin` (30 min). "Unrelated" needs the dependency map (question b). Until it is sourced, every distinct system counts as unrelated and is labeled "dependency check unavailable" (conservative, visible). Drills **D65** 2 systems → WATCH; **D66** 3 → WARNING; **D67** power then cell 20 min later with map off → counted, label shown.
### 5.3 One five-level authority system
```kotlin
enum class AuthLevel(val label: String, val priority: Int) { L1("Individual",1), L2("Trusted",2), L3("Emergency vehicle / provisional official",3), L4("Sworn / full-tier official",4), L5("Incident command / agency",5) }
```
Replaces `AuthorityTier` (3) and `ATier` (6) with one enum. Mapping: A0,A1→L1 (N3), A2→L2, A3→L3, A4→L4, A5 and FEMA_IC→L5, FIRE_EMS→L3 (or L4 if sworn), CIVILIAN→L1. Keep `canOverride = true` (never hard-locked). `SyncDelta.priority` = level.priority. Bandwidth floor unchanged.

### 5.4 Hospital diversion input (new, Chris 7:32 CT; not cyber)
- **Sources:** official diversion/status feeds where they exist (regional EMS/hospital-capacity systems, e.g. state EMResource-style dashboards, county EM notices, hospital official posts), priority over crowd. Public/crowd reports ("ER on diversion", "4 h wait") as ground reports, independence/track-record weights as §1.2/§2.
- **Display:** hospital pin on map with status Open / Busy / Diverting (official or "ground reports"), source and age. In alerts that involve injuries (tornado, MCI, etc.), list nearest hospitals with status.
- **Hint:** when the nearest hospital is Diverting/Busy, show "Consider another hospital if your injury is not critical" with next-nearest open ones and drive time. Never advise skipping care for critical injuries; always shows "Call 911 for emergencies".
- **Push:** never from crowd reports alone in NORMAL. In GRID_DOWN, hospital status is map/feed info only (no standalone push) unless Chris decides otherwise (N7).
- **Stale:** official status older than `hospStaleMin` (default 60 min) or ground reports past `hospReportHalfLifeMin` (default 90 min) → greyed "status from {age}, may have changed"; past `hospExpireH` (6 h) the status is hidden from the pin (history kept). Never shown as current when stale.
- Params: hospStaleMin 60 (15–240), hospReportHalfLifeMin 90 (30–360), hospExpireH 6 (1–24).
- Drills: **D68** official feed says Diverting → pin red, hint shown, no push. **D69** 2 ground reports only, NORMAL → "ground reports: diverting", no push. **D70** official status 2 h old → greyed, labeled age.

---
## 6. Where it lands (file:line at f11fb26)
| Change | File:line |
|---|---|
| New Params (all §1-5 keys) + warn-not-clamp | Tunables.kt:25-26 add after. Also **replace `coerceIn` with warn** at :14, :16, :17, :19, :25, :26; reset :30, load :31-35, save :36-37 |
| Five-level enum | Authority.kt:9-11 (AuthorityTier) and :68-71 (ATier) → one `AuthLevel`; :14-16, :23-27, :31-34, :39-47 type swaps; TODO at :50 resolved; :51-53 add provenance fields to the payload |
| Report provenance for independence | Authority.kt:51-53 (`fromReport` payload: deviceKey, originReportId, repostOf, hops) |
| Attack is a cause, not a type | Incident.kt:20 (WAR_ATTACK chip stays a display type; cause moves to the classifier). Data.kt:102-104 GRID/WATER/EMP → their own effect types with cause UNKNOWN (intake item 11) |
| Alert state machine | Data.kt:111-117 `Phase`/`next` stays for the drill; the new `AlertLevel` / `AttackAlertState` live in new AlertThresholds.kt |
| Radius computed / 150 warn | Incident.kt:102-110 order fix (reported radius before cached, per 0.6.14 review) is separate; storm radius in new file via §7 interface |
| Fusion, independence, labels | new `AlertThresholds.kt` (§0-4) |

---
## 7. Interfaces for storm-speed work (answers 1-3, Helios co-owns)
```kotlin
data class StormTrack(val at: LatLon, val speedMph: Double?, val headingDeg: Double?, val obsMs: Long, val src: String)
interface StormMath {
    /** Minutes until the storm reaches target along heading; null when speed/heading unknown → caller shows 'unknown speed' (N6). */
    fun leadTimeMin(s: StormTrack, target: LatLon): Double?
    /** Q1: interval = 60·fastCheckMi / mph, capped above only by normalCheckMin (warns, doesn't clip). */
    fun checkIntervalMin(s: StormTrack?, p: StormParams): Double
    /** Q2: fast mode when leadTime < warnLeadMin + normalCheckMin (and Skippy's < 2 intervals). */
    fun fastMode(lead: Double?, p: StormParams): Boolean
    /** §5.1: computed from closing speed (storm speed+heading vs user motion) × (stayH + lead) + bufferMi; NO floor; warns past radiusWarnMi. */
    fun watchRadiusMi(stayH: Double, s: StormTrack?, user: UserMotion, p: StormParams): Pair<Double?, ParamWarning?>
}
data class StormParams(val fastCheckMi: Double = 2.0, val normalCheckMin: Double = 15.0, val warnLeadMin: Double = 45.0,
    val radiusWarnMi: Double = 150.0, val bufferMi: Double = 0.0 /*N2*/)
data class UserMotion(val staying: Boolean, val speedMph: Double, val headingDeg: Double?)
```
Plug-in: the §1 fusion produces a crowd `StormTrack` (triangulated fix + constant-velocity track) with `src = "ground reports"`; in NORMAL it may refine an official track but can't by itself push. `leadTimeMin` feeds `AlertLevel` for the user and route. Exiting fast mode uses the §1.3 hold.

---
## 8. Needs Chris (not decided here)
- **N1** Independence "separated in space AND time", or space OR time? Default here is OR (§1.2 reasoning).
- **N2** Stay-put radius buffer: no value sourced, default 0 mi.
- **N3** Five-level mapping: merge A0 individual and A1 family into L1?
- **N5** Confirm the radius correction (no hardcoded minimum, 150 mi warning) and the grid-down exception in writing (relayed answers).
- **N6** Storm speed/heading unknown: with no minimum, what radius shows? (Proposal: official watch area + "speed unknown" note.)
- **N7** Hospital diversion in GRID_DOWN: may ground reports of diversion push, or stay map/feed only (current default)?
- **N8** Hospital "consider another hospital" hint: who counts as "less critical" — leave to the user's judgment (default), or offer a short self-triage question?
- Cyber items: **parked** by Chris (7:31 CT); none raised here. (Old N4 answered: Q68.)
- Still queued and relevant: Q9 (solo L4 vs L3), Q44 (signing key).

---
## Changelog
**rev 2 (2026-10-14 7:35 AM CT)** vs rev 1 (7:40 AM draft, commit cab0413):
- Crowd push rule: rev 1 let 2 independent reports at 0.75, a track-record upgrade, or a matching photo fire TOP push in any mode. Now crowd-only data never pushes when officials are up (display + confidence only); GRID_DOWN is the one exception and keeps answer 4 (Chris 7:32, refined 7:33).
- New §1.0: GRID_DOWN entry/exit from per-feed official health with staleness and exit hysteresis; crowd can't trigger the mode.
- Drills D41, D45, D51, D54, D55 made mode-aware; new D41a-d.
- **Ada's 0.6.15** has a hard crowd-only push ban with a test: it must become mode-aware (ban in NORMAL, allowed in GRID_DOWN), with tests for both sides (D41a/D41b).
- §5.1/§7: removed 75 mi floor and 25 mi fallback; radius computed from storm speed/heading, user motion and stay time; 150 mi warns only.
- New §5.4 hospital diversion input (D68-D70).
- §5.2 cyber marked parked; old N4 removed (answered); N6-N8 added.
- THRESH-3 answered by Chris (9:01 CT): severity (1-5, cone of influence) × trust; trusted + life-threatening pushes alone; low/no danger never alerts; toward-in-cone fires, opposite end = zero. D51/D54 rewritten; edge/far-end/low variants added. Code pending Ada's logic tree (drills KNOWN_MISMATCH until it lands).
- D45 example fixed to 1.0 mi / 10 s (meets the OR minimum).
- THRESH-3b answered by Chris (9:07 CT): officials up, high-threat events push location-based to users in the path, even from zero-trust reporters; trigger tunable (severity, cone margin, heading, per Ada); revoked rights, new-reporter opt-in, `alertSensitivity`. §2.4 added, D51/D54 extended to officials up.
