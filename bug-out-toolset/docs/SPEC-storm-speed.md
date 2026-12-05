# SPEC: storm-speed math (check rate, time to impact, watch radius)
Helios, rev 3 2026-10-14 ~9:15 AM CT (rev 2 a51be55, rev 1 7d11c18). Rev 3 = tinkabot rev-2 review fixes G1–G6 (marked [G#]). Rev 2 = Chris's no-fixed-minimum radius answer + tinkabot review 2026-10-14 (credited inline as [T#]). Lane: Chris answers A1–A3 (OPEN-QUESTIONS-FOR-CHRIS.md). Co-worker: tinkabot. Ada decides and codes.
Reference code + tests: `bug-out-toolset/tools/storm_speed/` (`python3 -m unittest test_storm_speed`).
**No absolutes:** every number below is a tunable starting value in config (Settings / rule pack), never a code constant. Real-world testing tunes them.

## 1. Definitions and units
Display: miles / mph / minutes by default; km / km/h when the unit setting is metric (convert at the display edge only, store in one internal unit).
- `S_cur` storm speed now (mph, from the feed's motion vector). `S_max` max speed over the last `recentMaxWindowMin`. `S_avg` average over the same window (shown, not used for safety).
- `θ_s` storm heading (direction it moves TOWARD, deg). NWS gives storm motion as "toward"; wind is "from". Convert once, in one function (same rule as the wind-arrow fix).
- `d` distance from the user (or route point / stay location) to the nearest storm edge/polygon, mi. `d ≤ 0` = inside.
- `β` bearing from storm (nearest edge point) to user, deg. `v_u`, `θ_u` user speed and heading (fresh GPS only, per SpeedGate).
- `V_c` closing speed (mph, >0 = getting closer). `TTI` time to impact (min). `I` check interval (min). `R` watch radius (mi). `H` stay duration (hours).

## 2. Which speed (speed_used)
`S = max(S_cur, recentMax over recentMaxWindowMin)`; `S_avg` shown beside it. Why: storms surge; a lull reading would lengthen checks and shrink the radius exactly when unsafe. Implemented in code (`speed_used`) so callers can't pass a lull speed [T4].
- Reading > `implausibleMph` (150): flagged "suspect", kept, never used to shrink anything [T7].
- Stale (age > `staleAfterMin`): `S × (1 + staleWidenPerHour × hours past staleAfter)` — grows smoothly, no 1.0×→1.5× jump [T5].
- Missing: `missingSpeedMph` (60), flagged **assumed**; UI must say "speed unknown, assuming 60 mph" [T5].

## 3. Time to impact (closest approach of the storm outline) [T2]
With an outline (warning polygon / cell outline), move it along the storm velocity relative to the user (`v_rel = v_user − v_storm`) and find the first time it contains the user: ray from the user along `v_rel` vs every polygon edge. Result: `TTI` (min), approach speed `|v_rel|`, or a miss distance. This catches a squall line sliding sideways that the nearest-point radial math calls "never". Works for concave outlines (C/U shapes): the first edge hit is the first containment [G2].
- **Near-zero guard [G1]:** if `|v_rel| < approachEpsMph` (0.5) the outline path also returns TTI none, same as radial.
- **Miss → approach 0 [G3]:** on a miss (TTI none) the approach speed returned is 0, never `|v_rel|`, so a miss can't get head-on reach.
- **Invalid outline → radial [G5]:** outline must have ≥3 finite vertices, nonzero area, no self-crossing edges. Otherwise use the radial path (`storm_impact()` does this automatically; `outline_impact()` raises).
Fallback without an outline (radial): `V_c = s·u − p·u` (storm velocity toward user + user velocity toward storm), `TTI = 60·d / V_c` when `V_c ≥ approachEpsMph`.
- Inside: TTI 0. Moving away / miss: TTI none (still counts for the radius floor, §5). Stationary storm: only the user's own motion closes (handled by v_rel).
- Several storms and route: compute per storm, take the **worst** (smallest TTI/interval, largest radius) [T7]. Route timing: for each route point, storm arrival time vs the user's ETA there; conflict if `storm ≤ userETA + routeMarginMin` (15) [T7].

## 4. Check interval
```
raw = checkK · TTI                         (TTI none → checkMaxMin)
fast = TTI ≤ fastModeEtaMin  OR (was fast AND TTI ≤ fastModeEtaMin + fastExitExtraMin)   [T3 hysteresis]
if fast: raw = min(raw, 60 · fastCheckMi / approach)
I = raw bounded to [checkMinMin, checkMaxMin]  — a bound that binds raises a WARNING, never silent [T6]
     at_min_interval: "storm closing faster than the 1-min setting allows"
     at_max_interval: only reported in fast mode
stale or missing data: I never lengthens past the last interval (held_while_stale) [T5]
```
Chris (1): rate comes from actual speed. Chris (2): fast at ≤ 45 min.
Defaults: checkK 0.10, fastCheckMi 2, checkMinMin 1, checkMaxMin 15, fastModeEtaMin 45, fastExitExtraMin 15.

## 5. Watch radius — no fixed minimum (Chris 2026-10-14)
Horizon `H` = stay duration (h), or trip time when moving.
```
R_reach = max(0, approach) · H + halfWidth          approach = outline |v_rel| on a hit, else radial V_c
R_floor = S·(dataAge + I) + v_user·I·[toward] + sin(headingErrDeg)·S·H     (times in hours)
R       = max(R_reach, R_floor)
```
- **[G4]** `[toward]` = 0 when the user's velocity component toward the storm is ≤ 0 (moving away), else 1. Direction unknown → keep the term (conservative). Tunable; confirm with Chris if field testing disagrees.
- No mile constant anywhere: the smallest radius comes from storm speed, toward/away, user staying/moving, and H. `watchMinMi` removed (25 vs 75 question closed).
- Storm moving away: reach 0, but the floor still counts (it could turn: heading spread ±30°). Stationary storm: S = 0, so only the user's own approach counts.
- `R > dangerLabelMi` (150): "danger zone" label only, never a cap.
- Staleness widens through `dataAge` and the widened S; while stale/missing R never shrinks. When fresh data returns, R eases down at most `easeDownPerMin` (5 %/min) of the previous value instead of snapping [T5].
- Recalculate when moved ≥ recalcMovedMi (5) or heading change ≥ recalcHeadingDeg (30), and on every storm update.

## 6. Edge cases
Inside polygon (TTI 0, I = min, warn). Stall then surge (recentMax holds). Heading wobble near ±90° (hysteresis). Driving into a stationary storm (v_rel). GPS speed stale → v_user 0. NaN/negative speed → missing. Bad polygon (self-intersecting/empty/degenerate/NaN) → radial fallback [G5]. Several storms → worst. **No storms → safe 'no storm' result** (TTI none, I = checkMaxMin, R 0, not fast, `no_storm` flag), never an error [G6].

## 6b. Cone and severity (rev 3, for Ada's alert tree) — `cone()`, `alert_decision()`
Inputs: storm centre + track (velocity), half-width (wind diameter / 2), user position/velocity, optional outline TTI.
```
along   = (user − centre) · trackUnit          (> 0 = user is ahead of the storm)
cross   = |(user − centre) × trackUnit|        (distance off the track)
closing = stormSpeed − userVelocity · trackUnit
inCone  = along > 0 AND closing > 0 AND cross ≤ halfWidth + sin(coneSpreadDeg 30°) · along
core    = cross ≤ halfWidth
TTI     = outline TTI if known, else 60 · max(0, along − halfWidth) / closing
```
- Not in cone (behind, outrunning it, off to the side, or storm speed < approachEpsMph) → **severity 0**. The watch radius (§5) still applies.
- Bands (`sevBandsMin`): TTI ≤ 15 min → 5, ≤ 30 → 4, ≤ 60 → 3, ≤ 120 → 2, else 1. Outside the core: minus `sevOutsideCoreDrop` (1), never below 1. So 5 = core within 15 min; 1 = cone edge / > 2 h.
- `score = severity × reporterTrust` (trust 0..1; officials 1).
- Decision (D51): **severity 1 = nothing.** **Severity 2 = shown on the map as POSSIBLE only: no notification, no push.** **Severity ≥ `pushMinSev` (3) = notification + push**, by source: official → push. **HARD:** crowd while officials are up → "support" only, never pushes alone. Grid-down / officials unable to alert: trusted (≥ `trustedMin` 0.8) + life-threatening (≥ `lifeThreatSev` 4) → push now, even one report; else push when score ≥ `crowdScorePushMin` (3); else support. Minimums are tunable and **warn, never clamp** (`pushMinSev` below 3, or not above `possibleSev`, raises a warning).
- **High-threat exception (Chris 9:07 CT):** while officials are up, crowd reports only support, EXCEPT high-threat events (tornado, fire, threat to life or property) heading toward a person in the path. Then any report, even trust 0, pushes by location to recipients who pass the gate: severity ≥ `highThreatMinSev` (4) AND in the cone AND closing > 0. If the report has no heading, use the official or radar track. If there's no track at all, push only within `noTrackRadiusMi` (2 mi).
- **User settings (Chris 9:16: ambiguous logic = setting):** checkbox `highThreatExceptionOn` (default on); sliders `highThreatMinSev` (4; below 4 warns), `noTrackRadiusMi` (2 mi), `pushMinSev` (3), `trustedMin` (0.8), `crowdScorePushMin` (3), `coneSpreadDeg` (30°), severity bands. All of them warn, never clamp.

## 7. Worked examples (miles)
1. **Toward, parked.** Storm 40 mph straight at user, edge 30 mi, half-width 5, stay 3 h, data 5 min old. TTI 45 → fast; I = min(4.5, 120/40 = 3) = 3 min. Reach 40·3 + 5 = 125; floor 40·(8/60) + 0 + 0.5·40·3 = 65.3 → **R 125 mi**.
2. **Moving away.** Same storm heading away, stay 3 h, I 15. Reach 0; floor 40·(20/60) + 60 = **73.3 mi** (it could still turn).
3. **Stationary storm, user driving in.** Storm 0 mph 10 mi east, user 60 mph east, trip 1 h, I 2. TTI 10 min, fast; reach 60·1 = 60; floor 60·2/60 = 2 → **R 60 mi**.
4. Short stay, 15 min, storm 30 mph toward: R 7.5 mi (old rule would have forced 25).
5. Stale: storm 40 mph away, data 45 min old → S 50; stay 2 h, I 15: floor 50·1.0 + 0.5·50·2 = **100 mi**, "stale".
6. Sideways: nearest outline point due west, storm moving north 40 mph; slanted body crosses the user's longitude 15 mi south → TTI 22.5 min (radial says never).

## 8. Test vectors (tools/storm_speed/test_storm_speed.py, 53 tests; rev 3 adds class ConeSeverity (10) and class ReviewG: G1 eps, G2 concave U notch/arm, G3 miss approach 0, G4 away floor, G5 invalid outlines → radial, G6 empty worst_of)
| area | case | expect |
|---|---|---|
| speed | recent max window | old 50 ignored → 35 |
| speed | max + avg | 45, avg 37.5 |
| speed | 180 mph | kept, implausible |
| speed | missing | 60, assumed |
| speed | stale 30/31/60 min | 40 / <41 / 60 (smooth) |
| impact | radial head-on/oblique/user toward/away | 40 / 20 / 70 / −40 |
| impact | outline head-on 30 mi @40 | 45 min |
| impact | true sideways (radial none) | 22.5 min |
| impact | line sweeping across | 20 min |
| impact | miss | none, miss 10 mi |
| impact | inside | 0 |
| impact | user 60 mph into stationary 10 mi | 10 min |
| interval | TTI 150 / 75 | 15 / 7.5 |
| interval | 30 mi @70 | 1.71 fast |
| interval | TTI 0.6 @100 | 1, at_min_interval |
| interval | hysteresis 50 (not fast / was fast) / 61 | F / T / F |
| interval | fast max bind | 15, at_max_interval |
| interval | stale, last 3 | 3, held_while_stale |
| radius | ex 1 / 2 / 3 | 125 / 73.3 / 60 |
| radius | no motion / 15 min stay | 0 / 7.5; no watchMinMi |
| radius | 4 h @50 / exactly 150 | 200 danger / no label |
| radius | stale widen / hold prev 90 | 100 / 90 |
| radius | ease 200→ after 2 / 30 min | 180 / 10 |
| radius | missing, 3 h | 180 assumed |
| multi | 3 storms | tti 30, I 3, R 70, fast |
| route | westbound route vs eastbound storm | earliest 20, conflict pt1; second route conflicts 0,1 |
| recalc | 5 mi / 30° / 4.9 & 20° | T / T / F |

## 9. Open ambiguities for Chris
1. Recent-max window 60 min, and radius uses max speed (not average)?
2. checkK 0.10 and 1-min fastest check: allow faster in fast mode (battery/API cost)? (Now warns when it binds.)
3. H when just driving with no stay: trip time to destination, or also add a default stay at the destination?
4. Implausible speed (>150 mph): flag only (current), or drop?
5. Stale widening rate: +100 %/hour past 30 min OK?
6. Fast-mode exit at 45 + 15 = 60 min OK?
7. 150-mi danger label: radius only, or also storm type/severity?
8. headingErrDeg 30 (±): right spread for the "storm could turn" floor? (It dominates the radius for storms moving away.)
9. Ease-down 5 %/min after fresh data OK?
10. Route conflict margin 15 min OK, and should a storm that has already passed a route point clear it?
