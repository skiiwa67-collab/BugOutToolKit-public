# SPEC: BugOutToolKit mesh protocol layer (Helios, 2026-10-14, branch radio-mesh). Owns MESH-PLAN §3-5
Defensive, civilian use only. **Chris's design:** the app has its own transport-agnostic protocol layer that talks to every radio through adapters and meshes them together. The user never picks a radio.
Companion to Perseus's `SPEC-mesh-envelope-relay-v1-perseus.md` (envelope fields, relay rules, radio chain, privacy). This doc does **not** repeat those; it adds the layer structure, framing, and the red-team changes ([RT-n], see `REVIEW-mesh-envelope-v1-helios.md`).
Reference: `tools/radio_mesh/mesh.py`, 36 tests (`python3 -m unittest test_mesh` in that folder). Every number is a `mesh.*` setting that warns, never clamps.

## 1. Layers
```
App (alert tree, check-ins, map)  ──►  Protocol core  ──►  Transport adapters (BLE | Wi-Fi Aware/Direct | Cell | future LoRa)
```
- **Transport adapter interface:** `send(peer, frame)`, `recv → core.on_frame(radio, frame)`, `mtu`, `cost`, `range`, `visible_peers()`, `up`. Adapters know nothing about envelopes.
- **Protocol core:** envelope sign/verify (Perseus §1 + RT changes), framing/chunking to each radio's MTU, reassembly, dedup by message id **across all radios**, radio selection and switching (Perseus §3 chain), store-and-forward queue, rate limits, per-hop budget.

## 2. Framing
- Frame = 16-byte header `{id[0:8], u32 offset, u32 total}` + bytes. Chunks are **byte ranges**, not numbered pieces, so a message can start on BLE (512 B MTU) and finish on Wi-Fi (4 KB) from the same offset.
- Reassembly keys on the 8-byte id prefix, whichever radio a byte came in on. It's complete when every byte is covered. The envelope is then decoded and **verified as a whole**: a tampered chunk makes the signature/id check fail and the **whole message is dropped**.
- Partial messages expire after `mesh.reassemblyTimeoutSec`=120 (inclusive at 120 s).
- The same message arriving on two radios is delivered once (the seen-cache is shared).

## 3. Selection and switching (implements Perseus §3)
- Normal: first radio in BLE → Wi-Fi → Cell with a visible peer. Bulk (> 64 × BLE MTU) skips BLE. No radio → store-and-forward queue.
- **Prio 0-1 (SOS, life-threat): every visible radio at once**, ignoring energy limits and budget.
- **Mid-message handoff:** if the radio drops, the remaining bytes go out on the next radio in the chain from the last unacknowledged offset.

## 4. Envelope additions [RT]
- **RT-1 `max_hops` is signed** (≤ class cap 7, SOS 12). `hops_left` stays unsigned/mutable but must satisfy `0 ≤ hops_left ≤ max_hops`. A relay can't push it past the sender's signed value.
- **RT-2 `prio` must equal the type's class.** SOS priority only on the SOS type.
- **RT-6 the receiver recomputes `id`** from sender_pub/created/nonce/payload. A signer can't reuse another message's id to suppress it.
- **Tier** (GUARD/FEMA/STATE/LOCAL/FAMILY) is signed. It's a trust input to the alert tree, never a bypass.
- Time checks: expired when `now ≥ expires`; future when `created > now + 15 min` (exactly 15 min is OK); `expires − created` must not exceed the class TTL.

## 5. Replay, storms, budget
- Seen-cache `mesh.seen.max`=20000, persisted across restarts. **RT-4 eviction floor** (`mesh.seen.evictFloor`=ON): an evicted id's `created` raises a floor, and non-SOS items created at or before it are dropped. A storm can't flush the cache to enable replays.
- Rate per sender key: reports 6/h, check-ins 12/h, SOS 3/10 min. **RT-3** unknown-key SOS is also capped per link (`mesh.rate.unknownSosPerLinkPer10Min`=10), so rotating keys can't flood. Known keys (family, own devices) are always counted separately.
- Per-hop budget `mesh.budget.relaysPerMin` = normal 60 / saver 15 / grid-down 120. Prio 0-1 are exempt.
- Delivery estimate: P = 1 − (1 − (q·p)^h)^paths with q = `mesh.hopSuccess` 0.9 and p = gossip p (1.0 for prio 0-1). Latency = h × per-radio hop latency.

## 6. Alert rules (unchanged)
Mesh items enter the same alert tree. Crowd never pushes alone while officials are up, except grid-down and the 9:07 high-threat in-path exception. **RT-7:** a mesh `ALERT_OFFICIAL_RELAY` counts as official only after the original feed signature is re-verified. Our envelope signature or a high tier never makes it official.

## 7. Rev 2 (Helios, 11:50 CT): alignment + buffer layer
- **Adapter names now match MESH-PLAN §8 / Perseus §2b exactly:** `isAvailable()`, `peersVisible()`, `cost`, `maxPayload`, `send(frame, peer)`, `onReceive(frame)`.
- **Perseus §3 (5f7d7a5):** fast chain with one window each (BLE 20 s, Wi-Fi 40 s, cell 15 s = 75 s worst case, ≤ `sel.targetSec` 90; warns above). Rechecks run in a background loop (BLE 120 / Wi-Fi 300 / cell 180 s, ×3 on low battery). Parallel uplink whenever cell is reachable. The cheapest visible adapter whose limit fits wins (tie order BLE, Wi-Fi, cell). Climbs back to a cheaper radio when it returns.
- **Defaults approved as settings:** `rate.unknownSosGridDownMult`=3; `collapse.keep`=3 per sender+type+cell per 10-min bucket (never applied to SOS); `store.sosMaxFrac`=0.25 warns and never evicts SOS early (non-SOS are evicted first).
- **Buffer layer** (`tools/radio_mesh/buffer.py`, Perseus §3a-3c drills 1-10 in `test_buffer.py`). Tuning, all settings:
  - **TUNE-1** effective chunk = min(`chunkMaxKB` 64 KB, adapter `maxPayload`) − 16 B header (BLE 496 B, Wi-Fi 4080 B, cell 16368 B).
  - **TUNE-2** ack timeout per radio: floor BLE 1500 / Wi-Fi 800 / cell 4000 / LoRa 30000 ms, and adaptive `max(floor, 4 × smoothed RTT)`. This replaces the single 2000 ms, which is too short for cell/LoRa (false "down") and too slow for Wi-Fi.
  - **TUNE-3** `sosBypassSwitchGap`=ON: SOS ignores the 15 s minimum switch gap, the flap penalty and the debounce. Without this, an SOS whose radio just dropped waits up to 15 s.
  - **TUNE-4** a radio marked down by missed acks must re-debounce (5 s) before reuse, even if the OS still says it's up.
## 8. Doc conflicts (for Perseus/Saxon)
- **CONFLICT-1:** §8/§2b say `send(envelope, peer)` / `onReceive(envelope)`, but §3a puts chunking in the buffer layer, so adapters carry *frames*. Proposal: rename to `send(frame, peer)` in both docs.
- **CONFLICT-2:** §3 "over `payload.max.bleGatt` (512 B) skip BLE" vs §3a/drill 2 "finish on BLE (512 B chunks)", which needs chunked BLE for big messages. Proposal: `mesh.payload.bleMaxMessageBytes`=512 for *new* sends, but a transfer already in flight may *resume* on BLE when nothing else is up (`mesh.buf.bleResumeAnySize`=ON).
- **CONFLICT-3:** MESH-PLAN §7 still describes per-step retries (30 s × 3), while SPEC §3 has non-blocking rechecks. SPEC §3 wins (newer); PLAN §7 should point to it.
- **CONFLICT-4:** §3a "switching to a pricier radio needs the current one down" vs §3 "life-threat on every radio at once". Resolved: SOS/life-threat skips selection entirely.
- **CONFLICT-5:** partial TTL: §3a 60 min vs `reassemblyTimeoutSec` 120 s in my rev 1. Adopted 60 min for the buffer (resumable); 120 s stays only for unacked fire-and-forget frames.
