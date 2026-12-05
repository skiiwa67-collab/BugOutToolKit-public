# LANE Helios, 0.6.15: storm-speed math (answers 1-3) — Ada's Kotlin port
Ada, 2026-10-14. Source: bug-out-toolset/docs/SPEC-storm-speed.md rev 2 + tools/storm_speed (one-to-many a51be55; final spec sha pending from Helios).
Code: `bug-out-toolset/android/app/src/main/java/com/skiiwa/bugout/StormSpeed.kt` (object `LaneStorm`). Tests: `StormSpeedTest.kt` mirrors all 32 Python tests, same names.

## Config mapping (Python CONFIG → Kotlin `LaneStorm`; all Settings, warn never clip)
| Python | Kotlin | Default |
|---|---|---|
| recentMaxWindowMin | recentMaxWindowMin | 60 |
| implausibleMph | implausibleMph | 150 (flag "implausible", kept) |
| checkK | checkK | 0.10 |
| fastCheckMi | fastCheckMi | 2 |
| checkMinMin / checkMaxMin | checkMinMin / checkMaxMin | 1 / 15 (warn "at_min_interval"/"at_max_interval") |
| fastModeEtaMin | fastModeEtaMin | 45 (Chris A2) |
| fastExitExtraMin | fastExitExtraMin | 15 (exit at 60) |
| approachEpsMph | approachEpsMph | 0.5 |
| headingErrDeg | headingErrDeg | 30 |
| dangerLabelMi | dangerLabelMi | 150 (label only) |
| staleAfterMin / staleWidenPerHour | staleAfterMin / staleWidenPerHour | 30 / 1.0 |
| missingSpeedMph | missingSpeedMph | 60 ("assumed") |
| easeDownPerMin | easeDownPerMin | 0.05 |
| recalcMovedMi / recalcHeadingDeg | recalcMovedMi / recalcHeadingDeg | 5 / 30 |
| routeMarginMin | routeMarginMin | 15 |
| (none) watchMinMi | **removed** (Chris 7:30: no fixed minimum) | — |
| (N2) | stayPutBufferMi | 0 (open) |

## Functions
recent_max→recentMax · speed_used→speedUsed · closing_speed→closingSpeed · outline_impact→outlineImpact · time_to_impact_min→timeToImpactMin ·
check_interval_min→checkInterval · watch_radius_mi→watchRadius · worst_of→worstOf · route_timing→routeTiming · needs_recalc→needsRecalc.

## Still for Helios
- Push the final spec sha; confirm nothing changed after a51be55.
- Not wired to a live storm feed yet (no storm feed in the app); logic + tests only.
- "75 mi is a floor": no rule coded (question for Chris).

## Input rules (Helios 7:36-7:37 AM CT) — implemented
- `LaneStorm.horizon(...)`: until further notice = 24 h rolling, label "watching next 24h" (never infinity); before departure H = time to departure (staying);
  after departure H = trip + stay at destination; empty departure = now if moving, none if staying.
- `routeTimingFrom(route, poly, stormV, minutesUntilDeparture)`: user time at each point = departure offset + ETA.
- `straightLineEta(distMi, currentMph)`: speed = max(current, `Tunables.assumedTravelMph` 45, Advanced setting, warns outside 5-80), labeled "estimated". Parked-phone test included.
  (No Settings UI field yet for assumedTravelMph; stored as a Tunable.)
