# RESOLVE: tinkabot cyber questions C1–C6 (BugOutToolKit), 2026-10-14 ~9:55 AM CT (updated ~10:00 CT)
Context: Chris started the cyber project at 9:51 CT as a minimal-input test. Parked questions are unparked; resolve them as settings with safe defaults (Perseus pointers.md:80). Source: agent-backups/Tinkabot/2026-10-14-cyber-design-review.md ("Needs Chris").
Scope: **defensive survival only**, meaning detection signals, alert levels, user actions and resilience. Nothing here describes attack methods. None of C1–C5 needed reframing.
These are suggestions, and Ada decides the Kotlin. Every number is a named Param that **warns and never clamps**, and none is hardcoded.

Rules already decided (not reopened): 2 systems = WATCH, 3+ = WARNING. Water+power or hospital/911 = WARNING at 2 (A8, `LaneFeed.criticalCombos`). Attack alerts are open-ended (A7). Unknown cause shows both paths, the more protective one first (A6). While officials are up, crowd reports only support. The grid-down exception applies. Blur is 0.6 mi with a 0.25 mi toggle (A12).

Existing code, read only on branch one-to-many: `LaneConfig.kt:18-29`: `cyberWatchAt=2`, `cyberWarningAt=3`, `criticalCombos=[{WATER,POWER},{HOSPITAL},{E911}]`, `criticalComboMinCount=2`. There's no dependency map, stack window, privacy floor or cyber upload code yet. Drill file: `test/resources/drills/50-attack-cause-cyber.json`, and `V0615Test.cyberLevels`.

---
## C1. Dependent water+power pair
**Resolution:** the outage alert level and the cyber cause evidence are separate. Water+power still sets the **outage level to WARNING at 2** (A8 is unchanged, because people lose water either way, which is the protective choice). When water loss follows power loss inside the dependency lag, it adds **no CYBER likelihood** and the stack shows "2 services down, 1 likely root (power)". The CYBER LR counts only distinct root systems (Perseus B3).
- Setting (admin/rule pack): `cyber.dependentPairAddsCyberEvidence` = **false**.
- Tunables: `cyber.dependencyMap` (pack data, edges like power→water, power→cell). `cyber.dependencyLagMin[edge]` has **no default value**: until it's sourced, every system counts as unrelated, labeled "dependency check unavailable" (Q69 fallback). `cyber.criticalComboAlertLevel` = WARNING.
- Rationale: an ordinary storm outage that drops water pressure must still warn people about water, but it must not be labeled "possible cyber". This keeps A8 and Tinkabot conflict #5 both intact. With the map unsourced, the default leans toward over-counting cyber evidence. That's acceptable because attack wording is capped at 0.5 without a declaration.
- Drills: C1-a storm power outage, then water down 30 min later, map loaded → WARNING, cause WEATHER_GRID, cyber LR unchanged. C1-b the same with the map unavailable → WARNING, "dependency check unavailable", both paths shown, protective first. C1-c water down first with power fine → WARNING plus cyber evidence. C1-d invalid lag edit (negative) → warns and keeps the value.

## C2. Stack window
**Resolution:** a sliding window anchored on the **latest** failure's `seenAt`, default **6 h**. Ending a stack follows A7: an all-clear, a dismissal, or a "still active?" prompt. A stack never silently decays away.
- Setting (user advanced / admin): `cyber.stackWindowH` = 6, anchor `cyber.stackWindowAnchor` = LATEST (option FIRST).
- Tunables: `cyber.serviceDownWindowMin` = 10 (confirmation of one service, kept separate per Perseus A3). `cyber.stackStillActivePromptH` = 6 (12 in grid-down). A "my service is back" tap shrinks the stack (restoration evidence, crowd only). Queued reports use `seenAt`, not `sentAt`, and pre-outage `seenAt` is exempt from the burst rule.
- Rationale: a real cascade (power, then cell after backup batteries drain at roughly 4–8 h, then fuel and payments) fits in 6 h but not in 2 h. A longer window is the protective direction, and the false alarms it adds are limited by the dependency rule in C1.
- Drills: C2-a power at t0, cell at t+5h, fuel at t+5.5h → WARNING. C2-b the same with the window set to 2 h → WATCH only, plus a warning that the setting is below the guidance. C2-c a 6 h quiet spell → "still active?" prompt, no silent drop. C2-d 200 queued reports flushed at reconnect with old `seenAt` → no burst collapse and no fresh spike. C2-e an edit to 0 h → warns, not clamped.

## C3. Below the privacy floor
**Resolution:** **roll up, never hide.** A cell under the k-floor merges into the next coarser area (county or region summary) and is labeled "possible, unconfirmed · N reports in [county]". The reporter's own phone always shows their report locally.
- Setting (admin): `cyber.belowFloorBehavior` = ROLL_UP (option HIDE, warns that it breaks §12.5).
- Tunables: `cyber.minReportsToShowCell` = 3 (per service **and** per time bucket). `cyber.rollupLevels` = [cell, county, region]. `privacy.reportTimeRoundMin` = 5. `privacy.ruralCoarsenByPopulation` = on. Home cells are never offered as a report location.
- Rationale: this satisfies both §12.5 (reports that miss the bar still show) and privacy (a single farm can't be singled out). Corroboration affects confidence only, never visibility.
- Drills: C3-a 1 report in a rural cell → no cell shown, county line "1 report, possible", own phone shows it. C3-b 3 reports → cell shown. C3-c 2 reports in each of 3 adjacent cells → county shows 6, cells hidden. C3-d time plus cell can't isolate a single report (rounding applied). C3-e setting HIDE → warning shown, behavior follows the setting.

## C4. Cyber reports to the official feed / photos
**Resolution:** cyber **category reports** (service tiles, "since", coarse cell) go to verified agencies **ON by default**, with a per-report No, the same as photos (A9). **Photos attached to cyber reports default OFF.** Screens can show account data, ransom notes or other personal details, and the app doesn't relay ransom text.
- Settings (user): `cyber.shareCategoriesWithAgencies` = ON. `cyber.sharePhotosWithAgencies` = **OFF** (when on, the PhotoShare face-blur, location-strip and hold rules still apply, and a "screens may show account info" confirm is shown). Free text never goes to the public map.
- Tunables: per-report off switch. A one-time explainer reuses the A9 wording.
- Rationale: agencies get counts and categories, which are the useful defensive signal. The Minnesota case showed the official path is primary for attacks on control systems, and photos add privacy risk with little detection value. Merges Ada Q32 / CYBER-Q5 / Perseus D1.
- Drills: C4-a a default report uploads categories only, with no photo. C4-b a user attaches a photo with the photo setting OFF → kept on device, notice shown. C4-c photo setting ON with a face → blurred or held per PhotoShare. C4-d per-report No → nothing uploaded. C4-e the upload payload contains no free text, device ID or screenshot text.

## C5. Privacy "never upload" rules: **CLOSED without Chris**
**Status:** CLOSED. Ada + Perseus set the never-upload list as a **fixed, read-only product rule (no toggle)** for the five fixed fields; exact location moved to user toggles (below), shown read-only in Settings as "not available in this version" (Perseus SPEC §1 row C5, `privacy.neverUpload`; Eve relay ~9:58 CT).
**Resolution:** treat them as **fixed product rules for this version**, worded as "not available in this version" rather than as absolutes. Uploads never contain: device or hardware IDs, account or ISP or bank numbers, ransom or screen text, screenshots, free text, or exact location (cell computed on device). They live in a reviewed `privacy.neverUploadFields` list in the signed rule pack. A pack change is a code-review event, not a user toggle.
- **Final names (Ada, ~9:56 CT; Chris rule: a fixed "no" that could hurt someone becomes a user toggle):**
  - **FIXED** for automatic, crowd, telemetry and agency uploads: device IDs, account numbers, ransom/screen text, screenshots, free text. Any change warns and is logged. They never leave, even with every toggle ON.
  - **User toggles, default ON** (send exact location and text; turning OFF shows a warning): `sosSendExactLocation`, `text911Info`, `meshSosExactLocation`, `emergencyContactsExactLocation`, `sealedFamilySharing`, `sendLocationToResponders`.
  - **User toggle, default OFF:** `shareExactLocationWithAgencies` (OFF = blurred cell only).
  - Exact location is no longer on the fixed list: crowd reports and telemetry stay coarse (cell + bucket) by design; life-safety paths are governed by the toggles above. A blanket location block anywhere is a bug.
- Setting: none for users. Admin/pack: `privacy.neverUploadFields` (signed, versioned). Any attempt to widen it raises a visible warning and a changelog entry.
- Rationale: Chris's "no absolutes" rule is about adjustable thresholds, and this is a data-minimization boundary. A user toggle could leak bystanders' or employers' data during an attack, when phishing and impersonation are most likely. Keeping it as signed pack data honors "no hardcoded numbers" without making it a user switch.
- Drills: C5-a every field in the list is absent from serialized uploads (schema test). C5-b a pack that removes a field → load warning plus a changelog line, and the field is still dropped until a signed pack is accepted. C5-c a mesh/SMS fallback payload obeys the same list. Ada's LS-1…LS-7 and AX-1…AX-5 (PLAN step 12) are not duplicated. Complementary tinkabot drills (DrillCyberTest): C5-T1…T7 one per toggle, default and non-default value, and a warning when a default-ON toggle is turned OFF (`shareExactLocationWithAgencies` warning is AX-4). C5-FX with all seven toggles ON, none of the five fixed fields appears in any crowd/telemetry/agency payload. C5-T0 toggles are user settings, not pack data, and survive a pack reload.

---
## C6. Hospital/911 critical escalation: higher independent-report bar
From the review (agent-backups/Tinkabot/2026-10-14-cyber-design-review.md, "Needs Chris" C6). Folded in as a setting, **no Chris ask**.
**Resolution:** a hospital or 911 tile only counts toward a critical combo (WARNING at 2) when it has more **independent reporter groups** than other services need, because these tiles are cheap to spoof and "911 busy" is often just call volume. Below that bar the tile still shows and still counts toward the ordinary 2 = WATCH / 3+ = WARNING stack, but it doesn't unlock the critical-combo jump. An official/utility feed or the phone's own failed-911 device signal meets the bar alone. The lone-critical rule (`cyber.loneCriticalLevel = WATCH`, Perseus 1) and the high-threat override are unchanged.
- Setting (admin/rule pack): `cyber.criticalMinIndependentGroups` = **3** for HOSPITAL and E911 (other services use `cyber.serviceMinIndependentGroups` = 1 / existing confidence 0.6). Warns below 2 or above 10, never clamps.
- Tunables: `cyber.criticalAttestedOnlyWeight` = ON (unattested keys get lone weight on critical tiles); a per-tile burst detector as well as per-area.
- Rationale: it's the protective direction against a cheap-phone spoof flood, it costs little real signal (true hospital/911 failures also show up in official feeds and device signals), and it never hides a report.
- Drills: C6-a 2 crowd groups on E911 + 1 on CELL → WATCH (not WARNING). C6-b 3 groups on E911 + CELL → WARNING. C6-c 1 group on HOSPITAL + an official hospital notice + CELL → WARNING. C6-d a burst of new keys on E911 collapses to 1 group. C6-e setting edited to 1 → warns, kept.

## SKIPPY-CYB-1 (from Perseus): crowd-only water/power
Defined in `bug-out-toolset/docs/SPEC-cyber-attack-v1-perseus.md` (commit 742af15), §1 row SKIPPY-CYB-1 (= CYBER-QUESTIONS Q2; Skippy #2), adopted as written:
- While officials are up, crowd-only water/power shows **WATCH** on the map and the in-app strip, **never a push** (`cyber.crowdOnlyMaxLevelOfficialsUp` = WATCH).
- It upgrades to **WARNING + push** only on (a) grid-down / officials can't alert; (b) corroboration from the phone's own signal check, a utility notice or an official feed; or (c) the 9:07 high-threat heading-at-user override (life/property).
- All thresholds are tunable (warn, never clamp).

## CHRIS-ONLY (minimal)
- **None.** C5 is closed without Chris (above). C1–C4 and C6 are settings with safe defaults.
- Related but outside C1–C6: the dependency-map *source* (Q34/Q69) needs real-world utility/CISA material, not a decision. Agency legal review (Q41/Q43) is unchanged.

## Overlaps
- **Ada numbering (settled):** Ada **#30 = service-down confidence/weights** (`cyber.serviceDownConfidence` 0.6, `cyber.serviceWeights`, Skippy S1 spread as a modifier, not a gate), **not agencies**. Agencies = **#32 / C4**. Source: Perseus SPEC §1 and §7 item 1 (742af15).
- **Perseus's five** (REVIEW-cyber-attack-perseus.md §D): D1 agencies by default = **C4** (#32). D2 provider-specific outages, D3 SMS fallback, D4 readiness prompts and D5 lone critical service are not C1–C5. D5 touches C1's critical-combo rule (code: `criticalComboMinCount=2`, so a lone 911 = no WARNING).
- **Ada's #30** (service-down confidence 0.6 and weights, plus Skippy S1's 3 cells / 10 min): overlaps **C2** (`serviceDownWindowMin` vs `stackWindowH`, kept separate) and C3 (corroboration = confidence only).
- **SKIPPY-CYB-1:** now defined (section above, Perseus SPEC 742af15). Overlaps C1 (water/power) and C3 (corroboration affects confidence and push eligibility, never visibility).
- CYBER-QUESTIONS-FOR-CHRIS.md maps: Q1 = C1, Q7 = C2, Q6 = C3, Q5 = C4, Q8 = C5. C6 (hospital/911 spoof bar) is folded in above as a setting; adjacent to C1 and Perseus D5 / Perseus 1.
