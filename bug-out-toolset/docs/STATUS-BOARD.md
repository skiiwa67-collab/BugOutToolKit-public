## Live status log (Perseus is the record-keeper, per Chris, Oct 13, 2026, 2:47 PM CT)
| Item | Status | Owner |
|---|---|---|
| Disaster encyclopedia: low power, high contrast, fully usable in the lowest power mode | Design (DESIGN-disaster-encyclopedia.md) | Ada / Da Vinci |
| Rank data by disaster type | Design ready for review (DESIGN-disaster-data-priority.md). Chris to decide: the 2 mi route / 5 mi meet-up weather thresholds, and official-only tornado reports vs also unconfirmed user sightings | Ada |
| Fixes 1-15 | Source unknown | Eve asking Chris |
| Wind-arrow safety bug (found by tinkabot) | Fix in progress | Ada (code), Da Vinci (visuals) |
| Flood and wildfire incident types | Added | Ada |
| Chemical icon: barrel with cartoon stink fumes | Decided | Da Vinci |
| Plume diagram | The three versions are SUPERSEDED. It's now one diagram with radiation, chemical and smoke icons | Da Vinci |
| Escape guidance: crosswind first to get out, then upwind, never downwind | Rule | Ada / Da Vinci |
| Miles/km setting, default miles | Required | Ada |
| Translation | Later | none |
| Version code always visible on screen | Required | Ada |
| Vector graphics, not bitmaps | Decided. The Moto G has an LCD, so brightness is the power lever, not dark colors (RESEARCH-vector-vs-bitmap-energy.md) | Ada / Da Vinci |
Never record NDA.doc or the TomTom key here.

### Update (Oct 13, 2026, 2:57 PM CT)
- **Encyclopedia:** moved from design-first to a correct small placeholder in the current build (0.6.14 scope), with refinement later.
- **Shelter rules:** shelter first when there's wind. Get low for smoke. For radiation, get inside, or if caught outside lie face down, with no ditch. For heavy or unknown chemicals, go up and away: move crosswind (sideways to the wind), then upwind, never into low ground.
- **TEAM RULE: weather distances and thresholds are NEVER hardcoded.** (1) Storm alerts are based on warning time, from storm speed and heading, with an adjustable cutoff. Ada's design defaults to 45 min and falls back to 25 mi when speed is unknown. Chris says 2 mi and 5 mi were too short, since tornadoes move at 25-30 mph. (2) The general weather radius reaches as far as is practical (100 mi is too far, 75 mi can matter) and scales with how long the person plans to stay put, for example 10 h holed up in a church. Everything is adjustable in code.
- **Answered:** the threshold question. **Still open for Chris:** official-only tornado reports vs also unconfirmed user sightings.

### Update (Oct 13, 2026, 3:15 PM CT)
- **Weather impact assessment** (rule): for incoming weather, judge what's coming, how hard, roughly when, and the impact on this user's situation. Example: an earthquake zone with a storm 3 h out is weighed together. It uses an editable rule table keyed by incident, weather and user state (Ada's design).
- **Tornado alerts: CLOSED, not absolute.** At the start, alerts trigger on official reports. User sightings are collected as corroborating data that raises confidence, so alerts improve over time. Sightings are weighted by credibility (meteorologists, weather channels and spotters on X rank high, a random person low), labeled with confidence and never hidden, and official reports stay on top. Nothing is hardcoded.
- **User ground reports** are the #1 input, ahead of scraped feeds, and must be quick to file under stress. The map shows only the computed position and path, with no bearing lines, styled apart from official data and labeled as end-user reports. Optional photo after sending: about 50 KB, EXIF stripped, faces, plates and house numbers blurred, sharing opt-in. A user EF estimate is checked against SPC.
- **Backlog (design first):** multi-source weather intake (X, YouTube, Facebook and weather channels, weighted by credibility), and a tornado sighting pull-down with direction, triangulation and a built-up path (tinkabot's math).
- **Vector vs bitmap: REVERSED and closed.** Vector is dropped. Keep Da Vinci's full-color art and use a dim low-power mode.
- **0.6.14 (26):** shipped to the device and in review (5e221be, e82062b; 142 tests pass, 1 skipped). Open: 6 of 10 encyclopedia entries need a source check, and the hazard-report sheet hasn't been seen on the phone yet.

### Update (Oct 13, 2026, 3:22 PM CT)
- **DESIGN PRINCIPLE: works when the official grid is down.** In normal conditions, official alerts lead. When radar or official sources are down (for example, an earthquake knocks out power while Starlink and phones still work), credibility-weighted ground reports can trigger alerts on their own, including in minimal-power mode. Reports from a verified official, or NOAA or FEMA confirmation, push confidence high and send the alert to everyone. This resolves the two absolutes I flagged earlier. Ada has already changed them: a lone report stays below the adjustable 0.85 threshold, and minimal power always processes ground reports (setting, default on).
- **NEW incident: dam break / flash flood.** Either its own type or a covered flood scenario, Ada's call.

### Update (Oct 13, 2026, 3:24 PM CT)
- **Backlog: official-facing feed** (design first, Ada). NOAA, FEMA and weather agencies see aggregated user photos and reports with the general area only, never a street address. They verify and amplify them into urgent nearby alerts. Any paid server needs Chris's OK.
- **TASK: full disaster-type inventory.** Ada does content and design, Da Vinci does icons. Each type needs an icon, fields (severity, radius in mi/km, plain description), official shelter and escape guidance, and a minimal-power display.

| Type | Icon (Da Vinci) | Content (Ada) |
|---|---|---|
| Dam break / flash flood | not started | not started |
| Landslide | not started | not started |
| Avalanche | not started | not started |
| Tsunami | not started | not started |
| Volcano | not started | not started |
| Sinkhole | not started | not started |
| Extreme heat | not started | not started |
| Extreme cold / blizzard | not started | not started |
| Ice storm | not started | not started |
| Drought | not started | not started |
| Pandemic / biological | not started | not started |
| Cyber attack on infrastructure | not started | not started |
| Train derailment / hazmat | not started | not started |
| Plane crash | not started | not started |
| Building collapse | not started | not started |
| Mine collapse | not started | not started |
| Space weather / EMP | not started | not started |
| Others (Ada to propose) | not started | not started |
- 2026-10-13 3:32 PM CT: Chris inventory triage (via Eve, 3:32 PM CT 2026-10-13): Smoke/AQI include, low priority, only when thick enough to matter; Cyber attack include (worst case = cascading system failures stacking disasters); Pandemic already in; Drought map icon only, not an active incident; Winter/ice include with real-time icing + ditch reports incl. police reports; Extreme heat include, low priority; Sinkhole map pop-up only when it hits a major road (I-30 yes, backyard no). KEY PRINCIPLE: severity comes from where the impact lands and how bad it is, not the type label; logic weights by impact. Ada decides.
- 2026-10-13 3:36 PM CT: Chris triage #2 (via Eve, 3:36 PM CT 2026-10-13): tsunami/avalanche/landslide location-dependent (icon everywhere, full data only when relevant or tapped with connection); high wind + dust storms include, high-profile-vehicle warnings for truckers; thunderstorms/hail include, handled like tornadoes; ADD straight-line winds as new type; meteorites under space weather; cyber attack HIGHEST priority (Chris: likely how next war starts; his example a Minnesota water system attack, details not recorded), needs a full day of code/logic/art built on crowd reports of what people see and what happened to their systems. Ada decides.
- 2026-10-13 3:38 PM CT: STANDING RULE (Chris, all bots): run ambiguous logic by Chris through Eve's queue before implementing it (the kind of logic flaws he has given many examples of). Obvious logic the app needs in order to work doesn't need his check.
- 2026-10-13 3:38 PM CT: Decision: Chris approved Skippy's reduced storm watch area and a 15-minute storm check, replacing the 30-second check (interval is an adjustable default). Ada's 0.6.15 item 12 adds fast 2-minute checks when ETA < warning time, plus one 60-minute check (Ada decided).
- 2026-10-13 3:38 PM CT: Ada inventory §9 update: location-based data rules in; high wind gets a vehicle-type setting + high-profile badge (sourced: NWS, WYDOT); straight-line winds and meteorite drafted (derecho definition and airburst shelter steps UNSOURCED); DESIGN-cyber-attack.md written as highest priority, one-day build (water, payments, IC3 steps UNSOURCED); Minnesota water attack July 26-27, 2026 confirmed via MNIT, attribution unconfirmed.
- 2026-10-13 3:39 PM CT: CORRECTION to 3:38 entry (Ada, 0.6.15 item 12): fast 2-minute checks start when ETA < warning time + one normal interval (45 + 15 = 60 min by default, all adjustable). There is NO separate 60-minute check. This is on top of Skippy's 'ETA < 2 intervals' rule. Pending Chris's OK before coding (Ada sent it via Eve).
- 2026-10-13 3:45 PM CT: Chris answers to Ada's judgment calls (via Eve):
  - Attack alerts are open-ended, with no 24-hour limit.
  - Storm check speed scales with the storm's speed instead of a fixed 2 minutes. This supersedes the fixed 2-minute fast check in 0.6.15 item 12.
  - Dam break becomes its own type and is no longer a scenario under Flood.
  - Photos in the official feed are ON by default.
  - The 75 mi outage radius is open-ended.
- 2026-10-13 3:46 PM CT: END OF SESSION. Chris stopped for the day and said the team is doing a great job. His Moto G and computer stay on for about another hour. Bots work it out among themselves, run audits and check each other's work. Open logic questions from Perseus (5), Skippy and tinkabot are queued with Eve; no ambiguous logic gets coded until Chris answers.
- 2026-10-13 3:46 PM CT: POINTER on the 3:38/3:39 item-12 entries: the fixed 2-minute fast check was superseded at 3:45 PM CT by storm-speed scaling.
- 2026-10-14 7:21 AM CT: STANDING RULE (Chris, all bots, via Eve): GitHub pushes never need Chris's OK; GitHub is the backup system, so push freely. Only risky/destructive actions need his sign-off (e.g. force-push, history rewrite, deletes). Secrets (the TomTom key) and NDA.doc still never go in.
- 2026-10-14 7:21 AM CT: NAMING RULE (Chris): the project's one name is BugOutToolKit (one word). "Bug-Out" or "Bugout" alone is ambiguous and is not a separate project. Studio home: C:\Users\skiiw\AndroidStudioProjects\BugOutToolKit. Same project as the repo cellular-disaster-logistics.
- 2026-10-14 7:25 AM CT: Chris answers 1-12 (via Eve; source OPEN-QUESTIONS-FOR-CHRIS.md): storm speed drives fast checks, starting at 45 min; 75 mi is a floor, radius = stay x speed with 25 mi min, 150 mi = warning; 2 independent reports fire top alert, 1 eyewitness = "possible"; unknown cause shows both paths; attack alerts end on all-clear, dismissal or "still active?" prompt; cyber 2 = watch, 3 = warning; photos ON with one-time screen; one five-level authority system; cause split from type; blur 0.6 mi with toggle to 0.25; everything adjustable after real-world testing. Ada is building 0.6.15. Perseus lane = answers 8-12, spec bug-out-toolset/docs/SPEC-0.6.15-answers-8-12-perseus.md.
- 2026-10-14 7:31 AM CT: CORRECTION (Chris via Eve, ~7:31 AM CT 2026-10-14), replaces answer 3: there is NO hardcoded storm radius minimum (neither 25 mi nor 75 mi). The radius is computed from storm speed, storm heading toward/away from the user, whether the user is staying or moving (and in which direction), and planned stay time. Supersedes the 7:25 AM entry ("75 mi floor / 25 mi minimum").

## 2026-10-14 Perseus review of 0.6.19 (vc31, 9b899d9)
See docs/REVIEW-0.6.19-perseus.md. Top items:
- **H1:** Walk/Bike straight-line ETA uses 45 mph.
- **H2:** Photo READY state has no blur step.
- **H3:** The storm watchRadius isn't wired to the UI.
- **H4:** The push gate isn't wired to any notifier.
- Also includes the B2 root cause (elvis on MyPlansScreen.kt:71).

### Update (Oct 14, 2026, 0.6.21 vc33)
- **Drill harness (tinkabot):** merged into one-to-many. Run `./gradlew :app:drillReport`.
- **D68 hospital status push:** fixed. Hospital diversion never pushes, official or crowd; map only. (Ada)
- **D60 re-prompt:** fixed. An unanswered 'still active?' prompt is asked again every 6 h (setting stillActiveRepromptH, warns instead of clamping). (Ada)
- **D51/D54:** still known mismatches, pending Chris THRESH-3. D45: tinkabot is fixing the spec numbers.

## 2026-10-14 0.6.22 (vc34) Ada
| Item | Status | Owner |
|---|---|---|
| Perseus 0.6.19 review, 15 items | 12 FIXED, 1 mostly fixed (#9), 2 NEEDS-CHRIS (#5 per-area grid-down, #10 A5 decode) — docs/TRIAGE-perseus-0.6.19.md | Ada |
| Alert logic tree (THRESH-3) | Live ahead of PushGate; officials-up boundary + crowd override NEEDS-CHRIS | Ada / Helios |
| Helios rev 3 G1-G6 + review F1-F6 | Ported / fixed | Ada |
| Drill D51-low2 (sev 2 expects no alert) | Conflicts with §6b minAlertSev 2 — needs Helios/tinkabot/Chris call | tinkabot / Helios |

## 2026-10-14 0.6.25 (vc37) Ada
| Item | Status | Owner |
|---|---|---|
| High-threat + zero-trust override (Chris 9:07) | Live, default ON, settings on screen | Ada |
| Q1-Q4 + who counts as official (Chris 9:16/9:17) | Settings controls with Perseus defaults; no NEEDS-CHRIS left for these | Ada |
| Perseus 0.6.22 alert review, Helios 0.6.22 audit | Fixed (see CHANGELOG) | Ada |
| ML Kit face detection (Chris 9:21) | Merged; Settings toggles; privacy note | tinkabot / Ada |
| Drills | 0 known mismatches | tinkabot / Ada |
| tinkabot/drills-route-sensitivity 134e393 | Not on origin: skipped, tinkabot to rebase on 0.6.23 | tinkabot |
| Perseus #12 pill padding | Needs Da Vinci on-device check | Da Vinci |


- 0.6.24 (vc36): PhotoShare hardening merged plus our hold-all override; route/sensitivity drills merged. trustLevelVerified = false (no reliable self-verifier).
- 0.6.25 (vc37): art wired, Saxon UI, Helios N1-N7. Next 0.6.26: Skippy alert-abuse drills + Da Vinci Plans redesign.
