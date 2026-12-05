# SPEC: Mesh envelope + relay v1 (Perseus, 2026-10-14, branch radio-mesh)

Defensive, civilian use only. This spec is aligned with Saxon's plan, `docs/MESH-PLAN.md` (repo root, a52c632). Section tags such as [PLAN §3] refer to that plan. Helios owns PLAN §3-5 (protocol, security, test harness), so this spec is input to him, not an override. Every number is an adjustable setting (`mesh.*`), with the default shown. Distances are in miles. Nothing here is hardcoded.

## 1. Signed envelope [PLAN §3]
| Field | Type | Notes |
|---|---|---|
| v | u8 | Format version (1) |
| id | 16 bytes | Dedupe id = first 16 bytes of SHA-256(sender_pub, created, nonce, payload_hash) |
| type | u8 | SOS, ALERT_OFFICIAL_RELAY, ALERT_CROWD, CHECKIN_OK, REPORT, MAP_DELTA, OWN_DEVICE_SYNC |
| prio | u8 | 0 SOS > 1 life-threat alert > 2 family check-in > 3 report > 4 bulk (map/photo) [PLAN §3 order, SOS added on top] |
| hops_left | u8 | Hop TTL, default `mesh.ttl.hops`=7 (SOS 12). Not covered by the signature; relays decrement it, and a value above the class max is rejected |
| created | u32 | Unix seconds, signed |
| expires | u32 | Time TTL: SOS 24 h, alerts 6 h, check-in 12 h, reports 6 h, bulk 48 h (`mesh.ttl.time.*`) |
| cell | bytes | Coarse area only: grid cell ≥ `mesh.privacy.cellMiles`=1.0 mi, plus a 10-minute time bucket. Encrypted classes put the cell inside the ciphertext |
| sender_pub | 32 bytes | ed25519 key. Public reports use a rotating per-epoch key (`mesh.keys.rotateHours`=24) |
| enc | u8 | 0 = signed plaintext (public alerts/reports), 1 = E2E sealed (family/own devices) |
| payload | bytes | Size budget per transport, below |
| sig | 64 bytes | ed25519 over every field except hops_left |

Payload budget (`mesh.payload.max.*`): BLE advertisement 0 (beacon/id announce only), BLE GATT 512 B, Nearby 32 KB per message, Wi-Fi Aware/Direct 4 MB, cellular 4 MB. Larger items are chunked over Wi-Fi only.

## 2. Relay rules [PLAN §3, §4]
- **Store-and-forward:** keep a queue ordered by prio, then expiry. The store cap is `mesh.store.maxMB`=50. When full, evict the lowest prio and oldest first; SOS is never evicted before it expires.
- **Verify before storing:** bad signature, unknown version, expired, `created` more than `mesh.clockSkewMin`=15 min in the future, or `hops_left` above the class max means drop it. Dropped items are counted in diagnostics, never forwarded.
- **Unsigned relay packs are rejected**, always.
- **Replay rejection:** keep a seen-id cache of `mesh.seen.max`=20000 ids, held for at least the maximum time TTL. Same id = drop. The same sender + type + cell within the 10-minute bucket collapses to one item.
- **Rate limits (per sender key, sliding window):** reports 6/h, check-ins 12/h, SOS 3 per 10 min (`mesh.rate.*`). Over the limit means lowest priority, then dropped. Unknown keys rank below known ones [PLAN §4].
- **Flood control:**
  - Probabilistic rebroadcast, `mesh.gossip.p`=0.65, raised to 1.0 for SOS and official relays.
  - Skip the rebroadcast if `mesh.gossip.dupThreshold`=3 neighbors were already heard carrying the same id.
  - Per-link budget `mesh.link.kbpsCap` per transport.
- **Uplink:** any node with internet flushes the queue and pulls signed official feeds back into the mesh [PLAN §3]. Official feeds keep their native verification (for example NWS/IPAWS); they are not rejected for lacking our signature.

## 2b. Layer structure (mirrors MESH-PLAN §8 at 22c9b97; §8 wins any conflict with §3)
```
 App features (alerts, check-ins, reports, maps, own-device sync)
        |
 Mesh Protocol layer: envelopes (§1), relay rules (§2), routing, dedupe, priority queue,
        |              store-and-forward, cross-radio bridging, §3 auto-switching
 BLE | Wi-Fi Aware/Direct | Cell/Internet | LoRa (optional) | NFC (pairing only)   <- adapters
```
- **Adapter interface, identical for every radio:**
  - `isAvailable()`, `peersVisible()`, `cost` (per byte and energy, reported by the adapter), `maxPayload`
  - `send(frame, peer)`, `onReceive(frame)`. The buffer layer turns envelopes into frames.
  - Adapters hold no routing or priority logic.
- **The protocol layer owns every decision:**
  - which adapter carries each envelope (§3 lives here)
  - cross-radio relay: a message received on one radio can leave on any other
  - climbing back to cheaper radios
  - the parallel uplink and official-feed pull
- **Bridging:** any phone with two available adapters is automatically a bridge, for example from BLE-only phones to the internet.
- **One envelope format everywhere.** Features never see which radio was used, and a new radio means only a new adapter.
- **Nearby Connections** is not a separate adapter. It is an optional implementation inside the BLE and Wi-Fi adapters when Play Services is present.

## 3. Automatic radio selection (Chris core req 11:34 AM CT; matches MESH-PLAN §7 at 5f2ceac; replaces the earlier ladder)
**The user never picks a radio.** Selection is done entirely by app logic, and the main UI has no radio picker. The only manual override is the hidden debug setting `mesh.debug.forceTransport` (default: none), shown on the diagnostics screen only.

**Inputs, read live from the phone:**
- battery %, charging state and power-save mode
- which radios the probe found (`PROBE-motog-radio-capabilities.md`) and which are currently enabled and permitted
- the peers actually visible right now, and whether cellular/internet is reachable

**Uplink runs in parallel:** whenever cell or internet is reachable, the internet uplink (queue flush) and the official-feed pull run continuously alongside the chain, whatever peer transport is in use. The chain below only picks the **peer** transport.

**Fallback chain (fast: 20/40/15 s, 75 s worst case, `mesh.sel.targetSec`=75):**
1. **BLE:** one scan window, `mesh.sel.ble.windowSec`=20. Use it if any peer is visible.
2. **Wi-Fi Aware**, or Wi-Fi Direct where Aware is unavailable: one discovery window, `mesh.sel.wifi.windowSec`=40, if BLE found no peer.
3. **Cell/internet** as the carrier, if no Wi-Fi peer: reachability check `mesh.sel.cell.timeoutSec`=15.
4. **If cell is down:** use the longest-range radio actually present and available, with store-and-forward. That is LoRa if a bridge is attached and enabled (`mesh.lora.enabled`=OFF by default), otherwise Wi-Fi (§3b Q2).

**Retries never block the chain.** They run in a non-blocking background recheck loop (`mesh.sel.recheck.bleSec`=120, `wifiSec`=300, `cellSec`=180, backed off on low battery). When a cheaper radio becomes available again, the phone climbs back to it.

**Several radios with peers:** the protocol layer picks the adapter with the lowest reported `cost` whose `maxPayload` fits the envelope. When costs tie, the default order is BLE, then Wi-Fi Aware, then Wi-Fi Direct, then cell, then LoRa (`mesh.sel.tieOrder`).

**Special rules:**
- **Big payloads:** new messages over 512 B (`mesh.payload.max.bleGatt`) skip BLE. A transfer already in progress may finish on BLE if no other radio is up (`mesh.buf.bleFinishInFlight`=ON).
- **SOS and life-threat alerts (prio 0-1) skip radio selection.** They go out on all awake radios and wake any sleeping ones, ignoring the chain and the energy limits. Dedupe by id prevents double delivery.
- **Unavailable radios:** a step whose radio the probe or OS reports missing or not permitted is skipped silently.
- **Nearby and NFC:** Nearby lives inside the BLE and Wi-Fi adapters (§2b). NFC is an adapter used for in-person trust pairing only; it never carries relay traffic.

**Energy:**
- Scans are duty-cycled (`mesh.energy.dutyPct`=25).
- Below `mesh.energy.lowPct`=20 and not charging, the duty cycle drops to `mesh.energy.lowDutyPct`=10 and retry intervals are multiplied by `mesh.energy.lowBackoff`=3.
- Charging relaxes the limits.

**What the user sees:** a simple status line ("Connected via nearby phones / Wi-Fi / cell") and a queued-message count.
- **Step 4 vs battery (cross-ref §3d):** in the < 20% tier, the cell-down Wi-Fi fallback is used only for SOS and life-threat alerts. The battery tier takes precedence.

## 3a. Buffer layer (Chris, 11:41 AM CT)
The buffer layer sits between the protocol layer and the adapters: protocol, then buffer, then adapters. The protocol layer decides **what** goes **where**. The buffer makes sure every byte arrives exactly once, whatever happens to the radios. It uses Helios's byte-range framing (`SPEC-mesh-protocol.md`, 5e6da42): each chunk is identified by its transfer id plus its byte offset, and the offset serves as the chunk index. Every number is an adjustable default.

- **Transfer id:** the 8-byte envelope id prefix. Each chunk is `{transfer_id, offset, total}` plus its bytes.
- **Chunked, resumable sends:**
  - Chunk size = min(64 KB, adapter `maxPayload`) − 16-byte header (`mesh.buf.chunkMaxKB`=64).
  - Each chunk gets a per-chunk ack carrying the highest contiguous offset received plus a SACK bitmap of out-of-order ranges.
  - Ack timeout per radio: BLE 1.5 s, Wi-Fi 0.8 s, cell 4 s, LoRa 30 s, or 4× the measured round trip if that is longer (`mesh.buf.ackTimeoutMs.*`). A chunk is retried up to `mesh.buf.chunkRetries`=4 times, with backoff ×2.
  - Send window `mesh.buf.window`=8 chunks in flight.
- **Receiver reassembly and dedup:**
  - Reassembly is keyed by transfer id across **all** radios, and byte ranges already held are ignored.
  - The message is complete when the whole range is covered. The full signature is then verified; on failure the whole message is dropped.
  - Half-built transfers time out after `mesh.buf.partialTtlMin`=60 for resumable transfers and `mesh.buf.oneShotTtlSec`=120 for unacked one-shot frames (SOS: the envelope's own expiry).
- **Resume on any radio:**
  - When the radio changes, sending resumes from the last acknowledged offset on the new adapter.
  - When the new `maxPayload` is smaller, the unacked range is **re-chunked** at the new size. Offsets stay valid, so nothing is lost or duplicated.
- **Radios that drop, return or flap:**
  - An adapter is "down" after `mesh.buf.downAfterMissedAcks`=3 missed acks or an OS link-loss event.
  - In-flight chunks return to the buffer unacked, never discarded.
  - An adapter that drops `mesh.buf.flapCount`=3 times within `mesh.buf.flapWindowSec`=120 is marked flapping and held out for `mesh.buf.flapPenaltySec`=180. A radio marked down must be up again for `mesh.buf.reuseAfterUpSec`=5 before reuse.
- **Hysteresis and debounce:**
  - A newly available radio must stay up `mesh.buf.debounceSec`=5 before it is considered.
  - **SOS bypasses** the switch gap, the flap penalty and the debounce.
  - Switching to a pricier radio needs the current one down or dead-ended.
  - Switching to a cheaper radio follows the §3b Q3 dwell rule.
  - There is a minimum of `mesh.buf.minSwitchGapSec`=15 between **waking or sleeping a radio** (§3d). Per-message link choice among radios that are already active has no gap; the per-link debounce and drop rules still apply.
- **Persistent store-and-forward:**
  - The queue, partial transfers, ack state and seen-id cache are written to app-private storage. Writes are atomic (temp file, then rename) and flushed every `mesh.buf.persistEveryChunks`=16 chunks and on every state change.
  - Everything survives an app or phone restart and resumes from the persisted offsets.
  - The store cap is `mesh.store.maxMB`=50 (see §2).

- **LOCKED (Chris, 11:47 AM CT): buffer and user notification** (mirrors MESH-PLAN §9)
  - **Everything is buffered:** every message, talk, chat or data item enters the persistent buffer.
  - **Silent resume:** on any radio reconnect, the send resumes from the last acked offset. The user gets no notification of drops or handoffs.
  - **The only notification:** when **no connection of any kind** is available (every adapter down and no internet), one pop-up appears: "Your data was cut off mid-send. Messages will keep sending automatically once data or signal returns."
  - **Once per outage:** the pop-up waits for all radios to be down for `mesh.notify.outageDebounceSec`=10 and shows `mesh.notify.oncePerOutage`=ON. It is auto-cleared when any send resumes, and a new outage needs the full debounce again.

**Drills for Helios (notification):**
- **N1 flap suppression:** all radios drop for 6 s, then BLE returns. No pop-up appears, and the send resumes silently from the right offset.
- **N2 real outage:** all radios are down for 30 s, which shows exactly one pop-up (with no repeat while still down). A radio reconnect resumes sending, clears the pop-up and delivers everything queued, with no duplicates.
- **Drills:** the "data was cut off" pop-up never shows during drills unless it is clearly labeled **DRILL** (`mesh.notify.drillLabel`=required).

## 3b. Eve's questions, resolved as settings (Chris's 9:16 rule)
- **Q1, reachability-aware choice:**
  - Score = adapter cost ÷ usefulness. Usefulness counts acks or deliveries toward the destination or uplink by peers on that adapter within `mesh.reach.windowMin`=30. Unknown peers start neutral at `mesh.reach.neutral`=0.5.
  - A peer is demoted as a dead end after `mesh.reach.deadEndFails`=3 failed acks toward a destination, for `mesh.reach.demoteMin`=10.
  - Default ON.
- **Q2, cell-down fallback:** the longest-range radio actually present. That is LoRa only if a bridge is attached **and** enabled (`mesh.lora.enabled`=OFF), otherwise Wi-Fi.
- **Q3, climbing back down to a cheaper radio:**
  - The cheaper radio must stay up for `mesh.climb.dwellSec`=60 **and** pass `mesh.climb.probeAcks`=2 probe acks.
  - It never happens mid-transfer unless the current radio drops (`mesh.climb.allowMidTransfer`=OFF).

## 3c. Drills for Helios (buffer layer and Q1-Q3; own harness only)
1. **Chunk ack/resume:** drop 30% of chunks at random. Every byte arrives exactly once, with no duplicate reassembly.
2. **Handoff with re-chunk:** start on Wi-Fi (4 KB chunks), kill it mid-transfer, and finish on BLE (512 B). The offsets continue and the signature verifies.
3. **Cross-radio dedup:** the same chunks arrive on BLE and Wi-Fi at once and produce a single delivery.
4. **Tampered chunk:** the whole message is dropped and nothing partial is delivered.
5. **Flap:** toggle the adapter every 5 s. It is marked flapping, there's no thrash, and the minimum switch gap holds.
6. **Debounce/hysteresis:** a cheaper radio blips up for 3 s and is ignored. If it stays up 60 s and passes 2 probe acks, the phone climbs back to it, but not while a transfer is in flight.
7. **Persistence:** kill the app mid-transfer and restart. It resumes from the persisted offset and the seen-cache still blocks replays.
8. **Q1 dead end:** a peer that never forwards is demoted after 3 failed acks, and traffic moves to a useful peer.
9. **Q2 LoRa:** cell down with a LoRa bridge attached but disabled stays on Wi-Fi. Attached and enabled uses LoRa for envelopes that fit.
10. **SOS:** under flap and low battery, SOS still goes out on all awake radios (waking sleeping ones) and bypasses the switch gap, flap penalty and debounce.

## 3d. Concurrent radios (Chris, 11:46 AM CT; reconciles §3, §3a and §3b)
Radios run **in parallel**, not either/or. For example, BLE stays up as the low-power local layer for people walking nearby while Wi-Fi runs alongside it for long-range or passing contacts, such as a fire truck driving by. The protocol layer intermeshes everyone's data across all active radios.

- **Two separate decisions:**
  - **Radio roles (the active set):** which radios are kept awake. This is chosen by the energy budget below and what's visible, and changes are spaced at least `mesh.buf.minSwitchGapSec`=15 apart.
  - **Per-message routing:** the §3 chain, the cheapest-capable rule and the §3b Q1 reachability score pick a **link per message or peer among the active radios**. There is no single global radio anymore.
- **SOS and life-threat alerts (prio 0-1)** skip radio selection and go out on **all awake radios**, waking sleeping ones.
- **Buffer per link and per transfer:** acks, retries, flap and debounce are tracked per link. A transfer can continue on another **already active** radio from its last acked offset without any global switch. Climbing back (§3b Q3) applies per transfer.
- **Dedup across radios:** the same message arriving on BLE and Wi-Fi is delivered once, keyed by id and byte range (§3a).
- **Bridging:** any received message can be relayed out on any other active radio (§2b).

**Energy budget (all adjustable, `mesh.energy.tier.*`):**

| Battery and state | Radios kept awake |
|---|---|
| Charging | BLE + Wi-Fi Aware/Direct continuously, plus cell; LoRa if enabled |
| ≥ 50% | BLE duty 25%, Wi-Fi discovery every 60 s, plus cell |
| 20-49% | BLE duty 15%, Wi-Fi discovery every 180 s, or on demand for queued prio ≤ 2 |
| < 20% | BLE duty 10% only; Wi-Fi woken only for SOS and life-threat items or a user-opened bulk item |
| < 5% (`mesh.energy.criticalPct`) | SOS send and receive only |

Tier boundaries are `mesh.energy.tierPct`=[50,20,5]. A tier changes only after it has held for 60 s (`mesh.energy.tierHysteresisSec`), so the phone doesn't thrash near a boundary.

**Future, not tested now:** Starlink direct-to-cell satellite texting through carrier partners (for example T-Mobile). Later it is treated as just another internet/uplink adapter with a tiny payload budget, best suited to prio 0-2 text. It is unknown whether Chris's devices or plans support it. `mesh.future.satText`=OFF.
- **Cross-ref §3 step 4:** in the < 20% tier, Wi-Fi is used only for SOS and life-threat alerts even when cell is down. The tier wins.

## 3e. Drills for Helios (concurrent radios; own harness only)
1. **Parallel delivery:** BLE peer A walking and Wi-Fi peer B passing at the same time. Both receive the queue, and each message is delivered once at the receiver even when it arrives on both radios.
2. **Per-message routing:** a small check-in goes on BLE while a photo goes on Wi-Fi at the same moment, with no global switch.
3. **Resume within the active set:** kill Wi-Fi mid-photo while BLE is active. The rest of the photo continues on BLE from the last acked offset (re-chunked), and no radio wake/sleep event is logged.
4. **SOS fan-out:** at the < 20% tier with Wi-Fi asleep, an SOS wakes Wi-Fi and is sent on every radio.
5. **Energy tiers:** drop the battery 55 → 45 → 15 → 4%. The active set matches the table, the 60 s tier hysteresis holds, and the 15 s wake/sleep spacing holds.
6. **Bridging:** a message from a BLE-only peer is relayed out on Wi-Fi and cell, then deduped where it loops back.
7. **Per-link flap:** BLE flaps while Wi-Fi is stable. Only the BLE link is penalized, and Wi-Fi transfers are unaffected.

## 3f. App distribution over the mesh (Chris, 11:50 AM CT; mirrors MESH-PLAN §11)
Defensive, civilian only. **No Play Store publishing:** the app is shared device to device with the user's consent.

**Message type `APP_SEND`** (prio 4, bulk; always below SOS and life-threat alerts):
- **Token gate:** the sender's screen shows a six-digit code, which the recipient reads or enters to unlock the transfer.
  - The code expires after `mesh.appsend.codeTtlSec`=300 and is single use per recipient.
  - Wrong tries are limited to `mesh.appsend.maxTries`=5, then a lockout of `mesh.appsend.lockoutMin`=10.
  - The code is generated with a CSPRNG and is never logged or relayed.

**(a) First hop to a phone without the app:** no internet is needed for either path.
1. **Quick Share / Nearby Share** of the APK file, the OS-native sheet (`Intent.ACTION_SEND` with a FileProvider URI).
2. **Local-only hotspot**, as the fallback when Quick Share isn't available:
   - `WifiManager.startLocalOnlyHotspot()` brings up an offline hotspot, and the screen shows its SSID and password, or a QR code.
   - The app runs a small HTTP server bound only to that hotspot interface, port `mesh.appsend.port`=8080.
   - The server serves a page that asks for the code, then the APK and the cert fingerprint.
   - Server and hotspot shut down when idle (`mesh.appsend.idleStopSec`=120) or after the last transfer.

**(b) Integrity:**
- **Only the app's own APK:** the sending app serves only its **own installed** APK (`applicationInfo.sourceDir`, plus splits if any). It verifies that APK's signing certificate against the expected SHA-256 fingerprint compiled into the app before serving. On a mismatch it refuses to serve.
- **Fingerprint on the page:** the page shows the expected SHA-256 cert fingerprint so it can be compared.
- **Tampered builds are blocked:** Android enforces signature continuity, so an update signed with a different key can't install over ours, and a tampered APK fails the sender-side check.
- **No key material is ever written** to the app, the docs, the repo or the page; only the public cert fingerprint.

**(c) Recipient steps (plain language):**
1. Join the Wi-Fi name shown on the sender's phone, or accept the Quick Share.
2. Open the page shown (for example http://192.168.x.1:8080) and enter the six-digit code.
3. Tap Download. When Android asks, tap **Settings → Allow from this source** for your browser or Files app, then go back.
4. Tap **Install**. If you like, check that the fingerprint on the page matches the one in the app's About screen.

**(d) Transfer:**
- It goes through the buffer layer (§3a): resumable, with offsets kept across reconnects.
- It is never sent over BLE, since the payload is far over 512 B.
- **Energy budget:**
  - The sender needs `mesh.appsend.minBatteryPct`=30 or to be charging.
  - At most `mesh.appsend.maxConcurrent`=3 recipients are served at once; the rest queue.
  - Serving pauses automatically if an SOS or life-threat item needs the radio.

**(e) Trust:** a new install starts at mesh trust level 0 under the existing new-reporter rules, so its reports can't push alerts until it earns trust.

**Drills for Helios** (own devices and harness only):
- **AS1 code gate:** a wrong code 5 times triggers the 10-min lockout. An expired code (> 5 min) is refused. A used code is refused for a second recipient.
- **AS2 integrity:** the sender with a mismatched cert refuses to serve. A tampered APK placed on the page fails to install over a real install (signature continuity).
- **AS3 offline hotspot:** airplane mode plus a local-only hotspot. The second phone downloads and installs with no internet, and the server stops after idle.
- **AS4 resume:** kill the hotspot mid-download, restart it, and the download resumes from the last offset.
- **AS5 priority and energy:** an SOS arriving mid-transfer goes first. Below 30% battery and not charging, serving is refused. A 4th recipient is queued.
- **AS6 trust 0:** a new install's crowd report shows as WATCH only, with no push.
- **Battery for sharing:** sharing the stage 1 core APK is allowed at any battery level above the SOS-only tier (`mesh.energy.criticalPct`=5). `mesh.appsend.minBatteryPct`=30 (or charging) applies only to stage 2 packs and concurrent bulk transfers.

### 3f.1 Staged transmission (Chris, 11:51 AM CT; mirrors MESH-PLAN §11a)
The full app is about 600 MB, roughly 2 hours over BLE, so it is sent in two stages.

**Stage 1, the core APK:**
- A minimal signed base APK with alerts, SOS and the mesh client, plus all app code. Target `appsend.coreTargetMB`=30, **TBD pending Ada's size audit**.
- It is sent over the fastest OS-native path available, in the order Quick Share, then local-only hotspot page, then Wi-Fi Direct. **BLE is never used for bulk.**
- The six-digit code gate, the cert fingerprint and the integrity rules from 3f apply unchanged.

**Stage 2, data packs** (maps, assets, guidance packs):
- **Data only, never code.** Play asset packs and dynamic feature modules only work offline when sideloaded as split APKs, so the app downloads **data packs it verifies itself**. Code always ships in the signed base APK, so a pack can never change what the app does.
- **Signed manifest:** `{manifest_version, app_version_min, packs:[{id, version, sha256, size, priority, required}]}`.
  - It is signed with the same publisher key used for alert packs; the public key is compiled into the app, and no private key is ever stored anywhere.
  - The manifest itself travels in the base APK and newer versions can be fetched. A manifest whose signature fails, or which is older than the one held, is rejected.
- **Chunks:** packs travel as resumable byte ranges through the buffer layer (§3a), at prio 4, always below SOS, alerts, check-ins and reports.
  - Every chunk's range is checked against the pack hash on completion. A pack is used only after its SHA-256 matches the manifest.
  - A failed pack is discarded and refetched from a different source.
- **Sources:** any peer running the app that holds the pack (advertised as pack ids and versions in discovery), not only the original sender, or the internet when it's up. Several sources can fill different ranges of the same pack.
- **When packs are fetched:**
  - Background only.
  - Battery ≥ `appsend.stage2.minBatteryPct`=40, or charging.
  - The radio is quiet: no queued prio ≤ 3 items, and link use below `appsend.stage2.maxLinkSharePct`=50.
  - Over Wi-Fi or cell only, never BLE. With `appsend.stage2.cellAllowed`=ON, cell is used only when unmetered or when the user opts in (`appsend.stage2.meteredOk`=OFF).
  - Fetch order: required packs first, then by manifest priority. Packs for the user's area come first, decided on the phone with no location sent.

**Drills for Helios (staged):**
- **ST1 core size and path:** the core APK installs and SOS and alerts work with zero packs present. The path picked is Quick Share or hotspot, never BLE.
- **ST2 pack verify:** a pack with one flipped byte fails its hash, is discarded and is refetched from another peer, and is never used. A manifest with a bad signature or an older version is rejected.
- **ST3 multi-source resume:** start a pack from peer A, drop A, finish from peer B (or the internet) from the same offset, and the hash matches.
- **ST4 quietness and energy:** a queued SOS or alert pauses the pack fetch. Below 40% battery and not charging, there is no fetch. Over BLE only, there is no fetch.
- **ST5 no code in packs:** a pack containing a dex or so file is refused by the loader.

- **Map data (Chris, 11:52 AM CT):** the 600 MB is most likely map data, so the core APK ships with **no maps**. Map tiles travel as stage 2 data packs, nearest area first and expanding outward in rings. The nearest area is decided on the phone, and no location is sent.
- **Stage 1 includes App send:** the core APK includes the APP_SEND feature (§3f), so every new phone can pass the app on.

## 3g. All five transports + emergency auto-activation (Chris, 12:04 PM CT; mirrors MESH-PLAN §12)
- **Adapters:** `NearbyAdapter`, `BleAdapter`, `WifiAwareAdapter`, `WifiDirectAdapter`, `LoraAdapter` (Meshtastic-class). All implement the §2b interface `isAvailable()`, `peersVisible()`, `cost`, `maxPayload`, `send(frame, peer)`, `onReceive(frame)`. Nearby is a first-class adapter here (Chris 12:04) and still deduped with the raw BLE and Wi-Fi adapters by message id.
- **Normal mode:** an adapter is active only while the user has that radio on, and the energy budget (§3d) applies.
- **Emergency mode:** `mesh.emergency.autoActivate`=ON.
  - It enters when any trigger fires. Each trigger is a setting, all default ON:
    - grid-down for the user's area (`mesh.emergency.trigger.gridDown`; 2+ independent suspect feeds per area);
    - the high-threat heading-at-user override (`...trigger.highThreat`);
    - an official life-threat alert for the user's area (`...trigger.officialLifeThreat`);
    - the user's own SOS (`...trigger.userSos`).
  - It exits when every trigger has been clear for `mesh.emergency.exitAfterMin`=30, with a 10-min hold before re-entry so it doesn't flap.
  - In emergency mode, each battery tier keeps the radios of the tier above it awake (`mesh.emergency.tierShift`=1), down to the < 5% SOS-only floor. SOS keeps working at every level.
  - LoRa joins only if hardware is attached **and** `mesh.lora.enabled`=ON. Buying hardware needs an OK-REQUEST to Chris (through Eve).
- **Android API 33+ limit (explicit):** the app **cannot** programmatically turn Bluetooth or Wi-Fi on; `BluetoothAdapter.enable()` and `WifiManager.setWifiEnabled()` no longer work for normal apps. In emergency mode the app:
  1. uses whatever radios are already on;
  2. if one is off, shows one prompt per radio per emergency (`mesh.emergency.promptOncePerEvent`=ON): `ACTION_REQUEST_ENABLE` for Bluetooth, and `Settings.Panel.ACTION_WIFI` for Wi-Fi;
  3. keeps the needed runtime permissions granted persistently (BLUETOOTH_SCAN/ADVERTISE/CONNECT, NEARBY_WIFI_DEVICES), so no further prompts are needed once radios are on;
  4. never claims a radio is on when it isn't. The status line shows "Turn on Bluetooth/Wi-Fi to reach nearby phones".
- **Drills for Helios:**
  - **EA1:** grid-down fires; emergency mode enters and the tiers shift.
  - **EA2:** Bluetooth off on API 33+; exactly one enable prompt, and the mesh runs on Wi-Fi meanwhile.
  - **EA3:** triggers clear; mode exits after 30 min, with no flapping.
  - **EA4:** LoRa attached but disabled; not used.
  - **EA5:** SOS at 4% battery in emergency mode; sent on all awake radios.

## 4. Private by default [PLAN §4]
- No location in the clear: cell plus 10-minute buckets only. Exact location requires the explicit toggle "Share my exact location with family", E2E only.
- No device ids, names or phone numbers in any envelope. BLE ids rotate.
- The never-upload list is honored at the envelope builder, and the relay re-checks it: NDA/legal files, keys and secrets, contacts, raw photos without blur (PhotoOutbox rule), and exact home location.
- Relays can't read enc=1 payloads.

## 5. Own-device push
- Chris's devices pair as "own devices" via NFC/QR, which exchanges ed25519 keys plus a sealed-box key.
- OWN_DEVICE_SYNC is E2E. It is delivered over mesh or internet, whichever arrives first, and deduped by id. Unpairing revokes the key, and revocation is gossiped as a signed item.

## 6. Interplay with the alert rules
- Mesh crowd reports enter the same ALERT-LOGIC-TREE as internet crowd reports, with no separate path.
- While officials are up, crowd-only reports never push, except through the high-threat heading-at-user override.
- Grid-down is decided per area and is never stricter than officials-up.
- One spoofed feed can't declare grid-down. That needs corroboration per Skippy's SKIPPY-CYB-1 default.
- Unsigned or invalid envelopes never reach the tree.

## 7. Extras [PLAN §6]
- A. **LoRa/Meshtastic bridge** (off by default): it carries only prio 0-2 envelopes that fit `mesh.lora.maxBytes`=200. Meshtastic channel PSKs are user-set.
- B. **"I'm OK" check-in:** one tap sends CHECKIN_OK E2E to family, with last-seen time plus a rough cell.
- C. **Offline map sharing:** MAP_DELTA chunks over Wi-Fi only, with a signed manifest and per-chunk hashes.
- D. **Coverage view:** nearby relay count, last-uplink age and a rough "walk toward" hint. Neighbors are counted only, never located.

## 8. Test plan for Helios [PLAN §5]
1. Run the capability probe (`PROBE-motog-radio-capabilities.md`) on the Moto G and attach the JSON.
2. Envelope unit vectors: sign/verify round trip; field tampering fails; hops_left tamper above the max is rejected; expired, future-skew and unknown-version envelopes are rejected.
3. Replay: re-inject a captured envelope and confirm it is dropped, with the seen-cache surviving a restart.
4. Flood: one key sends 1000 reports. Confirm the rate cap holds, SOS still gets through, and the store cap is respected.
5. Three-hop line A-B-C: relay, dedupe and TTL both ways.
6. Privacy: capture BLE ads and envelopes and confirm no stable id, no exact location and no never-upload items. Confirm the relay can't decrypt enc=1.
7. Alert-tree parity: mesh crowd input matches internet crowd input, and grid-down is never stricter than officials-up.
8. Unsigned pack, spoofed official feed, and revoked own-device key: all rejected.
9. Permission-denied paths, and battery drain per mode over 1 h with the screen off.
All tests run against our own devices and harness only.

## 9. How it works for the end user
You never choose a radio. The app quietly tries nearby phones over Bluetooth, then Wi-Fi, then cell signal. If the cell network is down, it keeps holding and passing messages phone to phone over Wi-Fi until they get through.
It saves battery when you're low and not plugged in, but a life-threatening alert goes out on every radio the phone can use, right away.
You just see "Connected via nearby phones / Wi-Fi / cell" and how many messages are waiting. Phones that relay your messages can't read family messages or see exactly where you are.

## 10. Open items (resolved as settings, safe defaults)
- Gossip p, TTLs, rate limits and cell size are defaults that Helios may tune.
- LoRa bridge: OFF.
- Exact-location sharing: OFF.
- Relaying for strangers: ON, encrypted or signed only (per PLAN §4).
