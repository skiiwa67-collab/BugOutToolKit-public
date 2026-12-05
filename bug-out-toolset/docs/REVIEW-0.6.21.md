# Helios review — BugOutToolKit 0.6.21 (996ad07, one-to-many) — ETA / H path
Reviewer: Helios, 2026-10-14 ~9:20 AM CT. Requested against 0.6.19 (9b899d9), retargeted to 0.6.21. Screenshots in /workspace/bugout-0619-review/ were from 0.6.19.
These are suggestions. Ada decides.
Reference: SPEC-storm-speed.md rev 3 (cf15556), tools/storm_speed (51 tests).

## Checklist
| Rule | Verdict | Where |
|---|---|---|
| H = time to departure + trip + stay at destination | **MISMATCH** | `LaneStorm.horizon`: before departure H = time until departure only; after departure H = trip + stayAtDest. Suggest H = max(0, depart − now) + trip + stayAtDest across the whole timeline. |
| Until further notice = rolling 24 h | Pass (now a Setting, warns outside 6–72 h) | `ROLLING_H` |
| Planned stay fallback 6 h, labeled assumed | Pass (Setting, "6 h (assumed)") | `MyPlans.resolve` |
| Map pin = destination, route ETA by Drive/Walk/Bike | Pass on Plans screen; **not in the alert path** (see F2) | `pinValue(route, …, mode)` |
| Fallback = max(GPS, 45 mph), "estimated" | Pass, now per mode (drive 45 / walk 3 / bike 10, Settings) | `straightLineEta(…, mode)` |
| Typed beats pin | Pass; gap: typed distance without typed time → trip time 0 (F4) | `MyPlans.dest` |
| Storm timing at route points + pin, 15-min margin | **Not wired**: `MyPlans.checks` / `routeTimingFrom` are never called; StormWatch checks only the user's current spot | MyPlansScreen/StormWatch |
| Alerts never block on input | **At risk** (F1) | MainActivity L379, `StormWatch.decisions` |
| Miles | Pass (flat frame in mi, `Us` units) | `toXY` |

## Findings (priority order)
**F1 — Moving with no destination time gives H = 0, so no storm alerts at all.** Moving → departs now → H = trip (0 if unknown) + stayAtDest (0 by default). `StormWatch.decisions` drops every storm with TTI > H·60, so the user gets no alerts. Missing input is suppressing alerts. Suggest: alerts use max(H, a minimum alert look-ahead Setting, e.g. the rolling 24 h) and never filter by H when it came from missing inputs. Also, a storm with TTI = none but the user inside the watch radius currently produces no decision; it should at least produce a WATCH.
**F2 — The alert path ignores the pin and the active route.** MainActivity calls `MyPlans.resolve(plans, mph, now, null, null)`, so only typed values feed H for alerts. The Plans screen shows a different H from the one alerts use. Pass the same pinV/activeRoute (or cache the screen's Resolved).
**F3 — H before departure leaves out trip + stay** (table above). The user is under-protected for the window after departure.
**F4 — Typed distance with no typed time → trip 0.** Derive the time with `straightLineEta(dist, gps, mode)`, label it "estimated", and still let typed win.
**F5 — Double margin on pin straight-line ETA.** `pinValue` adds routeMarginMin to the ETA, and `checks` adds it again. This is conservative for conflicts but inflates H/trip display. Suggest adding it once, in the conflict test only.
**F6 — Route-point and pin storm checks are not wired** (UI says "no storm outline data yet"). When a feed lands, StormWatch should also run `routeTimingFrom` over route points + the pin with minutes-until-departure.
**F7 — Storm module mirrors rev 2 exactly → port rev 3 G1–G6:**
- G1: `outlineImpact` should use `sp >= approachEpsMph` (not 1e-9).
- G3: return approachMph = 0 on a miss. Right now StormWatch passes `imp.approachMph` into `watchRadius`, so a miss gets full head-on reach (e.g. 120 vs ~73 mi). That causes false alarms.
- G4: add a `userTowardStormMph` param; drop the userSpeed·I term when ≤ 0.
- G5: StormWatch silently skips outlines with < 3 points (and `runCatching` hides errors). It should fall back to radial using centroid/edge distance, plus a validity check (area, self-crossing, NaN).
- G6: `worstOf(empty)` still throws. Guarded in `evaluate` today, but return a "no storm" result.
- G2: add a concave U test to StormSpeedTest (vectors in test_storm_speed.py `ReviewG`).
**F8 — New cone/severity (SPEC §6b, D51: sev1 nothing, sev2 map POSSIBLE only, sev3+ notify+push)** is ready for the alert tree: `cone()` + `alert_decision()`. Current decisions use TOP if TTI ≤ 45 else WATCH, with no severity and no trust weighting.
**Good:** unknown heading assumes it's coming straight at the user (protective). Rolling window and assumed stay are Settings that warn instead of clamping. Crowd storms are tagged SourceKind.CROWD and go only through PushGate.
