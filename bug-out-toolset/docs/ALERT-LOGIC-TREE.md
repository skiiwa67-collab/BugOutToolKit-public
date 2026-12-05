# Alert logic tree (0.6.23) — `AlertLogicTree.kt`
Spec: SPEC-storm-speed.md rev 3 §6b (Helios cf15556, d04f4a8, 345c8af) + Chris's rulings below. The tree runs **ahead of PushGate**:
tree -> (SHOW: `AlertMapLayer`) / (PUSH_ELIGIBLE: AlertHub -> AlertNotifier -> PushGate re-check at send -> AndroidAlertSink).
Every number is a Setting in `AlertTreeParams` (shown as "default, setting"); out-of-range values warn and are kept, never clamped.

## Rules and their timestamps (CT, 2026-10-14)
| Rule | Source / time | Setting(s) |
|---|---|---|
| Officials up: crowd reports only support; never push alone | Chris 7:33 | — (hard), except the high-threat override |
| Grid-down: ground reports can push | Chris 7:33 | `crowdScorePushMin` (3), `trustedMin` (0.8) |
| Severity from the phone's position in the cone; x trust; trusted + life-threatening pushes on one report (THRESH-3) | Chris 9:01 | `coneSpreadDeg` (30), `sevBandsMin` (15/30/60/120 min), `sevOutsideCoreDrop` (1), `lifeThreatSev` (4), `trustWeight` |
| High-threat in-path crowd override, default ON | Chris RULED 9:07 | `crowdOverrideWhileOfficialsUp` (on), `highThreatMinSeverity` (4, slider, warns < 4), `noTrackRadiusMi` (2, slider) |
| Zero-trust override inside that gate (edge counts as inside) | Chris 9:07 | `zeroTrustMinSeverity` (4), `zeroTrustConeMarginMi` (0), `zeroTrustHeadingMaxDeg` (30) |
| New reporters opt-in; nonsense marks lower the record; below the floor = blocked | Chris 9:07 | `newReporterOptIn` (on), `reporterBlockFloor` (-3) |
| User dial-back of crowd pushes (edge counts as inside) | Chris 9:07 | `alertSensitivity` (LOW, NORMAL, HIGH; first = least noisy), `sensitivityRaise` (LOW +1) |
| Severity 1 nothing; 2 = POSSIBLE on the map only (no notification, no push); push from 3 | Chris 9:15, Helios d04f4a8 | `minAlertSev` (2), `pushMinSev` (3) |
| Ambiguous logic becomes a Settings control with a sensible default | Chris 9:16 | Q1 `gridDownScope` (PER_AREA), Q2 `a5MapsToFema` (on), Q3 `highThreatBy` (EITHER) + `highThreatKinds`, "who counts as official" `soloPushMinLevelOfficialsUp` (2 = LOCAL) |
| Q4: dial-back never silences official / life-threatening alerts unless opted in | Chris 9:17 | `allowDialBackSilenceCritical` (off) |
| Official covering the user is never downgraded by cone math | Perseus A6 | `officialSeverity` floor |
| Grid-down never stricter than officials up | Perseus A7 | — |
| Low-danger kinds: NO_ALERT (not WATCH) | Perseus B4 | `lowDangerKinds` |
| Trust from reporter level / local store only, clamped 0-1 with a warning | Perseus B5 | — |
| A reporter's claimed severity never raises the computed (cone) severity | Helios 0.6.22 audit, Perseus A4 | — |

```mermaid
flowchart TD
  A[Report / feed item] --> R{Reporter allowed? not revoked, record >= reporterBlockFloor, new reporter needs newReporterOptIn}
  R -- no --> IG[Ignored, logged]
  R -- yes --> K{Low-danger kind? lowDangerKinds}
  K -- yes --> N0[NO_ALERT]
  K -- no --> T{Track: report, else official, else radar}
  T -- none --> NT{Within noTrackRadiusMi, default 2 mi?}
  NT -- no --> N0
  NT -- yes --> SV
  T -- track --> C{In cone? ahead AND closing AND cross <= halfWidth + sin coneSpreadDeg x along}
  C -- no --> W{No TTI but inside watch radius?}
  W -- yes --> MAP[SHOW WATCH on map, no push]
  W -- no --> N0
  C -- yes --> B[computed severity by TTI bands, outside core -1; reporter claim can only lower it]
  B --> SV[severity; official covering user: at least its official severity]
  SV --> M1{severity < minAlertSev 2?}
  M1 -- yes --> N0
  M1 -- no --> M2{severity < pushMinSev 3?}
  M2 -- yes --> POS[POSSIBLE on map only]
  M2 -- no --> Q4{dial-back silences? only if allowDialBackSilenceCritical}
  Q4 -- yes --> MAP
  Q4 -- no --> O{Official, or verified >= who counts as official?}
  O -- yes --> P[PUSH_ELIGIBLE]
  O -- no --> HT{override ON AND high-threat per highThreatBy AND in path/closing AND sev >= highThreatMinSeverity<br/>zero-trust: + zeroTrust settings}
  HT -- yes --> P
  HT -- no --> U{Officials up?}
  U -- yes --> SUP[SHOW: support only, map]
  U -- no: grid-down --> G{trust >= trustedMin AND sev >= lifeThreatSev?}
  G -- yes --> P
  G -- no --> GS{sev and score >= thresholds + alertSensitivity raise?}
  GS -- yes --> P
  GS -- no --> SUP
  P --> PG[PushGate re-check at send]
```

Q1 note: grid-down scope PER_AREA is the default. Every official feed is polled for the user's own location (NWS point, IPAWS state FIPS), so today per-area and app-wide give the same result; app-wide is the fallback when the area can't be determined.

## Public fields (for drills)
- `TreeInput(text, hazardKind, cone: ConePosition, reporterLevel: AuthLevel?, verification: Verification, official, officialsUp, hospitalStatus, reportedSeverity: Int?, localTrust: Double?, insideWatchRadius, highThreat, headingOffDeg: Double?, coneMarginMi: Double?, officialCoversUser, officialSeverity: Int?)`; `gridDown = !officialsUp`.
- `ConePosition(inCone, core, alongMi, crossMi, closingMph, coneEdgeMi (<0 inside), ttiMin, severity 0-5, stormTrack TOWARD|AWAY|NONE, trackSource REPORT|OFFICIAL|RADAR|NONE, distanceMi)`.
- `TreeResult(severity, trust, score, outcome NO_ALERT|SHOW|PUSH_ELIGIBLE, override, branch, decision)`.
- Drill helper: `AlertLogicTree.coneFromLabel(cone, coneEdgeMi, stormTrack)`; reporter admission `ReporterRights.allowed(track, revoked, newReporter)`.
