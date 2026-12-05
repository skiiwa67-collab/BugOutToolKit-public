# Program Logic: merged (2013-era draft + Bug-Out Toolset, 2026-10-13)

Legend: **[ORIGINAL]** = kept word for word from the old `Program Logic.odt` (cdlp-2013). **[NEW]** = added for the one-to-many / Bug-Out Toolset platform. The original ODT is untouched in `cdlp-2013/`.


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

- FEMA and incident command sit at the top tier. They get priority for logistics data transfer and set the default route in their geofence (a default, never a lock; see below). That priority cascades down: state, then sworn authority, then fire and EMS (for example, Starlink-equipped trucks get bandwidth and route priority over civilian traffic), then trusted, family, and individual.
- **There is always an override path at every level.** If FEMA or any upper tier is compromised (spoofed, wrong, or offline), the structure must not fail. Lower tiers and people on the ground can override, and the group can reject an upper-tier directive.
- **Every override is logged and audited, never silently blocked:** who, what tier, what they overrode, when, where, and why (optional). Logs sync over the mesh and up the chain when connectivity returns, and upper tiers see the overrides of their directives.
- Data-transfer priority means queue order and bandwidth, never exclusive access. Lower-tier messages are delayed under load, but never dropped.
- This is a core design principle, not a later feature. It's built into the data model and sync from day one.

### Authority route default (replaces any 'hard-lock' wording)
- The authority route is the DEFAULT for everyone in its geofence, not a lock. Only a verified pass from an equal or higher tier with jurisdiction over the same area can replace it.
- Anyone can pick another route for themselves at any time. It's logged and never changes anyone else's default. The family reunion override is one case of this. Leaving the default shows a warning but is never blocked.
- The default shows its age. It goes to 'STALE, VERIFY' after the TTL (placeholder: 30 min near an active hazard front, 2 h otherwise), or right away when newer verified hazard data intersects it. Unverified reports only add a flag. Expiry never removes a route. It stays visible and followable, marked STALE/UNVERIFIED with its last-verified time, until a verified replacement arrives.
- Routes are signed, with an HLC time and an expiry, so replays arrive stale.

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
- **Last-known authority direction:** if the authority figure is lost (killed, incapacitated, or out of contact), every phone keeps the last authority route as the default path, marked "last authority, Nm ago." It stays the default until a verified pass of equal or higher authority replaces it, or the group confirms a change; it ages to 'STALE, VERIFY' per the TTL below, and anyone may still pick their own route.
- **Integrity:** A3 and above need an official-device code. Fake authority claims are flagged, and lower tiers can still report hazards on an authority route, which raises a caution.

## Part A. [ORIGINAL] Full text of the old Program Logic document

```text
﻿Question:Can you build me a logic tree for a disaster management system using the radios in phones that can help control the logistics of people and materials into and out of a disaster situation?


Sure, I can help you build a logic tree for a disaster management system using the radios in phones. Here is a possible starting point:
DRAFT1-
* **Start**
    * **Determine if disaster has occurred**
        * If yes, proceed to next step
        * If no, end system
    * **Activate the system**
        * This will send a notification to all phones in the area, alerting them to the disaster and providing instructions
        * It will also activate the radio network, allowing people to communicate with each other and with emergency services
    * **Gather information**
        * This will help to assess the situation and determine what resources are needed
        * It will also help to identify people who are in need of assistance
    * **Dispatch resources**
        * This will send the necessary resources to the affected area
        * This will include things like food, water, shelter, and medical care
    * **Monitor the situation**
        * This will help to ensure that the resources are being used effectively
        * It will also help to identify any new problems that may arise
    * **Provide updates**
        * This will help to keep people informed of the situation
        * It will also help to reduce anxiety and panic
    * **End the system**
        * Once the disaster has been resolved, the system can be deactivated
        * This will return the phones to their normal state

This is just a basic example, and there are many other things that could be added to the system. For example, the system could be used to track people who have been displaced by the disaster, or to provide financial assistance to those who have lost their homes.

Draft 2
Sure, here is a logic tree for a disaster management system using the radios in phones that can help control the logistics of people and materials into and out of a disaster situation:

* **Step 1:** The system would first need to identify the location of the disaster. This could be done using GPS or other location tracking technology.
* **Step 2:** The system would then need to identify the resources that are available in the area. This could include things like food, water, shelter, and medical supplies.
* **Step 3:** The system would then need to identify the people who are in need of assistance. This could be done by using social media or other communication channels.
* **Step 4:** The system would then need to allocate the resources to the people in need. This could be done by using a bidding system or by simply assigning resources to the most needy people.
* **Step 5:** The system would then need to track the movement of the resources and people. This could be done using GPS or other tracking technology.
* **Step 6:** The system would then need to provide feedback to the people who are using the system. This could be done by sending them text messages or by providing them with updates on the website.

This logic tree shows the basic steps that would need to be taken to build a disaster management system using the radios in phones. The system would need to be able to identify the location of the disaster, identify the resources that are available, identify the people who are in need of assistance, allocate the resources to the people in need, track the movement of the resources and people, and provide feedback to the people who are using the system.

Draft 3
Sure, here is a logic tree for a disaster management system using the radios in phones that can help control the logistics of people and materials into and out of a disaster situation:

[Image of a logic tree]

The logic tree starts with the goal of "Disaster management system." The next level down has the objectives of "Control the logistics of people and materials," "Provide communication," and "Provide information." The next level down has the tasks of "Use radios in phones," "Use a centralized database," and "Use a logistics management system." The final level down has the resources of "Radios in phones," "Centralized database," and "Logistics management system."

The logic tree can be used to plan and implement a disaster management system. The objectives, tasks, and resources can be used to create a detailed plan for the system. The logic tree can also be used to track the progress of the system and to identify any problems that may arise.

Here is an example of how the logic tree could be used:

The goal of the disaster management system is to control the logistics of people and materials into and out of a disaster situation. The objectives of the system are to provide communication, provide information, and control the logistics of people and materials. The tasks of the system are to use radios in phones, use a centralized database, and use a logistics management system. The resources of the system are radios in phones, a centralized database, and a logistics management system.

The system will be implemented in the following steps:

1. The radios in phones will be used to communicate with people in the disaster area.
2. The centralized database will be used to store information about the disaster area and the people in the area.
3. The logistics management system will be used to track the movement of people and materials into and out of the disaster area.

The system will be monitored and evaluated in the following way:

1. The effectiveness of the system will be evaluated by measuring the number of people who are able to communicate with each other, the amount of information that is stored in the database, and the number of people and materials that are able to move into and out of the disaster area.
2. The system will be improved by making changes to the system based on the evaluation.

The logic tree can be used to plan and implement a disaster management system. The objectives, tasks, and resources can be used to create a detailed plan for the system. The logic tree can also be used to track the progress of the system and to identify any problems that may arise.
```

## Part B. [NEW] Merged logic for the one-to-many platform

Each step lists the original logic string it grows from (D1 = Draft 1 flow, D2 = Draft 2 six steps, D3 = Draft 3 goal/objectives/tasks/resources tree).

### DECISIONS (Chris, 2026-10-13)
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

### OPEN QUESTIONS (Da Vinci)
1. Does a ground-confirmed GO expire, and when?
2. When ground reports disagree, which wins, or are both shown?
3. What's the minimum trust level (tier) before data is shared over the mesh?

### B1. Master flow (D1 Start to End, extended)

1. **Start** [ORIGINAL D1]
2. **Determine if disaster has occurred** [ORIGINAL D1], now driven by the trigger layer [NEW]:
   - The user dials 911 or uses SOS on their own phone (the app watches only its own device's call and SOS state).
   - A Wireless Emergency Alert, NWS or IPAWS alert, or USGS quake feed arrives for the user's area.
   - The user presses the manual "Activate" button.
   - The native app's simulated 911-trigger test mode (drills only) fakes any of the above without dialing.
   - The app never connects to, intercepts, or taps the 911 dispatch system.
   - If yes, proceed. If no, stay in standby with cached maps and plans kept fresh. [ORIGINAL D1 "end system" becomes standby, NEW]
3. **Activate the system** [ORIGINAL D1]
   - Notify phones in the area. [ORIGINAL] Online this goes through push. Offline it goes phone to phone over Bluetooth and Wi-Fi Direct, or by a phone acting as a hotspot (mesh relay). [NEW]
   - Activate the radio network. [ORIGINAL] Fallback ladder: cellular, then Wi-Fi, then the Bluetooth or hotspot mesh, then Starlink Direct-to-Cell or satellite SOS, then a Starlink dish or other satcom at hubs. [NEW]
   - Pick a scenario profile: riots / civil unrest, pandemic, power grid attack, water infrastructure attack, EMP, and nuclear (worst case). [NEW]
4. **Gather information** [ORIGINAL D1]: the D2 steps 1 through 3 below.
5. **Dispatch resources** [ORIGINAL D1]: food, water, shelter, and medical care [ORIGINAL], plus routing by mobility tier [NEW] (B3).
6. **Monitor the situation** [ORIGINAL D1]: the D2 step 5 tracking, plus scenario escalation checks, for example moving up to the nuclear profile. [NEW]
7. **Provide updates** [ORIGINAL D1]: the D2 step 6 feedback, carried over the mesh when there's no network. [NEW]
8. **End the system** [ORIGINAL D1]: deactivate and return phones to normal [ORIGINAL]. Sync offline logs up to official databases once connectivity is back. [NEW]

### B2. Six-step operations loop (D2, extended)

| Step | [ORIGINAL] | [NEW] |
|---|---|---|
| 1 Locate disaster | GPS or other tracking | USGS, NWS and IPAWS feeds, plus crowd reports from phones and the mesh |
| 2 Find resources | food, water, shelter, medical | caches, fuel, charging, Starlink hubs, vehicles by tier |
| 3 Find people in need | social media, other channels | SOS pings, mesh check-ins, and an "I'm OK / need help" status |
| 4 Allocate | bidding or neediest first | triage priority set by the scenario profile and scale level (B4) |
| 5 Track movement | GPS | GPS cached offline, with positions relayed over the mesh |
| 6 Feedback | texts or website | in-app, mesh broadcast, satellite SMS |

### B3. [NEW] Mobility tiers, used by Dispatch and routing

- Tier 1, on foot: shortest safe path, avoiding damaged bridges, downed power lines, gas mains, and flood zones.
- Tier 2, bike: an extended radius, with paths that allow it.
- Tier 3, small engine (motorcycle, ATV, small car): road network with damage overlays.
- Larger vehicles and trucking modules sit above these, from the 2013 modules and spec sheet.

### B4. [NEW] Scale logic, extending the D3 tree

Individual, then household or group, then neighborhood or mesh cluster, then city, then county, then state, then federal (FEMA and military).
- Each level holds data for the levels below it. Official devices hold the full local database (from the spec sheet).
- Any device can be promoted to an official device with a code from a first responder, official, or ranking military member (from the spec sheet).

### B5. Goal tree (D3, extended)

- **Goal:** Disaster management system [ORIGINAL]
- **Objectives:** Control the logistics of people and materials, Provide communication, Provide information [ORIGINAL]; plus Work offline and Scale from individual to federal [NEW]
- **Tasks:** Use radios in phones, Use a centralized database, Use a logistics management system [ORIGINAL]; plus Trigger detection, Mesh propagation, Satellite fallback, and Tiered routing [NEW]
- **Resources:** Radios in phones, Centralized database, Logistics management system [ORIGINAL]; plus Bluetooth and hotspot mesh, Starlink and satcom, official device database, and USGS, NWS, IPAWS and FEMA feeds [NEW]

### B6. Scenario profiles [NEW]

Each profile changes the trigger sensitivity, the route avoidances, the resource priorities, and the update wording.
- Riot or civil unrest: avoid crowds and flashpoints.
- Pandemic (phase-dependent): early on, avoid medical sites and keep spacing. Later, route sick or dying people to medical sites while healthy people keep spacing.
- Power grid attack: assume no cellular service after the batteries die, so lean on the mesh and satellite, with low-power duty rotation (2–3 phones active).
- EMP: assume electronics and engines may be dead; use pre-cached routes and foot/bike tiers.
- Water infrastructure attack: water becomes the top resource.
- Nuclear, the worst case: shelter-in-place versus evacuate decision. Upwind is the rule and crosswind is allowed. A 1–2 h weather snapshot (wind, temperature, humidity) auto-blocks the downwind direction as an overridable suggestion. Every fallback is active.

All statuses are suggestions (VETTED / CAUTION / BLOCKED). The system never issues GO; **GO, ground-confirmed** is a separate state set by a person on the ground.

Evaluation [ORIGINAL D3] still applies: how many people can communicate, how much information is stored, and how many people and materials move, now measured offline as well. [NEW]
