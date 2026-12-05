# Bug-Out Toolset
Created 2026-10-13 (CT). Owner: Chris Olsen. Status: build sprint started 2026-10-13. Duration: 2-week heads-down sprint (Oct 13–26, 2026).

**History:** Chris has worked on this since November 2013 as the Cellular Disaster Logistics Project (CDLP). The Bug-Out Toolset is its individual-first successor.


## CORE PRINCIPLE: Adaptive, learning logic, with humans on the ground in charge (Chris, 2026-10-13)

This is a fundamental design principle, not a feature. It overrides any fixed rule elsewhere in this document.
- Ground truth is fluid. A person on the ground using their own eyes has better situational awareness than any system.
- No hardcoded "you must go this way" or "you can't do that." **The system proposes; people on the ground confirm or override; the system learns from those overrides.**
- Every input source feeds the same adaptive logic layer: ground observers, the situation on the ground, satellite imagery, vehicles such as a fire truck's view, National Guard and emergency service reports, and sensor and public feeds (USGS, FEMA, NWS).
- Each input carries its source, time, and confidence, and fresher, closer, firsthand reports weigh more. Overrides and outcomes (for example, a route that worked or a blocked bridge) update the hazard map and future proposals for everyone in range, including over the offline mesh.
- Route statuses (go, caution, blocked), scenario rules, and mobility tiers are therefore defaults the system suggests, never locks. Any of them can be adjusted by people on the ground.



## CORE PRINCIPLE: Family reunion priority (Chris, 2026-10-13, day-one)

- Family lines are **ON by default** for logged-in family members, replacing the earlier off-by-default toggle. A parent immediately sees where each family member is and where they're being routed.
- When the parent chooses, a parent's route to their kids can override FEMA, fire, or authority routing. The override is logged and audited.
- The app shows both routes, the authority route and the reunion route. If a reunion path is blocked, it always shows why (bridge down, road damaged, not reachable at this mobility tier, no fuel), along with the best alternative or a meet-point.
- Families are expected to be separated across the Metroplex.

## CORE PRINCIPLE: Authority is never hard-locked (Chris, 2026-10-13, day-one programming rule)

- FEMA and incident command sit at the top tier. They get priority for logistics data transfer and can override individual routing. That priority cascades down: state, then sworn authority, then fire and EMS (for example, Starlink-equipped trucks get bandwidth and route priority over civilian traffic), then trusted, family, and individual.
- **There is always an override path at every level.** If FEMA or any upper tier is compromised (spoofed, wrong, or offline), the structure must not fail. Lower tiers and people on the ground can override, and the group can reject an upper-tier directive.
- **Every override is logged and audited, never silently blocked:** who, what tier, what they overrode, when, where, and why (optional). Logs sync over the mesh and up the chain when connectivity returns, and upper tiers see the overrides of their directives.
- Data-transfer priority means queue order and bandwidth, never exclusive access. Lower-tier messages are delayed under load, but never dropped.
- This is a core design principle, not a later feature. It's built into the data model and sync from day one.

## DECISIONS (Chris, 2026-10-13)
Kept the same in DESIGN-individual-v1.md, PROGRAM-LOGIC.md and PROJECT.md.
1. **Native app: YES.** This settles the helper question: the native app itself watches the user's own 911/SOS state and received emergency alerts. It has a built-in **simulated 911-trigger test mode** that fakes a call, SOS or alert without dialing anything. It never taps 911 dispatch.
2. **Real map tiles are in v1.** The user downloads areas the way Google Maps offline works: drag an expandable box, see the storage space it needs, zoom down to tree level, and optionally add satellite imagery. Minimum: an **always-saved 10-mile radius** with roads, bridges and pump stations, with the radius settable in Settings. OSM attribution is required (ODbL).
3. **Scenario rules.** The single scenario list is: riots / civil unrest, pandemic, power grid attack, water infrastructure attack, EMP, and nuclear (worst case).
   - **Nuclear:** upwind is the rule. Crosswind isn't banned, because the actual travel pathways are unknown. The app snapshots the weather (wind, temperature, humidity) for the next 1–2 hours and auto-blocks the bad (downwind) direction. That block is an overridable suggestion.
   - **Pandemic is phase-dependent.** Early on, avoid medical sites and keep spacing. Later, sick or dying people may need routing *to* medical sites, while healthy people keep spacing.
   - **GO status:** the system never issues a GO. It suggests VETTED / CAUTION / BLOCKED. **GO, ground-confirmed** (who, and how long ago) is a separate state that only a person on the ground sets.
4. **Cross-platform target:** Android, iOS, Windows, Linux, all devices. Ada and tinkabot pick the framework (TBD).
5. **Low-power mode from the start:** vector graphics. Group phones rotate duty as batteries die, so 2–3 phones are active (radio relay, GPS) while the others sleep to save power, and the roles hand off.
6. **Data model:** positions are lat/lon. There's a first-class **Cluster** entity, and every item, cluster and hazard links to a `placeId`.

## OPEN QUESTIONS (Da Vinci)
1. Does a ground-confirmed GO expire, and when?
2. When ground reports disagree, which wins, or are both shown?
3. What's the minimum trust level (tier) before data is shared over the mesh?

## Overview
A portable bug-out toolset: offline maps plus other tools (inventory, plant ID with poison flags) that run on a phone or any device. You carry it on a USB stick and load it onto someone's device. It gives one person local logistics support. **Superseded 2026-10-13: it IS a native app** (Android, iOS, Windows, Linux; framework TBD by Ada and tinkabot). It's still shareable offline (see Offline propagation).

## Handwritten note (verbatim, see handwritten-note.png)
"Bugg-Out Toolset. A robust mapping system that can run on anything. Ingress, egress with multiple paths. Robust marker system for caches, impassable terrain and passable terrain. Map has a built-in comm system, multi mode for power and connection accessibility."

## Features
1. **911 trigger / auto-activation** (see Trigger design).
2. **Offline propagation**: pass the whole toolset phone-to-phone with no internet (see Offline propagation).
3. Offline map that runs on anything, ingress/egress over multiple paths.
4. Markers for caches, impassable and passable terrain, feeding routing. Infrastructure hazard layer (bridges, gas, water/sewer) from CDLP, with a simulated bridge-damage score until real data (FEMA Hazus) is loaded.
5. **Mobility tiers**, individual outward: on foot → bike → small engine. Routes, range and supply math change per tier.
6. **Scenarios**: riots / civil unrest, pandemic, power grid attack, water infrastructure attack, EMP, and **nuclear (worst case)**. Nuclear: upwind rule, crosswind allowed, 1–2 h weather snapshot auto-blocks downwind (overridable). Pandemic is phase-dependent (see DECISIONS).
7. Built-in multi-mode comms (see Comms ladder), including the CDLP "phoneweb" mesh.
8. Inventory tied to cache markers; checklists.
9. Plant ID with edible / poisonous flag.
10. Loads from USB, Quick Share/AirDrop, or a phone hotspot page.

**Scale logic:** individual first, then small group, county, state, federal. Each level only adds optional layers (shared markers, group comms, agency feeds); the individual tool never depends on the higher levels.

## Trigger design
The toolset does not wait for anyone's permission. It arms itself and fires on signals the device can legitimately see:
- The user's own 911 call or SOS action (dialer, side-button SOS, satellite SOS).
- Wireless Emergency Alerts received on the device.
- Public alert feeds: NWS alerts API (`https://api.weather.gov/alerts/active?area=XX`, CAP v1.2/JSON, no key; https://www.weather.gov/documentation/services-web-alerts) and the FEMA IPAWS All-Hazards Information Feed (CAP, free, every public IPAWS alert incl. WEA/EAS, signed; needs an IPAWS User Portal account; https://www.fema.gov/emergency-managers/practitioners/integrated-public-alert-warning-system/technology-developers/all-hazards-information-feed). Last alerts cached for offline.
- Manual trigger: one big button.
- On fire: enter bug-out mode, pick scenario from alert type, show routes for current mobility tier, log time/place, start comms ladder.
- Intercepting or accessing 911/PSAP dispatch systems without authorization would be illegal and is not part of the design.
- **Resolved 2026-10-13:** native app, so it watches the user's own call/SOS and alert state directly. A built-in simulated 911-trigger test mode is used for drills.

## Offline propagation (core, added 2026-10-13)
Chris must be able to hand the toolset to others with no Wi-Fi or internet, and every recipient can pass it on. This is the expansion logic: **one person → small group → county → state → federal**. Each copy is a full seed.

**Method 1: Bluetooth / nearby share**
- Android Quick Share: Bluetooth finds the device, then files move over a direct local Wi-Fi link; no shared network or data needed, no fixed size limit (https://www.android.com/quick-share/with-android/).
- Android → iPhone works offline only on newer Quick Share phones that speak AirDrop (Pixel 8a/9/10, Galaxy S24–S26 and recent foldables, some others); iPhone must set AirDrop to "Everyone for 10 Minutes". Older Android phones fall back to a QR method that **needs internet on both** (https://www.android.com/quick-share/with-iphone/, https://support.google.com/android/answer/9286773).
- AirDrop is Apple-to-Apple, within ~30 ft (https://support.apple.com/guide/iphone/use-airdrop-to-send-items-to-nearby-devices-iphcd8b9f0af/26/ios/26). iPhones do not accept classic Bluetooth file transfer (OBEX) (third-party source: https://zapfile.ai/blog/bluetooth-file-transfer-not-working). Classic Bluetooth between Androids works but is slow (~1 Mbps class), fine only for a small core.

**Method 2: phone hotspot + local web page**
- Seed phone turns on its hotspot and runs a small local web server; others join and open the gateway IP (often 192.168.43.1) to download. Works with no internet (example server: https://github.com/toptstudio/WebServer-Android). Reaches iPhones and old Androids alike, and many people at once.
- Catch: service workers / installable PWA need HTTPS on a non-localhost origin (https://web.dev/learn/pwa/service-workers, https://github.com/johannesjo/parallel-code/issues/192). So the hotspot page offers a **download of the bundle (zip or single HTML file)** that then runs from the recipient's own storage, rather than relying on PWA install. Self-signed HTTPS requires each client to trust a cert, too much friction in the field.
- Serving needs a server program on the seed phone: easy on Android, not practical on iPhone without an app (not verified in depth). iPhones are receivers; Android phones, laptops or a Pi hotspot box are seeders.
- APK sideloading: Android allows installing from files once the user allows "install unknown apps" for that source; iPhone cannot sideload in the US (not re-verified this session). Relevant for passing the native app phone to phone; iOS recipients need a store or TestFlight install.

**Design: small core first, regions later**
- **Core bundle target ≤ 25 MB**: app shell, checklists, scenario packs, plant DB, trigger logic, and a low-zoom overview map of the home region. Small enough for any link, even slow Bluetooth.
- **Region packs** (PMTiles detail by county, 50 MB–1 GB+): pulled after, from any seeder over hotspot/Quick Share, or USB.
- Every install has a "Share this toolset" screen: shows a QR for the hotspot URL, starts the local share, and lists which region packs it holds. Version + checksum on every file so people can tell a good copy from a tampered one (sign bundles if distributed widely).

## Comms ladder (2013 work assumed no Starlink)
Use the best link available; drop down as power or coverage fails:
1. Normal cell / Wi-Fi.
2. Direct-to-cell satellite on ordinary phones: T-Mobile T-Satellite with Starlink: texts incl. text-to-911, location, picture messages, select apps, limited data; continental US + PR, HI, parts of AK; $10/mo or included in some plans (https://www.t-mobile.com/support/coverage/satellite-support, https://www.t-mobile.com/news/network/t-satellite-data-ready-app-expansion).
3. Built-in phone satellite: iPhone 14+ Emergency SOS, Messages via satellite (iOS 18+), Find My via satellite (https://support.apple.com/en-us/105097, https://support.apple.com/en-us/120930). Pixel 9 (not 9a) and Pixel 10: Satellite SOS, emergency only (https://support.google.com/pixelphone/answer/15254448).
4. Starlink terminal (e.g. Mini): broadband, ~20–40 W, 12–48 V DC or 100 W USB-C PD (third-party spec summary: https://www.starlinkrvkit.com/blog/how-to-power-starlink-mini-off-grid). Fits the small-engine tier or a fixed cache, and can be the uplink for a hotspot seeder.
5. Truck satellite links (Qualcomm OmniTRACS heritage, now Omnitracs): two-way satellite data and position for fleets (https://www.qualcomm.com/content/dam/qcomm-martech/dm-assets/documents/omnitracs.pdf). Opportunistic relay only; some current Omnitracs gear is cellular-only.
6. Phone-to-phone mesh (CDLP "phoneweb") over Bluetooth/Wi-Fi Direct, plus LoRa (Meshtastic) off-phone.
7. Store-and-forward queue.
8. Fully offline: maps, plants, inventory, scenarios still work.

## CDLP 2013 (cdlp-2013/*.odt; trusted text copies in cdlp-2013/text/)
Note: some text reads like later AI-chat drafts (the "Claude" protocol uses a timestamp "Year Offset (from 2024)"), so the folder mixes 2013 ideas with later rework. Diagrams are 2013.
- **Claude 911 protocaol**: emergency mesh protocol: discovery beacons, authentication (PKI, responder priority, restricted civilian access, offline auth cache), bit layouts for header, UUID, timestamp, network fields. *Forward:* beacon, priority classes, offline auth, battery fields. *Out of scope now:* P25/responder-radio integration, full PKI.
- **Cell Phone Data**: phone radio bands (some dead, e.g. AMPS) and three drafts of a "data web" relaying phone to phone until one reaches a tower. *Forward:* mesh-until-uplink. *Outdated:* band list; phones can't mesh over cellular radios, so mesh uses Bluetooth/Wi-Fi/LoRa, and satellite now covers "until a tower is found".
- **Data Collection**: real-time infrastructure sensor data (bridges, gas, water/sewer) into a server DB. *Forward:* hazard layer, shipped as offline snapshots, not live servers.
- **Database**: bridge data, random damage generator to simulate bridge integrity for routing, RSS updates, later Hazus. *Forward:* damage score in routing; CAP feeds replace RSS.
- **Modules**: outline only: connectivity, look, hardware/software integration.
- **Players**: Esri ArcGIS to estimate what breaks and how badly; resell collected data. *Forward:* damage estimation via open data (OSM, Hazus).
- **Program Logic**: logic tree: detect → activate → gather → dispatch → monitor → update → deactivate. *Forward:* becomes the trigger state machine, scaled to one person.
- **Revenue Streams**: scientists, planners, federal/military, carriers ("it's a FEATURE"), mapping and architecture firms, governments, police; hope it joins the 911 system. *Parked.*
- **Diagrams**: First phase.jpg (2013-11-06): phoneweb → hotspot collection points (rescue services; Qualcomm/phoneweb/Starbucks) → app/web/DB servers with country/state/local + international cloud redundancy; feeds from USGS, stations, weather, EAS. NDMD.png (2013-03-02): low-end app user ↔ app DB servers with live earthquake/weather/man-made feeds, shared with government, responders, military, FEMA infrastructure DB. *Forward:* the "hotspot collection point" becomes the hotspot seeder in Offline propagation.

**2013 → 2026 shift:** 2013 was top-down (servers, agencies, carriers). Now it is individual-first and offline-first; the central pieces are optional uplinks, and satellite fills the gap the mesh was meant to bridge.

## Architecture
- Native cross-platform app (framework TBD) + offline areas: an always-saved 10-mile radius (roads, bridges, pump stations; settable) plus user-boxed downloads to tree-level zoom, satellite optional, vector rendering (OSM attribution).
- Local store (IndexedDB): markers, inventory, logs, cached alerts, message queue.
- Trigger engine: own-phone 911/SOS + WEA + feed poller + manual button + simulated test mode → state machine.
- Router: tier-aware (foot/bike/small engine), avoids impassable markers and damaged infrastructure.
- Share module: hotspot page / Quick Share / USB export, with version + checksum.
- Comms adapter: picks highest available rung.

## Constraints
- Native app on Android, iOS, Windows, Linux (decided 2026-10-13).
- Must work fully offline and use little power: vector graphics, and 2–3 phones active while the rest sleep, rotating as batteries die.
- Must fit on a USB stick. Data sets are split by region.
- Every data source needs a compatible license (OSM data is ODbL, so attribution is required).

## Research findings
**Mapping**
- PMTiles: a single-file map archive that renders in the browser with MapLibre, Leaflet or OpenLayers. It is read-only and needs range requests or a local server. https://docs.protomaps.com/pmtiles/ (library is BSD-3; Protomaps basemaps use OSM data under ODbL)
- pmtiles-offline: stores PMTiles in IndexedDB for offline use in a web bundle or PWA. https://github.com/jtbaker/pmtiles-offline. Chrome limits a single blob to 2 GB, so large maps need chunking: https://github.com/protomaps/PMTiles/discussions/100
- Service-worker tile caching for PMTiles: https://www.jeremymax.com/blog/offline-maps-pmtiles
- Existing offline map apps to borrow ideas from, not verified this session: OsmAnd (https://osmand.net), Organic Maps (https://organicmaps.app), ATAK/CivTAK (https://www.civtak.org), Gaia GPS, Locus Map. MBTiles is a SQLite tile format: https://github.com/mapbox/mbtiles-spec
- Passable and impassable routing: candidate engines are GraphHopper and BRouter, which support custom profiles and blocked areas. Not verified this session.

**USB loading (background; superseded by the native-app decision)**
- Kiwix: an offline reader for ZIM archives. The Play Store build on Android 11+ can only read files in its own app folders. The full or standalone build (from download.kiwix.org or IzzyOnDroid) opens files from any location, including USB, through the file picker. https://github.com/kiwix/kiwix-android
- USB OTG path detection on Android 10+ has been unreliable and was fixed in Kiwix: https://github.com/kiwix/kiwix-android/pull/4218
- Implication: phones will not run code straight off a USB stick. The realistic options are (a) copy an HTML bundle to the phone and open it in a browser, (b) run a ZIM file inside Kiwix, or (c) run a small local hotspot or server that phones browse to (the Kiwix Hotspot model). iOS is more limited and is untested.

**Existing similar bundle**
- Kiwix Preppers: a 200 GB offline library (Wikipedia, Ready.gov, water and food, iFixit, amateur radio, first aid, plus the Trail Sense and Survival Manual Android apps). It runs on a Raspberry Pi hotspot or is sold as an OS image ($29). https://get.kiwix.org/en/solutions/hotspots/content-bundles/preppers/ and https://get.kiwix.org/en/product/preppers-os-only/

**Plant ID and toxicity**
- Pl@ntNet offline mode only works inside its mobile app, needs an account, and has downloadable regional floras. https://docs.plantnet.org/en/tutorials/install-the-offline-embedded-mode/. The model can't be embedded in our own bundle without a separate license or arrangement (license not verified).
- FDA Poisonous Plant Database: decommissioned, but its content is public domain. https://www.fda.gov/food/science-research-food/fda-poisonous-plant-database
- TPPT database (Agroscope): 844 poisonous plants and 1,586 phytotoxins, covering Switzerland and Central Europe. Free download as SQLite (1.19 MB). https://www.agroscope.admin.ch/en/toxic-plants-phytotoxin-tppt-database (license terms not checked)
- Not yet checked: iNaturalist open data (licensed per photo, CC), USDA PLANTS (https://plants.usda.gov), and the ASPCA toxic plant list (pets).
- Safety: image-based ID should never be the only basis for deciding something is "edible".

**Comms (not verified this session; verify before relying on them)**
- Meshtastic (LoRa mesh, phone or browser client, low power): https://meshtastic.org
- Briar (P2P over Bluetooth, Wi-Fi or Tor): https://briarproject.org
- Bridgefy (Bluetooth mesh), APRS (ham radio, needs a license)
- Meshtastic has a web client and an app SDK; a possible comms layer for the native app.

## Programs Chris may have meant
ATAK / CivTAK, OsmAnd, Organic Maps, Gaia GPS, Locus Map, Kiwix (Preppers), Trail Sense, Survival Manual, Meshtastic, Briar, CalTopo, Avenza Maps.

## Open questions
1. ~~"Not an app" / helper~~: resolved, it's a native app.
2. ~~Android only or iOS too~~: resolved, all platforms.
3. Which map regions first, and USB size?
4. Comms: Meshtastic/LoRa hardware, or phone-only? Which carrier/phone does Chris use?
5. Plant ID: image-based or searchable key?
6. Personal or distributed to others (licenses, liability, bundle signing)?
7. The program name he was trying to remember?
8. Scenario list is fixed (see DECISIONS). What counts as "small engine"?
10. (Da Vinci) Does a ground GO expire, and when? When ground reports disagree, which wins or are both shown? Minimum trust level before mesh sharing?
9. Build the CDLP mesh protocol now or park it?

## Two-week plan (Oct 13–26, 2026)
- Day 1 (Tue 10/13): settle open questions; CDLP imported; pick bundle format; set core size budget.
- Day 2 (Wed 10/14): PMTiles map opens from local file on a test phone.
- Day 3 (Thu 10/15): trigger engine: manual button, NWS poller + offline cache, state machine.
- Day 4 (Fri 10/16): **propagation v1**: hotspot local page serving the core bundle; test Android + iPhone download offline.
- Day 5 (Sat 10/17): markers (cache/passable/impassable), save, export/import.
- Day 6 (Sun 10/18): mobility tiers and multi-route routing.
- Day 7 (Mon 10/19): hazard layer + bridge-damage score; scenario packs, nuclear first; review with Chris.
- Day 8 (Tue 10/20): inventory + checklists.
- Day 9 (Wed 10/21): plant module with toxicity flags.
- Day 10 (Thu 10/22): **propagation v2**: Quick Share/AirDrop path, region packs, version/checksum, "Share this toolset" screen; chain test A→B→C.
- Day 11 (Fri 10/23): comms ladder adapter, message queue, mesh option or stub.
- Day 12 (Sat 10/24): native 911/WEA trigger + simulated test mode; IPAWS feed if account granted.
- Day 13 (Sun 10/25): USB packaging, multi-device and power tests, transfer-time tests per method.
- Day 14 (Mon 10/26): fixes, docs, handoff.


## Source extracts (2012-2018 CDLP docs)

What was kept and discarded from each original CDLP document, tagged [CLAUDE], [BARD] or [CHRIS]: see [AI-SOURCE-EXTRACTS.md](AI-SOURCE-EXTRACTS.md). The merged Program Logic is in [PROGRAM-LOGIC.md](PROGRAM-LOGIC.md). Originals and text extracts are in `../cdlp-2013/`.
