# Bug-Out Toolset (Android) changelog

Native Kotlin + Jetpack Compose + MapLibre. Debug builds are sideloaded to Chris's Moto G only; never published to Play.
Format: version (versionCode), commit on `one-to-many`.

## 0.6.37 (vc49): fix for the live Razr test
- The bond/discovery listener and the RFCOMM receiver are app-scoped now, so they keep listening while system dialogs pause the screen. Bond state is re-read on every resume.
- Already-paired devices are listed at the top when the screen opens, without scanning. A newly paired device is auto-picked as the send target.
- The share intent result is logged. If the system Bluetooth share target can't be resolved, the log says so and the chooser opens instead.
- New top-level "Bluetooth pair & test" entry in the ⋮ menu.

## 0.6.36 (vc48): send app over Bluetooth (first two-phone test)
- New "Bluetooth pair & test" screen, reachable from Radio diagnostics and from Settings › Radios:
  - Make this phone discoverable (300 s).
  - Classic scan showing names and paired state. Quick Share (0xFE2C) adverts are ignored.
  - Tap a device to pair. The screen shows Pairing, Paired or Failed.
- Send test file: a bugout-test-<time>.txt pre-check under 1 KB.
- Send app over Bluetooth: the installed signed APK (about 57 MB) goes through the system Bluetooth share (classic OBEX/OPP, never BLE).
  - If Bluetooth share refuses the .apk MIME type, it falls back to application/octet-stream, still named BugOutToolKit-<ver>.apk.
  - The screen shows a time estimate instead of progress. Bluetooth share shows its own progress in the notification shade.
- RFCOMM receiver with an ack shows "Delivered ✓" when the other phone runs BugOutToolKit.
- Every step is logged to the Pair & test log in Radio diagnostics. Bluetooth permissions are requested only when you tap.
- The mesh map (v4) isn't built yet. A phone that installs this gets Radio Diagnostics v1.

## 0.6.35 (vc47)
- Fix: all cyber settings load at app startup (CyberStore.load), so saved choices apply before Settings is opened.
- Merged tinkabot/diag-drills (RD1–RD6 radio diagnostics drills).
- Fix: Node.statsFor no longer files Wi-Fi Direct under Wi-Fi Aware. Wi-Fi Direct has its own lane id.
- Radio drills: all 8 "awaiting" drills pass, each marker cleared with its fix:
  - Nearby, Aware, Direct and LoRa placeholder adapters report unavailable.
  - Fake radios can report last-seen.
  - Emergency exit timer: 30 min all-clear before exit, 10 min re-entry hold; your own SOS always re-enters.
  - One Bluetooth enable prompt per emergency on Android 13+.
  - LoRa adapter stub with the mesh.lora.enabled toggle (OFF by default, warns when on).
  - Pure lane builder for "Radio unavailable: <reason>".
  - Wi-Fi Direct and LoRa lanes on screen. LoRa (lane and toggle) stays hidden unless a radio is attached.

## 0.6.34 (vc46): cleanup build, no behavior change
- Skippy cleanup (15 items):
  - Renamed version-named files to feature names: RouteShare, CrowdIntake, CrowdReceiver, RouteRules, CyberParams and CyberLive.
  - Settings now load and save through one path, `CyberStore`.
  - Hospital/911 bar: one source of truth (3 groups, officials-up). The toggle shows the live value, and a parity test checks PLAN-cyber C6.
  - Renamed `criticalComboMinServices`. Removed the duplicate pickTrack wrapper.
  - Grid-down suspect marks: TTL setting (180 min). Marks age out with a warn only; clearing is opt-in and off by default.
  - Refreshed the PushGate header. Gas tiles now say "Natural gas" and "Gas stations / fuel".
  - "One report can clear an outage" moved to Advanced, behind a confirmation.
  - Status card: the official hospital line now sits above ground reports. Services with no reports collapse into one line.
  - SKV drills are de-duplicated and referenced by id.
- Cell lane reads "Standby · phone is using Wi-Fi now" (not "Off") while on Wi-Fi with a SIM ready.
- tinkabot cleanup:
  - Removed the duplicate timeout test.
  - The PII payload test runs again (the family key is set in the test).
  - Settled the B5 default comment.
  - Added docs/MAP-TILES-SOURCE.md.

## 0.6.33 (45)
- Mesh slice 1 (OFF by default, Settings › Radios): new `:mesh` module, a Kotlin port of Helios's reference at e39a130 (merged radio-mesh d3f6eb0).
  RadioAdapter interface (isAvailable, peersVisible, cost, maxPayload, send(frame, peer), onReceive); BLE adapter (GATT, 512-byte frames).
  Bluetooth permissions are asked for only when the user turns mesh on. Signed Ed25519 envelopes with the RT-1..7 fixes; seen/replay floor,
  rate limits, collapse, priority store. §9 buffer layer: chunked transfers with offsets and acks, resume on any radio, dedup, hysteresis,
  flap penalty, atomic persistence. LOCKED pop-up rule (one pop-up after 10 s with every radio down, auto-clears, DRILL label).
  Helios's 60 tests ported (46 core + 14 buffer/drills d1-d10), plus pop-up/energy and diagnostics tests.
- Radio diagnostics v1 (Da Vinci SPEC): RadioDiagSnapshot per transport at 1 Hz, all 18 NEEDS-HOOK fields, lanes BLE / Nearby / Wi-Fi Aware / Cell / NFC
  (LoRa hidden: no radio attached). Lanes without an adapter show unavailable; unmeasured values (e.g. battery drain) show "not measured".

## 0.6.32 (vc44) — 2026-10-14
- CYBER: hospital/911 3-group bar is now a setting `cyber.criticalGroupsBarMode`: default OFFICIALS_UP_ONLY (Helios AMBIG-5); Settings toggle "Hospital/911 needs 3 groups in grid-down too" = BOTH_MODES, warns, kept, persisted. Bar value stays 3. SKV-20 updated (officials up -> WATCH, grid-down -> WARNING) + SKV-20b (BOTH_MODES); V0626 C6 test updated; never-stricter property now randomises the mode (20 000 cases, passes).
- CYBER: CyberLive state (evidence, confirmations, series) persists across restarts in files/cyber-live.json (atomic tmp+rename; corrupt file ignored).
- Merged Perseus radio-mesh 5d39f3a (MESH-PLAN, SPEC mesh envelope/relay v1, mesh-probe skeleton; not in the app build).
- Tests: 551 (0 fail, 1 skipped). Drills: 103 + 62 + 31 + 25 SKV + 11 = 232 pass, 0 known mismatch, 0 fail. tools/cyber_verify 27/27.

## 0.6.31 (vc43) — 2026-10-14
- CYBER, NEXT-cyber-build-queue.md in order. DEFENSIVE ONLY. User flows: docs/FLOWS-cyber-v1.md.
  - #1 Receiver transport + photo server: ReceiverTransports (own files/crowd-inbox, handled files renamed .done, never deleted; your HTTPS report server, blank = off, non-HTTPS warns and is never used); kind=cyber payloads go to CyberLive, others to CrowdIntake; the wire can't claim official origin or trust. PhotoOutbox.configure: your HTTPS photo server (blank = stays on the phone), EXIF-stripped JPEG + blurred cell only, off-thread; still the only photo path.
  - #2 Skippy's 5 fails + partials, drills SKV-01..20 (DrillSkvTest, 24 incl. b/c cases): >= 2 suspect (200 + unreadable) feeds -> area grid-down, wired in OfficialFeeds.poll (SKV-06); spread bar -> "reported, not confirmed" (SKV-08); symmetric all-clear (SKV-10); GPS jump -> last good cell, SOS still sends marked (SKV-12/14); child-before-parent slack 0.25 h (SKV-16); silence = "Unknown (few reports)" (SKV-17); mesh relay as per-area counts, SOS first and never limited (SKV-18).
  - #3 Helios REVIEW-cyber-0.6.29 1-6 + 8: confidence computed on the phone (noisy-OR, spread penalty 0.8, device x 0.3; weights only rank/score the stack); 10-min hold, a dip resets; 6 h stack slides from the latest failure (6 h included); lone hospital/911 = WATCH; dependency lags power->cell 4 h, power->water 2 h (Settings, warn); corroboration + high-threat override in the cyber level; cyber pushes through the dial-back guard (critical never muted while allowDialBackSilenceCritical is OFF) and PushGate. Hospital/911 crowd bar stays at 3. CyberVerifyParityTest ports the tools/cyber_verify vectors (incl. 20 000-case grid-down-never-stricter property); tools/cyber_verify 27/27.
  - #4 FLOWS-cyber-v1 first slice: CyberLive engine + Reports "Cyber status" card (level, per-service Down / Reported, not confirmed / Unknown, biggest impact, offline guidance, feed status line); own reports feed it but never push back to the user alone.
  - #5 tinkabot drills 439f60f merged; guessed classes mapped to the real ones (CyberGuidance -> CyberGuidance, CyberStatus -> CyberFeedStatus + RelayPacks, MeshRate -> MeshRelay); OFF-a/b/c and MESH-b/c/d markers cleared in this commit.
- Tests: 548 (0 fail, 1 skipped). Drills: 103 harness + 62 cyber + 31 cyber life-safety + 24 SKV + 11 route-sensitivity = 231 pass, 0 known mismatch, 0 fail.

## 0.6.30 (vc42) — 2026-10-14
- CYBER, phone side, first slice (PLAN-cyber-phone-side.md, Chris 11:09 CT; cross-checked with Perseus SPEC-cyber-attack-v1 and tinkabot RESOLVE C1-C6). DEFENSIVE ONLY. Builds on 0.6.26 CyberSettings/NeverUpload/LifeSafety and 0.6.27 GridDownArea/CyberEval; nothing duplicated.
  - §1 / step 1: CyberParams (all warn, never clamp): serviceDownConfidence 0.6 + service weights (#30), confirmMinCells 3 / confirmAreaMi 1 / confirmSpanMin 10 (SPEC §7.2: 10 not 20), serviceDownWindowMin 10, still-active prompt 6 h (12 h grid-down), noContactUnknownMin 30, Da Vinci Q1-Q7, loneCriticalLevel WATCH, readiness nudges WATCH / calm prompts OFF, single provider ON, my-systems visibility, requirePhoneSelfTest OFF (ON warns), officialsSuspectMinFeeds 2, requireSignedRelay ON, smsFallback OFF (opt-in), mesh per-origin 6/min, gps.suspectFixDetection ON (OFF warns), GPS jump 0.5 mi / 5 s.
  - Step 12: Outbound payloads. Life-safety kinds (SOS, text-to-911 info, mesh SOS, emergency contacts, responders) follow the LifeSafety toggles and are never filtered by the never-upload list; crowd/agency/telemetry are scrubbed. Crowd = services/status/cell/10-min bucket, never the home cell (rolled up to the area). Agency exact location only with shareExactLocationWithAgencies (OFF); toggling either way warns + logs, one-time explainer on first ON. NeverUploadPack: fixed fields always enforced, packs can only add (signed), every proposed change warns + logs + audits. Mesh order: SOS first, cyber counts rate-limited per origin.
  - Step 8: OfficialsSuspect: an area flips to grid-down only with >= 2 suspect feeds (all-unreachable stays the app-wide FeedMode rule); our signature required only on relayed/mesh packs, direct TLS verified; last good verified pack kept.
  - Step 2/3 (first slice): Reports > "Something's down": 3x3 Da Vinci cyber tiles (>= 96 dp, hollow vs solid + double border, labels for TalkBack), status DOWN/Degraded/Notice (default DOWN), per-report "Don't send to agencies", privacy box, Send. Own report always kept on the phone; local level with the SKIPPY-CYB-1 cap. No transport yet: payloads stay queued on the phone and the status says so.
  - Settings: "Cyber attack" block (agency categories, photos, GPS check, self-test requirement, SMS fallback) + never-upload list shown read-only.
  - Drills: DrillCyberLifeSafetyTest LS-1..LS-7 (+LS-3b, LS-6b), AX-1..AX-5, LT-1..LT-6, OS-1..OS-5, RP-1..RP-4, SET-1..2: 31 pass.
- Art: riots = scenario-icons-v2 (md5 d1f47a16, replaces provisional v1); cyber-icons-v1 drawables (16, byte-identical, test). Da Vinci 0.6.29: Legend badges on a neutral plain circle (not the trefoil); "green 12m = makes it in time"; "Community center", "Rec / sports center".
- Drills: 47 cyber + 31 cyber life-safety + 103 harness + 11 route-sensitivity pass, 0 known mismatch, 0 fail.

## 0.6.29 (vc41) — 2026-10-14
- LIFE-SAFETY (Da Vinci REVIEW v0628): removed Ada's 0.6.28 blue "crosswind" arrow from the chemical-leak escape art (it read as "go downwind into the plume"); enc_10_escape.xml restored byte-for-byte to Da Vinci's original (md5 7c7017a9). Da Vinci's standalone mark crosswind-arrow-v1/final/ic_crosswind_escape.xml (md5 f676575a, verified) shown beside the crosswind escape step.
- One escape rule everywhere: "move crosswind (sideways to the wind), then upwind". Chemical leak Step 1 + the unknown-chemical step, escape caption, "Or move crosswind, then upwind", "Crosswind, then upwind and uphill"; design docs (encyclopedia, type inventory, Perseus proposal, status board) aligned. Ready.gov quotes left verbatim. Test: every app step/caption that says upwind says crosswind first; none says go downwind.
- Captions: a part already said by an earlier part is dropped at the caption builder, so Radiation says "Go deep" once (test over every variant).
- Legend route key: + red solid BLOCKED road, + white dashed route to MY PIN (pink family dashes and amber hazard rows were already there).
- Route list: one row per place (same normalized name within route.dedupSameKm = 1 km, a Setting that warns). Open listing wins; the CLOSED shelter duplicate is hidden and noted on the open row; a CLOSED-only place is labeled and sorted below open places. MLK Community Center shows once.
- Art (concept): unchanged, debug builds only (test).
- Drills: 47 cyber + 103 harness + 11 route-sensitivity pass, 0 known mismatch, 0 fail.

## 0.6.28 (vc40) — 2026-10-14
- Da Vinci REVIEW v0627: #1 Radiation step 2 nuclear flash + rays red-orange #D55E00 (was amber). #2 selected bottom-nav tab = palette cyan #56B4E9, encyclopedia disclaimer = off-white #F2F2F2 (amber stays hazard-only). #3 every sheet/screen list gets bottom padding = nav height (NavBar.HEIGHT, 48 dp; the nav uses the same value). #4 Legend family row picks samples by role, so the dog uses the existing avatar_dog asset (0.6.27 picked Dad by index). #5 chemical-leak escape art gets a crosswind cue (wind-blue reference arrow + right-angle mark at the escape arrow's shaft; for Da Vinci review); encyclopedia captions de-duplicated (Radiation's repeated "Go deep"). #6 Legend badges drawn on a sample icon. #7 scenario-icons-v1 wired, md5 verified: earthquake c8c3db9d, nuclear 966237f6, riots 6a85b80d (PROVISIONAL).
- Saxon: Route sheet lists destinations first, engine/tiles/closures line moved to a small footer; scale bar inset 16 dp with a light backing; Settings "Show route to MY PIN when idle" (default OFF = 0.6.27 behavior; draws only a real road route, neutral dashed).
- Perseus live paths, first slice: CrowdReceiver (JSON wire -> CrowdIntake; size cap setting warns; trust only from local record/history/revocation, the wire can't claim level, verification, record or high-threat; no network/mesh transport registered yet). Reports "Share a photo" -> PhotoShareAction -> PhotoOutbox.share (the single path; consent, EXIF strip, face hold/blur; no uploader wired, so nothing leaves the phone and the status says so).
- No knownMismatch markers existed or were added. Drills: 47 cyber + 103 harness + 11 route-sensitivity pass, 0 known mismatch, 0 fail.

## 0.6.27 (vc39) — 2026-10-14
- Perseus REVIEW-0.6.25 (a61a263): #1 per-area grid-down (GridDownArea: app-wide FeedMode OR the recipient's ~10 mi area flagged suspect; unknown area = app-wide; never stricter), wired into MainActivity storm/pin paths, AlertHub.pushThreat and the cyber suspect-feed switch (cyber.suspectFeedMeansGridDown, ON). #2 CrowdIntake: the one live crowd-report intake (ReplayGuard -> ReporterRights.allowed -> locationPlausible -> trustScore x newReporterWeight -> severity decay -> AlertLogicTree.run); no network receiver exists yet. #3 PhotoOutbox: the only upload path, always via PhotoShare.prepare/prepareAsync + canSend; grep test; no network uploader wired. #4 official feeds go through the tree (OfficialIntake, officialCoversUser), POSSIBLE shown not dropped. #5 no-track radius number field (above 10 mi warns, kept). #6 Plans Close pill: top padding (MyPlans.closePillClearDp = 56), no end padding. #7 resetDefaults sets the override once. Alert-sensitivity names unchanged.
- Da Vinci Legend: family row = 4 avatars with labels under (adult, kid, dog, can't make it); header "Disaster icons"; route key (green, yellow, red dashed, pink family dashes, amber hazard line); "Art (concept)" only in debug builds; Scenario picker shows v5 disaster icons (falls back to the approved incident icon where v5 has none). MY PIN stays orange.
- Cyber KNOWN_MISMATCH cleared (CyberEval): C1-b, C1-c, C2-c, C2-d, C3-c, C3-d, C4-c, SK1-c2 (SourceKind.DEVICE_PROBE, cyber.deviceProbeCorroborates ON). Drills: 47 cyber + 103 harness + 11 route-sensitivity pass, 0 known mismatch, 0 fail.

## 0.6.26 (vc38) — 2026-10-14
- Skippy alert-abuse #1-#12 (28b5581), AbuseGuard.kt + AbuseParams (all warn, never clamp): heading official > radar > report with 'conflicting heading' (crowd override then needs a 2nd source); zero-trust unknown heading/margin fail confirmed; PushBudget per-reporter/per-target budgets, one push per threat id, 'this is false' demotion (AlertHub.pushThreat, used by AlertLogicTree.run); evaluateMax per-source/per-track max; GPS-track plausibility; ReplayGuard (ts + one-time id + window + severity half-life); new-reporter weight + per-tile burst collapse; unknown cone margin needs a 2nd source; trust decay + independent confirmers + out-of-pattern discount; zero-trust keyed on "no record". Worst case = "Shown on map, needs a second source". Tests V0626Test s01-s12.
- tinkabot gaps: LaneFeed.cyber(down, origins, officialsUp, crowdGroups): officials-up crowd-only capped at WATCH (SKIPPY-CYB-1); cyber.criticalMinIndependentGroups=3 for hospital/911. FamilySync.outgoingLocation/sendOrHold: family location sealed, or HELD until a family key exists; never sent unsealed; wired to sealedFamilySharing (ON). Merged tinkabot/cyber-drills 5c798c0: 39 pass, 8 known mismatch, 0 fail.
- Cyber settings (CyberSettings) + life-safety toggles (LifeSafety: 6 ON, agencies exact location OFF; OFF warns + audit) on Settings, persisted; NeverUpload fixed list scrubber.
- Da Vinci: Close pill + "▼ Close" + pin banner neutral (amber = hazards only; banner "Place your pin", outlined Cancel); Plans three cards (DESTINATION / STAY AT DESTINATION / STORM CHECK); Drive/Walk/Bike segmented control; "by road · Mode" / "straight line" chip; MY PIN = mypin-marker-v1/ic_map_my_pin.xml anchored at bottom tip.
- On-device: Map 'YOU' and 'HOME' merge into "YOU · HOME" when within MapLabels.atHomeMi (0.05 mi).

## 0.6.25 (vc37) — 2026-10-14
- Da Vinci art wired (md5-checked, 64 drawables byte-identical to source): encyclopedia-v8 #10 (12 enc_10_* + ic_wind_calm, enc_10_labels.json) on chemical/radiation/wildfire entries; disaster-icons-v5 (30 icons + 4 badges incl. ic_badge_hp_vehicle_v2, ic_officials_offline) in Legend; incident-icons-v8 (all 10; chemical leak = v7, same bytes); tornado-strength-v3 (7 buttons + labels json). Placeholder "take shelter now" not shipped (only in a crowd-state mock). Cyber icon + v4 hp-vehicle badge not wired. No drawables deleted.
- Saxon: Plans pill padding (Perseus #12); pin shows "Dropped pin" + small coords + "MY PIN · dist · ~time" (by road chip); tabs: 9 primary scroll, Reports/Legend/Docs/Plans in ⋮; Simulate 911 moved to Drill (outlined amber, DRILL label); banner "or tap Cancel". B2 rechecked (already fixed).
- Helios 0.6.24 re-audit N1-N7: highThreatBy default KINDS; noTrackMaxSev (3) + hazard gate on no-track; zero-trust unknown heading/margin = fail (heading derived from a real track when available); dial-back label says what it does; zeroTrustMinSeverity warns <4; pushMinSev + noTrackMaxSev on Settings and persisted; KDoc fixed; map layer keyed by storm id + point; route points every routeSampleMi (0.25).
- PushGate.flush re-checks held pushes instead of dropping; header refreshed. tools/__pycache__ untracked + .gitignore.

## 0.6.24 (vc36) — 2026-10-14
- Merged tinkabot/photoshare-faces f14d43c: bundled ML Kit model, FaceDetectorHealth (holds photos with people on load failure, one-time notice, retries on next start), no-faces prompt (default Hold), FaceDetectionLevels (all ON, prominent up to level 3), autoShareWhenNoFaces (default OFF), allowUnblurredShareTopLevel (default OFF, verified level 4-5 only, asks on every share, re-checks the level at confirm).
- Kept holdAllPhotosWithPeople (default ON). It overrides allowUnblurredShareTopLevel, so nothing goes out unblurred while it is ON (V0624Test).
- Settings: PhotoShareSettings sits at the top of Settings at levels 0-3 and lower down at 4-5. The unblurred toggle is hidden below level 4. Added the one-time detector notice dialog, the Hold/Share prompt and the unblurred confirmation. Updated the privacy note.
- trustLevelVerified stays false: AuthLevel has no reliable way to verify the user's own level yet, so the unblurred option stays locked.
- Merged tinkabot/drills-route-sensitivity 9c77ecc: R1-R4, S0-S4, Q4 (11 drills, no markers).

## 0.6.23 (vc35) — 2026-10-14
- Chris 9:07 RULED: high-threat in-path crowd override ON; zero-trust override (zeroTrustMinSeverity / zeroTrustConeMarginMi / zeroTrustHeadingMaxDeg); newReporterOptIn + nonsense marks lower the record, blocked below reporterBlockFloor; alertSensitivity (LOW first = least noisy).
- Chris 9:15 + Helios d04f4a8: sev 1 nothing, sev 2 POSSIBLE on map only (never reaches AlertNotifier), push from pushMinSev 3, officials included.
- Chris 9:16: Q1 gridDownScope, Q2 a5MapsToFema, Q3 highThreatBy, "who counts as official" as visible Settings; Q4 allowDialBackSilenceCritical (off). NEEDS-CHRIS tags for these removed.
- Perseus 0.6.22 review: A3, A6, A7, B4, B5, C1-C5. Helios 0.6.22 audit H1-H8: SHOW to AlertMapLayer, default storm radius, pin + route points through the tree, real mode route ETA in the alert path, reporter claim never raises computed severity, sliders.
- Photos (Chris 9:21, ML Kit approved): merged tinkabot/photoshare-faces f725a3e; Settings useFaceDetection (on) + holdAllPhotosWithPeople (on); prepareAsync on Dispatchers.IO; ML Kit privacy note.
- Merged tinkabot/drill-harness af7e39a; all knownMismatch markers removed (0 left); D51-low2 expectation set to POSSIBLE per Chris 9:15.

## 0.6.22 (vc34) — 2026-10-14
- ALERT LOGIC TREE (`AlertLogicTree.kt`, docs/ALERT-LOGIC-TREE.md): Helios rev 3 §6b cone + TTI severity bands, score = severity x trust, THRESH-3 (grid-down: trusted + life-threatening pushes on one report). Runs ahead of PushGate in the live app (MainActivity -> StormWatch.treeInputs -> AlertLogicTree.run -> AlertHub). NEEDS-CHRIS: officials-up solo boundary (`soloPushMinLevelOfficialsUp`) and high-threat crowd override (`crowdOverrideWhileOfficialsUp`, default OFF).
- Storm module ported to rev 3 G1-G6 (eps guard, miss approach 0, away floor, invalid outline -> radial, worstOf(empty) safe, concave tests).
- Helios 0.6.21 review F1-F6: alert look-ahead >= 24 h when H = 0; inside-radius-not-heading = WATCH; alert H uses pin + active route; before departure H = depart + trip + stay; typed distance without time = estimated time; pin margin added once; pin storm check wired live.
- Perseus 0.6.19 triage (docs/TRIAGE-perseus-0.6.19.md): #9 more settings (ROAD_FACTOR, GPS stale, Declutter, storm normal-warn), #13 active-route label, #14 Locale.US field format.
- Merged tinkabot/drill-harness 6786929; `applyThreat` wired to the tree (12 of 13 THRESH-3 drills resolved).

## 0.6.21 (vc33)
- Merged tinkabot/drill-harness (8f69a43): 58 JSON drills in app/src/test/resources/drills/, `./gradlew :app:drillReport`. No app code in the merge; the OfficialFeeds.kt add/add conflict kept the one-to-many version (the harness didn't change it).
- D68 fix: PushGate.mayPush never pushes a hospital-diversion status (official or crowd); it only shows on the map.
- D60 fix: an unanswered 'still active?' prompt is asked again every AlertParams.stillActiveRepromptH (default 6 h; warns outside 1-24 h, never clamps). The alert stays visible.
- Still pending Chris THRESH-3: D51/D54 (known mismatches).

## 0.6.20 (vc32)
- Merged tinkabot/b2-plans-distance (destLines) and tinkabot/official-feeds (OfficialFeeds: NWS, USGS, IPAWS, hospital stub).
- Notifications: the only path is AppAlerts -> AlertHub -> AlertNotifier -> PushGate, with grid-down = officialFeeds.mode.officialsDown() (app-wide; per-area is a future question; PushGate docs fixed). A grep test blocks any other .notify path. POST_NOTIFICATIONS declared; the app posts only if already granted.
- Official feeds: WorkManager FeedWorker (one-time work, re-enqueued at the shortest feed interval: NWS 2 / USGS 1 / IPAWS 2 / hospital 15 min) runs due() polls and refresh(). FileFeedCache(filesDir/feeds). NWS point and IPAWS state FIPS come from the last known location (no new permission), else Home.
- Severity settings: NWS Extreme/Severe=top, Moderate=watch, Minor=possible. IPAWS *W + EAN/TOR/SVR (+ tinkabot's CAE/CEM/EVI/SPW/LEW) = top, *A = watch. Quakes leveled by impact at the user (ShakeMap radius, else MMI from distance vs the MMI setting), not M4.5/M6.0 labels.
- Settings -> Official feeds (advanced): intervals, timeout, quake MMI, NWS map, IPAWS codes, staleness table.
- Perseus 0.6.19 review: per-mode straight-line floors (drive 45 / walk 3 / bike 10); photos with faces are held unless actually blurred; StormWatch wires the storm-speed math into Plans and the alert path ("no storm data yet" otherwise); 0.25 mi blur toggle; photo consent persisted; "Leave in" no longer rewrites itself while typing; settings for stay default, rolling window, stay chips, photos default, staleness table; splash "BugOutToolKit"; Plans heading clear of the close button; active route falls back to the drawn suggestion; comma decimals, negatives warned; Plans and Map travel modes both shown.
- Last-known-location re-check interval is a setting (15 s). Optional family location sealing (see docs/FAMILY-SEALING-0.6.20.md). Nothing removed.

## 0.6.19 (vc31) — retest fixes
- N2 pin banner anchored at the bottom of the map, above the sheet / tab bar; text wraps to 2 lines, Cancel always visible.
- B2 "pin set · distance needs your location" only when no distance at all; last-known distance labeled; last known re-checked every 15 s.
- Plans scroll position kept across tabs (hoisted rememberSaveable ScrollState).
- N1 in-app splash with version now shown at least 600 ms (it was replaced before the first visible frame). Nothing removed.

## 0.6.18 (vc30) — phone retest fixes
- B1 root cause: Plans routed the pin with the Map tab's travel chip (walking); offline Valhalla returned a REAL pedestrian route (~4 mi / 1 h 24), shown as "route to pin" with no mode. Fix: Plans has its own travel mode (Drive / Walk / Bike, default Drive, independent of the Map chip), and routed results always name the mode ("walking route to pin"). Estimates still fall back to max(GPS, 45 mph) "estimated".
- B2 uses last known location (labeled); otherwise "pin set · distance needs your location". Never waits.
- N1 version on the splash. N2 pin-mode banner is a slim pill below the title and chips. Nothing removed.

## 0.6.17 (vc29) — phone-test fixes
- B1 pin ETA: real road-engine route only (its own mode speed); otherwise straight line at max(GPS, assumedTravelMph 45), "estimated" (no more 3 mph walking estimate).
- B2 destination status is pin-aware. B3 pin mode turns off after the drop; pin buttons stacked full-width. B4 map hint banner "Long-press to drop your destination pin" + Cancel.
- B5 "Stay at destination: 0 h (tap to set)". B6 number keyboard (Decimal), adjustResize + imePadding; version tag stays visible.
- Settings: "Authority levels" (5 levels) + link to legend. Encyclopedia Call 911 line confirmed. Nothing removed.

## 0.6.16 (vc28) — My plans + map-pin destination
- New "My plans" screen (tab 📅 Plans): staying/moving auto from GPS with override; planned stay chips 1/3/6/12/24 h, Skip = 6 h "assumed", "Until further notice" = rolling 24 h ("watching next 24h"); departure time (blank = now when moving, none when staying); destination from active route, typed distance/time, or map pin.
- Map pin: "Drop / move pin" turns on pin mode; long-press the map drops the pin, long-press again moves it (home is not changed in pin mode); Clear pin. Orange "MY PIN" marker on the map.
- Pin uses a road route when an engine is available, else straight-line at max(GPS speed, assumedTravelMph) labeled "estimated" plus routeMarginMin. Typed values win; pin value shown when they differ by a lot (settings diffFrac 25%, diffMinMi 1).
- Closest approach / time to impact at route points and pin with the 15-min margin (MyPlans.checks); UI shows "no storm outline data yet" until a storm outline feed is wired.
- Stay at destination defaults 0 h, labeled pending Chris. Inputs persist in prefs; every change recomputes. Advanced: assumedTravelMph, route margin, moving threshold, diff fraction (warn, never clamp).
- Nothing removed.

## 0.6.15 (27) — Chris's 12 answers, lanes (Helios/tinkabot/Perseus), push rule, intake items
- **Storm math (Helios rev 2, a51be55):** StormSpeed.kt ports SPEC-storm-speed.md; 32 mirrored tests. Interval from time-to-impact (0.10×TTI, fast cap 120/approach mph at ≤45 min, exit 60), outline closest-approach TTI, recent max, implausible flag, worst-of storms, route timing, smooth stale widening, ease-down, bounds warn. **No fixed minimum radius** (Chris 7:30). 150 mi = label. Not wired to a live storm feed yet.
- **Alert thresholds (tinkabot):** AlertThresholds.kt: fusion over independent groups (device/person/burst/provenance, 0.3 mi OR 120 s, N1 switch pending), track record + photo upgrade, hysteresis, open-ended attack alert with 'still active?' prompt.
- **Push gate (Chris HARD RULE 7:32/7:33):** PushGate/AlertNotifier: crowd-only pushes only while officials are down for the area (2 independent ≥0.75); otherwise never. Re-checked at send.
- **Perseus lane:** five-level AuthLevel (+ legacy decode, payload schema 3), cyber 2/3 + critical combos, photo pipeline logic (consent, EXIF strip, HELD without face detector), 0.6/0.25 mi blur grid, Cause split from type; WAR_ATTACK→EXPLOSION; GRID_OUTAGE/WATER_OUTAGE/SPACE_WEATHER_EMP; DAM_BREAK own type. Hotspots `Tier` renamed `TravelMode`.
- **Hospital diversion (Chris 7:32):** advisory badge with source + age, "Emergency? Call 911 or go anyway.", other hospitals nearby (mi); TODO-CHRIS settings.
- **Encyclopedia:** earthquake, hurricane, tornado, flood, war/terror, riot (Chris-approved, step 4 team guidance), dam break (NWS) sourced; grid/water/EMP pending. "Call 911 if you are in danger." on every entry screen, incident sheet and final card. Disclaimer once per screen.
- **Intake:** Gradle wrapper committed; radius priority reported > USGS > cached USGS > estimate (estimates never cached); ShakeMap labeled "map area"; Bakun comment + MMI setting + region warning; warn-not-clamp everywhere (Tunables.warnings shown in Settings); hardcodes → settings (Routing/Family/Hotspots, SpeedGate, ShareThrottle, nearby, LOW_RANK, traffic opacity); RouteGen AtomicLong; lost traffic key → "re-enter" prompt, empty never cached; adb `--es trafficKey` debug intent REMOVED; key-not-in-stack-trace test; staff alert log no pipe parsing; debug/sim buttons only in debug builds or drill mode; vault logs debug-only; reduced storm watch area opt-in toggle + label.
- Not done: Da Vinci art (needs Chris sign-off), ML Kit adapter, strings.xml migration, live storm/feed sources.

## 0.6.14 (26) — map-first polish, runtime traffic key, privacy, no-absolutes, incident chip
- **Map first:** idle map is 75.2% of the full screen (Moto G, measured from a screencap: map y=240..2090 of 2460 px). Top bar 44dp, tab row 48dp (icon + short label), collapsed destination sheet is one line ("→ Mia · Dottie Lynn Rec · 5.4 mi · ~29 min" + small amber ⚠). Destination pin: one small amber CLOSED tag, no solid red. Hazard report and personal-pick warning are bottom sheets.
- **Version always visible:** tiny low-contrast "0.6.14 (26)" in the top-right corner on every screen and over open sheets (no tap); still in the ⋮ menu.
- **Incident chip (plain language, never truncates — wraps instead):** icon per type (earthquake, hurricane, tornado, power plant failure, attack, radiation, flood, wildfire, chemical leak; Da Vinci incident-icons-v4, md5-checked, VectorDrawables validated — no attribute fixes needed) + data, e.g. "[icon] M8.0 · ~99 mi radius (est.)", "Cat 3 · …", "EF2 · 6 mi path · ~1 mi (est.)", "Dirty bomb · ~15 mi radius (est.)", "Nuclear · ~10 kt · …". Riot shows the WORD (icon is for pins/legend). Full type word is the contentDescription ("Radiation event, …"). Neutral grey pill; urgent = amber border. The blocked count moved into the incident sheet: "Routes blocked: N", plus "Radius source: … · age".
  - Radius: reported/authority value first; USGS ShakeMap grid extent when online and a real USGS event id exists ("USGS ShakeMap est."); else documented estimates labeled "(est.)": quakes = Bakun & Wentworth (1997) MMI VI distance; radiation = Settings defaults nuclear ~75 mi / dirty bomb ~15 mi. Last value is cached for offline use. The drill quake is M8.0 (new Scenario field).
- **Traffic key out of the APK:** Settings → General → "Live traffic key" (masked, Android Keystore AES-GCM, never logged; "no key" until set). The release APK contains no key. Traffic tiles at 50% opacity under the routes; "Shares the map area you view with TomTom."; "offline (cached)" label; "loading" until the first tile; no 2-min full layer rebuild.
- **Privacy:** family ETA share is numeric (schemaVersion 2: etaMin, src=avg|engine, etaAt); sends throttled to 30 s / 150 m / ETA change >10%; venue/plan logs debug-only. TODO (PR #1 B1): no plaintext lat/lng in delta payload (test @Ignore'd); no family-key sealing yet.
- **ETA/speed:** ETA from remaining distance along the route; GPS jitter filter (moves under fix accuracy, min 15 m, dropped); device speed preferred when it has speed accuracy; live speed only from a fix <10 s old, else "— mph"; one clock (elapsedRealtimeNanos).
- **Routing:** results generation-tagged (stale results dropped); InterruptedException caught in engine-lock callers. NOTE: a native Valhalla call already in flight still blocks until it returns (cannot be interrupted).
- **No absolutes (Skippy 1-9, tinkabot B1-3/5-8):** schools/worship included, ranked lower ("check if open", toggle); spots over the time limit shown + flagged (limit is a setting, 120 min); low battery Auto/Always/Never with adjustable cap ("60 of N shown"); final card shows all steps or "+N more" + final turn, falls back to nearest hotspot of any kind with heading; adjustable safe list; hotspot distance slider + "show all nearby"; pets routed by default (opt-out); "Show earlier" in member threads; hazard/override payloads keep tier/source/location/who/overridden via a shared versioned encoder; 25/10/3 limits widen and say so; unreachable family show a reason; offline area adjustable, tile-limit message, packs keyed by style+version, local PMTiles win; per-pack status line (amber past 30 days); "Why this route". Hazards/POIs toggle; hotspots clustered.
- **Disaster encyclopedia (placeholder):** ⋮ → Encyclopedia, and "? What to do" in the incident sheet (opens the matching entry). Content is versioned JSON (`assets/encyclopedia/encyclopedia-v1.json`, schema 1, content 2026-10-13.1); `res/values/strings.xml` holds its UI labels only. 10 entries. Sourced (CDC / Ready.gov wording cited in bugout-sec/DESIGN-disaster-encyclopedia.md): radiation (go deep, no ditch), chemical leak (up and upwind; unknown = heavy), wildfire (clean room/N95; crawl low only inside a burning building), power plant failure (nuclear/radiation release only). Pending a source check (no steps shown, just "follow official orders"): earthquake, hurricane, tornado, flood, war/terror, riot. Dark true-black, body 20sp, headings 26sp, no animation, offline, never disabled in any power mode. Diagram slots are empty (art not approved).
- **Units:** the miles/km setting drives every distance/speed label (incident radii, routes, ETA, speed, sliders, nearest-open, offline area); payloads stay numeric; radius defaults stored in miles and converted for display. Moving ALL existing UI text into strings.xml is deferred to 0.6.15.
- **Startup:** style build + prefs on IO, splash, clock no longer recomposes the whole app: skipped frames ~190 → ~97, cold start 3940 → ~2840 ms.
- Tests (143 run, 142 pass, 1 @Ignore'd pending PR #1 B1): V0614Test, NoAbsolutesTest, IncidentChipTest, EncyclopediaTest (enabled in every power mode, JSON complete, hazard branches, no raw units) (labels, fallbacks, radiation defaults, ShakeMap parsing, unit flip) + updated Declutter/Traffic/Vault tests.

## 0.6.13 (25) — map declutter (Da Vinci SPEC-v1 + v4b mockups), live speed/avg/ETA, traffic toggle, bug fixes
- **Declutter (layout only, no features removed):** one 48dp top bar: DRILL tag, one data-age chip ("data 18h", oldest layer; amber only when stale; tap = every layer's age), incident chip ("⚠ Earthquake · 2 blocked"; tap = BUG OUT details sheet with blocked family, conflicts, first aid / water / plant ID, reroute Accept/Keep, semi no-go). Version (small, plus full "v0.6.13 (25)"), Simulate 911 / Reset and Art are in the ⋮ menu (Simulate 911 also stays on the bar before a drill).
- Destination: collapsed bottom sheet, one line "→ Meet Mia · Dottie Lynn Recreation Center · 5.4 mi", small amber ⚠ CLOSED chip and the ETA; tap to expand (full CLOSED note, reason, destination override, routes, cap, best/2nd/3rd legend). No full-width red/yellow blocks.
- Travel mode: one floating chip ("🚲 9 mph") that opens Foot / Bike / Car / Semi; family lines + layers: floating layers button (family lines stay ON by default). Only one sheet is open at a time; sheets open from the bottom, never over the top bar.
- **Speed:** while navigating, the mode chip shows live GPS speed and the trip average ("🚲 9 · avg 7 mph"). Average = GPS track distance / moving time (stops and GPS jumps excluded). **ETA** = remaining route distance / average ("~20 h moving (your avg)"); until there is enough track (2 min moving, 0.2 km) it falls back to the routing engine's ETA, labeled "(route ETA)". Shown in the collapsed destination sheet and sent with the family location share (store-and-forward payload `|eta=…|etaAt=<ms>`). Units follow the setting (mph default).
- **Live traffic (online only):** Layers → Traffic, OFF by default. TomTom raster flow tiles (relative0) under the routes, "© TomTom" attribution, data age ("traffic 2m"), greyed "offline"/"stale" (>5 min). Display only: never fed to Valhalla. Key from git-ignored local.properties → BuildConfig.TOMTOM_API_KEY (empty default); MapLibre's own logs are redacted so the key never reaches logcat. See ../docs/ACCOUNTS-tomtom.md.
- **Fixes:** (1) slow/failed reroute on mode switch: cancelled routing jobs (old mode) stayed queued on the engine's non-interruptible lock, so the new mode waited behind them. Routing now runs interruptibly and stale requests are dropped; the notice clears when YOUR routes are ready (family routes keep updating behind a small note); timeout 60 s with a clear message. Verified on the Moto G: Bike 16 s, Car 10 s, Semi 15 s, Foot 24 s, 3 routes each. (2) Semi reachable (mode sheet). (3) Launch ANR: the hotspot GeoJSON parse moved off the main thread. (4) Destination/CLOSED/legend now reachable from the bottom sheet. (5) Home and other screen sheets open at ~40% and the venue card is a ~45% bottom sheet (was a near-fullscreen dialog); drag the handle up for full height.
- Tests: declutter helpers, trip average/ETA/fallback, live+avg chip units, ETA in family share, traffic state logic + key redaction.

## 0.6.12 (24) — CLOSED warnings + venue capacity
- CLOSED places stay ALLOWED as meeting points / destinations for everyone (tier 0, family, Fire/EMS and up). No skip. A prominent yellow "⚠ CLOSED: <place> — destination kept; check before you go" shows on the destination bar and the BUG OUT card, and the map pin reads "⚠ CLOSED · …". Audit-logged.
- **Venue capacity** (first-class): every venue has maxOccupancy (from feed caps like "cap 100"; otherwise unknown) and a currentAssigned count (you + the family member you're meeting + others assigned there). Shown as "cap N · M assigned" on the destination pin and in the destination bar.
- Caps are DYNAMIC starting points, never walls: no hard stop at any percentage; nobody is ever blocked or skipped. The user sees "approaching cap (82/100)" / "⚠ Over capacity: 113/100".
- The venue's STAFF (any venue type: church, fire station, police, rec center, shelter…) get early warnings at station-staff priority (Fire/EMS) through the store-and-forward queue: at the early-warning level ("Approaching cap: 82/100, 15 more incoming") and again past the cap ("Heads up: 13 more people incoming with nowhere else to go."). One message per venue, replaced when the count/state changes, nothing re-sent while unchanged; shown on the station view ("STAFF ALERT"). Audit-logged.
- Early-warning level is a setting (Settings → General: 70/80/90%, starts at 80%).
- Staff can adjust a venue's cap on the station view ("Adjust cap (staff)" → Set cap). Audit-logged with who and when; the cap then shows "set by … HH:MM (Nm ago)" and the destination bar shows "(staff-set Nm ago)". Settings → Debug: "Sim +110 assigned at my destination".
- Tests: closed place kept with warning (pin + bar text), open place no warning; cap parsing, labels, configurable early level, over cap never changes the destination, early + over staff alerts fire once each and replace (no stacking), raised cap sends a below-level update.

## 0.6.11 (23) — mode-switch notice (UI only)
- Switching travel mode (Foot, Bike, Car, Semi…) immediately shows a blue bar with a spinner: "Rerouting for <Mode>… please wait a moment, don't close the app." It sits under the title, so it's visible on Map, Group and with the BUG OUT card open. It clears when all new routes (plan, family, map routes) are ready.
- If routing fails (no plan) or takes over 90 s, it turns into a red error ("Couldn't reroute for <Mode>… showing the last routes"), tap to dismiss.
- Rapid switches don't stack: only the latest mode is shown. Routing is unchanged and stays on background threads.

## 0.6.10 (22) — "Where am I being routed to?"
- Big red ★ destination pin at the end of the plan routes, labeled (e.g. "MEET MOM · Sycamore Rec Ctr"). Your position is labeled "YOU" (HOME pin unchanged).
- Always-visible destination bar (one line, wraps to two on narrow phones) on Map and Group whenever plan routes are drawn: "To: Meet Mom · Sycamore Rec Ctr · 4.1 mi · green 77 min". Tap it to open the BUG OUT card with the destination override chips.
- Route legend under the bar: green = best, yellow = 2nd, red dashed = 3rd.
- Camera auto-fits start through destination when the routes first appear (and again when the destination changes); after that it's yours to pan.
- Distances in US units (mi). Test: pin/bar labels, no km.

## 0.6.9 (21) — vault: Add photo / Add file now save
- Fix: Add photo and Add file saved nothing. Opening the camera/picker sent the app to the background, which locked the vault (and the screen could be recreated), so the result arrived with no key and was dropped.
- While the vault's own camera or file picker is open, the background lock is suspended until the result returns (3 min max). Every other rule unchanged: 2-min idle lock, lock when you leave the app.
- Vault session survives the screen being recreated (key in RAM only); the app returns to the Documents tab.
- Camera now takes a full-size photo into an app-private temp file, which is encrypted and then overwritten + deleted. Files: picked with the system document picker (PDFs, images) and copied immediately while access is granted.
- If the vault did lock anyway, the item is held in memory, you're asked for fingerprint/PIN, then it's encrypted and the plaintext zeroed. Never dropped silently. Save errors are shown on screen with "Retry save". Leftover camera temp files (app killed mid-photo) are picked up the next time you open Documents.
- Vault log: "added document" (no document name). Diagnostics in logcat tag BugOutVault (no names/contents).
- Vault buttons: Add photo / Add file / Lock fit on one line ("Lock" no longer wraps to "Loc/k"); long vault buttons are full width.
- Tests: picker grace (3 min max, background/idle lock otherwise), held-until-key then encrypt + zeroize, failed save kept + error, temp-file secure delete.

## 0.6.8 (20) — Documents vault, STALE·VERIFY authority routes, route-default rules
- **Documents vault** (new "Documents" tab): owner-only, on-phone, AES-GCM. Each file has its own random key, wrapped by a vault key that is wrapped by an Android Keystore key (StrongBox if present, else TEE) needing fingerprint (strong) or device PIN on use. Not bound to fingerprint enrollment: if the fingerprint set changes, PIN is required once. No app wipe counter (OS lockout applies); optional panic wipe, off by default. Stored in app-private no-backup storage; app backup and device-transfer disabled. Never sent over the mesh, to family, to any tier, or in emergency grants.
  - Add by camera or file picker. Auto-lock after 2 min idle or when the app leaves the foreground; decrypted data zeroized. FLAG_SECURE (no screenshots/recents thumbnail), nothing copied to the clipboard.
  - Share = one document, fresh fingerprint/PIN each time, logged locally (no document names).
  - Opt-in recovery: 24-word phrase shown once (BIP39), Argon2id (64 MiB, 3 passes) protects a backup file you save yourself (SD/USB/PC via the file picker; never the mesh). Restore re-wraps under the new phone's hardware key. Setup states plainly: no backup + lost phone = documents gone. Optional: also seal the backup to the other parent's family key (outside every tier; SAMPLE key in this build).
  - Warns (never blocks) when the key is not hardware-backed.
- **Authority routes: STALE, VERIFY**: stale or expired routes are never removed. They stay drawn faded + hatched with "STALE · last verified HH:MM" until a verified replacement arrives (forever if none). Expiry changes only style and confidence. TTL 30 min near a hazard front, 2 h otherwise (placeholders, configurable); a route also goes stale at once when newer verified hazard data crosses it. "Auth routes" age (and stale count) in the data-age strip.
- **Route default**: authority routes are signed (ECDSA P-256), carry an HLC time and an expiry. Only a verified pass from an equal-or-higher tier with jurisdiction over the same area replaces the default (older HLC, expired, lower tier, wrong jurisdiction and unsigned offers are rejected and logged). Unsigned/unverified reports only add a ⚑ flag. A personal pick (Route screen → "Use route X as my own pick") is this-phone-only, warned, logged, never blocked.
- Settings → Debug/sim: "Sim verified pass (A/C)", "Sim unsigned route (A)", "Sim lower-tier pass (B)". Sample authority key is generated per launch (SAMPLE).
- Tests: vault document roundtrip/tamper, 24-word phrase checksum, backup restore with right/wrong phrase, family seal, auto-lock policy; signature, replace rules, TTL/hazard staleness, HLC, and "expired route is still drawn". 71 unit tests pass.
- Tier rework untouched (tier rank is a plain number; AuthorityTier isolated).

## 0.6.7 (19) — mesh merge + schema versions (in progress; vault next)
- **G2-6 mesh merge**: one MAIN route per area after a split heals: highest verified tier with jurisdiction there, ties by lowest record id. Losers stay as alternates (never deleted); decision text for the audit log. Tier ranking passed in (isolated for the five-tier rework).
- **G8-3 schemaVersion** on every sync record (SyncDelta, AreaRoute). Unknown newer versions: read-only "Newer format, update app", never interpreted; relayed and stored unchanged.

## 0.6.6 (18) — no auto-reroute everywhere, battery final card
- **No auto-reroute anywhere**: family routes home and the suggestion route now stay on the accepted closure set. New hazard data shows a suggestion per route (reason + time difference), a red URGENT banner if a current route is blocked (including "no alternative road route"), and changes only on Accept. Suggestions, accepts and declines are audit-logged. The user's own actions (scenario, mode, ignore-reports, own semi report) apply immediately.
- **Battery final card**: time-to-empty predicted from the last 3 measured 1% drops (re-estimates as drain changes; charging resets). Full-screen, high-contrast, no map tiles, at ~5 min left with a live countdown: "In N minutes you will have no phone. Write this data down now." 5% early warning banner. Not enough drain data: card at 2%, re-shown at 1%. Contents precomputed in the background: your coordinates, each family member's last location + last-updated time, destination with distance and compass heading, turns from the real route, nearest staffed station/shelter.
- **Units toggle** (Settings → General): Miles/feet (default: mi, ft, mph, °F) or Kilometers/meters. Every distance, speed and temperature goes through one formatter (Units.kt); Valhalla turn-by-turn is requested in the matching units. A unit test fails on any hard-coded unit string.
- Settings → Debug/sim: "Sim final card", "Sim 5% warning", "Sim new hazard on my route".
- Fix: the hotspot-near-routes filter ran on the main thread over long road paths (ANR); now in the background with thinned paths.
- Authority tiers unchanged (five-tier rework pending Chris's mapping).

## 0.6.5 (17) — offline road routing
- **Valhalla on-device** (valhalla-mobile 0.6.4 AAR, MIT, arm64). DFW tiles (tiles.tar, 388 MB) are adb-pushed to app external files; never in the APK. Offline only, no online fallback.
- Every route is road-following: family routes home, reunion routes, meet points (matrix), BUG OUT suggestion, authority sample routes A–D, Route screen, and turn-by-turn steps (Route screen + member popup). Times, can't-make-it and the hotspot filter use these routes.
- Modes (picker: Foot, Bike, Car, Semi): foot→pedestrian (kids 3.6 km/h), bike→bicycle (Hybrid, use_roads 0.75; bike_direct 1.0 defined), car→auto, **semi→truck** (sample 13'6", 80,000 lb, 53' trailer, 5 axles; editable in Settings; no residential cut-throughs). Confidence: walk 0.9, bike 0.8, car/semi 0.6 (no traffic data), estimate 0.2.
- **Semi no-gos**: red = hard exclude, yellow = soft penalty (avoid only if ≤10 min extra each). Driver reports (low clearance / weight limit / blocked / couldn't turn / other) stored locally, queued in store-and-forward, audit-logged, with Clear/undo. 1 driver = "reported (1 driver)", soft; 2 independent drivers or one A2+/verified authority = confirmed, hard exclude. Reports expire after 24 h unless re-confirmed. Shows count + newest age.
- Verified closures (scenario + A3+) → exclude_polygons per request. Unverified reports never hard-block.
- Router interface: engine per mode via config (all Valhalla until benchmark), alternates, confidence value. GraphHopper mirrors (bike, truck custom_model) defined; GraphHopper engine not shipped yet.
- **Disaster plan**: on BUG OUT, 3 routes to one target — green best, yellow 2nd, red dashed 3rd. Destination selector (family nearby → meet point, earthquake toward each other; semi at work → job site; near home → home; family out of state → safest space outside town; else nearest staffed station/shelter) with one-line reason and user override (audit-logged). Sample home/work profile.
- **No auto-reroute**: new hazards only suggest a reroute (reason + time difference; urgent if the current route is blocked); route changes only on Accept. Suggestions/accept/decline audit-logged.
- Straight line ×1.4 survives only as a labeled "ESTIMATE (no road engine)" fallback.

## 0.6.4 (16), commit: see git log ("Bug-Out 0.6.4 (16)")
- **Data age is always visible during a scenario:**
  - A strip shows the oldest data per layer: Hazards, Routes, Hotspots, Family and Authority.
  - Each item on the map shows its own compact age: hazard labels, hotspot labels, route labels and family badges.
  - Scenario hazards carry the time the scenario started. Hotspots show the age of their latest presence report, or the date of the database snapshot.
- **Low-battery mode** turns on automatically at 20% battery or lower, or with a manual switch in Settings:
  - GPS updates every 5 min instead of every 60 s.
  - The map is capped at 15 fps and ages refresh every 2 min.
  - At most 60 hotspots are drawn, picked by rank.
- **Water and first-aid layers** can be toggled. Threats (hazard labels) draw above them, and first aid ranks above water, which ranks above everything else.
- **Plant-ID safety labels** (DFW): a toggle that appears only after you tap "Initial danger passed", with a disclaimer.
- **Fixes from Skippy's audit:**
  - #3: "Ignore my reports" now drops only your own reports and never A3+ reports.
  - #5: the store-and-forward queue keeps each item until an end-to-end ack and retries it on every contact.
  - #6: REPLIED is set only through in-reply-to IDs, and a new DELIVERED status is shown on ack.
  - #8: IDs are UUIDs (messages, deltas and audit entries), and SOS/help requests now go before location.
  - canOverride now has a real test covering every tier pair: each override is accepted, logged with unique IDs and records the tier it overrode.
- **Fixes from tinkabot's logic-holes report:**
  - Merging reports keeps safety first: a lower-tier Clear can't erase a higher-tier Down.
  - Reports with future timestamps are treated as oldest, not freshest, and flagged.
  - Conflicts are shown in the BUG OUT panel and on the Reports screen.
  - The route "GO · vetted" state is now computed against current hazards. A ground state can only make a route worse.
  - Detours home are re-checked against every hazard.
  - Suggestions are spread across the top 3 reachable spots, chosen per device.
  - Pin → Guard is now sent as an A1 help request to the A4 guard, with SOS priority.
  - Sewage lift stations and wastewater sites (117 of 712) are moved out of the water layer.
  - "Gas mask" no longer counts as fuel.
  - A stale GPS fix (older than 5 min) is shown with its age, drawn as a gray dot and not used as your live position.
  - Drill data (from Simulate 911) is tagged and kept separate from real reports and queues.
- **Left for later:** #1, #2 and #4 (tier verification, signatures and the audit hash chain) wait for tinkabot's signed-envelope spec and Helios's review. The 1.5 s trigger is unchanged; that's Chris's call.

## 0.6.3 (15), c18beb8
- Sample family renamed to match Da Vinci v3 mockups: Lee → **Mom (Ruth)** (Sundance Square, Fort Worth); new **Dad (Tom)** (Main St, Grapevine; on foot, alone, danger high). Kids Mia and Noah and dog Biscuit keep their names because the mockups and NOTES.md don't name them. Members are still spread across DFW.
- Added CHANGELOG.md (docs only).

## 0.6.2 (14), d744df7
- Bug fixes: the popup travel-mode tile and each member's route home now use that member's own mode instead of the global picker.
- The last-updated time now sits below the popup photo, so it no longer overlaps the age badge.
- The number of hotspots shown during BUG OUT is logged to logcat (tag `BugOut`). The sample run showed 482 of 11,038.

## 0.6.1 (13), a1e7df7
- Dark map style plus a member popup that matches the v3 dark mockups:
  - Photo, last seen, and a CAN'T MAKE IT tag.
  - Tiles for alone, mode and danger (danger shows bars).
  - Mode-specific action buttons, the latest A-tier report, and a message field.
- Two-way family messaging over the shared store-and-forward queue, with status queued → relayed, no reply yet → replied. Demo buttons simulate a fire truck, phone or Starlink relay.
- Every member photo has an age badge and a last-updated clock time. Photos never fade.

## 0.6.0 (12), 09f9eed
- Family map: one family color, a distinct color per category, dots when zoomed out and icons when zoomed in, and avatars (adult, kid, dog).
- Lines and badges:
  - A dotted line to each member and their route line.
  - A time-to-reach badge on each member, shown red when the route calculation says they can't make it.
  - The route home reroutes automatically and shows a status.
- Sharing:
  - Two-way sharing with a store-and-forward queue.
  - Updates are prioritized location first, then kids first.
- Popup and legend:
  - The member popup shows triage first.
  - A legend sheet is added.
- Da Vinci v3 art pack: palette, 15 VectorDrawable icons, avatars and the legend. Authority labels are A0–A5.
- Only hotspots within 0.5 mi of the current or alternate routes are drawn; the full database stays on the phone.
- A staffed station off the route is still shown. An empty station on the route is moved to the bottom of the list but not hidden.

## 0.5.5 (11), 7596ccb
- During BUG OUT, the reasons and the scenario line collapse into one compact chip that expands.

## 0.5.4 (10), 204792b
- Family lines on by default and a sample family across DFW.
- Reunion priority: the parent can override authority routing; the override is logged and both routes are shown.
- Live blocked reasons, an alternative route and a meet point.

## 0.5.3 (9), 9d30167
- Authority is never hard-locked: override, audit log and weighted sync bandwidth.
- Added substations and water data.
- 48dp Open/Close chips and a Family lines switch.

## 0.5.0 (6), 5dbb439 (plus an earlier 0.5.0 commit, ef3a2c8)
- Map-first layout with minimizable sheets.
- Inventory sheet with text and voice input.
- Small Simulate 911 button, a scenario picker (Earthquake by default) and a suggested out/in path.
- Bridge and hotspot report menus.
- US units and a scale bar.
- EIA, OSM water and FEMA NSS data feeds.

## 0.4.0 (5), 8442a93
- First commit of the Android app: the v2 screens, simulated 911 → BUG OUT, DFW sample data, GPS centering and a Home setting, a 10-mi offline area, local PMTiles, and real OSM hotspots with a reach estimate.

## 0.1.0 (1), no separate commit
- First working build, sideloaded to the Moto G before the code was committed. Its code is included in 0.4.0 (8442a93).
