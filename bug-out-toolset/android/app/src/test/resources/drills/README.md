# BugOutToolKit drills

Each `*.json` file is one drill or a list of drills. `DrillHarnessTest` replays them against the real
FeedHealth/FeedMode, AlertThresholds, PushGate/AlertNotifier, AttackAlerts, HospitalDiversion and LaneFeed.
Run: `./gradlew testDebugUnitTest` → report in stdout and `app/build/reports/drills/drill-report.txt`.

Drill: `id`, `title`, optional `params` (AlertParams/FeedParams names, e.g. `"indepRequireBoth": true`),
optional `feeds` (`[{"id":"nws_cap","intervalMin":1,"alerting":true}]`, fresh at t=0), optional
`knownMismatch` (reason; the drill encodes the SPEC, and is reported KNOWN_MISMATCH instead of FAIL), and `steps`.

Step (time `tMin` or `tH` from start, increasing): `params`, `poll` (`{"nws_cap":"good"|"fail"}`),
`pollSeries` (`[{"feed","how","fromMin","toMin","everyMin"}]`, runs FeedMode every poll), `reports`
(`key`, `id`, `person`, `northMi`, `dtSec`, `track:[confirmed,refuted]`, `bearingDeg`, `photo:{ageMin,bearingDeg,onDevice}`,
`origin`, `signer`, `repostOf`, `hopSigners`, `keyFirstSeenMin`), `burst` (`{count,spacingSec,northMi,prefix}` new keys),
`clearReports`, `official` (`[{"level":"TOP","text","kind":"OFFICIAL"}]`), `clearOfficial`,
`hospital` (`[{hospital,status,official,key,ageMin}]`), `attack` (`start|tick|stillActive|later|dismiss|evidence|allClear:LEVEL`).

`expect`: `mode`, `level`, `push`, `groups`, `cAtLeast`, `cBelow`, `labelContains`, `warning`, `attackState`,
`attackVisible`, `attackHistoryContains`, `attackPromptsAtLeast`, `hospitalPin:{hospital,textContains,stale,hint,push}`,
`cyber:{down:[..],level}`, `paths:{protectiveness:{..},first}`.
Reports accumulate across steps. `push` = the step's combined decision went through AlertNotifier (gate checked at send time).

Feed health (default `"feedHealth":"http"`): each drill feed is a real `HttpOfficialFeed` polled through `OfficialFeeds` with a scripted
HTTP fake, so FeedHealth/FeedMode bookkeeping is the production path. `poll`/`pollSeries` `how`: `good` (200 + valid body), `fail`
(network down), `http503`, `garbage` (200, unparseable). `"feedHealth":"direct"` on a drill sets FeedHealth by hand (old path; no drill needs it today).

THRESH-3 (Chris 9:01 CT) report fields: `severity` (1-5, from the person's position in the threat's cone of influence),
`cone` (`inside|edgeInside|edgeOutside|oppositeEnd|farEnd`), `coneEdgeMi` (signed, negative = inside), `stormTrack` (`toward|away`).
App code does not read them yet; wire `applyThreat` in DrillHarnessTest to Ada's logic tree, and the drills in
25-thresh3-severity-cone.json plus D51/D54 should then report MISMATCH_RESOLVED (remove their `knownMismatch`).
