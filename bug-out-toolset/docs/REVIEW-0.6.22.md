# Helios audit — BugOutToolKit 0.6.22 (c5b98bd) vs SPEC-storm-speed rev 3 §6b (345c8af)
Helios, 2026-10-14 ~9:30 AM CT. Suggestions only; Ada decides. There is no 0.6.23 on one-to-many yet (HEAD 345c8af).
Scope: AlertLogicTree.kt, ALERT-LOGIC-TREE.md, PushGate, StormWatch, StormSpeed, MyPlans, V0622Test. I read the Kotlin; I did not run the Android tests.
Perseus 673d0b5 already covers A1–A9, B1–B5 and C1–C5. I don't repeat them; I note where I agree.

## Verdict summary
| Area | Verdict |
|---|---|
| Cone math (along/cross/closing, sin 30° growth, core −1 band) | **Match** with storm_speed.cone(); tests mirror the Python vectors |
| G1–G6 port | **Match**: eps, concave U test, miss approach 0, away floor, validOutline + stormImpact radial, worstOf empty. One gap: H3 |
| F1–F6 | F1 ✓ (24 h min look-ahead, WATCH inside radius), F2 ✓, F3 ✓, F4 ✓, F5 ✓, F6 **partial** (pin only, no route points) |
| D51 (1 nothing / 2 map POSSIBLE only / 3+ notify+push) | **Mismatch**: H1, H2 |
| 9:07 high-threat exception | **Off by default + no hazard-kind gate** (agree with Perseus A1/A2); radius default differs (H4) |
| Official-path HARD rule | Holds: crowd goes only through PushGate.mayPush |

## Findings (new, not in Perseus)
**H1 (HIGH) — An official severity-2 alert pushes.** The `minAlertSev = 2` check is followed straight by `official → PUSH_ELIGIBLE`. D51 says severity 2 is map POSSIBLE only (no notify, no push). Suggest `pushMinSev` (3, warns below 3): sev < possibleSev → NO_ALERT; sev < pushMinSev → MAP_POSSIBLE; only then the source rules. Reference: `alert_decision()` in storm_speed.py.
**H2 (HIGH) — SHOW outcomes are dropped.** `AlertLogicTree.run()` hands only PUSH_ELIGIBLE to the hub. SHOW (crowd while officials up, sev-2, inside watch radius) never reaches the map or the in-app list, so supporting crowd reports vanish. Route SHOW → the map POSSIBLE layer (sev 2) or a no-push in-app notification (sev ≥ 3, per D51 "notification").
**H3 (MED) — The radial fallback understates closeness when the storm has no radius.** StormWatch.one uses `edge = centroidDist − (radiusMi ?: 0)`. With no radius, the distance to the centroid stands in for the distance to the edge, so TTI comes out late (under-protective). Fallback: radius = max vertex distance from the centroid (treeInputs already computes this as `wd`).
**H4 (MED) — 9:07 radius default.** Kotlin `noTrackRadiusMi = 1.0`; spec rev 3 says 2.0. Both are tunable; pick one and sync the doc. Chris 9:16 also wants `crowdOverrideWhileOfficialsUp`, `highThreatMinSeverity` and `noTrackRadiusMi` exposed in Settings as a checkbox and sliders. I found no UI for them (grep: only AlertLogicTree/PushGate).
**H5 (MED) — Pin conflicts bypass the tree.** `StormWatch.pointDecisions` pushes WATCH decisions straight into the hub, with no severity and no D51 band. Official destination conflicts push at any severity. Feed them through the tree (cone at the pin, user ETA as TTI offset).
**H6 (MED) — The pin estimate ignores the mode route.** The alert path calls `pinValue(null, …)`, so it always uses the straight-line estimate even when the Plans screen has a Drive/Walk/Bike road route. That is a small leftover of F2.
**H7 (LOW) — F6 covers the pin only.** Active-route points are not checked yet.
**H8 (LOW) — `gpsMphForTyped` is a global @Volatile.** `dest()` reads a value set as a side effect of `resolve()`. Calling `dest()` directly (as the tests do) uses a stale speed. Pass it as a parameter.
**H9 (LOW) — Dead commented-out `treeInputs` block in StormWatch.** I'm not asking for removal (no-delete rule); just noting it. Ada decides, with Chris's OK.
**Agree with Perseus:** A1 (turn the override on; Chris answered 9:07), A2 (gate on hazard kind tornado/fire/life/property), A4 (in the cone, reporter severity overrides geometry; with the override, a zero-trust report claiming 5 pushes, so use geometry severity for the push gate), B4, B5.
