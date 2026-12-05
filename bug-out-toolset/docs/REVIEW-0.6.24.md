# Helios re-audit — BugOutToolKit 0.6.24 (69ada9b, includes 0.6.23 b7d441f) vs SPEC rev 3 §6b (345c8af)
Helios, 2026-10-14 ~10:00 AM CT. Read-only; Android tests not run. Suggestions only; Ada decides.

## REVIEW-0.6.22 items
| Item | Result | Evidence |
|---|---|---|
| H1 official sev-2 must not push (D51) | **PASS** | `sev < pushMinSev -> SHOW` sits before the official branch |
| H2 SHOW outcomes reach map/list | **PASS** | `AlertMapLayer.put` for every non-NO_ALERT result |
| H3 no-radius fallback | **PASS** | `radiusOf`: feed → max vertex distance → `defaultStormRadiusMi` 5 (warns 0.5–50) |
| H4 9:07 settings exposed + 2 mi | **PASS** | checkbox (default ON), sliders for min severity (warns <4) and no-track radius (2.0); persisted |
| H5 pin conflicts via the tree | **PASS** | `pointTreeInputs` → `AlertLogicTree.run`; old path @Deprecated |
| H6 alert path uses the mode road route | **PASS** | `alertPinRoute` from the engine with planMode |
| H7 route points checked | **PASS** | `routePoints` every `routeCheckEveryN` (10, Setting) |
| Cone-geometry rule (claim never raises the cone severity) | **PASS in cone; GAP with no track** (N2) | `minOf(reported, c.severity)` |

## Spec §6b / Chris rulings
| Rule | Result |
|---|---|
| D51 levels (1 nothing, 2 map only, 3+ notify/push) | **PASS** (code). KDoc on `pushMinSev` still says "quiet in-app notice", which is stale wording (N5) |
| 9:07 default ON | **PASS** |
| Hazard-type gate | **FAIL by default** (N1) |
| Min severity 4, warns | **PASS** (`highThreatMinSeverity` warns 4–5) |
| No-track radius 2 mi, setting | **PASS** |
| Warn-not-clamp | **PASS** for tree settings; `zeroTrustMinSeverity` warns only outside 1–5 (N4) |
| 9:17 dial-back silencing toggle, default OFF | **PASS**: `allowDialBackSilenceCritical=false`; officials and life-threat bypass `raise` when OFF; checkbox persisted |

## New findings
**N1 (HIGH) — The hazard-type gate isn't enforced by default.** `highThreatBy = EITHER` means severity ≥ 4 alone counts as "high-threat". Because the in-path gate also needs severity ≥ 4, the hazard list has no effect: any kind (e.g. a "power outage" or "crowd" report at sev 4) gets the zero-trust override. Spec/Chris 9:07: tornado, fire, threat to life or property. Suggest default `KINDS` (with "life/property" kinds listed), or EITHER = kind OR an explicit `highThreat` flag, never severity alone. If Ada prefers EITHER, it's a Chris question via Eve.
**N2 (MED) — With no track, the reporter's claim is the only severity.** Within the 2-mi no-track radius, `sev = reportedSeverity`, and the zero-trust checks pass (margin defaults 0, heading null→0). So one zero-trust report claiming 5 pushes to everyone within 2 mi, for any kind (made worse by N1). Suggest either capping the no-track severity at a setting (e.g. `noTrackMaxSev` 4) or requiring the hazard-kind gate on this branch. When `headingOffDeg`/`coneMarginMi` are unknown, treat them as failing for zero-trust.
**N3 (MED) — When the dial-back toggle is ON, it silences unevenly.** `silenced = sev < lifeThreatSev + raise`: on LOW (raise 1) it silences sev 4 but still pushes sev 5, and on NORMAL/HIGH it silences nothing. That may be intended; document it in the Settings label so the user knows what "silence" covers.
**N4 (LOW) — `zeroTrustMinSeverity` and `pushMinSev`.** zeroTrustMinSeverity should warn below 4 like highThreatMinSeverity. `pushMinSev` isn't in Settings UI or save/load (resets each launch). Fine if intended; spec lists it as a setting.
**N5 (LOW) — Stale doc string:** `pushMinSev` KDoc says "severity 2 = quiet in-app notice"; D51 says "map POSSIBLE only". Also check that ALERT-LOGIC-TREE.md uses the same wording.
**N6 (LOW) — `AlertMapLayer` de-dups by text only.** Two storms with the same label replace each other on the map. Key by storm id + point label.
**N7 (INFO) — Route points sampled every 10 path points**, so dense paths can skip short exposed stretches. Consider sampling by distance (mi) instead of index.
