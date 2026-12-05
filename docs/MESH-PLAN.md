# BugOutToolKit: Real Radio Mesh, feature plan (Saxon draft, 2026-10-14, PLANNING ONLY)

## 1. Radios on Android (what each can do)
| Radio | Range (typ.) | Use in mesh | Notes |
|---|---|---|---|
| BLE advertising/scan | ~100-300 ft | Discovery + tiny beacons (alerts, "I'm OK") | Low power; works screen-off with foreground service; ~20-250 bytes/adv |
| BLE GATT | ~100 ft | Small message exchange | Reliable, slow |
| Classic Bluetooth RFCOMM | ~30 ft | Fallback to older phones | Needs pairing-ish UX |
| Wi-Fi Direct (P2P) | ~200-600 ft | Bulk sync (maps deltas, photos) | One group owner; drops normal Wi-Fi on some phones |
| Wi-Fi Aware (NAN) | ~300 ft | Best peer-to-peer data, no AP | Hardware support varies, so check Moto G with isAvailable() |
| Google Nearby Connections | wraps BLE+BT+Wi-Fi | Fastest path to working mesh | Needs Play Services, so keep a raw fallback |
| Cellular / internet | wide | Uplink when any node has signal; push to Chris's devices | Relay nodes forward signed deltas |
| Starlink / LAN Wi-Fi | wide | Same as cellular uplink | Treat as just "internet available" |
| LoRa via USB/BT dongle (optional) | miles | Long-haul text beacons | Future add-on (Meshtastic-compatible) |
| NFC | touch | Key exchange / trust pairing | Great for "add family" securely |

## 2. Permissions
- Android 12+: BLUETOOTH_SCAN (neverForLocation), BLUETOOTH_ADVERTISE, BLUETOOTH_CONNECT.
- Android 13+: NEARBY_WIFI_DEVICES (neverForLocation) for Wi-Fi Direct/Aware.
- ACCESS_FINE_LOCATION only for features that truly need location (map); not for mesh.
- FOREGROUND_SERVICE + FOREGROUND_SERVICE_CONNECTED_DEVICE (Android 14) for background relay; POST_NOTIFICATIONS.
- Ask in context, one radio at a time, with a plain-English reason. App works with any subset.

## 3. Offline mesh relay design
- Store-and-forward (DTN): every message = signed envelope {id, type, priority, TTL hops, expiry, cell, payload}.
- Gossip with dedupe by id; priority queue (life-threat alerts > family check-ins > reports > map deltas).
- Bandwidth classes: BLE carries only small alerts/check-ins; Wi-Fi carries bulk.
- Any node that reaches internet uplinks queued items and pulls official alerts back down into the mesh.
- Battery modes: Normal / Saver (BLE only, duty-cycled) / Grid-down (relay priority, user-visible).
- Push to Chris's other devices: his devices pair as "own devices" (NFC/QR) and get everything over mesh or internet.

## 4. Security (private by default, explicit overrides)
- Relaying is ON for encrypted blobs only; the relay can't read them.
- Family/own-device messages: end-to-end encrypted (keys exchanged by QR/NFC in person).
- Public reports: signed and anonymized to the coarse grid; no device IDs, names or exact location.
- Rotating BLE identifiers so phones can't be tracked.
- Overrides are explicit toggles with clear wording (e.g. "Share my exact location with family").
- Alert pushes follow existing rules: crowd-only pushes only in grid-down or high-threat-in-path cases.
- Rate limits + reputation stop mesh flooding; messages from unknown keys are lowest priority.

## 5. Test plan
1. Capability probe screen on the Moto G: lists which radios and APIs actually work (Aware? Direct? BLE adv?).
2. Two-device: Moto G + Chris's second device, airplane mode + BT/Wi-Fi only: send check-in, alert, photo.
3. Three-hop: A-B-C in a line, A and C out of range; verify relay, dedupe, and TTL.
4. Range walk in feet/miles, screen off, 1 h battery drain per mode.
5. Uplink test: one node gets cell back, so the queue flushes and the other devices receive.
6. Security: relay can't read family messages; captured BLE ads show no stable ID.
7. Permission-denied paths: app still works with each radio refused.

## 6. More feature ideas (pick 2-4)
- A. LoRa/Meshtastic bridge: miles of range with a $30 radio, ideal for rural bug-outs.
- B. "I'm OK" one-tap family check-in that rides the mesh, with last-seen time + rough area.
- C. Offline map/tile sharing over Wi-Fi Direct so one phone with maps seeds the group.
- D. Mesh coverage view: show nearby relay count and best direction to walk for signal.

## 7. Seamless end-user experience (Chris core requirement, 2026-10-14)
- The user NEVER picks a radio. No radio settings on the main UI; selection is automatic logic.
- Selection is based on what is actually visible right now, and is energy-aware.
- Fallback chain per message:
  1. Bluetooth (BLE) first: lowest power; use if any peer is visible.
  2. Wi-Fi (Aware/Direct) if Bluetooth finds no peer.
  3. Cellular/internet if Wi-Fi finds no peer.
  4. If cellular is down: use the longest-range radio available (Wi-Fi) and keep store-and-forward queuing.
- Big payloads: new messages over 512 B skip BLE; a transfer already in progress may finish on BLE if nothing else is up (setting, default ON).
- Retries never block: they run in a non-blocking background recheck loop. The fast chain is 20/40/15 s, 75 s worst case (see SPEC §3).
- Energy: scans are duty-cycled, and slow down on low battery; SOS and life-threat alerts skip radio selection and go out on all awake radios, waking sleeping ones.
- The user only sees a simple status: "Connected via nearby phones / Wi-Fi / cell" and a queued-message count.
- Advanced radio info lives in a diagnostics screen only (for testing), never required.
- **Step 4 vs battery (cross-ref §10):** in the below-20% battery tier, the cell-down Wi-Fi fallback is used only for SOS and life-threat alerts. The battery tier takes precedence.

## How it works for the end user
1. You never choose a radio. The app tries nearby phones over Bluetooth, then Wi-Fi, then cell, and if cell is down it keeps relaying phone to phone over Wi-Fi.
2. It saves battery when you're low and unplugged, but life-threat alerts go out at once on every radio.
3. You only see a simple connection status and how many messages are waiting, and relaying phones can't read your messages or see exactly where you are.

## 8. Our own protocol: one transport-agnostic layer (Chris's original idea, 2026-10-14)
The app speaks ONE protocol of its own. The radios are just pipes underneath it.

```
 App features (alerts, check-ins, reports, maps, own-device sync)
            |
  Mesh Protocol layer  <- envelopes, routing, dedupe, priority queue,
            |              store-and-forward, AUTO radio switching (§7)
  ----------+-----------+-----------+----------+-------------
  BLE adapter  Wi-Fi Aware/Direct  Cell/Internet  LoRa (opt)  NFC (pairing)
```
- **Adapters** each implement the same small interface: `isAvailable()`, `peersVisible()`, `costPerByte/energy`, `maxPayload`, `send(frame, peer)`, `onReceive(frame)`. Each talks to its radio independently.
- **The protocol layer owns all decisions**: which adapter carries each envelope (the §7 fallback chain and the no-user-choice rule live here), cross-radio relay (a message received on BLE can leave on Wi-Fi or cell), and climbing back to cheaper radios.
- **Cross-radio bridging**: any phone with two radios is automatically a bridge between them (e.g., BLE-only phones reach the internet via a phone that has cell).
- **One envelope format everywhere** (Perseus SPEC §1), so features never know or care which radio was used.
- New radios = new adapter only; no feature code changes.
- Owners: Saxon (plan), Perseus (spec/coordination), Helios (protocol, security, harness).

## 9. Buffer layer (Chris, 11:41 AM CT)
- **Placement:** the buffer layer sits between the Mesh Protocol layer and the radio adapters.
- **Sends:** chunked and resumable, with per-chunk acks, keyed by transfer id plus byte offset (Helios framing).
- **Reassembly:** the receiver reassembles and dedups across all radios, so nothing is lost or duplicated on handoff.
- **Resume on any radio:** the unacked range is re-chunked when the new radio's maxPayload is smaller.
- **Unstable radios:** drop, return and flap are handled with debounce and hysteresis, and a flapping radio is penalized so the phone doesn't thrash.
- **Restarts:** store-and-forward state is persisted and survives app or phone restarts.
- **Radio choice and climbing back** (the cell-down fallback is LoRa only if attached and enabled, which is off by default; otherwise Wi-Fi): see Perseus SPEC §3b.
- All numbers are adjustable defaults; see SPEC §3a-3c for the defaults and Helios's drills.
- **LOCKED (Chris, 11:47 AM CT): buffer and user-notification behavior**
  - **Everything is buffered:** every message, talk, chat or data item.
  - **Silent resume:** when any radio reconnects, sending resumes where it left off. The user isn't notified of drops or handoffs.
  - **The only notification:** when no connection of any kind is available, one pop-up says data was cut off mid-send and that messages will keep sending automatically once data or signal returns.
  - **Once per outage:** the pop-up shows only after all radios have been down for 10 s (adjustable debounce), so brief flaps don't trigger it. It clears automatically when sending resumes.
- **Drills:** the "data was cut off" pop-up never shows during drills unless it is clearly labeled **DRILL**.

## 10. Concurrent radios + energy budget (Chris, 11:46 AM CT)
- **Radios run in parallel, not either/or.** BLE stays up as the low-power layer for people walking nearby, while Wi-Fi runs alongside it for long-range or passing contacts, such as a fire truck driving by. The protocol layer intermeshes data across all active radios.
- **Two separate decisions:** an energy budget picks which radios stay awake (by battery tier and what's visible). The §7 chain and the cheapest-capable rule then pick a link per message or peer among the active radios.
- **SOS and life-threat alerts** skip selection and go out on all awake radios, waking sleeping ones. Buffer, hysteresis and flap rules apply per link and per transfer. The 15 s spacing applies only to waking or sleeping a radio.
- **Dedup and bridging:** messages are deduped across radios, and bridging between radios is allowed.
- **Battery tiers** (adjustable): charging = everything on; ≥ 50% = BLE plus periodic Wi-Fi; 20-49% = lighter; < 20% = BLE only, and Wi-Fi only for SOS and life-threat items; < 5% = SOS only. See Perseus SPEC §3d-3e.
- **FUTURE, not tested now:** Starlink direct-to-cell satellite texting through carrier partners (for example T-Mobile), as just another uplink adapter. It is unknown whether Chris's devices support it. Off by default.
- **Cross-ref §7 step 4:** below 20% battery, the cell-down Wi-Fi fallback carries only SOS and life-threat alerts. This tier overrides step 4.

## 11. App distribution over the mesh (Chris, 11:50 AM CT)
- **Scenario:** 50 people in a crowd, 10 without the app. An app holder sends them BugOutToolKit with no internet and no Play Store. We never publish to Play, and this is defensive, civilian design only.
- **"App send" message type**, gated by a token: the recipient sees or enters a six-digit code to unlock the transfer.
- **First hop to a phone without the app**, using OS-native paths:
  - Android Quick Share/Nearby Share, or
  - the sender's local-only hotspot serving a simple local page with the APK, gated by the code.
- **Integrity:** the APK is signed with our release key. The app serves only its own installed, verified APK, and the page shows the expected signing-cert SHA-256 fingerprint. Android enforces signature continuity on updates, which blocks tampered builds.
- **Recipient:** allows "install unknown apps" for their browser or file app (plain steps are in the SPEC).
- **Transfer:**
  - Large and resumable through the buffer layer (§9), at priority below SOS and life-threat alerts.
  - Energy budget: the sender needs at least 30% battery or to be charging, and serves at most 3 recipients at once.
  - Never sent over BLE.
- **Code rules:** expires in 5 min, single use per recipient, and 5 wrong tries trigger a 10-min lockout, all as settings. New installs start at mesh trust level 0.
- Details and drills: Perseus SPEC §3f.
- **Battery for sharing:** sharing the stage 1 core is allowed at any battery level above the SOS-only tier (5%). The 30%-or-charging rule applies only to stage 2 packs and concurrent bulk transfers.

### 11a. Staged transmission (Chris, 11:51 AM CT)
- **Why:** the full app is about 600 MB, roughly 2 hours over BLE, so it is sent in two stages.
- **Stage 1, the core:** a minimal signed base APK with alerts, SOS and the mesh client.
  - It goes over the fastest OS-native path available: Quick Share, the local-only hotspot page, or Wi-Fi Direct. BLE is never used for bulk.
  - Target core size is TBD pending Ada's audit, with a placeholder goal of 30 MB or less (adjustable).
- **Stage 2, the rest:** maps, assets and guidance packs, sent as signed, resumable chunks through the buffer layer (§9).
  - Fetched in the background only when the energy budget and radio quietness allow, always below SOS and alert traffic.
  - A signed manifest lists each pack's hash, size and priority, and every piece is verified before use.
  - Packs can come from any app peer, not only the original sender, or from the internet when it's up.
- **Android mechanism:** Play asset packs and dynamic feature modules only work offline when sideloaded as split APKs, so we use downloadable **data packs that the app verifies itself**. All code stays in the signed base APK.
- Details and drills: SPEC §3f "Staged transmission".
- **Map data (Chris, 11:52 AM CT):** the 600 MB is most likely map data, so the core APK ships with **no maps**. Map tiles come in the stage 2 bulk, nearest area first and expanding outward.
- **Stage 1 includes App send:** the core includes the App send feature (§11), so every new phone can pass the app on.

## 12. All five transports + emergency auto-activation (Chris, 12:04 PM CT)
- **Five adapters, one interface (§8):** Google Nearby Connections, BLE, Wi-Fi Aware, Wi-Fi Direct and LoRa (Meshtastic-class). All sit behind the same adapter interface, with the protocol and buffer layers above them.
- **Normal mode:** a radio is used when the user has it on.
- **Emergency mode (default ON):** auto-activates in a dire situation, using the existing trigger list. Each trigger is an adjustable setting with a safe default:
  - grid-down per area (2+ independent suspect feeds);
  - the high-threat heading-at-user override;
  - an official life-threat alert for the user's area;
  - the user's own SOS.
- **Battery in emergency mode:** the tiers (§10) bias toward staying reachable, keeping BLE plus periodic Wi-Fi awake one tier lower than normal. SOS keeps working at every level.
- **LoRa hardware** needs an OK-REQUEST to Chris (through Eve) before any purchase.
- **Android limit, stated plainly:** on Android 13+ (API 33+), an app **cannot turn Bluetooth or Wi-Fi on by itself**; the user must. What the app can do:
  - use the radios that are already on;
  - prompt the user (`BluetoothAdapter.ACTION_REQUEST_ENABLE` dialog);
  - open the system panel (`Settings.Panel.ACTION_WIFI` / `ACTION_INTERNET_CONNECTIVITY`) for one-tap enable;
  - keep the runtime permissions granted persistently, so once a radio is on the mesh starts with no further prompts.
- Details: Perseus SPEC §3g.
