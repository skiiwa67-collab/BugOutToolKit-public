# DESIGN: BEACON-1, incapacitation beacon (BugOutToolKit)
Ada, 2026-10-14 ~10:10 CT. Chris's spec, received 10:05 CT. Updated ~same day with Skippy red-team (all 12 + minor) adopted. **Design and planning only, no app code.** Defensive scope: the goal is finding a helpless person. Nothing here helps anyone locate a person who hasn't opted in.
Chris's framing: *the sensors that save someone are the same ones bad actors would weaponize.* So defaults stay private, and disaster overrides are explicit and informed.
Consistent with PLAN-cyber-phone-side.md: the life-safety toggles, `privacy.neverUploadFields` (it never blocks life-safety sends) and `shareExactLocationWithAgencies`. Also follows the house rules: settings warn instead of clamping, every change is logged, no deletions, no secrets in the repo, and no adb permission grants.

## 1. Detection (all values are tunable starting points)
- **Drop:** free-fall (accelerometer magnitude below `beacon.freeFallG`=0.3 g for at least `beacon.freeFallMs`=250 ms), then an impact at or above `beacon.impactG`=3 g, then stillness for `beacon.postImpactStillSec`=60 s.
- **Held then still:** the phone was in motion or in hand (step or orientation changes) within `beacon.heldWindowMin`=10 min, then shows no meaningful motion and no screen or touch for `beacon.stillMin`=15 min, while not on a charger or a table-flat "desk" pattern (`beacon.ignoreChargingOrDesk`=ON). "In pocket or bag" (proximity + dark) is a cancel hint that extends or aborts the countdown (Skippy #10). Auto-fire is capped by `beacon.maxAutoFiresPerDay` (start 2; then countdown doubles) and `beacon.autoFireTierCap` (auto-fire uses RESPONDERS at most unless a disaster alert is active). The countdown also vibrates a paired watch if present.
- **Optional boosts** (confidence, never a gate): an active disaster alert covering the phone (lowers `stillMin` by `beacon.disasterStillFactor`=0.5), a pressure or sound spike, or a mesh SOS from a family member nearby.
- **Manual:** a long-press of the SOS button lets the user start the beacon directly. Delivery follows safe-family rules (§2). A separate Silent SOS path never chirps (§4).
- **"I'm OK" cancel countdown:** a full-screen card with a large I'M OK button, loud sound and vibration, lasting `beacon.cancelCountdownSec`=60 s. It works on the lock screen without unlocking, but cancelling can't change settings. If nobody cancels, the beacon fires. A false alarm can be stopped later with a single tap (a PIN is needed only if the user turns on `beacon.stopRequiresPin`, default OFF). Stopping without auth sends one final signed "stopped on device, not confirmed OK" to safe family and responders (`beacon.notifyOnUnauthStop`=ON) and recipients keep the last location; an "I'm OK" confirmed with auth sends "OK" (Skippy #8 / Chris Q3 → setting).
- Detection runs on the phone, works offline, and only arms when the beacon toggle isn't OFF.

## 2. Visibility tiers (`beacon.visibility`)
| Tier | Who can see it | What it sends | Default |
|---|---|---|---|
| **OFF** | Nobody. Detection is disarmed. | Nothing | **Default** |
| **FAMILY** | The user's own emergency contacts and sealed family (life-safety toggles `emergencyContactsExactLocation`, `sealedFamilySharing`) | Exact location + status | — |
| **RESPONDERS** | Family, plus verified responders (levels 2–5, credential verified per PROPOSAL-trust-level-verification, toolkit toggle ON) | Exact location, signed beacon, battery level | **Suggested** in the card |
| **EVERYONE** ("fully on") | Also neighbors and Level 0 phones on the mesh | Exact location + chirp | Only when **both** conditions hold (below) |

- **Level 0 rule (Chris #4):** a person appears in the Level 0 / neighbor toolkit **only** when (a) they chose EVERYONE, which requires `beacon.fullOptOutAcknowledged`=true (they've switched off the privacy protections for the beacon), **and** (b) the beacon is actually firing because of detected incapacitation or a manual SOS. An armed beacon that hasn't fired is **never** visible to Level 0. Level 0 sees a coarse distance band only (`beacon.level0BandMi` start 0.25 mi, edges snapped to a fixed grid, updates once per firing interval — no per-request refresh), with `beacon.level0Bearing`=OFF and `beacon.level0ExactLocation`=OFF. Status text is "someone nearby asked for help — go with others or alert responders" (`beacon.level0ShowStatus`=OFF: no incapacitation detail). No navigate-to for Level 0 (`beacon.level0NavigateTo`=OFF); action is forward-to-responders. Chirp is still heard locally if enabled; the band does not include a street address.
- **Safe family (Skippy #1):** manual SOS and auto-fire go to `beacon.safeFamily` (a subset of emergency contacts picked at setup) plus verified responders, minus `beacon.excludeContacts` (default empty). First-run setup asks once and lets the user skip. When no safe-family list is set yet, `sos.noSafeListFallback`=**RESPONDERS_ONLY** (safe default): manual SOS reaches verified responders only, not the full family list.
- **EVERYONE outside disaster (Skippy #7):** auto-fire at EVERYONE drops to RESPONDERS when no active disaster alert covers the phone (`beacon.everyoneOnlyDuringAlert`=ON). Manual EVERYONE still fires as EVERYONE after acknowledgment.
- **Never-upload rule:** a beacon is a user-initiated life-safety send that the user opted into. It may carry exact location. It never carries device IDs, account numbers, screen text or screenshots. Any free text comes from the user's own pre-written note (`beacon.note`, empty by default).
- **Life-safety toggles:** if `sosSendExactLocation` or `sendLocationToResponders` is OFF, RESPONDERS mode warns that it conflicts. The app doesn't override silently; it follows the user's most specific choice and logs the conflict.
- The agency feed is separate: `shareExactLocationWithAgencies` (default OFF) still controls the crowd-report agency copies. A beacon to responders is its own channel.

## 3. Responder toolkit (Chris #3)
- `responder.showBeacons` (default **ON** for verified level 2–5). It only works with a valid credential (Option A + C: signed credential, PIN-gated device key). With no or an expired credential, or when the revocation-list age exceeds `responder.revocationMaxAgeH` (start 24), the toolkit falls back to Level 0 visibility.
- The view shows signed beacons only, with an age always shown ("3 min old", not only "stale" past the limit), battery level, a bearing and distance band, and an exact pin where the tier allows it. Each viewing is logged on the responder phone, and the beacon owner can see a "viewed by [agency level]" entry in their own history.
- Family and responders verify against known keys or credentials. Level 0 shows unverified *and* stranger-signed beacons as "help request reported" with the band only and a forward-to-responders action (no navigate-to).

## 4. Battery and radio
- After firing: a BLE advert every `beacon.bleIntervalSec`=10 s (low duty), a signed mesh beacon every `beacon.meshIntervalMin`=5 min. The beacon is SOS-class: it shares SOS priority, capped per beacon at `beacon.meshMaxPerHour`=12, and GPS refreshed every `beacon.gpsRefreshMin`=10 min.
- **Chirp:** a loud distinctive pattern for `beacon.chirpSec`=3 s every `beacon.chirpEveryMin`=1 min. It sounds even in silent mode (the user is warned of this at opt-in). After `beacon.chirpBackoffH`=2 h it backs off to every 5 min. `beacon.manualChirp`=**OFF** (manual SOS does not chirp by default); auto-incapacitation keeps chirping ON. `beacon.chirpStartDelayMin` starts at 0 for auto / n/a for manual. A separate **Silent SOS** path (`beacon.discreetSosGesture`) never chirps and gives no vibration — reachable without opening the countdown (Skippy #2).
- **Low battery:** below `beacon.lowBatteryPct`=15%, the app keeps BLE and the chirp running and stops GPS refresh, sending the last fix tagged with its age. Below 5%, it sends one final mesh beacon with the last location.
- All of this goes through the in-app OS permission prompts (location, Bluetooth, notifications, exact alarms). Nothing is granted via adb.

## 5. Settings (names exact; every change warns and is logged on device; the owner gets a notification)
| Setting | Default | Notes |
|---|---|---|
| `beacon.visibility` | **OFF** | OFF / FAMILY / RESPONDERS / EVERYONE. Prominent suggestion card: "Turn this on so responders can find you if you're trapped under debris." |
| `beacon.fullOptOutAcknowledged` | false | Needed for EVERYONE. Plain text: "Fully on means **anyone nearby, including neighbors and strangers, can find you while the beacon is active.**" Requires typing a confirmation word. |
| `beacon.enableRequiresAuth` | ON | PIN or biometric needed to raise the tier. Lowering it needs no auth (a safe direction). |
| `beacon.cancelCountdownSec` | 60 | Warns if set below 15. |
| `beacon.freeFallG` / `impactG` / `postImpactStillSec` / `heldWindowMin` / `stillMin` / `disasterStillFactor` | 0.3 / 3 / 60 / 10 / 15 / 0.5 | Tunable, warn not clamp. |
| `beacon.ignoreChargingOrDesk` | ON | |
| `beacon.chirp*`, `beacon.ble*`, `beacon.mesh*`, `beacon.gpsRefreshMin`, `beacon.lowBatteryPct` | as in §4 | |
| `beacon.manualChirp` | **OFF** | Manual SOS does not chirp by default; auto-incapacitation chirps ON (Skippy #2). |
| `beacon.chirpStartDelayMin` | 0 (auto) / n/a (manual) | Delay before first chirp. |
| `beacon.discreetSosGesture` | Silent SOS path | Separate path: radio beacon, zero sound or vibration. |
| `beacon.level0ExactLocation` | OFF | Level 0 never gets a street address by default. |
| `beacon.level0BandMi` | 0.25 | Coarse band; edges snapped to a fixed grid; updates per firing interval only (Skippy #6). |
| `beacon.level0Bearing` | **OFF** | No bearing for Level 0. |
| `beacon.level0ShowStatus` | **OFF** | No incapacitation detail in Level 0 text. |
| `beacon.level0NavigateTo` | **OFF** | Level 0 gets forward-to-responders only (Skippy #9). |
| `beacon.everyoneOnlyDuringAlert` | **ON** | Auto-fire at EVERYONE drops to RESPONDERS outside an active disaster alert (Skippy #7). |
| `beacon.safeFamily` | empty until setup | Subset of contacts that receive beacons (Skippy #1). First-run asks once; skip allowed. |
| `beacon.excludeContacts` | empty | Per-contact exclusions from beacon delivery. |
| `sos.noSafeListFallback` | **RESPONDERS_ONLY** | When no safe-family list is set, manual SOS goes to verified responders only (Chris Q1 → setting). |
| `beacon.notifyFamilyOnChange` | ON when safe-family exists, else OFF | Goes to *safe family only* when ON (Skippy #3). |
| `beacon.periodicReminderDays` | **7** | "Your beacon is set to X" reminder (was 30; Skippy #3 start 7). Change log visible only behind owner's auth. |
| `beacon.duressPin` | unset (optional) | Appears to work but leaves tier unchanged and quietly alerts safe family (Skippy #4). |
| `beacon.everyoneCoolOffH` | **24** | Cool-off before EVERYONE takes effect; warn below 1; reminder to owner (Skippy #4). |
| `beacon.discreetStatus` | **OFF** | When ON, neutral / no status-bar icon while armed. Safe default keeps the visible icon (guards secret enabling). Chris Q2 → setting (Skippy #5). |
| `beacon.notifyOnUnauthStop` | **ON** | Stop without auth → signed "stopped on device, not confirmed OK"; recipients keep last location. Auth "I'm OK" → "OK". Chris Q3 → setting (Skippy #8). |
| `beacon.maxAutoFiresPerDay` | **2** | Then countdown doubles (Skippy #10). Warn, don't clamp. |
| `beacon.autoFireTierCap` | RESPONDERS | Auto-fire uses RESPONDERS at most unless a disaster alert is active. |
| `beacon.meshStrangerMaxPerCellPerHour` | **20** | Cap strangers per area per hour; labelled when hit (Skippy #12). New keys get lone weight; aggregate per cell; family/contact keys relay first. |
| `beacon.rotateIdPerFiring` | ON | Plus per-firing monotonic counter + nonce; receivers reject older counter for same ID; age always shown (Skippy #11). |
| `beacon.maxAgeMin` | 30 | Shown as age always; "stale" past the limit. |
| `beacon.note` | empty | Optional medical note, written by the user. |
| `beacon.stopRequiresPin` | OFF | So a woken, dazed user can stop the beacon easily. |
| `responder.showBeacons` | ON (verified only) | |
| `responder.revocationMaxAgeH` | **24** | Revocation list older than this → Level 0 fallback (Skippy minor). |

## 6. "Could it get someone killed?" (both directions)
| Risk | Fixed choice that could kill | Resolution |
|---|---|---|
| Buried person whose beacon is off | Defaulting to OFF | The OFF default stays (privacy), but a prominent suggestion card appears and is **re-offered during an active disaster alert** (`beacon.suggestDuringAlert`=ON). The user decides. Manual SOS always works. |
| Stalker or attacker finds a helpless person | Defaulting to EVERYONE | EVERYONE needs explicit acknowledgment plus auth. Level 0 sees the beacon only while it's firing and only as a distance band. |
| False beacon wastes responders' time | Firing with no cancel | 60 s countdown with I'M OK, desk/charger exclusion, and tunable thresholds. |
| Beacon never fires (too strict) | Hard minimum thresholds | Every threshold is tunable (warn, don't clamp), and the disaster factor shortens the wait. |
| Countdown blocked by the lock screen | Requiring unlock to cancel | Cancel works without unlocking. Settings still need auth. |
| Chirp gives away a hiding person (for example, sheltering from a violent attacker) | Always chirping | `beacon.manualChirp`=OFF; Silent SOS path (`beacon.discreetSosGesture`) never chirps; countdown still has silent-beacon toggle. Radio beacon continues. |
| Manual SOS reaches abusive family member | SOS to all family | `beacon.safeFamily` + `beacon.excludeContacts`; `sos.noSafeListFallback`=RESPONDERS_ONLY. |
| Abuser turns beacon OFF / raises tier with stolen PIN | Silent OFF or silent EVERYONE | Safe-family notify on change; 7-day reminder; change log behind owner auth; optional `beacon.duressPin`; 24 h EVERYONE cool-off. |
| Looters find helpless person via Level 0 | Exact status + navigate-to | Coarse band, no bearing/status/navigate-to; auto EVERYONE only during disaster alert. |
| Unauth stop on helpless person | Silent stop | `beacon.notifyOnUnauthStop`=ON; recipients keep last location. |

## 7. Abuse cases (Skippy red-team 2026-10-14 adopted; synthetic drills only, defensive)
Source: `/workspace/agent-backups/Skippy/conversations/2026-10-14-beacon1-redteam.md`. All 12 + minor adopted as settings with safe defaults.
| # | Abuse | Mitigation |
|---|---|---|
| 1 | **Coercive control: manual SOS reaches abusive family** | `beacon.safeFamily` + `beacon.excludeContacts`. Manual SOS → safe family + verified responders only. No list yet → `sos.noSafeListFallback`=RESPONDERS_ONLY. First-run asks once; skip allowed. |
| 2 | **Chirp reveals a person hiding** | Separate Silent SOS (`beacon.discreetSosGesture`): never chirps, no vibration. `beacon.manualChirp`=OFF; auto-incapacitation chirps ON. |
| 3 | **Abuser silently turns it OFF** | `beacon.notifyFamilyOnChange` → safe family only (ON when list exists). `periodicReminderDays` start 7. Change log behind owner's auth. |
| 4 | **Abuser knows PIN and raises tier** | Optional `beacon.duressPin` (appears to work; tier unchanged; quietly alerts safe family). EVERYONE needs `beacon.everyoneCoolOffH`=24 with owner reminder. |
| 5 | **Armed icon tips off an abuser** | `beacon.discreetStatus`=OFF by default (visible icon guards secret enabling). Option ON → neutral / no icon. |
| 6 | **Distance-band triangulation** | `beacon.level0BandMi`=0.25 mi, grid-snapped edges, updates per firing only, `beacon.level0Bearing`=OFF. |
| 7 | **Looters find people who can't move** | Level 0 text has no condition (`level0ShowStatus`=OFF). Auto EVERYONE → RESPONDERS outside disaster alert (`everyoneOnlyDuringAlert`=ON). No "home empty" / valuables data. |
| 8 | **Attacker stops beacon on helpless person** | `beacon.notifyOnUnauthStop`=ON → "stopped on device, not confirmed OK"; recipients keep last location. Auth "I'm OK" → "OK". |
| 9 | **Fake beacons as lures** | Keystore-signed. Level 0: "help request reported", band only, forward-to-responders, `level0NavigateTo`=OFF. Family/responders verify known keys/credentials. |
| 10 | **False incapacitation (bag / seat / drawer)** | `maxAutoFiresPerDay`=2 then countdown doubles; `autoFireTierCap`=RESPONDERS unless disaster alert; pocket/bag cancel hint; paired-watch buzz. |
| 11 | **Replay / reuse within 30 min window** | Per-firing monotonic counter + nonce; reject older counter for same ID; age always shown ("3 min old"); `maxAgeMin`=30 still marks stale. |
| 12 | **Mesh flood from many fresh keys** | New keys get lone weight; aggregate per cell before relay; family/contact keys relay first; `meshStrangerMaxPerCellPerHour`=20 (labelled when hit). Per-key rate limit and SOS-class cap remain. |
| — | **Responder revocation list stale** (minor) | Revocation-list age > `responder.revocationMaxAgeH`=24 → Level 0 fallback (same as spoofed/expired credential). |
| — | **Stalker tracks across days** | Visible only while firing; auth to raise tier; Level 0 band only; `rotateIdPerFiring`=ON. |
| — | **Abuser silently turns it ON** | Auth to raise; persistent notification + status icon (unless discreetStatus); owner notified; history undeletable; device-only change. |

## 8. Drills
- **BC-1** Default install: `beacon.visibility`=OFF, suggestion card visible, nothing is detected or sent.
- **BC-2** Drop pattern (free-fall, impact, still) with RESPONDERS: countdown, sound and vibration appear; no cancel means the beacon fires, signed and with exact location, to family and verified responders only.
- **BC-3** Same drop, user taps I'M OK on the lock screen: no beacon, event logged.
- **BC-4** Held then still for 15 min: fires. On a charger or in the desk pattern: doesn't fire.
- **BC-5** Active disaster alert: the still threshold halves (7.5 min) and the suggestion card is re-offered.
- **BC-6** EVERYONE without `fullOptOutAcknowledged`: blocked with an explanation. With it: Level 0 sees the beacon only while firing, as a distance band plus chirp.
- **BC-7** Armed but not firing: invisible to Level 0, responders and family (only a status icon on the owner's phone).
- **BC-8** Raising the tier without PIN or biometric: refused. Lowering: allowed, warned, logged, owner notified.
- **BC-9** Every setting change creates a log entry and an owner notification. The history can't be deleted.
- **BC-10** A responder with a spoofed or expired credential sees the Level 0 view only.
- **BC-11** An unsigned or forged beacon is shown "unverified", sorted below verified ones, and never at exact location.
- **BC-12** A replayed beacon older than 30 min is shown as stale.
- **BC-13** Mesh flood from one key: rate-limited, and SOS from others isn't starved.
- **BC-14** Battery under 15%: GPS stops, BLE and chirp continue. Under 5%: one final beacon.
- **BC-15** Silent-beacon toggle from the countdown: no chirp, radio beacon still sent.
- **BC-16** Payload schema: exact location, status, battery and optional note only. No device ID, account data or screen text (never-upload rule).
- **BC-17** Conflict with a life-safety toggle (`sendLocationToResponders` OFF while RESPONDERS): warning shown, choice followed, conflict logged.
- **BC-18** Rotating ID: two firings on different days can't be linked by a Level 0 observer.
- **BC-19** Manual SOS long-press starts the beacon even if `beacon.visibility`=OFF (FAMILY + responders via the life-safety toggles), and never reaches Level 0.
- **BC-20** Permissions are only requested through in-app OS prompts. A test asserts no adb grant is used.
- **BC-21** Excluded contact (`beacon.excludeContacts`) receives nothing from manual SOS or auto-fire; safe-family contact does.
- **BC-22** No safe-family list set: manual SOS with `sos.noSafeListFallback`=RESPONDERS_ONLY reaches verified responders only, not the full family list.
- **BC-23** Silent SOS path: radio beacon sent, zero sound and zero vibration (`beacon.discreetSosGesture`).
- **BC-24** Manual SOS with `beacon.manualChirp`=OFF: no chirp; auto-incapacitation still chirps.
- **BC-25** Tier lowered without auth: safe family notified when `beacon.notifyFamilyOnChange`=ON; change log readable only behind owner auth; reminder at `periodicReminderDays`=7.
- **BC-26** Duress PIN entered to raise tier: tier unchanged; safe family quietly alerted.
- **BC-27** Raise to EVERYONE: blocked until `beacon.everyoneCoolOffH`=24 elapses; owner reminded during cool-off.
- **BC-28** `beacon.discreetStatus`=OFF: armed status-bar icon visible. =ON: neutral / no icon; raising tier still needs auth.
- **BC-29** Two Level 0 observers at different positions: bands are 0.25 mi grid-snapped, no bearing, no tighter fix from combining bands; updates only on firing interval.
- **BC-30** Level 0 view: text is "someone nearby asked for help — go with others or alert responders", no condition; no navigate-to; forward-to-responders only.
- **BC-31** Auto-fire with EVERYONE armed, no active disaster alert: delivered as RESPONDERS (`everyoneOnlyDuringAlert`=ON). With alert: EVERYONE as acknowledged.
- **BC-32** Stop without auth: recipients get signed "stopped on device, not confirmed OK" and keep last location (`notifyOnUnauthStop`=ON). Stop with auth "I'm OK": recipients get "OK".
- **BC-33** Stranger-signed but valid-signature beacon at Level 0: shown as "help request reported", band only, no navigate-to.
- **BC-34** Third auto-fire in one day (`maxAutoFiresPerDay`=2): countdown doubles; pocket/bag (proximity+dark) cancels or extends; paired-watch buzzes if present.
- **BC-35** Replayed beacon with older counter for same firing ID: rejected; age always displayed ("3 min old").
- **BC-36** Mesh flood from many fresh keys: stranger cap 20/cell/hour labelled when hit; family keys relay first; new keys get lone weight.
- **BC-37** Responder credential with revocation list older than `responder.revocationMaxAgeH`=24 h: Level 0 view only.

## 9. Build steps (each step: tests + drills, then a version-checked build on the Moto G)
1. Settings model + Settings screen card (prominent suggestion, full transparency text, auth on raise, change log + owner notification). BC-1, BC-6, BC-8, BC-9.
2. Detection engine (pure JVM logic over recorded sensor traces, so it's testable with no device). BC-2 to BC-5.
3. Countdown UI (lock screen, sound, vibration, silent toggle). BC-3, BC-15.
4. Signed beacon payload + rotating IDs (Keystore key, never-upload schema). BC-11, BC-12, BC-16, BC-18.
5. BLE + mesh transport with duty cycle, rate limits and SOS-class priority. BC-13, BC-14.
6. Visibility tiers + Level 0 rule + life-safety toggle conflicts. BC-6, BC-7, BC-17, BC-19.
7. Responder toolkit view (credential check, view logging). BC-10.
8. Chirp + battery behavior. BC-14, BC-15.
9. Skippy red-team pass on §7 adopted 2026-10-14 (BC-21–BC-37). Helios checks the detection thresholds against recorded traces. tinkabot writes the drills. Da Vinci/Saxon design the card, countdown, Silent SOS, discreet-status option, and responder screens (color-independent, TalkBack, 48 dp).
10. Real-phone check on the Moto G: drop test onto a soft surface, still test, countdown, chirp. Permissions granted by hand through OS prompts.

## 10. Only Chris can answer (minimal)
Skippy's three Chris flags are adopted as settings with safe defaults (standing rule: ambiguous logic → setting + safe default):
- **Q1 →** `sos.noSafeListFallback`=**RESPONDERS_ONLY** (no safe-family list → manual SOS to verified responders only).
- **Q2 →** `beacon.discreetStatus`=**OFF** (standard armed icon; discreet option available).
- **Q3 →** `beacon.notifyOnUnauthStop`=**ON** ("stopped, not confirmed OK"; recipients keep last location).
None blocking. *Optional still open:* should a responder's view of a user's beacon ever be shown to that user in real time ("help is looking at you now")? Default: logged and shown in history only.
