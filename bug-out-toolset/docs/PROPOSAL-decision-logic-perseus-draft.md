# Perseus notes for tinkabot's decision-logic framework (2026-10-13, 3:28 PM CT)
This is input for tinkabot's framework at /workspace/agent-backups/Team/bugout-decision-logic-PROPOSAL.md, not a separate proposal. tinkabot folds it in, and Ada writes the Kotlin and makes the final call.
It builds on inventory §6 (Ada's 12 pairs, her sourced/UNSOURCED status, and her default `causeUnknownMode = SHOW_BOTH_PROTECTIVE_FIRST`). It doesn't override any of that.

## 1. Rule-table schema (all data, no constants in code)
```
Rule { id, typeId, causePathId?, when: [Condition], weight, action, version }
Condition { input, op, paramRef }          # paramRef points to Params, never a literal
Input sources (weighted by credibility):  ground_report (#1), official_feed, sensor/device, co_occurrence, user_profile
Params { key, default, unit(mi default/km setting), min, max, adjustBy: user|situation|official, label "est." if inferred }
Situation context: location, terrain/elevation, indoors/outdoors, mobility, stay-duration, power mode (normal/dim/grid-down), comms state
```
- Every threshold (radius, warning minutes, confidence cutoffs, hold hours) is a Param that the situation can scale. Example: the watch radius grows with stay-duration and drops in grid-down to save power.
- Scoring: `score = Σ weight × credibility × freshness(dataAge)`. The alert tier comes from comparing that score with adjustable Param cutoffs.
- Fixed invariants that stay as they are: NWS warnings are never cancelled by the app; the grid-down crowd path can fire the top alert; data age is always shown.

## 2. Per-type path template
`detect → classify cause → pick causePath → shelter-or-escape decision → route → hold/clear → teach`
- **detect:** which inputs confirm this type, with ground reports first.
- **cause:** run §3 on paired types; for other types cause = NATURAL/ACCIDENT from the feed.
- **shelter vs escape:** choose by time-to-impact against time-to-safety, both Params. Built-in physics: wind → shelter first; smoke → get low; radiation → get inside, or lie face down if caught outside; chemical → up and away, upwind; escape crosswind, then upwind, never downwind.
- **route:** use terrain (uphill for water, away from low ground for heavy gas) and the attack modifiers when they apply.
- **hold/clear:** clear only from an official all-clear, or after `holdHours` (Param).
- **teach:** link the encyclopedia entry; UNSOURCED steps are never shown as steps.

## 3. Paired-cause disambiguation
- Each pair shares one display group, and each cause keeps its own path, shelter, escape and radius (§6 rule).
- Evidence ladder (Ada §6.2): official declaration > feed type > co-occurrence (raises ATTACK, never sets it alone) > corroborated ground reports.
- Each piece of evidence moves `causeConfidence` by a Param weight. The path switches only past a Param cutoff, with hysteresis so the alert doesn't flip back and forth.
- **While the cause is uncertain:** show both paths, protective one first (Ada's default). Proposed addition: compute a "safe-for-both" action set, meaning the steps both paths share or that the protective path requires and the other path doesn't forbid. Show that set as "Do now", then label the cause-specific differences.
- If the two paths conflict (for example go outside vs stay in), follow the protective path until the confidence cutoff is crossed.

| # | Display group | Causes | Tips toward attack | Safe-for-both while unsure | Status (Ada) |
|---|---|---|---|---|---|
| 1 | Space weather vs EMP | NATURAL · ATTACK | No SWPC G-alert, NTAS/air-raid alert, sudden total electronics loss incl. vehicles, nuclear flash reports | Stay put, unplug, use offline maps/mesh, conserve water | EMP UNSOURCED |
| 2 | Radiation: plant vs RDD vs detonation | ACCIDENT · ATTACK×2 | No operator/NRC notice, blast/flash reports, declaration | Get inside, stay in (official duration) | Sourced (Ready.gov) |
| 3 | Dam failure | ACCIDENT/NATURAL · ATTACK | No rain/structural warning, co-occurring incidents | Uphill, out of the valley | Sourced |
| 4 | Chemical leak | ACCIDENT · ATTACK | No transport/plant source, crowd venue, multiple casualty reports | Up and away: crosswind, then upwind; never low ground | Attack steps UNSOURCED |
| 5 | Grid outage | NATURAL · CYBER · ATTACK | No weather polygon, multi-utility failures in window | Power-outage steps, conserve battery | Sourced |
| 6 | Explosion | ACCIDENT · ATTACK | Crowded/symbolic site, gunfire reports, second blast | Leave area, avoid crowds, watch for second device | Secondary-device UNSOURCED |
| 7 | Water contamination | NATURAL/ACCIDENT · ATTACK | No main break/flood, health-order wording | Don't drink tap; use stored water | UNSOURCED (both) |
| 8 | Structural collapse | ACCIDENT · ATTACK | Blast reports, co-occurrence | Leave area, avoid adjacent structures | UNSOURCED (both) |
| 9 | Pandemic vs bioterror | NATURAL · ATTACK/ACCIDENT | Point-source cluster, official release notice | Mask/distance, follow health orders | Sourced |
| 10 | Wildfire vs arson | NATURAL · ARSON/ATTACK | Multiple ignition points | Same wildfire escape | Sourced |
| 11 | Riot vs coordinated attack | UNREST · ATTACK | Weapons/explosion reports, multiple sites | Leave, avoid crowds, cover | Sourced |
| 12 | Aircraft crash | ACCIDENT · ATTACK | Declaration, co-occurrence | Leave area, avoid debris/smoke | UNSOURCED (both) |
(The "tips toward" and "safe-for-both" columns are Perseus's app-logic suggestions, not official steps.)

## 4. Open questions
1. Hysteresis and confidence cutoffs: what defaults should they use, and should the user see them?
2. Should the safe-for-both set be computed automatically from the path steps or curated per pair?
3. How should an attack declared in one region affect cause priors in nearby regions?
4. Who sources the UNSOURCED rows (EMP, chemical attack, water, collapse, aircraft), and when?
5. Should the arson path get attack modifiers when arson isn't declared terrorism? Ada currently says no.
