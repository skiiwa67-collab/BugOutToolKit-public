# SPEC: Cyber attack, phone side, v1 (Perseus), 2026-10-14 ~10:05 CT
Input to Ada's master plan **PLAN-cyber-phone-side.md**; her plan governs where the two differ. Sources:
- `docs/DESIGN-cyber-attack-v2.md` (v1 `DESIGN-cyber-attack.md` isn't in the repo; v2 supersedes it)
- `docs/CYBER-QUESTIONS-FOR-CHRIS.md`, `docs/REVIEW-cyber-attack-perseus.md` (c60815e)
- `SPEC-0.6.15-answers-8-12-perseus.md` (2 services down = WATCH, 3+ = WARNING; critical combos as a config list)
- Skippy's 12-item red-team (`agent-backups/Skippy/conversations/2026-10-14-cyber-design-review.md`)
- tinkabot's cyber review (C1-C5)

## 0. Scope and invariants
- **DEFENSIVE ONLY (Chris).** This spec covers what a civilian's phone does during an infrastructure cyber attack. It contains no attack steps, exploit PoCs, malware, phishing or unauthorized-access procedures, and no armed-response content. All "attack" testing means synthetic inputs fed to *our own* app or test harness.
- **Alert rules:**
  - **7:33:** while officials are up, crowd reports support but never push alone. In grid-down, ground reports can push and become priority.
  - **9:01:** severity 1-5 from position in the cone times trust; a trusted life-threat pushes on a single report; low/no-danger never alerts; the far end of the track gets 0.
  - **9:07:** every threshold is tunable; a high-threat (life or property) heading-at-user override fires even for a zero-trust reporter; there's a new-reporter checkbox, nonsense posters lose rights, and the user has a dial-back setting.
  - **Grid-down is never stricter than officials-up.** This is a property test.
- **9:16:** every ambiguity is a user setting with a safe default. No absolutes: every number below is an adjustable default that warns and never clamps. Distances are in miles, with km via the unit toggle.
- No TomTom key or NDA.doc anywhere. Only pinned *public* verification keys ship; signing roots stay offline.
- Wording: "possible, not confirmed" until a level 2-5, tier-1 declaration exists. Use counts and ages, not adjectives. Every alert carries the officials status line (unreachable / no notice yet / notice issued (source)). Never say "attack" without a declaration.

## 1. Resolved questions
| ID | Found at | Resolution (setting = default) |
|---|---|---|
| **SKIPPY-CYB-1** (= CYBER-QUESTIONS Q2; Skippy #2) | DESIGN-v2 §98; Skippy review #2 | **Adopted as written.** Crowd-only water/power → WATCH on the map + in-app strip, never a push while officials are up. Upgrades to WARNING + push only if: (a) grid-down / officials can't alert; (b) corroborated by the phone's own signal check, a utility notice or an official feed; or (c) the high-threat override fires (life/property, heading at the user). `cyber.crowdOnlyMaxLevelOfficialsUp = WATCH`; all thresholds tunable. |
| **Perseus 1** (Q3, lone hospital/911) | CYBER-QUESTIONS Q3 | `cyber.loneCriticalLevel = WATCH`. Overrides still apply. |
| **Perseus 2** (Q4, readiness nudges) | Q4 | `cyber.readinessNudgesMinLevel = WATCH`; `cyber.calmTimePrompts = OFF`. |
| **Perseus 3** (Q5, cyber reports to official feed) | Q5 | `cyber.shareReportsToOfficialFeed = ON` (per-report off); `cyber.shareRansomScreenPhotos = OFF`. |
| **Perseus 4** (Q9, SMS fallback) | Q9 | `comms.smsFallback = OFF` (opt-in, carrier-charge notice). |
| **Perseus 5** (Q11, one provider's outage) | Q11 | `cyber.showSingleProviderOnMap = ON`, labeled "one provider", never stacked, never cause evidence. |
| **tinkabot C1** (water+power double count) | Tinkabot cyber review l.43 | Combo raises the *outage* level; a dependent child adds no cyber evidence. `cyber.dependentFailureAddsCyberEvidence = OFF`; `cyber.criticalCombos = [[WATER,POWER],[HOSPITAL],[E911]]`. |
| **tinkabot C2** (stack window) | l.44 | `cyber.stackWindowH = 6`, sliding from the latest failure; separate `cyber.serviceDownWindowMin = 10`. |
| **tinkabot C3** (below privacy floor) | l.45 | `cyber.belowFloorMode = FOLD` into the coarser area/county count, never hidden. |
| **tinkabot C4** (cyber reports to feed) | l.46 | Same as Perseus 3. |
| **tinkabot C5** ("never upload" as a fixed rule) | l.47 | Resolved without Chris: it isn't a numeric threshold, so the no-absolutes rule doesn't bite. Shown read-only in Settings as "not available in this version" (`privacy.neverUpload`: device IDs, IPs, SSIDs, ransom text, screenshots, account data). |
| **Ada #30** (service-down confidence + weights) | `bugout-sec/OPEN-QUESTIONS-FOR-CHRIS.md:48` | Accept the proposal. `cyber.serviceDownConfidence = 0.6`; `cyber.serviceWeights` = water 1.0, hospital 1.0, power 0.9, cell 0.8, gas 0.7, fuel 0.6, payments 0.5, traffic lights 0.5, internet 0.4. Skippy S1 spread adopted as a *confidence modifier, not a gate*: `cyber.confirmMinCells = 3`, `cyber.confirmSpanMin = 10`, `cyber.confirmAreaMi = 1`. |

All 13 were found on disk. tinkabot's C1-C5 are only in his review file, not the repo.

## 2. What the phone does
### 2.1 Offline guidance (cached)
- Per-service playbooks (water, power, payments/cash, fuel, cell/internet, 911, traffic lights, GPS) and a general "infrastructure attack" card.
- Ready.gov/CISA/FEMA text verbatim, each with source and fetch date; anything else is labeled UNSOURCED. CISA org-facing reporting text isn't shown as a personal step (Skippy #12).
- Downloaded at install and refreshed when online (`guidance.refreshDays = 7`). Renders with no network and in minimal-power mode.
- "What to do now" leads every screen.

### 2.2 What still works: self-test panel
Each probe is tapped by the user or runs passively with consent, and shows a result with an age. Nothing auto-dials 911, and there's no account access.
- **Cell:** service state, signal, carrier.
- **Data:** a reachability probe to 2+ independent hosts (`selftest.hosts`, config), DNS vs HTTP distinguished.
- **GPS:** sanity check (fix jumps > `gps.jumpMi = 0.5` in `gps.jumpS = 5`, cell/Wi-Fi mismatch > `gps.mismatchMi = 3`) → "GPS suspect". A suspect fix is never used as a report location.
- **911:** info only: text-to-911 availability (cached, UNSOURCED until sourced), non-emergency numbers, "call still works over any carrier".
- **Power:** charging state, battery %, estimated hours left.
- **Banking/ATM:** user taps "card worked / failed / ATM empty"; the app reads no financial data.

Results feed aggregation as device signals at a lower weight (`cyber.deviceSignalWeight = 0.3`). A phone's own failed probe is corroboration (b) for SKIPPY-CYB-1.

### 2.3 Comms fallbacks
- `comms.order` = mesh (Bluetooth/Wi-Fi Direct) → SMS (if opted in; compact signed format) → queue.
- Cell/data down are expected inputs, not errors.
- Mesh relays per-area *counts*, not raw reports (`mesh.relayCyberAsCounts = ON`), priority below SOS and location, with a per-origin rate limit `mesh.perOriginPerMin = 6`.
- A radio guidance screen (NOAA Weather Radio, local AM/FM EAS, GMRS/FRS family channels), cached, receive-only info; licensing notes are UNSOURCED until sourced.
- Family "I'm OK" one-tap burst at WATCH+.

### 2.4 Alerting when officials may be compromised
- **Signed alerts.**
  - Relayed or mesh alert packs must verify against pinned public keys.
  - Alerts fetched direct from the source over TLS (NWS CAP, IPAWS, USGS) count as verified. TLS hostname validation is required, and pinning is optional per feed (`officials.pinTls`).
  - A failed signature → "unverified", no push, logged.
  - The last good signed rule/agency pack is kept.
- **Officials suspect → grid-down path.** If official feeds in an area are unreachable, fail verification, or contradict each other beyond `officials.conflictMin = 15`, then that area's officials are *suspect* (`cyber.officialsSuspectTriggersGridDown = ON`). The grid-down crowd path then applies, with no stricter bar than officials-up (property test).
  - A single conflicting feed alone doesn't flip the state; it needs `officials.suspectMinFeeds = 2`, or all feeds unreachable.
- **Spoofed "all clear".** Restoration needs the same corroboration as "down"; otherwise an official clear or the user's dismiss. Counter-reports lower crowd confidence only, never an official notice.
- **Silence isn't OK.** A cell with no contact for `cyber.noContactUnknownMin = 30` shows "unknown: comms may be down here".
- **9:07 tie-ins:**
  - `reporters.allowNew = ON`.
  - Nonsense/false posters: after `reporters.strikesToRevoke = 3` contradicted reports, reporting rights are revoked; this is logged, appealable and not silent.
  - `alerts.userMinSeverity = 2` (dial-back) never mutes official or life-threat pushes.
  - The high-threat override fires for life/property (`alerts.highThreatKinds` + severity ≥ `alerts.highThreatMinSeverity = 4`), heading at the user, in both officials-up and grid-down.

### 2.5 Cash, fuel, medical prep
A readiness card shown at WATCH+ (calm-time prompts are opt-in), profile-aware (kids, pets, power-dependent medical devices, prescriptions):
- Small-bill cash target `prep.cashUsd = 200`.
- Fuel above `prep.fuelMinFrac = 0.5`.
- Water `prep.waterGalPerPersonDay = 1` × `prep.days = 3`.
- Medications `prep.medDays = 7`, written prescriptions, printed contact list, charged power banks.

All wording is UNSOURCED until checked against Ready.gov.

### 2.6 Misinformation resistance
- Counts and ages, never adjectives; free text never goes on the public map.
- No relaying of ransom notes or rumors.
- Burst detection on new keys collapses to 1 ("unusual burst").
- Per-key and per-cell rate limits.
- Play Integrity is a weight, never a gate.
- Proof of presence comes from the device's own (non-suspect) GPS track.
- Single-provider grouping; root-system clustering ("3 services down, 1 likely root: power"), with the dependency map as data, `cyber.childLagH` power→cell 4, power→water 2. The map is UNSOURCED until sourced.
- The "possible, not confirmed" ceiling stays until there's a declaration (`cyber.gridDownAttackWordingCeiling`).

### 2.7 Our own servers unreachable
- All aggregation, the level engine and guidance run on the device. A relay or backend outage changes only freshness.
- The status line reads "BugOutToolKit feed unreachable (last good 14 min ago)", never "all clear".
- A relay serving bad or unsigned data → reject, keep the last good pack, and say so.
- Reports queue with signed `seenAt`. A late flush is exempt from the burst rule and never re-aged as new.

## 3. Settings (all adjustable; warn, never clamp)
| Setting | Default | Notes |
|---|---|---|
| cyber.cyberWatchAt / cyberWarningAt | 2 / 3 | lane spec A8 |
| cyber.criticalCombos | [[WATER,POWER],[HOSPITAL],[E911]] | data list |
| cyber.criticalComboMinCount | 2 | |
| cyber.loneCriticalLevel | WATCH | Perseus 1 |
| cyber.crowdOnlyMaxLevelOfficialsUp | WATCH | SKIPPY-CYB-1 |
| cyber.dependentFailureAddsCyberEvidence | OFF | C1 |
| cyber.serviceDownConfidence | 0.6 | #30 |
| cyber.serviceWeights | see §1 | #30 |
| cyber.confirmMinCells / confirmSpanMin / confirmAreaMi | 3 / 10 / 1 | modifier, not gate |
| cyber.serviceDownWindowMin / stackWindowH | 10 / 6 | C2 |
| cyber.belowFloorMode | FOLD | C3 |
| cyber.deviceSignalWeight | 0.3 | |
| cyber.childLagH | power→cell 4, power→water 2 | |
| cyber.noContactUnknownMin | 30 | |
| cyber.showSingleProviderOnMap | ON | Perseus 5 |
| cyber.shareReportsToOfficialFeed / shareRansomScreenPhotos | ON / OFF | Perseus 3, C4 |
| cyber.mySystemsVisibility | authorities + family | Q10 |
| cyber.readinessNudgesMinLevel / calmTimePrompts | WATCH / OFF | Perseus 2 |
| cyber.officialsSuspectTriggersGridDown | ON | |
| officials.suspectMinFeeds / conflictMin / pinTls | 2 / 15 / per feed | |
| officials.requireSignedRelay | ON | relayed packs only |
| reporters.allowNew / strikesToRevoke | ON / 3 | 9:07 |
| alerts.userMinSeverity | 2 | never mutes official / life-threat |
| alerts.highThreatKinds / highThreatMinSeverity | tornado, fire, flood, explosion, active threat / 4 | 9:07 |
| privacy.blurMi | 0.6 (toggle 0.25) | |
| privacy.timeBucketMin | 10 | Ada/Skippy; accepted over my 5 |
| privacy.kFloor | 3 per (cell, service, bucket) | |
| privacy.rotateKeyPerIncident / rawRetentionH | ON / 24 | |
| privacy.neverUpload | fixed list, read-only | C5 |
| comms.order / smsFallback | mesh→SMS→queue / OFF | Perseus 4 |
| mesh.relayCyberAsCounts / perOriginPerMin | ON / 6 | |
| gps.suspectFixDetection / jumpMi / jumpS / mismatchMi | ON / 0.5 / 5 / 3 | |
| guidance.refreshDays | 7 | |
| prep.cashUsd / fuelMinFrac / waterGalPerPersonDay / days / medDays | 200 / 0.5 / 1 / 3 / 7 | UNSOURCED wording |

## 4. Ada build list
Follow PLAN §2 steps 1-15. Additions from this spec:
- Ada #30 weights and confidence (step 1/3).
- TLS-direct feeds count as verified (step 8).
- Single-feed conflict doesn't flip grid-down (step 8).
- 9:07 reporter/dial-back settings (step 5).
- Prep numbers as settings (step 13).
- The GPS thresholds above (step 2/7).

## 5. Verify plan (defensive only; synthetic inputs to our own harness)
- **Skippy:**
  - Synthetic report floods (Sybil burst), spoofed all-clear, conflicting/unsigned feed packs, GPS-suspect fixes in the test harness.
  - Expected: no push officials-up; WATCH caps; burst collapse; last good pack kept.
- **tinkabot:**
  - Offline behavior: airplane mode, backend dead, relay serving bad data, mesh flood vs SOS priority.
  - Privacy payload tests (only category/cell/bucket; never the home cell; neverUpload list).
  - Settings warn-not-clamp.
- **Helios:**
  - Math: confidence/decay/stack window, dependency lags (substation cascade = 1 root in any order).
  - Property test: for every input, the grid-down outcome ≥ the officials-up outcome.
  - Severity/override for 9:01/9:07.
- No real-world networks, devices or accounts are touched.

## 6. Needs Chris
None. The PLAN §3 items are handled here: Q8 is resolved as C5; credential issuance doesn't gate cyber v1.

## 7. Diff vs Ada's PLAN-cyber-phone-side.md (differences and gaps only)
1. **Ada #30 is mislabeled in PLAN §1 as the "cyber reports to the official feed" question.** The real #30 (`OPEN-QUESTIONS-FOR-CHRIS.md:48`) is service-down confidence 0.6 plus service weights plus the Skippy S1 spread option. PLAN has no `serviceDownConfidence`/`serviceWeights` settings. **Add them.**
2. **Conflicting default:** PLAN `cyber.confirmMinSpanMin = 20`, vs Skippy S1 / DESIGN-v2 §71 at 10 min. I suggest 10, or 20 only with a stated reason. PLAN also lists `requirePhoneSelfTest = ON` as part of the confirm bar.
   - In grid-down the cell/data probes may be the very things that are down, so requiring them would make grid-down stricter than officials-up. Make the self-test a *corroboration path*, not a requirement, or exempt grid-down.
3. **Signed-feed rule could block real NWS/IPAWS alerts.** PLAN `officials.requireSignedFeed = ON; unsigned = no push`. Direct TLS feeds from NWS/USGS aren't signed with our keys. **Fix:** require our signature only on relayed/mesh packs; direct TLS-validated feeds count as verified.
4. **One conflicting feed can flip grid-down.** PLAN §0 treats "conflict with each other" as officials down. A single spoofed or broken feed would unlock crowd pushes. Require ≥2 feeds suspect, or all unreachable (`officials.suspectMinFeeds`), plus `conflictMin`.
5. **Missing in PLAN:**
   - 9:07 items: `reporters.allowNew`, nonsense-poster revocation (`strikesToRevoke`), user dial-back `alerts.userMinSeverity` (must never mute official/life-threat), and `highThreatKinds` with the override active in grid-down too.
   - Cash/fuel/medical numbers as settings (PLAN step 13 has nudges, no values).
   - GPS suspect thresholds as settings.
   - Mesh per-origin rate limit.
   - Guidance refresh interval.
   - Text-to-911 / non-emergency cache.
   - A radio guidance *content* list.
   - Accessibility (text labels, 48 dp, TalkBack) is in step 2 only, not on the self-test/readiness screens.
6. **Q8 / C5 flagged for Chris in PLAN §3.** I resolve it without Chris: it's a non-numeric privacy invariant, shown read-only. Ada decides whether to drop the ask.
7. **Accepted:** privacy time bucket 10 min (Ada/Skippy) over my 5.
8. **Agreed, no difference:**
   - Defensive-only scope.
   - SKIPPY-CYB-1 as written.
   - Q1/Q3/Q4/Q6/Q7/Q9/Q10/Q11 defaults.
   - The no-auto-dial 911.
   - Server-unreachable behavior.
   - The test split.
   - No conflicts with the TomTom/NDA rule.

- **Correction (2026-10-14, hospital/911 bar):** the critical hospital/911 bar is **3 independent groups** (`cyber.criticalGroupsBarMode`), applied **while officials are up only**. This replaces any earlier "2 groups" text (for example PLAN-cyber-phone-side C6, `cyber.criticalTileMinIndependentGroups`=2). In grid-down, the grid-down rules apply instead and are never stricter than officials-up.
