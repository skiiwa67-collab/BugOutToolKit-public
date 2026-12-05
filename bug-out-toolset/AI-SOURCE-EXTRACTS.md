# AI and Original Source Extracts (CDLP 2012-2018 → Bug-Out Toolset)

Source: MiniME `C:\Users\skiiw\Dropbox\Projects\Cellular Disaster Logistics Project` (copied to `cdlp-2013/`; text in `cdlp-2013/text/`). Originals unchanged. NDA.doc deliberately excluded. `Claude 911 protocaol.rtf` on MiniME is 7 bytes (empty); the ODT holds the content.

Tags: **[CLAUDE]** Claude chat output · **[BARD]** Bard 2023-era "Draft 1/2/3, Sure, here is..." output · **[CHRIS]** Chris's own notes. "Likely" = inferred from content.

**Map priority (Chris, Oct 13):** (1) PRIMARY: resource clusters/hotspots on the map (stored supplies, equipment, vehicles, people with skills); (2) PRIMARY: coordinated egress of each resource group as a unit, on a vetted, hazard-avoiding route per group. Routing someone the wrong way through a disaster area can get them killed. Family links across groups are a SECONDARY toggle overlay, not the purpose of the map.

Bug-Out Toolset constraints applied: the 911 trigger watches the user's own phone only (own 911/SOS call, emergency alerts, manual button) and **never taps 911 dispatch**; offline mesh via Bluetooth/Wi-Fi/hotspot; mobility tiers foot/bike/small engine; scale individual→federal; scenarios incl. nuclear worst case; Starlink/satcom fallback.

---

## Program Logic.odt — [BARD]
Already merged word for word plus the new logic in [PROGRAM-LOGIC.md](PROGRAM-LOGIC.md). Nothing more here.

## Claude 911 protocaol.odt — [CLAUDE]
**Kept**
- Mesh protocol skeleton: discovery beacons on every available radio, low power, offline auth cache, rolling keys, PKI device verification.
- Device classes: Civilian / Infrastructure / Emergency Responder / Command Center / Airborne, with responder subclasses (Police, Fire, EMS, Command). Maps directly onto **official-device codes**: a code promotes a civilian node to responder class and priority.
- "Civilian joins with restricted privileges, responders get priority validation" → the access model at every scale tier.
- Beacon fields that matter for bug-out: radio-interface bitmap, power source (incl. solar), power mode (save/critical/emergency reserve), battery %, link quality, hop count, node health. These drive relay choice and the battery-saver mode.
- Message priority ladder (emergency/critical first → full refresh last) and delta updates for bandwidth-starved links (satcom, BLE).
- Known-node list + route-table hash for syncing route data phone to phone.

**Discarded**
- Exact bit/byte layouts (header bits, RLE/delta/hybrid compression specs): premature; we'll use an existing mesh stack (BLE/Wi-Fi Direct, e.g. Meshtastic/Briar-style) rather than a custom wire format.
- P25/commercial responder radio integration: needs licensed hardware and agency agreements; out of scope for a phone app.
- Security-clearance bits: overkill. Use simple signed responder codes instead.
- Repeated "Would you like to..." menu prompts: chat filler.
- Gap noted: no 911 trigger logic in it despite the title, so the trigger comes from PROGRAM-LOGIC.md.

## Cell Phone Data.odt — [BARD]
**Kept**
- Core mesh idea (Chris's question): pool every phone radio into a "data web" that relays phone to phone until one node reaches a tower or institution. This is the offline mesh requirement.
- Draft 2 algorithm: scan for neighbors → share location and signal strength → keep a neighbor list → keep relaying until a node with backhaul is found or the battery dies. Kept as the baseline relay loop; now a Starlink/satcom node also counts as backhaul.
- Wi-Fi and Bluetooth on 2.4/5 GHz are the usable mesh radios.

**Discarded**
- Cell band list (AMPS 850, "GSM 900 most common in US", "700 MHz LTE latest"): outdated and partly wrong, and phones can't do phone-to-phone over cellular bands anyway.
- Draft 1/3 restatements and "challenging but possible" filler.

## Data Collection.odt — [BARD]
**Kept**
- Infrastructure condition data (bridges, gas mains, water/sewer) can feed a server DB for routing hazards; useful for the grid-attack and water-attack scenarios.
- Sensor types to look for: pressure, vibration, leak detection, satellite imagery.

**Discarded**
- Generic SHM/maintenance prose: no real sources named. Replace it with concrete feeds: USGS earthquake/ShakeMap, FEMA (NFHL, OpenFEMA declarations), NWS/IPAWS alerts, National Bridge Inventory, ArcGIS Living Atlas.
- "Real-time sensor data is available" is overstated. Most utility sensor data isn't public, so plan for crowd reports + public feeds.

## Database.odt — [CHRIS] (likely; personal shorthand)
**Kept**
- Bridge data table plus a bridge type/integrity → simulated damage score feeding the routing algorithm. Good for test fixtures.
- Plan to replace the fake data with HAZUS (FEMA loss model) output. Still valid.
- Live feed integration for DB updates (RSS then → today use the USGS GeoJSON and CAP/IPAWS feeds).

**Discarded**
- RSS as the transport: outdated.

## Modules.odt — [CHRIS] (likely)
**Kept**
- Module split: Connectivity, Look/Aesthetics, Hardware/Software integration. Reuse as top-level workstreams (mesh/satcom; UI icons; platform/helper app).

**Discarded**
- Nothing substantive. It's an outline stub.

## Players.odt / Players.doc — [CHRIS]
The two are identical in text.
**Kept**
- Esri ArcGIS as baseline hazard data to estimate what breaks and by how much (disaster magnitude).

**Discarded**
- Selling collected disaster data back to Esri and others: privacy/legal risk with location data from people fleeing. Park it and only revisit with anonymized aggregates and explicit consent.

## Revenue Streams.odt / .doc — [CHRIS]
The .doc adds "General Population – peace of mind".
**Kept**
- Stakeholder list doubles as the scale ladder: general population → law enforcement → city planners → state → federal/military → countries.
- Riots and invasion named as scenarios, which supports the civil-unrest and attack profiles.
- "Become part of the 911 system": reinterpreted as integrating with the user's own phone SOS and alerts, **not** tapping 911 dispatch.

**Discarded**
- Monetization specifics (cell carriers, architects, scientists): not relevant to the two-week build.

## FirstPhase Sacremento.doc — [CHRIS]
**Kept**
- Phase-1 pattern: regional basemap (Sacramento) → bridge failure scale → routing overlay driven by that scale.
- Up to 4 color-coded routes, best to worst, with percentages ("path of least resistance ×4"). Kept as the **per-group safe-egress** route set, for every mobility tier; hazard avoidance comes first.
- Hooks so ANY scenario plugs in later (his example: nuclear plant containment failure). This is the scenario-profile system, with nuclear as worst case.
- Pull-down user reporting for real-time crowd data; human and vehicle flow simulation (people out, supplies in).
- Backend cost/reliability review.

**Discarded**
- "Get with Marketing" and carrier talks to make wireless work everywhere: replaced by the offline mesh + Starlink/satcom.

## Project Questions.doc — [CHRIS]
**Kept**
- Handset-only radio web that uses whichever radio has the best signal. Confirms the mesh plus a fallback order.
- Emergency battery mode: shut off non-essentials, dim/stripe the screen, hand radio control (BT, Wi-Fi, cellular) to the user. Kept as the Bug-Out low-power mode.

**Discarded**
- 3G references: networks retired. Use LTE/5G/Wi-Fi/BLE/satellite.
- Direct low-level radio control: not allowed by iOS/Android. Use the OS power-saver mode plus app-level radio toggles.

## Project.doc / Project.rtf / Project.docx (Spec Sheet) — [CHRIS]
The .doc is the fullest, newest version. The .rtf and .docx are an earlier, shorter draft.
**Kept**
- Route citizens out and rescuers/government logistics in when roads and infrastructure are damaged.
- Data sources: USGS live servers + user phone reports; FEMA national disaster DB + ArcGIS ("AGIS").
- Hazards: earthquake, flood, gas ruptures, bridges, downed power lines, trees on roads.
- Redundancy through every end-user phone (radio web), since towers and responder gear fail too.
- Official devices hold the full area database. **Any phone becomes official through a code entered by a responder, official, or ranking military.** These are the official-device codes.
- (.doc only) Multiple routes calculated and cached on the device for total comms failure, so offline routing works.
- (.doc only) Family/friends route coordination. Kept only as a **secondary toggle layer** (family lines across groups). The primary map is resource clusters plus group egress.

**Discarded**
- Paid modules inside Google Maps and retail mapping: business model, not core. Use offline map tiles instead.
- Facebook/Google+ social integration: Google+ is dead and a social dependency fails offline. Use in-app household groups over the mesh.
- .rtf/.docx duplicate text: superseded by the .doc.
