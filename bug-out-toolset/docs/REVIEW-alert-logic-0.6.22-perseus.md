# Perseus review: ALERT-LOGIC-TREE.md + TRIAGE-perseus-0.6.19.md at c5b98bd (0.6.22, vc34), 2026-10-14 CT
Checked against Chris's rules 7:33, 9:01 and 9:07 CT, and against `AlertLogicTree.kt`. Cyber is parked.
Locations: **TREE** = `docs/ALERT-LOGIC-TREE.md`, **ALT** = `android/app/src/main/java/com/skiiwa/bugout/AlertLogicTree.kt`, **TRI** = `docs/TRIAGE-perseus-0.6.19.md`.

## A. Ambiguous logic: needs Chris (via Eve)
**A1 (HIGH). The high-threat crowd override ships OFF, but Chris answered at 9:07.**
- Where: TREE:27 and :38 ("NEEDS-CHRIS, default OFF"); ALT:34 `crowdOverrideWhileOfficialsUp = false`.
- 9:07 says the no-crowd-push rule stands *except* for high-threat events. In those, a push goes by location to people in the path, and even a zero-trust reporter showing a threat heading toward the user fires.
- Suggested: default ON. The open question for Chris is narrower: is "high-threat" defined by hazard kind (tornado, fire, threat to life or property), by severity >= 4, or by either?

**A2 (HIGH). "High-threat" is keyed on severity only, not hazard kind.**
- Where: ALT:149-150 (`sev >= highThreatMinSeverity`).
- A tornado or fire report a few miles off can score severity 2-3 by TTI and miss the override. A non-life-threatening event at sev 4 qualifies.
- Ask Chris: should kind or severity decide? Recommend: `highThreatKinds` setting (tornado, fire, wildfire, active threat, flood, explosion) **OR** sev >= 4.

**A3 (HIGH). A trusted reporter with life-threatening severity can't push alone while officials are up.**
- Where: TREE:24-29, ALT:148-152.
- 9:01 says a trusted reporter at life-threatening severity "pushes immediately, even on a single report". The code allows that only in grid-down (ALT:151), or for TIER1-verified AuthLevel >= LOCAL.
- Ask: does 9:01 apply while officials are up (a trusted citizen), or only via the 9:07 high-threat override?
- Recommend: treat as covered by A1's override once it's ON. Otherwise add `trusted && sev >= lifeThreatSev` to the officials-up branch.

**A4 (MED). Reporter severity overrides cone geometry.**
- Where: ALT:137 `(i.reportedSeverity ?: c.severity)`.
- 9:01 says severity comes from *the phone's position in the cone*. Here a reporter's number replaces position, so a report of sev 5 hits everyone in the cone, the far edge included.
- Recommend: use `min(reported, coneSeverity)` for crowd reports and the cone value for officials. Ask Chris whether the reporter's value can ever raise it.

**A5 (MED). Severity is banded by time-to-impact, not distance.**
- Where: ALT:22 (`sevBandsMin`), TREE:19.
- 9:01 names track, wind diameter and distance. TTI includes speed, so a slow storm 2 mi away can rate lower than a fast one 20 mi away.
- Ask: TTI (current), distance, or worst of both? Recommend worst of both, each band a setting.

**A6 (MED). Officials can be suppressed by cone geometry.**
- Where: ALT:146.
- An official warning whose sev is below `minAlertSev`, e.g. outside the computed cone or with a far TTI, becomes NO_ALERT or SHOW. An NWS tornado warning polygon covering the user may never push.
- Ask: should an official warning that covers the user's location always push, regardless of the tree's severity? Recommend yes (polygon contains user → PUSH_ELIGIBLE).

**A7 (MED). Grid-down blocks a zero-trust high-threat report.**
- Where: ALT:151-153; TREE:30-34.
- In grid-down, a zero-trust reporter with sev 5 gets score 5 × 0.2 = 1.0 < 3, so it's SHOW only. The officials-up override (if ON) would push the same report, so grid-down is *stricter* than officials-up. That contradicts 7:33 (ground reports become priority) and 9:07.
- Recommend: apply the high-threat override in grid-down too.

**A8 (LOW). Hospital status never pushes, even from officials.**
- Where: ALT:147 (hospital is checked before the official branch), TREE:8.
- The earlier rule was "never a *crowd* push". Ask: may an official diversion notice push? Recommend: official can push to users with an active route to that hospital; crowd never.

**A9 (LOW). The "1-5" scale vs the code's 0-5.**
- Where: ALT:137 `coerceIn(0,5)`; `minAlertSev = 2` (ALT:24).
- With this default, severity 1 never alerts. Ask: is sev 1 the "low, no danger" level that never alerts? If so, the defaults are fine; just document it.

## B. Gaps vs 9:07 (obvious: Ada decides)
- **B1 (HIGH). No "allow new reporters" settings checkbox.** There's no field in ALT/TREE (grep: none). Add an `allowNewReporters` setting. When it's off, unknown or zero-history reporters → SHOW only (high-threat override still applies, per 9:07).
- **B2 (HIGH). No path to revoke reporting rights for nonsense posters.** Add a per-reporter strike count (`nonsenseStrikesToRevoke`, setting) and a `reportingRevoked` flag. Revoked reports are dropped before the tree, and the drop is logged for audit (Authority rule: logged, not silent).
- **B3 (HIGH). No user "dial back alerts" setting.** Add `userAlertMinSeverity` (default = `minAlertSev`) and an optional quiet-crowd toggle. It is applied after the tree and **never** suppresses official or life-threat (sev >= `lifeThreatSev`) pushes. That last part is ambiguous, so confirm it with Chris in the same message as A1.
- **B4 (MED). Low-danger kinds can still SHOW as WATCH inside the watch radius.** ALT:146 returns SHOW when `insideWatchRadius`, even for `lowDangerKinds`. 9:01 says low/no-danger events never alert. Return NO_ALERT for low-danger kinds before that check.
- **B5 (MED). Caller-supplied `trust` bypasses verification.** ALT:123 `i.trust?.let { return it }`. Accept it only from the local trust store, never from a report payload, and add a test.

## C. Hardcoded absolutes (obvious: Ada decides)
- **C1.** Literal `sev >= 3` for the WATCH level at ALT:157. Fix: `AlertTreeParams.watchLevelSev` with warn.
- **C2.** `trustWeight` (ALT:29), `sevBandsMin` (ALT:22) and `lowDangerKinds` (ALT:37) have no warn hooks, so nothing flags bad edits such as a non-monotonic list or a missing level. Fix: validate on set and warn without clamping.
- **C3.** Official trust is fixed at `1.0` (ALT:122). Fix: `officialTrust` setting, default 1.0.
- **C4.** The severity ceiling is fixed by `coerceIn(0, 5)` (ALT:137, :138). The 1-5 scale is Chris's, so this is acceptable as an identity, but make it a named constant and document it.
- **C5.** TREE:15 and :19 hardcode "sin 30deg", "<=15m 5…", "score >= 3" and "trust >= 0.8" in the diagram. Fix: label them "(default, Setting X)" so the doc doesn't read as fixed rules.

## D. TRIAGE-perseus-0.6.19.md
- Matches my 0.6.19 review. #5 and #10 are correctly NEEDS-CHRIS (questions below).
- **TRI:12 (#9):** I accept TravelMode kmh and AuthLevel levels as identities, since the ETAs now use Tunables floors. I'd still flag the mode floors and `Tunables.floorMph` for a test that walk < bike < drive warns rather than blocks.
- **TRI:15 (#12):** 72 dp pill padding still needs Da Vinci's on-device check. Open.
- **TRI:18 (#15):** no unit test. Add one (cheap).
- Nothing conflicts with Chris's rules.

## Questions for Chris (plain language)
**(a) #5 Grid-down: per area or app-wide?**
When official alert feeds go quiet, the app switches to "grid-down" mode, where neighbor reports can send alerts. Right now that switch is app-wide: if feeds go down anywhere it trips everywhere, and one working feed far away can keep it off for you. Options: keep app-wide (simple, Ada's current build), or decide it per area, such as your county or a few-mile cell around you. I recommend per area, since outages are local, with app-wide kept as the fallback when your area can't be determined.

**(b) #10 Old "incident command" (A5) records: FEMA or Local?**
Older saved reports marked "A5 incident command" have to be mapped onto the new 1-5 authority scale. If incident command always means FEMA, they become level 4; if it means whatever agency is running the scene, we can't tell which, and today they drop to Local (level 2). I recommend FEMA (level 4) until you tell us otherwise. Over-trusting a real commander is safer than burying their alerts, and this also answers my earlier Q1: does the incident-command badge always mean FEMA?
