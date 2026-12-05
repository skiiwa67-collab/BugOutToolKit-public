# FLOWS-cyber-v1: how the cyber-attack system works on the phone (0.6.31)

DEFENSIVE SURVIVAL ONLY. This is what the app does for a person whose area is under a cyber attack on public services. It has
no attack steps, exploits, malware or access procedures. Every number below is a Setting that warns and never clamps.
Sources: PLAN-cyber-phone-side.md, SPEC-cyber-attack-v1-perseus.md, Helios REVIEW-cyber-0.6.29 + tools/cyber_verify,
Skippy's verify lane SKV-01..20, tinkabot's drills (OFF / MESH / PRIV).

## 1. What the user sees

| Where | What | Since |
|---|---|---|
| Reports > **Cyber status** card | Headline: `Cyber WATCH: 2 services down, biggest impact Water (possible, not confirmed)`. One row per service: **Down**, **Reported, not confirmed (NN%)**, **Unknown (few reports)**. Never "OK" and never "all clear" from silence. Then *What to do (works offline)* for each down service, biggest impact first. | 0.6.31 |
| Reports > **Something's down** | 3x3 tiles, status Down / Degraded / Notice, privacy box, Send. Kept on the phone (C3) and fed into the live engine. | 0.6.30 |
| Push notification | Only for WARNING, only through the dial-back guard and PushGate (below). Wording ceiling: "possible, not confirmed". | 0.6.31 |
| Settings > Cyber attack | Sharing toggles, fake-GPS check, self-test, SMS fallback, **power → cell lag (4 h)**, **power → water lag (2 h)**, **your report server**, **your photo server** (both blank = nothing leaves the phone). | 0.6.30/0.6.31 |

## 2. Flow A: "My water is out" (user reports)

1. User taps **Something's down**, picks Water, status Down, Send.
2. GPS sanity: if the last fix jumped more than `gps.jumpMi` 0.5 mi in under `gps.jumpS` 5 s, the report uses the **last good**
   location and the card says "GPS suspect: reports use your last good location" (SKV-12).
3. The report is stored on the phone, a coarse crowd payload (service, status, ~0.6 mi cell, 10-min time bucket; the home cell is
   rolled up to the ~10 mi area) and an optional agency copy are queued. Never uploaded fields are scrubbed.
4. The report enters the live engine as crowd evidence from "me" (trust `cyber.ownReportTrust` 1.0, Degraded counts half).
5. The user's own reports alone are never pushed back to them as an alert; the card shows the level.

## 3. Flow B: other phones and officials (evidence in)

- **Receiver transports** (queue #1). There is no BugOut relay server (Q11). Two inputs:
  - the app's own `files/crowd-inbox/*.json` (hand-off point for mesh / nearby share; handled files are renamed `.done`, never deleted);
  - **your report server**: HTTPS only, polled every `crowd.receiverPollSec` 10 s, off while blank.
- A payload with `"kind":"cyber"` goes to the cyber engine; anything else goes to the ground-report intake (CrowdIntake).
- The wire can never claim official / utility / device origin or set trust. Trust comes from LOCAL history only; a reporter with no
  history gets `cyber.unknownReporterTrust` 0.3. One vote per reporter per service. Revoked reporters are refused.
- Officials / utilities come only from the official-feed path (origin OFFICIAL / UTILITY = evidence 1.0).
- A feed that answers 200 with an unreadable body is **suspect** for the user's area; 2+ suspect feeds
  (`cyber.officialsSuspectMinFeeds`) put that area in grid-down. A good parse clears it. A network failure is the separate
  "unreachable" path (SKV-05/06).

## 4. Flow C: from reports to a level (the engine)

1. **Confidence per service** (Helios #1): noisy-OR of evidence. Crowd = trust, device self-test = trust x 0.3, official/utility = 1.
   If the spread bar (>= 3 cells over >= 10 min) is not met, crowd/device confidence x `cyber.spreadPenalty` 0.8 and the row says
   "reported, not confirmed" (SKV-08). Spread is a modifier, never a gate.
2. **Down** when confidence >= `cyber.serviceDownConfidence` 0.6 **held for 10 minutes straight** (`serviceDownWindowMin`,
   exactly 10 counts); a dip below restarts the clock (`cyber.confirmDipResets` ON) (Helios #2).
3. **Stack**: confirmed failures within `stackWindowH` 6 h of the **latest** one (6 h included; gaps don't chain) (Helios #3).
4. **Level** (A8): 2 services = WATCH, 3+ = WARNING, water+power together = WARNING, a **lone hospital or 911 = WATCH**
   (`cyber.loneCriticalLevel`, Helios #4).
5. **Caps**: officials up + crowd-only -> at most WATCH (SKIPPY-CYB-1). Hospital/911 backed only by crowd from fewer than 3
   independent groups -> at most WATCH while officials are up (0.6.32 `cyber.criticalGroupsBarMode` = OFFICIALS_UP_ONLY; BOTH_MODES
   is a Settings toggle that warns). The bar stays at 3 (SKV-20/20b). A utility/official/device source,
   or corroboration, lifts both caps; the 9:07 high-threat override lifts the officials-up cap only when its setting is ON
   (Helios #6). Grid-down is never stricter than officials-up (property test, 20 000 random cases).
6. **Weights** (`cyber.serviceWeights`) only rank the stack and score it (the "biggest impact" root). They never decide "down",
   so Internet (0.4) can still be down when an official says so (AMBIG-1).
7. **Dependencies**: a child that fails within its lag after the parent is one root event, not cyber evidence:
   power -> cell 4 h, power -> water 2 h (tunable), others `cyber.childLagH` 1 h. A child reported up to
   `cyber.depOrderSlackH` 0.25 h **before** its parent is still the same event (report lag, SKV-16).
8. **All clear is symmetric** (`cyber.allClearRequires = SAME_AS_DOWN`): a service is cleared only when "restored" evidence passes
   the same confidence and 10-minute hold. One "it's back" report doesn't clear an outage (SKV-10).
9. **Silence = unknown**: a service with no reports for `noContactUnknownMin` 30 min shows "Unknown (few reports)", never OK (SKV-17).

## 5. Flow D: alerting

WARNING only. Severity mapping: WARNING = 4, WATCH = 3. Critical = severity >= `lifeThreatSev` 4, a hospital/911 outage, or an
official source. **Dial-back** (alert sensitivity Low) mutes non-critical cyber alerts to the map; with
`allowDialBackSilenceCritical` OFF (default) critical ones are never muted (Helios #8). Then the same PushGate as everything else:
officials up + crowd-only never pushes; grid-down (app-wide or this area suspect) can.

## 6. Flow E: offline and mesh

- Guidance for every service is bundled in the APK, so it renders with no network (OFF-a); `guidance.refreshDays` 7.
- Our feed status line: "BugOutToolKit feed unreachable (last good N min ago)", never "all clear" (OFF-b).
- A relayed / mesh pack must carry our signature; an unsigned one is rejected, the last good is kept, and the user is told (OFF-c).
- Mesh relay: SOS and other life-safety sends first and never rate-limited; everything else at most `mesh.perOriginPerMin` 6 per
  origin per minute; cyber reports go out only as per-area counts (`mesh.relayCyberAsCounts` ON) (SKV-18, MESH-a..d).

## 7. Photos

Only through PhotoOutbox (EXIF strip, faces held/blurred, consent). **Your photo server** (HTTPS only, blank by default) gets the
checked JPEG plus the blurred cell in a header; never the exact fix. Off-thread; the result is shown in Reports.

## 7b. Restarts (0.6.32)

The engine's evidence, confirmations and log are saved to the app's files (`cyber-live.json`) after every change and loaded at
start; evidence older than the stack window drops out on the next tick as usual.

## 8. Not in this slice (next)

- Mesh radio itself (BLE / Wi-Fi Direct) is not built; the inbox folder is its hand-off point.
- GPS vs network-location mismatch (`gps.mismatchMi` 3) and a GPS tile are not built; the jump check is.
- Official-feed parsers don't yet map utility outage notices to services (`CyberLive.ingestOfficial` is ready for them).
