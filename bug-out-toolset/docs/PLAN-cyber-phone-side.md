# MASTER PLAN: Cyber attack, phone side (BugOutToolKit)
Ada, 2026-10-14 ~9:55 CT (updated ~9:55+ for C1–C6, Da Vinci, Perseus PLAN-vs-SPEC). Project started by Chris 9:51 CT (low-input test). **Planning only. No app code touched** (0.6.25 is building elsewhere).
**Scope: defensive survival only.** No attack steps, exploits, malware or unauthorized-access procedures. Red-team = synthetic inputs to *our* app in drills only. No armed response.
Sources: DESIGN-cyber-attack.md (+v2), CYBER-QUESTIONS-FOR-CHRIS.md, REVIEW-cyber-attack-perseus.md, SKIPPY-CYB-1 + Skippy red-team review, PROPOSAL-trust-level-verification.md, SECURITY-NOTES.md, RESOLVE-cyber-C1-C5-tinkabot.md (**adopted as written**), Tinkabot 2026-10-14-cyber-design-review.md (C6), Da Vinci cyber-review-v1/REVIEW.md + cyber-icons-v1/, Perseus PLAN-vs-SPEC relay.
**Nothing on this plan needs Chris.** C5 "never upload" stays a fixed read-only product rule (no Chris ask). Credential-issuer Q is outside cyber v1 (PhotoShare/TIER1 track).

## 0. Invariants
- **Push rules.** Crowd-only never pushes while officials are up (map + in-app only). Push needs: grid-down, official/utility corroboration, phone self-test as a *path* (never a requirement), or high-threat heading-at-user override. **Grid-down is never stricter than officials-up** (so self-test is never required to escalate in grid-down).
- **Officials → grid-down.** Switch an area to grid-down only when **≥2 feeds are suspect** OR **all alerting feeds are unreachable**. One conflicting feed is not enough. (`cyber.officialsSuspectMinFeeds=2`, `cyber.officialsAllUnreachableTriggersGridDown=ON`.)
- **Feed verification.** Our signature is required only on **relayed or mesh packs**. Direct TLS feeds (NWS, IPAWS, USGS and peers) count as verified without our signature.
- **No deletions. Settings warn, never clamp. No secrets in the repo. Never grant permissions via adb.**
- Every fixed number is a tunable starting value. Wording: "possible, not confirmed" until a level 2–5 tier-1 declaration. Counts and ages, not adjectives. Every alert shows the officials status line.
- **Life safety beats privacy minimization.** The never-upload list applies to automatic/crowd/telemetry/agency-feed paths only; user-initiated SOS, 911/text-to-911, mesh SOS and emergency-contact messages always may carry exact location + free text.
- **9:07 settings apply here too:** new-reporter checkbox, revoke reporting rights, dial-back that never mutes official/life-threat (unless the Q4 toggle is ON, default OFF), high-threat override (default ON) during grid-down.

## 1. Open questions → settings (Chris 9:16 rule)
### 1a. tinkabot C1–C5 (RESOLVE adopted as written) + C6
| ID | Setting | Default | Why / notes |
|---|---|---|---|
| **C1** | `cyber.dependentPairAddsCyberEvidence` | **OFF** | Outage level for water+power still WARNING at 2 (A8). Dependent child adds **no CYBER evidence**; show "2 services, 1 likely root". `cyber.dependencyMap` pack data; `cyber.dependencyLagMin[edge]` **unsourced → no default**, systems count as unrelated labeled "dependency check unavailable". |
| **C2** | `cyber.stackWindowH`, `cyber.stackWindowAnchor` | **6**, **LATEST** (`seenAt`) | Sliding from latest failure. Option FIRST. `cyber.serviceDownWindowMin=10` kept separate. Stack never silently decays (A7: all-clear / dismiss / "still active?" at 6 h, 12 h grid-down). Queued reports use `seenAt`; pre-outage exempt from burst. |
| **C3** | `cyber.belowFloorBehavior`, `cyber.minReportsToShowCell` | **ROLL_UP**, **3** | Never hide. Roll to county/region "possible, unconfirmed · N". Own phone always shows own report. Corroboration = confidence only, never visibility. HIDE option warns it breaks §12.5. |
| **C4** (= OPEN-Q **#32**, was mislabeled #30) | `cyber.shareCategoriesWithAgencies`, `cyber.sharePhotosWithAgencies` | **ON** (per-report No), **OFF** | Categories to agencies like photos. Cyber photos OFF (ransom/account risk). Free text never sent. PhotoShare rules still apply if photo sharing turned on. |
| **C4b** | `shareExactLocationWithAgencies` (end-user toggle, Settings screen) | **OFF** | A responder may need exact location to reach someone trapped. **The only part of the agency-feed rule moved out of the fixed list.** When ON, agency-feed copies carry exact location; crowd/public map stays coarse. Device IDs, account numbers, ransom/screen text, screenshots and free text **stay fixed** (never sent on the agency feed). Turning it ON shows a one-time explainer; every change warns and is logged. |
| **C5** | `privacy.neverUploadFields` | **Fixed, read-only** (signed pack); exact location on the agency feed is governed by `shareExactLocationWithAgencies` instead | "Not available in this version." No user toggle, no Chris ask. **Scope (Chris life-safety test, 9:56 CT): governs automatic, crowd and telemetry uploads and agency-feed sharing only. It NEVER blocks user-initiated life-safety sends**: SOS, 911 call / text-to-911, mesh SOS, and messages to the user's own emergency contacts may carry exact location and free text. **Any change to the list warns visibly and is logged** (changelog + on-device audit entry). |
| **C6** | `cyber.criticalTileMinIndependentGroups` (code: `criticalMinIndependentGroups`), `cyber.criticalTileRequiresAttestationWeight` | **3** groups, applied **officials-up only** by default (`criticalGroupsBarMode` = OFFICIALS_UP_ONLY; BOTH_MODES is a user choice that warns; aligned 0.6.33 with code and Perseus spec at c85e7ff); attestation raises weight, never a gate | Hospital/911 are cheap to spoof. Higher bar than other pairs; lone unattested weight stays low. Crowds can't observe diversion well → lower crowd weight; diversion prefers official feed. |

#### Life-safety toggles (user settings; all default **ON**; send exact location + text; **warn when turned OFF**; change logged; never governed by `privacy.neverUploadFields`)
| Setting | Default | What it sends |
|---|---|---|
| `sosSendExactLocation` | ON | SOS carries exact location + free text |
| `text911Info` | ON | 911 call / text-to-911 info and exact location for the user's 911 contact |
| `meshSosExactLocation` | ON | Mesh SOS carries exact location + text, outranks cyber count relays |
| `emergencyContactsExactLocation` | ON | Messages to the user's own emergency contacts carry exact location + text |
| `sealedFamilySharing` | ON | Family sealed channel carries exact location + text |
| `sendLocationToResponders` | ON | User-initiated sends to responders carry exact location + text (separate from the agency-feed toggle `shareExactLocationWithAgencies`, default OFF) |


### 1b. OPEN-QUESTIONS **#30** (corrected label) + Skippy S1
| Setting | Default | Why |
|---|---|---|
| `cyber.serviceDownThreshold` | **0.6** | Confidence to count a service as down. |
| `cyber.serviceWeight.*` | water/hospital/911 **1.0**, power **0.9**, cell **0.8**, gas **0.7**, fuel **0.6**, payments/traffic **0.5**, internet **0.4** | Impact formula; tunable. |
| `cyber.confirmMinCells`, `cyber.confirmCellMi`, `cyber.confirmMinSpanMin` | **3**, **1**, **10** | Skippy S1: service counts as down only with reports from ≥3 separate 1-mi areas within 10 min — **confidence modifier, never show/hide**. Below bar → "reported, not confirmed". |

### 1c. SKIPPY-CYB-1 / push + red-team
| Setting | Default | Why |
|---|---|---|
| `cyber.crowdOnlyMaxLevelOfficialsUp` | **WATCH** (map + in-app, no push) | WARNING+push only in grid-down, with corroboration (phone *path* / utility / official), or high-threat override. |
| `cyber.requirePhoneSelfTest` | **OFF** (path, not requirement) | Requiring it in grid-down would make grid-down stricter than officials-up. Self-test can *help* corroborate. |
| Panic seeding | `cyber.confirmMinCells/Span` as above; burst on new keys → collapse to 1 "unusual burst"; Play Integrity = weight only | Below bar = "reported, not confirmed". |
| Root grouping | `cyber.dependencyMap` + C1 | Substation cascade = one root, any order. |
| All-clear | `cyber.allClearRequires` = same bar OR official clear OR user dismiss | Symmetric. Counter-reports lower crowd C only. |
| No-contact | `cyber.noContactUnknownMin=30` | Silence → "unknown", not OK. |
| Privacy | rotate key per incident ON; `privacy.timeBucketMin=10`; raw retain 24 h then aggregate; `privacy.blurMi=0.6` (0.25 toggle); k-floor 3 per (cell,service,bucket); never home cell | **10-min bucket** (Skippy over Perseus 5). |
| Mesh | `mesh.relayCyberAsCounts=ON`, priority below SOS; `mesh.rateLimitPerArea` tunable | Counts not raw; SOS wins. |
| GPS tile | `gps.suspectFixDetection=ON`; never use suspect fix as report location | New tile; last-good or manual area. |

### 1d. Perseus priorities + 9:07 / prep / a11y
| Setting / behavior | Default | Why |
|---|---|---|
| `officials.requireSignedFeed` | ON for **relayed/mesh** packs only | Direct TLS (NWS/IPAWS/USGS) = verified. Unsigned relayed = "unverified", no push. Last good signed pack kept. |
| `cyber.officialsSuspectMinFeeds` | **2** (or all unreachable) | Don't flip grid-down on one conflict. |
| Server unreachable | behavior | On-device aggregation; "feed unreachable", never "all clear". |
| `comms.order` | mesh → SMS (if opted in) → queue; radio guidance shown | Cell/internet down = expected. |
| `comms.smsFallback` | OFF (opt-in) + charge notice | Q9/D3. |
| `comms.textTo911Info` | ON (cached, UNSOURCED until sourced) | Info only; never auto-dials. |
| `comms.radioGuidance` | ON (cached channels / how-to) | Offline playbook. |
| High-threat override | ON; min severity slider default 4; no-track radius 2 mi | Applies in grid-down cyber too. |
| Dial-back silence critical | OFF | Never mutes official/life-threat unless user turns on. |
| New-reporter / revoke | checkboxes on Settings | 9:07. |
| Prep numbers | `cyber.readinessNudgesMinLevel=WATCH`; calm prompts OFF; cash/water/fuel/power-bank prompts tunable | Q4/D4. |
| GPS thresholds | jump / cell-WiFi mismatch Params | Tunable. |
| Accessibility | text labels + glyphs; 48 dp (tiles ≥96 dp); TalkBack; large text; high-contrast; haptic/voice summary in min-power | Newer cyber screens. |

### 1e. Da Vinci Q1–Q7 → settings
| ID | Setting | Default | Why |
|---|---|---|---|
| **Q1** | `cyber.reportStatusDefault` | **DOWN** (user can change; Send allowed without re-picking) | Keeps flow at 2 taps. |
| **Q2** | `cyber.collapseStatusToThreeMarks` | **ON** | Map slash/wave/! only; detail word kept as text ("data only", "cash only", "flashing" → degraded + label). |
| **Q3** | `cyber.hospitalCriticalStatuses` | **diverting OR unreachable** | Either counts for the hospital/911 critical-combo rule; C6 bar still applies. |
| **Q4** | (= C4 / #32) | categories ON, photos OFF | Same as C4. |
| **Q5** | `cyber.widespreadGeographyRaisesLevel` | **OFF** (tunable ON → watch when many cells, one service) | MN drill stays advisory (1 service, declaration). Geography raise is optional. |
| **Q6** | `cyber.declarationOnlyLevel` | **ADVISORY** | CISA/state IT declaration with no local crowd → advisory + cause line; not watch. |
| **Q7** | `cyber.showRootAndVisibleCount` | **ON** → "3 down (1 root cause)" | Honest to both dependency and what the user sees. |

Other Da Vinci UX (not questions): gas "smell" jumps to gas/explosion entry (UNSOURCED labeled); "my systems" optional hollow + Skip; privacy box above Send ("Sends only: what, status, ~area, time"); free text off + preview before send; below-floor shows "Not enough reports to show" / roll-up line, never empty-as-OK.

### 1f. Other (Q3 lone critical, Q10, Q11, trust timing)
| Setting | Default |
|---|---|
| `cyber.loneCriticalLevel` | WATCH (D5; A8 combo still WARNING at 2 *groups* with C6 bar) |
| `cyber.mySystemsVisibility` | Authorities + family only |
| `cyber.showSingleProviderOnMap` | ON, labeled "one provider", not stacked |
| Trust credential / revocation ages | 7 d / 24 h; TEE-only allowed with warning (PhotoShare track, not cyber v1) |
| `cyber.gridDownAttackWordingCeiling` | "possible, not confirmed" |

## 2. Phone-side build list (small steps; each → tests + drills → Moto G version check)
1. **Data model + settings.** INFRA_OUTAGE, Cause enum, every §1 setting (C1–C6, #30 weights/threshold/S1, Da Vinci Q1–Q7, 9:07, officials-suspect). Warn-not-clamp. *Tests:* defaults; out-of-range warns. *Drill:* settings round-trip.
2. **2-tap report UI + Da Vinci visual spec.**
   - Tap 1: full-width "Something's down" + type glyph (padlock-over-pylon), same place as tornado; also in ⋮.
   - Tap 2: 3×3 tiles (Other = text link below). Unselected = hollow + single border; selected = solid + inverted glyph + inner double border + check; ≥96 dp.
   - Status: default DOWN (Q1); three marks only (Q2).
   - **Level cards (color-independent):** ADVISORY = text row, no border. **WATCH = hollow card, single border**, stack badge. **WARNING = solid inverted card, inner double border**, badge. Same language on map cells (single/double/solid = confidence).
   - **Status marks:** slash (down), wave (degraded), `!` (notice) — assets `ic_cyber_mark_*.xml`.
   - **Hospital:** H in rounded square — `ic_cyber_hospital.xml` (never a cross).
   - **Asset root:** `/workspace/agent-backups/Da-Vinci/bug-out-toolset-20261013/cyber-icons-v1/drawable/` (`ic_cyber_water/power/gas/cell/internet/payments/fuel/traffic_lights/hospital/my_systems.xml`, marks, `ic_cyber_stack_2/3/4plus.xml`). Mocks in `cyber-review-v1/mock_*.png`. GPS tile: add when Da Vinci delivers (not in v1 set yet).
   - Privacy box above Send; free-text preview; gas smell → explosion entry.
   - *Tests:* payload = category/cell/time-bucket only; never home cell; suspect GPS rejected; TalkBack labels. *Drills:* GPS-spoof; a11y pass; watch vs warning grayscale.
3. **On-device aggregation.** Fused C, half-life, k-floor + roll-up (C3), S1 confirm as confidence only. *Drills:* C3-a…e; 2 reporters → rolled up.
4. **Dependency map + root clustering (C1).** *Drills:* C1-a…d; Skippy substation.
5. **Stack/level engine ↔ AlertLogicTree.** C2 window, SKIPPY-CYB-1, A8 combos, C6 bar, high-threat, dial-back. *Tests:* crowd-only officials-up never pushes; grid-down pushes; **grid-down ≤ officials-up strictness** property test; self-test not required. *Drills:* MN-water (advisory + declaration); Q2/Q3; C2-a…e; C6 spoof hospital.
6. **Anti-panic + all-clear symmetry.** Spread/time bar, burst, counter-reports, no-contact=unknown. *Drills:* Sybil flood (synthetic); spoofed all-clear; silent area.
7. **Phone self-test panel** (cell, data, GPS sanity, power, 911 **info only — never auto-dial**, ATM via user tap). Corroboration *path* only. *Drill:* airplane mode.
8. **Officials-suspect → grid-down.** ≥2 suspect OR all unreachable; signed check on relayed/mesh only; direct TLS trusted. *Drills:* one conflict stays up; two flip; spoofed relayed alert; last-good pack kept.
9. **Offline guidance cache** + text-to-911 info + radio guidance. Ready.gov/CISA verbatim; UNSOURCED labeled. *Drill:* no network + min power.
10. **Comms fallbacks.** Mesh counts below SOS + rate limit; opt-in SMS; queue (`seenAt`); radio screen. *Drill:* mesh flood; SOS not starved.
11. **Server-unreachable mode.** "Feed unreachable", never all-clear. *Drill:* dead/bad relay.
12. **Official-feed sharing (C4/#32) + never-upload scope (C5).** Categories ON, photos OFF, free text never on crowd/feed paths. Life-safety paths exempt. *Drills:* C4-a…e, plus:
    - **LS-1** user taps SOS → payload carries **exact** GPS location + free text; the same-moment crowd report stays coarse cell + 10-min bucket.
    - **LS-2** text-to-911 / 911 info path is never filtered by `neverUploadFields` (exact location kept).
    - **LS-3** mesh SOS carries exact location and outranks cyber count relays.
    - **LS-4** message to own emergency contacts keeps exact location + free text; agency feed copy of the same event stays coarse, no free text.
    - **LS-5** automatic/telemetry upload containing a listed field → field dropped (schema test).
    - **LS-6** any pack/list change → visible warning + changelog + audit log entry; field still enforced until a signed pack is accepted.
    - LS-1…LS-7 assume all life-safety toggles at default ON.
    - **LT-1** `sosSendExactLocation` defaults ON; turning OFF shows a warning and logs.
    - **LT-2** `text911Info` defaults ON; turning OFF shows a warning and logs.
    - **LT-3** `meshSosExactLocation` defaults ON; turning OFF shows a warning and logs.
    - **LT-4** `emergencyContactsExactLocation` defaults ON; turning OFF shows a warning and logs.
    - **LT-5** `sealedFamilySharing` defaults ON; turning OFF shows a warning and logs.
    - **LT-6** `sendLocationToResponders` defaults ON; turning OFF shows a warning and logs.
    - **AX-1** `shareExactLocationWithAgencies` OFF (default) → agency payload has coarse cell only.
    - **AX-2** ON → agency payload carries exact location; the public/crowd copy of the same report stays coarse + 10-min bucket.
    - **AX-3** ON → agency payload still contains no device ID, account number, ransom/screen text, screenshot or free text (schema test).
    - **AX-4** toggling it (either way) → visible warning + changelog + audit entry; one-time explainer on first ON.
    - **AX-5** OFF never affects life-safety sends (SOS still carries exact location, per LS-1).
    - **LS-7** suspect GPS during SOS → SOS still sends with best-available fix, flagged "location may be wrong" (never blocked).
13. **Readiness nudges + family "I'm OK"** at WATCH+; 9:07 reporter controls on Settings.
14. **Art wiring** from `cyber-icons-v1/` (+ GPS when delivered); Da Vinci/Saxon phone screenshot review.
15. *(Later)* Trust verification Option A+C (tinkabot proposal) — not cyber v1.

**Attack/verify split (defensive testing of our app only):**
- **tinkabot:** drills/tools for steps 2–7, 10, 12; C1–C6 + privacy payload tests.
- **Skippy:** red-team report pipeline with synthetic floods, spoofed all-clear, fake relayed alert, GPS spoof, hospital spoof (C6).
- **Helios:** confidence/decay/stack math, dependency lags, push-rule + grid-down-not-stricter property tests.
- **Perseus:** coordination; review plan against §0.
- **Da Vinci / Saxon:** tiles, hollow/solid cards, screens, a11y.

## 3. Chris-only
**None for cyber v1.** C5 stays fixed read-only. Credential issuer (who holds level 4–5 roots) is the PhotoShare/TIER1 track, not this build. Everything else ships with the defaults above; Chris changes them on the phone.
