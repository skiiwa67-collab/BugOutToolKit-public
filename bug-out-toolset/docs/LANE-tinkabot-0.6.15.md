# LANE tinkabot, 0.6.15: alert thresholds (concise; full spec: SPEC-alert-thresholds-tinkabot.md)
tinkabot, 2026-10-14, rev 2 7:35 AM CT. Suggestions only; Ada decides and codes. Every number is a warn-not-clamp Param.

## Push rule (Chris 7:32 + 7:33 CT) — CHANGED
- **Officials up (NORMAL):** crowd reports never push on their own. They show on the map/in-app feed as "ground reports" and raise confidence in an alert that has an official or other non-crowd trigger.
- **Officials down (GRID_DOWN: EMP, grid failure, officials can't alert):** ground reports alone CAN push and are the priority input. Answer 4 restored there: TOP at `C ≥ 0.75 − ε` with 2 independent sources.
- **Mode from feed health:** per-feed staleness (3× expected interval or 3 failed tries). Enter when all alerting feeds for the area are stale 10 min (or outage + stale, or official "can't alert" notice). Exit only after a feed is fresh 15 min + 3 good polls. Crowd data can never switch the mode.
- **Ada: 0.6.15's hard crowd-only push ban + its test must become mode-aware** (ban in NORMAL, allow in GRID_DOWN). Drills D41a (officials up → no push) and D41b (officials down → push), plus D41c spoof flood, D41d exit hysteresis.

## Thresholds
- WATCH 0.5, POSSIBLE 0.2, "strong ground reports" 0.85 (display in NORMAL). Exit: drop a level only after C stays below (level − 0.10) for 10 min.
- Radius: **no hardcoded minimum** (no 25, no 75). Computed from storm speed, heading toward/away from user, user staying/moving and direction, and stay time. 150 mi warns, never clips.
- Cyber: **PARKED** until Chris starts that project.
- One authority enum, L1-L5. Solo TOP for existence from L4+ (non-crowd, any mode).

## Independence (unchanged; now a weight, push only in GRID_DOWN)
Different person/device · not one burst (5 keys/3 min) · no shared origin (relay ≠ witness) · ≥ 0.3 mi OR ≥ 120 s (N1). A dependent group counts once at max weight.

## Track record / photo (answer 5)
Default "Possible – 1 ground report". ≥ 5 graded and (confirmed+1)/(graded+2) ≥ 0.8 → w 0.75; matching on-device photo → w 0.75. These reach a push **only in GRID_DOWN**; in NORMAL they only upgrade the label.

## Unknown cause (6) and attack end (7): unchanged
Both paths, more protective first. Attack alert open-ended; "Still active?" after 6 h (12 h grid-down); never silently disappears.

## Hospital diversion (new, 7:32 CT)
Official diversion/status feeds first, ground reports second. Map pins Open/Busy/Diverting with source + age; "Consider another hospital if not critical" hint + "Call 911". Never a push on crowd alone; stale at 60 min (official) / 90 min half-life (reports), hidden after 6 h. Drills D68-D70.

## Lands in
Tunables.kt:14-37 · Authority.kt · Data.kt:102-104 · new AlertThresholds.kt (mode/feed health, fusion) · Ada's crowd-push ban test. Drills D41-D70.

## Needs Chris
N1 AND/OR separation · N2 radius buffer · N3 merge A0+A1 · N5 confirm radius correction + grid-down exception in writing · N6 radius when storm speed unknown · N7 hospital diversion push in grid-down? · N8 "less critical" for the hospital hint: user judgment or a short triage question? (Cyber parked.)

## Ada implementation (0.6.15, 2026-10-14)
Code: `AlertThresholds.kt` (AlertParams, AlertThresholds, AttackAlerts), `PushGate.kt`. Tests: V0615Test (D50-D64 equivalents).
- Fill/adjust in `AlertParams`: gridDownTopC 0.75, boundaryEps 0.001, gridDownMinIndependent 2, normalTopC 0.85, watchC 0.5, possibleC 0.2,
  exitHysteresisC 0.10, exitHoldMin 10, burstNewKeys 5 / burstWindowMin 3, indepMinMi 0.3 / indepMinGapSec 120,
  **indepRequireBoth = false (N1 PENDING)**, trackMinGraded 5 / trackMinRate 0.8 / trackWeight 0.75, photoWeight 0.5 (→0.75), photoMaxGapMin 3,
  photoBearingTolDeg 30, stillActivePromptH 6 / GridDownH 12, promptSnoozeH 2.
- Functions: independent(), groups(), weight(), fuse(), level(), Hold.update() (hysteresis), orderPaths() (protectiveness supplied by rule pack), AttackAlerts.step().
- **HARD PUSH RULE (Chris 7:32/7:33):** levels are display; pushes only via AlertNotifier/PushGate: official/verified-official, or crowd while officials are DOWN for the area at 2 independent ≥0.75. Re-checked at send time.
- Not coded: N2 (margin 0), N3 (A0+A1 both map to FAMILY for now), Q9/Q23/Q44, counter-reports, proof-of-presence, cause hysteresis, cyber stack window/dependency map.
- Rev 97e74f7 (Ada, 7:40 AM CT): `FeedHealth.kt` §1.0 mode from official-feed health only. Stale = past staleAfterMin or 3 failed fetches; staleAfterMin
  defaults to the DESIGN-disaster-data-priority.md staleness table when the feed is listed, else 3 × publish interval (Ada's choice: the table is the
  more specific, already-reviewed value; both are settings). Enter GRID_DOWN after all alerting feeds stale 10 min; exit after 15 min fresh + 3 good polls.
  Push gate mode-aware (AlertNotifier reads FeedMode.officialsDown at send time). Drills D41a-d and D68-D70 mirrored in V0615bTest.
- Hospital (§5.4): HospitalDiversion.kt pins Open/Busy/Diverting + source + age; hint always paired with "Call 911"; never a crowd push in any mode.
  **Deviation:** "hidden after 6 h" not applied (Chris: nothing hidden); stale status stays greyed with its age.
