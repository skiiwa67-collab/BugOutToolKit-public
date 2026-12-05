# Open questions for Chris — Bug-Out Toolset (Ada, 2026-10-13 3:45 PM CT)
Every item: question · current proposed default · options. **[BLOCKS 0.6.15]** = code can't be finished without an answer (Ada can ship the proposed default as an adjustable setting if Chris prefers). All numbers are adjustable starting values either way. **Total: 67 questions** (Ada 62 + Perseus P2/P4/P5 + Skippy S5/S6; 11 duplicates from tinkabot/Skippy/Perseus folded in per OPEN-QUESTIONS-dedupe-perseus.md). Answered 3:45 PM: attack alerts open-ended, fast-check scales with storm speed, dam break own type, photo sharing on by default, 75 mi open-ended — follow-ups below.

## A. Storm alerts and polling
1. **[BLOCKS 0.6.15]** Fast-check formula: how fast should checks get as a storm speeds up? · Proposed: interval = time for the storm to cover a set distance, e.g. interval_min = clamp-warn(60 × `fastCheckMi` ÷ storm mph), `fastCheckMi` default 2 mi (70 mph → ~2 min, 30 mph → 4 min, 15 mph → 8 min), never longer than the normal 15 min · Options: this; fixed fraction of ETA (e.g. ETA ÷ 10); fixed steps by speed band.
   - **ANSWERED (Chris 2026-10-14 7:25 AM CT, adaptable logic, not hard walls; 0.6.15):** A1: check speed derived from the storm's actual current/max/average speed at that moment; no fixed interval. Implemented as Helios rev 2 (StormSpeed.kt): interval = 0.10×time-to-impact, fast mode caps at 120/approach mph, 1-15 min bounds warn.
2. **[BLOCKS 0.6.15]** When does fast-check mode start? · Proposed: storm ETA to you/route/stay < warning time + one normal interval (45 + 15 = 60 min), plus Skippy's "< 2 intervals" · Options: this; Skippy's rule only; any storm inside the watch area.
   - **ANSWERED (Chris 2026-10-14 7:25 AM CT, adaptable logic, not hard walls; 0.6.15):** A2: fast checking starts at the 45-minute warning (exit at 60 min, Helios rev 2).
3. **[BLOCKS 0.6.15]** "75 mi stays open-ended": what does it mean? · Proposed reading: no maximum; radius = stay hours × storm speed with 25 mi minimum, the old 150 mi becomes a warning not a limit, and "75 mi+" is just a typical value · Options: no max at all; keep 150 mi as a warn point; 75 mi minimum for outages specifically.
   - **ANSWERED (Chris 2026-10-14 7:25 AM CT, adaptable logic, not hard walls; 0.6.15):** A3 (corrected by Chris 7:30 AM CT): NO fixed minimum radius anywhere (replaces both the 25 mi minimum and the 75 mi floor). Radius from the situation (Helios final formula: max(reach, floor)). 150 mi = danger label only. Recalc when the user moves (5 mi / 30°).
4. Should a promotion vibrate/ring? · Proposed: only rank-1 tornado/flash-flood/dam-break warning on your route · Options: never; all top alerts; user choice per type.
5. Promotion buffers (2 mi route, 5 mi meet-up) and 10 min hysteresis OK? · Proposed: yes as starting values · Options: other values.
6. Opt-in single static radar frame? · Proposed: off, available as opt-in · Options: never; on.

## B. Ground reports, grid-down, confidence
7. **[BLOCKS 0.6.15]** Grid-down top alert from crowd reports: confidence 0.75 with at least 2 independent reports? · Proposed: yes (two ordinary reports = exactly 0.75, with a small tolerance) · Options: higher (0.8 / 3 reports); lower; per hazard type.
   - **ANSWERED (Chris 2026-10-14 7:25 AM CT, adaptable logic, not hard walls; 0.6.15):** A4: grid-down: 2 independent crowd reports at ≥75% fire the top alert; same source twice is not independent. **Refined 7:32/7:33 AM CT (HARD RULE):** crowd reports can push ONLY when official sources are down for that area (grid-down); when officials are up, crowd reports only support an alert and never push. Gate re-checked at send time.
8. Normal-mode top alert from crowd alone at 0.85? · Proposed: yes · Options: other value.
9. Can a single verified official (no agency confirmation) fire the grid-down top alert? Only full-tier, or also provisional (domain-email) officials? · Proposed: full-tier only · Options: any verified; none without a second report. (merges T3)
10. **[BLOCKS 0.6.15]** (Perseus P2) Can a single close, credible eyewitness (an ordinary user, not an official) fire the top alert in grid-down? · Proposed: not by default (shows "Possible – 1 ground report"); reaches top only if the user sets min reports to 1, or the report has a high track record/photo matching bearing and time · Options: yes when credibility ≥ a setting; never.
   - **ANSWERED (Chris 2026-10-14 7:25 AM CT, adaptable logic, not hard walls; 0.6.15):** A5: one eyewitness = 'possible, 1 ground report' unless strong track record (≥5 graded, (c+1)/(g+2) ≥ 0.8) or matching photo, or the user lowers the setting.
11. (Perseus P4) Confirm: "I don't see it" counter-reports can only lower crowd-only confidence, and never lower, cancel or hide an NWS or other official warning? · Proposed: yes (existing rule) · Options: —
12. Grid-down exit: timer (10 min) or N fresh radar scans in a row? · Proposed: N = 3 fresh scans · Options: timer; both.
13. Staleness: fixed minutes or learned from each feed's normal rhythm? · Proposed: learned cadence × multiplier, table as starting values · Options: fixed table.
14. Agency confirmation in app = C 0.95 and broadcast to everyone in range? · Proposed: yes · Options: lower; broadcast only to the impact polygon.
15. Track-record window 48 h (NWS surveys lag days) OK? · Proposed: yes · Options: 7 days.
16. Starter allowlist of meteorologists/chasers · Proposed: Ada drafts, Chris approves · Options: none at launch.
17. Ground-reports map color · Proposed: Da Vinci picks, colorblind- and OLED-checked · Options: Chris picks.

## C. Cause logic and attacks
18. **[BLOCKS 0.6.15]** Unknown cause: show both paths with the more protective steps first? · Proposed: yes · Options: most dangerous only; least dangerous only.
   - **ANSWERED (Chris 2026-10-14 7:25 AM CT, adaptable logic, not hard walls; 0.6.15):** A6: unknown cause shows both paths, more protective first.
19. **[BLOCKS 0.6.15]** What ends an attack alert (now open-ended)? · Proposed: an agency all-clear, OR the user dismisses it (it stays in history and comes back if new evidence arrives), OR no new evidence for a long time with a "still active?" prompt (never a silent expiry) · Options: agency all-clear only; user only; time-based prompt interval of your choice.
   - **ANSWERED (Chris 2026-10-14 7:25 AM CT, adaptable logic, not hard walls; 0.6.15):** A7: ends only on agency all-clear, user dismissal, or a 'still active?' prompt after a long quiet spell (6 h, 12 h grid-down, snooze 2 h; the prompt itself never ends it). Never silently expires.
20. Attack watch radius 1.5× the normal default when there's no official perimeter? · Proposed: 1.5× · Options: 1×; 2×; per type.
21. Should only an agency declaration be able to set the cause to attack (not an official's sighting, not crowd patterns)? And how strong is it: very strong but reversible (weight 50)? · Proposed: yes, only a declaration; weight 50, reversible · Options: declaration sets cause outright (not reversible); also allow verified officials; weaker weight. (merges Perseus P3)
22. Attack wording: without a declaration, the app never states "attack" as fact above 0.5, only "possible, not confirmed"; precautions show from 0.3. In grid-down, when officials are silent (e.g. EMP), may that 0.5 limit rise so a strong crowd pattern (all vehicles/electronics dead, no space-weather alert cached) can say "likely attack"? · Proposed: 0.5 / 0.3; grid-down limit may rise (per-mode setting), tuned by drills · Options: never relax; relax only with a verified official's report. (merges Skippy S2, Perseus P1)
23. Attack precautions (avoid targets, stay sheltered) shown at "possible" (0.3) labeled "not confirmed"? · Proposed: yes · Options: only once confirmed. (merges tinkabot T2)
24. Should an attack in one region raise the odds nearby? · Proposed: yes, small, shown, fading over time · Options: no. (merges T5)
25. "Avoid likely targets" layer: which categories (no official list found)? · Proposed: military bases, government buildings, major infrastructure, large venues; each toggles off; labeled app guidance · Options: no layer until sourced; user-built only.
26. Extra weight when you're near a likely target? · Proposed: yes, shown as "near a likely target" · Options: no. (merges Skippy S3)
27. Co-occurrence window 2 h for "several unrelated failures" · Proposed: yes · Options: other.
28. Undeclared arson: multi-front map, no attack handling unless declared? · Proposed: yes · Options: treat as attack. (merges S4)

## D. Cyber (highest priority)
29. **[BLOCKS 0.6.15 if cyber is in it]** Stacking: 2 services down = watch, 3+ = warning; water+power or hospital/911 = warning at 2? · Proposed: yes · Options: other counts.
   - **ANSWERED (Chris 2026-10-14 7:25 AM CT, adaptable logic, not hard walls; 0.6.15):** A8: 2 services down = watch, 3+ = warning; water+power or hospital/911 = warning at 2 (N4 YES). Combos are config.
30. "Service down" confidence 0.6 and service weights (water/hospital 1.0, power 0.9, cell 0.8, gas 0.7, fuel 0.6, payments/traffic lights 0.5, internet 0.4)? · Proposed: yes · Options: your weights. Option (Skippy S1): count a service as down only when reports come from at least 3 separate 1-mi areas within 10 min.
31. Minimum reports before a cell shows on the shared map (privacy floor) = 3? · Proposed: 3 · Options: 2; 5.
32. Do cyber reports go to agencies by default like photos now do? · Proposed: same as photos (on, per-report No) · Options: off by default.
33. (Skippy S5) When 911 is down, show cached alternate emergency numbers (local police/fire non-emergency, sheriff, text-to-911 where offered)? · Proposed: yes, only numbers from official local sources, cached with date; no source found yet (UNSOURCED) · Options: no; user-entered only.
34. (Skippy S6) Who builds the system-dependency map (power → cell towers → payments/fuel/traffic lights, power → water pumps)? · Proposed: Ada drafts it as rule-pack data, reviewed by tinkabot/Skippy · Options: Power Pod; Strip Electrical; other.
35. Build scope: one full day code + logic + art, which release? · Proposed: right after 0.6.15 · Options: inside 0.6.15.

## E. Sharing, privacy, consent
36. **[BLOCKS 0.6.15 if photo sharing ships]** Photo sharing is now ON by default, but the earlier rule said sharing with weather channels was opt-in, default off. What first-run wording? · Proposed: a one-time screen "Your photos help officials warn people. Shared with verified agencies: blurred area only, no faces, no address. Turn off anytime or per photo." plus a per-report No · Options: silent default; ask at first report.
   - **ANSWERED (Chris 2026-10-14 7:25 AM CT, adaptable logic, not hard walls; 0.6.15):** A9: photos ON by default with a one-time explainer: verified agencies only, area blurred, no faces, no address, per-photo off switch. Held if faces can't be blurred.
37. Text sharing with agencies: default on? · Proposed: on, same as photos · Options: off.
38. Location blur conflict: data-priority uses 0.25 mi base (widens to 0.5–1 mi in sparse areas, floor 0.25 mi); official feed and cyber use 1 km (~0.6 mi). One value? · Proposed: one setting, 0.25 mi base with sparse-area widening, officials see the same cell · Options: 1 km everywhere; separate values per audience.
   - **ANSWERED (Chris 2026-10-14 7:25 AM CT, adaptable logic, not hard walls; 0.6.15):** A12: privacy blur 0.6 mi default, toggle 0.25 mi (one value for feed, cyber, photos, ground reports).
39. (Perseus P5) Before any feed photo is shared: blur faces and license plates, strip location data, and fuzz home locations? · Proposed: yes, automatic, on-device, before upload; user sees the blurred version · Options: blur faces only; user chooses.
40. NWS User-Agent contact: your Gmail or a project address? · Proposed: a project address · Options: Gmail.
41. Location legal review for agency/law-enforcement use · Proposed: before any agency outreach · Options: later.

## F. Official feed (agencies)
42. Outreach to agencies (external action) · Proposed: wait until feed is built and you OK it · Options: now.
43. Who is responsible for alert text officials send through the app (legal)? · Proposed: needs review · Options: —
44. Who holds the agency-key-list and rule-pack signing key? · Proposed: you (P-256, offline) · Options: shared custody. (merges T1)
45. Security-expert items: agency enrollment/root keys, FirstNet/PIV interop · Proposed: defer to a real expert · Options: —

## G. Disaster types and display
46. Supporting types (outage, explosion, boil-water, active threat) as their own chips (32) or cards inside existing types (28)? · Proposed: own chips · Options: cards.
47. Ice storm: own chip or card under Winter? · Proposed: card · Options: chip.
48. Smoke/air quality promoted at AQI 151 ("Unhealthy")? · Proposed: 151 · Options: 101 (sensitive groups); 201.
49. Sinkhole pops up only on major roads (interstate/US/state highway) or your route? · Proposed: yes · Options: add county roads.
50. Drought map-only, no alert? (your call already; confirm the setting can turn alerts on) · Proposed: yes.
51. Location-based data diet starting values: coast 10 mi / below 100 ft, avalanche slope 30°, landslide 25°, volcano 60 mi, route corridor 10 mi, on-demand 72 h, cache 50 MB? · Proposed: yes · Options: your values.
52. High-profile vehicle badge at gusts 40 mph (advisory) / 50 mph (warning), from Wyoming DOT · Proposed: yes; state 511 closures override · Options: other.
53. International sources per country later? · Proposed: yes, phase later · Options: US only for now.
54. Outside the US with no weather source: show "no weather source here"? · Proposed: yes.
55. Team-guidance lines (like riot step 4) for types with no official wording (sinkhole, aircraft crash, collapse, boil-water, EMP)? · Proposed: none unless you approve each line · Options: allow.
56. NWS "Turn Around Don't Drown®" slogan: request a NOAA licence or keep omitting? · Proposed: keep omitting · Options: request.
57. Bundle PHMSA hazmat (ERG) distance tables in the app? · Proposed: yes if the licence check passes · Options: no.
58. Keyed feeds: AirNow and NASA FIRMS (free keys, stored like TomTom)? · Proposed: yes · Options: no.
59. War/terror and riot data beyond official alerts? · Proposed: none (no news/social scraping) · Options: —
60. Social sources: YouTube key (whose project?), Facebook Pages/App Review? · Proposed: skip for now, RSS only · Options: pursue.
61. Trusted weather sources list: ships only after you check it · Proposed: Ada sends the draft list for your review.

## H. Key carry-over (phone to phone)
62. Before the traffic key moves to a new phone, require a fingerprint/PIN on the old phone? · Proposed: yes, one prompt · Options: no prompt (key isn't auth-bound today).
63. Family root model (your family key certifies each phone) OK? · Proposed: yes · Options: per-phone trust only.
64. 120 s pairing timeout: a stated security exception to "no absolutes"? · Proposed: yes, starting value, warns on retry · Options: make it a free setting.

## I. 0.6.15 code items needing your OK
65. **[BLOCKS 0.6.15]** Merge the two authority tier systems into one five-tier model? · Proposed: yes · Options: keep both.
   - **ANSWERED (Chris 2026-10-14 7:25 AM CT, adaptable logic, not hard walls; 0.6.15):** A10: one five-level authority system (Guard 5, FEMA 4, State 3, Local 2, Family 1).
66. **[BLOCKS 0.6.15]** Split cause from type in code (grid/water/EMP currently all labeled "war attack"): OK to change labels users see? · Proposed: yes · Options: —
   - **ANSWERED (Chris 2026-10-14 7:25 AM CT, adaptable logic, not hard walls; 0.6.15):** A11: cause separated from type in code (grid/water/EMP by actual cause).
67. Grid-down: opt-in smaller watch area to save battery — confirm off by default, with label "Watching only N mi to save battery. Tap to widen." · Proposed: yes (Skippy spec, approved) — listed only to confirm nothing changed with "75 mi open-ended". (merges T4)

## tinkabot, 2026-10-14 7:45 AM CT
68. Storm/outage watch radius: Ada's locked 25/150 mi starting radii vs your stay-put rule (75+ mi, grows with stay-put hours × storm speed). A relay says "75 mi floor, 150 mi warning"; please confirm in writing. · Proposed: radius = max(75 mi, stay hours × storm mph + buffer); 150 mi warns, never clips; 25 mi kept only as the no-speed fallback distance · Options: keep 25/150 as radii; no floor.
69. Cyber system-dependency map (power → cell → payments/fuel/signals, power → water pumps): build it now from public CISA and utility material labeled "app guidance", or keep the dependent steps hidden until it's properly sourced? · Proposed: none chosen (your call); until then every failed system counts as unrelated, labeled "dependency check unavailable" · Options: public CISA/utility material as "app guidance"; hidden until sourced. (relates to Q34)

### Q68 / N4 / N5 ANSWERED: Chris by voice, 2026-10-14 7:24 AM CT (via Eve, recorded by tinkabot)
- A4: in grid-down, 2 independent crowd reports at 75% confidence fire the top alert. The same source twice is not independent.
- A5: one eyewitness = "possible, 1 ground report", unless the reporter has a strong track record or a matching photo, or the user lowers the setting.
- A6: when the cause is unknown, show both paths, the more protective one first.
- A7: an attack alert ends on an agency all-clear, a user dismissal, or a "still active?" prompt after a long quiet spell. It never just disappears.
- A3: 75 mi is a floor. Radius = stay time × storm speed, with a 25 mi minimum. 150 mi is a danger warning, not a limit.
- A8: cyber 2 systems = watch, 3 or more = warning. Water + power, or hospital/911, = warning at 2 (N4: YES).
- Still open: N1 (independence: separated in space OR time, vs both), N2 (extra margin on the stay-put radius), N3 (merge individual and family into L1).


### 0.6.15 open questions (Ada, 2026-10-14) — not implemented, defaults only
- N1 (tinkabot): independence = separated in space OR time (default, switch `AlertParams.indepRequireBoth`, PENDING) vs AND.
- N2: stay-put radius extra margin (`LaneStorm.stayPutBufferMi` = 0).
- N3 / Perseus Q2: individuals inside FAMILY (1) or a separate level 0?
- Perseus Q1: ATier A5 incident command -> FEMA or the running agency's level? (old data defaults to LOCAL)
- Perseus Q3: POWER_PLANT_FAILURE = nuclear only (RADIATION) or any plant (GRID_OUTAGE)? Unchanged in code.
- Perseus Q4: plate blur (no free on-device plate detector).
- Perseus Q5: lone 911/hospital outage = WARNING alone? Default no (needs 2 services).
- Hospital diversion (TODO-CHRIS): crowd reports to show the badge (default 2; 1 = "possible, 1 ground report"); stale after (default 60 min, shown amber, never hidden); can diversion ever raise the alert level (default no).
- What does "75 mi is a floor" mean now that there is no fixed minimum? (No rule coded.)
