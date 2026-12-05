# Bug-Out Toolset: Individual v1 Design

Status: draft for Chris's review · Branch `one-to-many` · Oct 13, 2026
Related: [PROJECT.md](PROJECT.md) · [PROGRAM-LOGIC.md](PROGRAM-LOGIC.md) · [AI-SOURCE-EXTRACTS.md](AI-SOURCE-EXTRACTS.md)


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

## AUTHORITY SYSTEM for routing (Chris, 2026-10-13)

This works within the adaptive core principle: the system proposes, people confirm or override, and personal choice is never locked.
- **Tiers of authority weight** (proposed defaults, adjustable):
  - **A0, individual:** any user.
  - **A1, family:** the first subgroup, and it overrides the circumstance group (mom at work, kids at school, dad at the DMV). A family's priority is finding each other, not following the circumstance group, so family members' routes toward each other take precedence for them.
  - **A2, trusted individual:** first aid trained, or a group leader picked by the group.
  - **A3, emergency vehicle or crew:** for example, a fire truck. Its "go this way" is a strong suggestion to everyone nearby.
  - **A4, sworn authority:** police, EMS command, or the National Guard, verified by an official-device code.
  - **A5, incident command:** state or federal emergency management.
- **Main highlighted path:** when an authority's phone tells the network "this is the way we need to go," that route spreads to every phone in range, including over the offline mesh, and becomes the main highlighted path. The main path always reflects the highest authority present, and newer reports win within the same tier.
- **Personal choice:** anyone can leave the group and go their own way. The app shows the risk but never blocks the choice.
- **Source and level shown:** every report and route shows where it came from, its authority level, and its age.
- **Last-known authority direction:** if the authority figure is lost (killed, incapacitated, or out of contact), every phone keeps the last authority route as the main path, marked "last authority, Nm ago." It stays the main path until a report of equal or higher authority replaces it, or the group confirms a change.
- **Integrity:** A3 and above need an official-device code. Fake authority claims are flagged, and lower tiers can still report hazards on an authority route, which raises a caution.

## 1. Purpose and priorities (in order)
1. **Usability first.** One-handed, high contrast, big targets, works stressed and offline. Three taps max to any critical action.
2. **Resource clusters on the map (PRIMARY).** Hotspots of stored supplies, equipment, vehicles, and people with skills. Inventory feeds the clusters.
3. **Coordinated group egress (PRIMARY).** The *circumstance group* (the people and resources together at the moment of the event) is the unit. Each group gets one **vetted, hazard-avoiding route** suggestion and moves out together. A wrong route through a disaster area can kill, so the system never issues GO itself; only a person on the ground can mark **GO, ground-confirmed**.
4. **Family / "where are my people" (SECONDARY).** Family lines across groups are a toggle layer plus a secondary panel. It's never the default view.

## 2. Scope for v1: the individual
v1 is one person on one phone: their inventory, their circumstance group (people physically with them who join by Bluetooth or hotspot), and their egress. Higher tiers are hooks only (section 9).

## 3. Core concepts
| Concept | Definition |
|---|---|
| Inventory item | Supply, equipment, vehicle, or skill, with quantity, location, and owner |
| Cluster | Map hotspot that aggregates inventory at one place (a cache, a garage, a person) |
| Circumstance group | The unit that moves. Members + their inventory + one mobility tier (the slowest member sets it) |
| Hazard zone | Area to avoid, from the scenario profile, live alerts, or user reports |
| Vetted route | Suggested route that clears every hazard zone with a margin, checked against the scenario rules. System status: VETTED / CAUTION / BLOCKED (suggestions) |
| Ground-confirmed GO | Separate state set only by a person on the ground: who confirmed it and how long ago |
| Family link | Secondary relation between people in different groups |

## 4. Scenarios (profiles set hazard shape, margin, and travel rules)
| Scenario | Hazard model | Egress rule |
|---|---|---|
| Riots / civil unrest | Moving crowd zones, chokepoints | Avoid arterials and crowds, small groups, daylight |
| Pandemic | Infection zones, checkpoints; phase-dependent | Early: avoid medical sites, keep spacing. Later: route sick or dying people to medical sites; healthy people keep spacing |
| Power-grid attack | Wide outage, traffic signals down, fuel scarcity | Favor foot/bike, fuel-aware routing |
| Water-infrastructure attack | Contamination area | Route to known clean-water clusters |
| EMP | Electronics down, vehicles may fail | Assume small-engine/vehicle loss, paper map fallback, pre-cached routes |
| **Nuclear (worst case)** | Blast + fallout plume from a 1–2 h weather snapshot (wind, temperature, humidity) | Shelter-vs-evacuate first. Upwind is the rule; crosswind is allowed. The downwind direction is auto-blocked as an overridable suggestion |

## 5. Mobility tiers
On foot · Bike · Small engine (motorbike, ATV, generator-carry). The group's tier is its slowest member. Each tier has its own speed and allowed paths (trails for foot/bike, roads for engine), so routes are recalculated per tier.

## 6. 911 trigger (user's own phone only)
Triggers: the user's own 911/SOS call (OS-reported), received emergency alerts (WEA/IPAWS), and a manual button. **Never** taps 911 dispatch or reads others' calls. This is a native app (decided), so it watches these OS signals directly. A built-in simulated 911-trigger test mode fakes them for drills without dialing.

## 7. Comms ladder (radios escalate power only when needed)
Cellular → Wi-Fi → Bluetooth/Wi-Fi Direct mesh + phone-as-hotspot → Starlink / direct-to-cell satellite. Start low-power (BLE); step up only if no peer acks within a timeout; step down when the link is good. Shares inventory, clusters, the group roster, and vetted routes as small signed deltas. Radio root access is **deprioritized today**: v1 uses only OS-permitted APIs.
**Low-power from the start:** vector graphics. Duty rotates so 2–3 group phones stay active while the rest sleep, handing off as batteries die.

## 8. Drill mode (test protocols)
A banner reads "DRILL — not real." It runs a scenario on a sandbox copy of the data. Test protocols:
- **D1 Trigger:** the manual button, and the simulated 911/SOS/alert test mode, open the egress screen in 3 taps or fewer.
- **D2 Route vetting:** the route clears every hazard with a margin. Moving a hazard onto the route turns it BLOCKED and a re-route is offered.
- **D3 Tier switch:** foot/bike/engine changes the ETA and route.
- **D4 Offline:** with airplane mode on, the app loads and routes from cache.
- **D5 Group share:** a 2-phone BLE/hotspot roster sync (native app).
- **D6 Nuclear:** the plume follows the weather snapshot; the downwind direction is auto-blocked; an upwind or crosswind route is suggested; a user override is allowed and logged.
- **D7 Family toggle:** the family layer is off by default and toggles without changing the routes (A1 family-first is a separate, explicit choice).
- **D8 Authority loss:** the main path is kept and labeled "last authority Nm ago"; override is still allowed.
- **D9 Low power:** with 5 phones, 2–3 stay active and roles hand off when one hits low battery.

## 9. Scale hooks
Individual → household → neighborhood → city → county → state → federal. Each cluster/group record carries `scale` and `jurisdiction`. Official-device codes (from the 2013 spec) raise a device to responder class so it can see aggregated clusters at its tier. v1 has only the data fields, no UI.

## 10. Screens (artist list) and wireframes
1. **Trigger / Home.** A huge red "BUG OUT" button (or "DRILL"), the scenario chip, and the comms status ladder icons. Nothing else.
2. **Map (default after trigger).** A full-screen offline vector map (OSM, attribution shown) with resource cluster bubbles sized by count and colored by type (supplies green, equipment blue, vehicles amber, skills purple), red hazard zones, and the group's suggested route as a thick line with a VETTED/CAUTION/BLOCKED badge. Bottom sheet: group, tier, ETA, Confirm (GO, ground-confirmed) / Override / Leave group. Layer toggles top-right: Clusters, Hazards, Route, *Family (off)*.
3. **Group.** Who's in my circumstance group, the pooled inventory, the tier (slowest member), join via Bluetooth/hotspot QR.
4. **Inventory.** List + add form (type, name, qty, location), feeding clusters live.
5. **Scenario picker.** Six large cards; nuclear is marked worst case.
6. **Route detail.** Turn list, hazards avoided, margin, fallback routes 2–4 color-coded best→worst.
7. **People (secondary panel).** "Where are my people": family links across groups, last-seen. Reached from a toggle and never the default.
8. **Drill.** Choose a protocol D1–D9, including the simulated 911 trigger, run it, pass/fail log.
9. **Settings.** Comms ladder, power policy, the always-saved radius (default 10 mi), offline cache, official-device code entry (hook).
10. **Offline areas.** Drag an expandable box on the map, see its size in MB/GB and the free space, choose detail down to tree level, and turn satellite on or off. The 10-mile home radius is always saved.

Visual rules: dark theme, 48px+ targets, color plus icon plus text for every status (colorblind-safe), and route status always in words.

## 11. Data model (v1, local store)
`place{placeId,lat,lon,name}` · `cluster{id,placeId,lat,lon,itemIds[],types[]}` · `item{id,type:supply|equipment|vehicle|skill,name,qty,placeId,lat,lon,owner}` · `group{id,members[],tier,routeId}` · `hazard{id,scenario,shape(geo),placeId?,source,tier,t}` · `report{id,source,tier,t,kind,lat,lon}` · `familyLink{a,b}` · `offlineArea{bbox,zoomMax,satellite,bytes}` · common fields `scale, jurisdiction, updated`.

## 12. Out of scope today
Radio root access (deprioritized). Everything else listed above is in v1 scope; the framework is pending Ada and tinkabot. See the Open Questions at the top.
