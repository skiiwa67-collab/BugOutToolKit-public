# DESIGN: Disaster-type inventory (Bug-Out Toolset, worldwide family app)

Status: DESIGN + CONTENT ONLY. No code, builds or pushes. Author: Ada, 2026-10-13. Perseus tracking.
Inherits every rule in DESIGN-disaster-encyclopedia.md and DESIGN-disaster-data-priority.md. Nothing here overrides them.

> Every entry shows: "General guidance. Not a substitute for instructions from local authorities. Follow official orders first."

## 0. Rules carried in (apply to every type below)
- **Official wording only.** Steps are quoted from the cited page (fetched live 2026-10-13). Where no official public page was found, the step is marked **UNSOURCED - needs source**. We don't fill the gap with our own words. A team-guidance line is only allowed if Chris approves it, and it's labeled as team guidance (same as Riot step 4).
- **Readability:** body 20sp+, headings 26sp+, 3-5 steps per screen, one idea per screen, no labels baked into art.
- **Power:** no animations, dark/true-black theme, high contrast (7:1 target), static vector icons.
- **Minimal-power mode:** the encyclopedia is NEVER disabled or cut. Every entry has to read as plain text plus one-color icons/diagrams. Map arrows fall back to a text bearing. Tested on the Moto G in lowest power mode and Android Battery Saver.
- **No absolutes:** every radius, threshold, timer and warning time is an adjustable setting with a visible default. Radii come **from feeds**, never from literal numbers in text (`{dist:...}` placeholders, miles by default, km setting). If a feed has no radius, the app shows "radius unknown, est. {dist:default_x}" using an adjustable default labeled est.
- **Shelter branches** follow `hazardClass` (RADIATION go deep; SMOKE; HEAVY_GAS/UNKNOWN_CHEMICAL up, crosswind then upwind, upper floor; outdoors at a chemical release, move crosswind (sideways to the wind), then upwind first). New classes added here: WATER_RISE (go up/inland), GROUND_FAIL (move away/uphill), ASH (shelter sealed, N95), CROWD/THREAT (Run/Cover/Defend), TEMP (heat/cold, shelter-centric), INFRA (outage, shelter-centric).
- **Grid-down rule** applies to every type: when official feeds are offline or stale, credibility-weighted ground reports can raise alerts on their own, labeled plainly (e.g. "Ground reports, feed offline").
- Licence: FEMA/Ready.gov and NWS follow the existing ENC-LIC rows: quote with citation, no logos, no endorsement. NWS "Turn Around Don't Drown®" slogan stays omitted (ENC-LIC-TADD).

## 1. Final type list (28 total = 11 existing + 17 new)
Existing (unchanged, already in the encyclopedia/data-priority docs): Earthquake, Hurricane (aliases: typhoon, cyclone), Tornado, Flood (incl. Dam break / flash flood scenario), Wildfire, Radiation, Chemical leak, Power plant failure, War/terror attack, Riot. Count 10 types + dam scenario = 11 tracked items.

**Merges / aliases (not new chips):**
- Typhoon / tropical cyclone / cyclone → **Hurricane** (display the regional name from the feed; GDACS "TC" events map here).
- Storm surge / coastal flooding → **Hurricane** surge card + **Flood** (WATER_RISE).
- Landslide + debris flow / mudslide → one type **Landslide / debris flow**.
- Extreme cold + blizzard + ice storm → one type **Winter storm / extreme cold** with an Ice storm card (separate chip optional; open question Q2).
- Hail + severe thunderstorm + lightning → one type **Severe thunderstorm / lightning / hail**.
- Derecho + high wind + dust storm → **High wind / derecho**, with a Dust storm card.
- Wildfire smoke + extreme air quality → **Smoke / poor air quality** (also fed by volcano ash and dust).
- Train derailment / hazmat spill → uses **Chemical leak** physics (HEAVY_GAS/UNKNOWN_CHEMICAL) under a new transport type **Hazmat transport incident** so the icon/data differ; guidance = same branch.
- Mass shooting / active threat → **Active threat** (separate from War/terror so a local incident doesn't read as war; same Ready.gov wording).
- Gas pipeline explosion + industrial explosion → one type **Explosion (gas / industrial)**.
- Grid blackout → **Power outage / grid blackout** (Power plant failure stays for the plant itself; nuclear → Radiation).
- Cyber attack on infrastructure → shown mainly as its effects (outage, water, comms); own type for the alert source.

**New types (17):**
1. Landslide / debris flow
2. Avalanche
3. Tsunami
4. Volcanic eruption (ash)
5. Sinkhole
6. Extreme heat
7. Winter storm / extreme cold / ice storm
8. Drought / water shortage
9. Pandemic / biological
10. Cyber attack on infrastructure
11. Hazmat transport incident (train derailment, truck, pipeline spill)
12. Aircraft crash
13. Structural collapse (building / bridge / mine)
14. Space weather (solar storm / EMP effects)
15. Severe thunderstorm / lightning / hail
16. High wind / derecho / dust storm
17. Smoke / poor air quality
Plus four supporting types that reuse existing physics but need their own chip/icon: Power outage / grid blackout, Explosion (gas / industrial), Water contamination / boil-water notice, Active threat. **Grand total incl. these: 32 chips** (open question Q1: ship all, or keep the 4 supporting ones as cards inside existing entries; Perseus board tracks 28 if they're cards).

## 2. Per-type entries
Format per type: Icon brief (Da Vinci) · Data fields (scale + source; radius feed) · Plain-language template · Steps (official, cited) · Branches · Minimal-power.

### 2.1 Landslide / debris flow (hazardClass GROUND_FAIL)
- **Icon:** a slope line with three tumbling boulders sliding down-left and a small house at the foot. One color, solid shapes, no fine texture.
- **Scale:** no public numeric scale. Use USGS landslide-hazard alert level (USGS postfire debris-flow hazard: low/moderate/high likelihood) + NWS Flash Flood/Debris Flow warnings. **Radius:** polygon from the NWS warning (api.weather.gov alerts) or USGS Landslide Hazards Program; else est. default `{dist:landslide_default}` (adjustable).
- **Plain text:** "Landslide / debris flow risk near {place}. {severity}. Source {feed}, {age} old."
- **Steps** (https://www.ready.gov/landslides-debris-flow, "Last Updated: 05/11/2026"):
  1. "Stay alert and awake during a storm that could cause a landslide. Many deaths from landslides occur while people are sleeping."
  2. "If you do get stuck in the path of a landslide move uphill as quickly as possible."
  3. "Never cross a road with water or mud flowing. Never cross a bridge if you see a flow approaching…"
  4. "Avoid river valleys and low-lying areas during times of danger."
  5. After: "Stay away from the slide area. There may be danger coming from additional slides."
- **Warning-signs card:** "Listen and watch for rushing water, mud or unusual sounds." / "…sudden increase or decrease in water flow or water that changes from clear to muddy."
- **Direction rule:** UPHILL, and out of the channel, labeled "app guidance" (the arrow math is ours; the "move uphill" words are Ready.gov's).
- **Minimal power:** text + icon; arrow → "move uphill, out of the valley".

### 2.2 Avalanche (GROUND_FAIL / TEMP)
- **Icon:** a mountain peak with a snow slab breaking off (jagged crown line), a small skier figure below. One color.
- **Scale:** North American Avalanche Danger Scale 1-5 (Low → Extreme), from avalanche.org regional centers / national equivalents (EAWS in Europe). **Radius:** forecast zone polygon from the avalanche center; no point radius.
- **Plain text:** "Avalanche danger {level} of 5 in {zone}. Source {center}, {age} old."
- **Steps** (https://www.ready.gov/avalanche):
  1. "Use and carry safety equipment and rescue gear."
  2. "If your partner or others are buried, call 9-1-1 and then begin to search if it is safe to do so."
  3. "If you have the proper training, treat others for suffocation, hypothermia, traumatic injury or shock."
  4. Hypothermia card: "Go to a warm room or shelter. Warm the center of the body first—chest, neck, head and groin."
  - **UNSOURCED - needs source:** what to do if caught in a moving avalanche (e.g. avalanche.org / national avalanche center guidance). Do not ship that step until sourced.
- **Minimal power:** text + danger level as a big numeral "3/5", no color dependence.

### 2.3 Tsunami (WATER_RISE)
- **Icon:** a curling wave with an up-arrow toward a hill (echoes the official evacuation-route sign idea without copying it). One color.
- **Scale:** NTWC/PTWC product level: Warning / Advisory / Watch / Information Statement; wave height forecast when given. **Feeds:** tsunami.gov (NTWC/PTWC) CAP/Atom, GDACS, JMA (Japan). **Radius:** affected coast segments from the bulletin; no hardcoded distance.
- **Plain text:** "Tsunami {level} for {coast}. First waves est. {eta}. Source {feed}, {age} old."
- **Steps** (https://www.ready.gov/tsunamis):
  1. "If there is an earthquake and you are in a tsunami area, protect yourself from the earthquake first. Drop, Cover, and Hold On."
  2. "When the shaking stops, if there are natural signs or official warnings of a tsunami, move immediately to a safe place as high and as far inland as possible. Listen to the authorities, but do not wait for tsunami warnings and evacuation orders."
  3. "If you are outside of the tsunami hazard zone and receive a warning, stay where you are unless officials tell you otherwise."
  4. "Leave immediately if you are told to do so. Evacuation routes often are marked by a wave with an arrow in the direction of higher ground."
  5. "If you are in the water, then grab onto something that floats…" / "If you are in a boat, face the direction of the waves and head out to sea. If you are in a harbor, go inland."
- **Branches:** on land in zone → UP/INLAND; outside zone → stay; in water / boat per step 5.
- **Direction rule:** UPHILL + INLAND (cached DEM/coastline). **Minimal power:** "Go high and inland now" + text bearing; never suppressed.

### 2.4 Volcanic eruption (ASH + GROUND_FAIL for lahars)
- **Icon:** a cone with a plume cloud and three falling ash dots. One color.
- **Scale:** USGS Volcano Alert Level (Normal/Advisory/Watch/Warning) + Aviation Color Code; VEI 0-8 for size (Smithsonian GVP) after the fact. **Feeds:** USGS VHP / Volcano Notification Service, VAAC ash advisories (ashfall area), GDACS, national observatories. **Radius:** ash-fall polygon from VAAC/USGS; hazard zone from the observatory; est. fallback labeled.
- **Plain text:** "Volcano {name}: alert level {level}. Ash moving {dir}. Source {feed}, {age} old."
- **Steps** (https://www.ready.gov/volcanoes):
  1. "Follow evacuation orders from local authorities. Evacuate early."
  2. "Avoid areas downwind, and river valleys downstream, of the volcano. Rubble and ash will be carried by wind and gravity."
  3. "Take temporary shelter from volcanic ash in the location where you are, if you have enough supplies. Cover ventilation openings and seal doors and windows."
  4. "If outside, protect yourself from falling ash… Use a well-fitting, certified face mask, such as an N95."
  5. "Avoid driving in heavy ash fall."
- **Branches:** ash only → shelter sealed + N95; lahar/flow zone (river valley downstream) → leave the valley, UPHILL; downwind plume → CROSSWIND (reuses the plume cone).
- **Minimal power:** text; alert level as a word, not color.

### 2.5 Sinkhole (GROUND_FAIL)
- **Icon:** a ground line with a round hole and cracks radiating out. One color.
- **Scale:** none official. Data: reported diameter/depth (ft) from local agency or user report. **Feeds:** state geological surveys (e.g. Florida), user reports. Radius = reported size + adjustable buffer `{dist:sinkhole_buffer}`.
- **Steps:** **UNSOURCED - needs source.** ready.gov/sinkholes returns 404; USGS sinkhole FAQ returned 403 to fetch (recheck in browser, ENC-SRC-6). Interim: show only the generic disclaimer + "Follow official orders first." No steps.
- **Minimal power:** text + icon.

### 2.6 Extreme heat (TEMP)
- **Icon:** a sun disk over a thermometer with a high mercury line. One color.
- **Scale:** NWS HeatRisk 0-4 (wpc.ncep.noaa.gov/heatrisk) + NWS Excessive Heat/Extreme Heat Warnings; international: national met-service heat warnings (via WMO/Meteoalarm in Europe). **Radius:** warning polygon / HeatRisk grid cell.
- **Plain text:** "Heat risk {level} of 4 today, high {temp}°F. Source NWS, {age} old."
- **Steps** (https://www.ready.gov/heat):
  1. "If air conditioning is not available in your home find a cooling center."
  2. "Drink plenty of fluids to stay hydrated."
  3. "Never leave people or pets in a closed car on a warm day."
  4. "If you're outside, find shade." / "Avoid high-energy activities or outdoor work during midday heat if possible."
  5. "Check on family members, older adults and neighbors."
- **Heat-stroke card** (Ready.gov heat; NWS https://www.weather.gov/safety/heat-illness): "If you suspect heat stroke, call 9-1-1 or take the person to a hospital immediately." / NWS: "Heat stroke is a severe medical emergency. Delay can be fatal."
- **Minimal power:** text; heat level numeral. Also listed in the Power outage card (heat can cause outages).

### 2.7 Winter storm / extreme cold / ice storm (TEMP)
- **Icon:** a snowflake with a downward-slanted wind line; Ice storm card variant: a power line with icicles. One color.
- **Scale:** NWS Winter Storm Severity Index (WSSI, minor→extreme) + NWS warnings (Winter Storm, Blizzard, Ice Storm, Extreme Cold); ice accretion inches from the warning. International: national met services/Meteoalarm. **Radius:** warning polygons.
- **Plain text:** "Winter storm {severity}: {snow/ice amount}, wind chill {x}°F. Source {feed}, {age} old."
- **Steps** (https://www.ready.gov/winter-weather):
  1. "Stay off roads if at all possible. If trapped in your car, then stay inside."
  2. "Limit your time outside. If you need to go outside, then wear layers of warm clothing. Watch for signs of frostbite and hypothermia."
  3. "Avoid carbon monoxide poisoning. Only use generators and grills outdoors and away from windows and never heat your home with a gas stovetop or oven."
  4. "Reduce the risk of a heart attack by avoiding overexertion when shoveling snow and walking in the snow."
  5. Hypothermia: "Go to a warm room. Warm the center of the body first—chest, neck, head and groin."
- **Outdoors card** (NWS https://www.weather.gov/safety/winter-during): "Try to stay dry and cover all exposed body parts." / "Build a lean-to, windbreak or snow cave for protection from the wind." / "Eating unmelted snow will lower your body temperature."
- **Ice storm card:** uses Winter steps + Power outage card. Ice-specific steps **UNSOURCED - needs source** (NWS https://www.weather.gov/safety/winter-ice-frost returned 200 but its steps weren't extracted yet; ENC-SRC-7).
- **Minimal power:** text; generator CO line always shown.

### 2.8 Drought / water shortage (INFRA, slow-onset)
- **Icon:** cracked ground with a single empty droplet outline. One color.
- **Scale:** US Drought Monitor D0-D4 (droughtmonitor.unl.edu); GDACS drought; national equivalents. **Radius:** USDM polygons (region, not point).
- **Steps** (https://www.ready.gov/drought): "Always observe state and local restrictions on water use during a drought. Contact your state or local government for current information and suggestions." (Ready.gov's other lines are conservation tips; add 2-3 after review.)
- **Display:** never a top alert (slow onset) unless paired with Wildfire/Heat; data-priority places it low but visible.
- **Minimal power:** text.

### 2.9 Pandemic / biological (BIO)
- **Icon:** a round virus particle with short spikes. One color.
- **Scale:** WHO Disease Outbreak News / PHEIC status; CDC Travel Health Notice levels 1-4; local public-health orders. **Radius:** jurisdiction (country/state/county), not a circle.
- **Steps** (https://www.ready.gov/pandemic):
  1. "Follow the latest guidelines from the CDC. Refer to your local and state public health departments for vaccine and testing updates."
  2. "Cover coughs and sneezes. Wear a mask in public. Stay home when sick (except to get medical care). Disinfect surfaces. Wash hands with soap and water for at least 20 seconds."
  3. "If you believe you've been exposed to the disease, contact your doctor, follow the quarantine instructions from medical providers and monitor your symptoms."
  4. "Know that it's normal to feel anxious or stressed."
- **Branch:** bioterror release (point source) → treat as UNKNOWN_CHEMICAL shelter until officials say otherwise? **UNSOURCED - needs source** (CDC bioterrorism page not fetched; ENC-SRC-8). Not shipped until sourced.
- **Minimal power:** text.

### 2.10 Cyber attack on infrastructure (INFRA)
- **Icon:** a padlock broken open over a small power-pylon. One color.
- **Scale:** none public for households. Source: CISA alerts / utility notices. Shown mainly through effects (outage, water, comms) which raise their own types.
- **Steps** (https://www.ready.gov/cybersecurity, "During a Cyberattack"):
  1. "If you notice strange activity, limit the damage by changing all of your internet account passwords immediately."
  2. "Consider turning off the device that has been affected."
  3. "Be alert for emails and social media users that ask for private information."
  4. "Let work, school or other system owners know what happened."
  - Infrastructure-down effects → link to Power outage and Water cards.
- **Minimal power:** text.

### 2.11 Hazmat transport incident: train derailment / truck / pipeline spill (HEAVY_GAS / UNKNOWN_CHEMICAL)
- **Icon:** a tank car on rails tipped on its side with a small vapor cloud. One color.
- **Scale/data:** UN/NA ID number + ERG guide (PHMSA Emergency Response Guidebook: initial isolation and protective-action distances, which are **data**, read per material, never hardcoded); NTSB/railroad/local EM notices. **Radius:** official evacuation zone if published, else ERG protective distance for the reported material (labeled "ERG est."), else `{dist:hazmat_default}`.
- **Steps** (https://www.ready.gov/hazardous-materials-incidents):
  - Outside: "Quickly decide what is the fastest way to find clean air. Move away immediately, in a direction upwind of the source." / "If in a car, keep car windows and vents closed and shut off the air conditioner and heater." / "Find the closest building to shelter-in-place."
  - Told to evacuate: "If asked to evacuate, do so immediately."
  - Told to stay in: "Seek shelter in an internal room. Close and lock all exterior doors and windows…" / "Turn off air conditioners and ventilation systems…"
  - After: "Do not leave the safety of a shelter to go outdoors, including to help others, until authorities say it is safe to do so."
- **Branches:** HEAVY_GAS / UNKNOWN_CHEMICAL rule from the encyclopedia applies (upper-floor interior room, never low ground). Note: Ready.gov says "internal room"; "upper floor" comes from the existing heavy-chemical branch and its sources.
- **Minimal power:** text + plume cone in one color; "move crosswind (north), then upwind (west)" text bearing.

### 2.12 Aircraft crash (EXPLOSION / FIRE)
- **Icon:** a plane silhouette angled nose-down with a short impact line. One color.
- **Data:** FAA/NTSB/local EM notices; no severity scale. Radius = official perimeter; else `{dist:crash_default}` est.
- **Steps:** **UNSOURCED - needs source.** No Ready.gov public page for a nearby aircraft crash. Interim: link Explosion card (ready.gov/explosions) and Smoke branch; no new steps.
- **Minimal power:** text.

### 2.13 Structural collapse: building / bridge / mine
- **Icon:** a building outline with a broken, sagging roofline; mine variant: a tunnel arch with fallen rocks. One color.
- **Data:** local EM / MSHA (mines) notices. No scale.
- **Steps:** partial. If trapped (Ready.gov earthquakes "If you become trapped" lines, to be re-fetched before use: ENC-SRC-9). Building/bridge/mine-specific public steps **UNSOURCED - needs source** (ready.gov/building-collapse 404; osha.gov/mining 403).
- **Minimal power:** text.

### 2.14 Space weather: solar storm / EMP effects (INFRA)
- **Icon:** a sun with one long flare loop and a small zigzag (signal) line. One color.
- **Scale:** NOAA SWPC G1-G5 (geomagnetic, Kp 5-9), S1-S5 (radiation), R1-R5 (radio blackouts) from services.swpc.noaa.gov JSON. **Radius:** planetary; aurora oval / latitude band from SWPC OVATION; no circle.
- **Plain text:** "Solar storm G{n} (strong). Power, GPS and radio may be affected. Source NOAA SWPC, {age} old."
- **Steps** (https://www.ready.gov/space-weather):
  1. "Keep your electricity usage as low as possible, which can help power companies avoid imposing rolling blackouts during periods when the power grid is compromised."
  2. "Follow the Emergency Alert System (EAS) instructions."
  3. "Disconnect electrical appliances if instructed to do so by local officials."
  4. "Do not use the telephone unless absolutely necessary."
- **App note:** GPS may degrade; app shows "GPS may be off during solar storm" and keeps offline maps. Man-made EMP (nuclear) → Radiation entry; EMP-specific steps **UNSOURCED - needs source**.
- **Minimal power:** text.

### 2.15 Severe thunderstorm / lightning / hail
- **Icon:** a cloud with a single lightning bolt and two hail dots. One color.
- **Scale:** NWS: severe = "hail that is an inch or larger or wind gusts over 58 mph" (https://www.weather.gov/safety/thunderstorm); SPC convective outlook 1-5 (Marginal → High); hail size in inches from the warning. **Radius:** warning polygons; time-to-reach logic from data-priority (warning time default 45 min, adjustable).
- **Steps** (https://www.ready.gov/thunderstorms-lightning):
  1. "When thunder roars, go indoors! Move from outdoors into a building or car with a roof."
  2. "Pay attention to alerts and warnings."
  3. "Avoid using electronic devices connected to an electrical outlet."
  4. "Avoid running water."
  5. "Do not drive through flooded roadways. Just six inches of fast-moving water can knock you down, and one foot of moving water can sweep your vehicle away." (slogan omitted, ENC-LIC-TADD)
- **Minimal power:** text.

### 2.16 High wind / derecho / dust storm
- **Icon:** three long curved wind lines with a bending tree. Dust card: wind lines over a wall of dots. One color.
- **Scale:** NWS High Wind / Severe Thunderstorm warnings with gust mph; NWS: "When winds are sustained at 40-50 mph, isolated wind damage is possible" (https://www.weather.gov/safety/wind). Dust: NWS Dust Storm Warning. **Radius:** warning polygons.
- **Steps** (https://www.weather.gov/safety/wind-during):
  1. "Immediately go inside a sturdy building during a high wind warning or severe thunderstorm warning and move to an interior room or basement."
  2. "If you are in a mobile home, move to a sturdy building before the winds pick up or the storm system reaches your location."
  3. "If no shelter is available avoid trees, power lines, and the side of the road."
  4. "If you are driving and aren't near a sturdy building, hold the steering wheel with both hands and slow down."
- **Dust storm card** (https://www.weather.gov/safety/wind-dust-storm): "Don't enter the dust storm area if you can avoid it." / "…pull your vehicle off the pavement as far as possible, stop, turn off lights, set the emergency brake, take your foot off of the brake pedal…" / "Never stop on the traveled portion of the roadway."
- **Minimal power:** text.

### 2.17 Smoke / poor air quality (SMOKE)
- **Icon:** a house with a closed window and three wavy smoke lines outside. One color.
- **Scale:** US AQI 0-500 (AirNow); international: national AQI / Copernicus CAMS. **Radius:** AQI grid / smoke polygons (NOAA HMS smoke). Fed also by volcano ash and dust.
- **Steps:** partial. N95 line sourced via Ready.gov volcanoes ("Use a well-fitting, certified face mask, such as an N95"). Wildfire-smoke clean-room steps: reuse the existing encyclopedia SMOKE branch sources; CDC/AirNow pages returned 403 to fetch (**UNSOURCED - needs source** for any new lines, ENC-SRC-10).
- **Minimal power:** text; AQI numeral.

### Supporting types (reuse existing physics)
- **Power outage / grid blackout** — icon: a light bulb with a slash. Feed: utility outage maps (where licensed), grid-down mode. Steps (https://www.ready.gov/power-outages): "Keep freezers and refrigerators closed." / "Use a generator, but ONLY outdoors and away from windows." / "Do not use a gas stove or oven to heat your home." / "Disconnect appliances and electronics to avoid damage from electrical surges." / "Go to a community location with power if heat or cold is extreme."
- **Explosion (gas / industrial)** — icon: a starburst over a pipe segment. Steps: existing encyclopedia ready.gov/explosions lines ("If things are falling around you, get under a sturdy table or desk." / "If it is safe to do so, leave the area as quickly as possible." / "Do not use elevators."). Gas-leak-smell steps **UNSOURCED - needs source**.
- **Water contamination / boil-water notice** — icon: a faucet with a droplet and an X. Feed: local utility / health department. Steps **UNSOURCED - needs source** (CDC boil-water URL 404/403; ENC-SRC-11).
- **Active threat (mass shooting)** — icon: an exclamation mark inside a shield (no weapons drawn). Steps: Ready.gov Mass Gathering Incidents wording already in the encyclopedia (https://www.ready.gov/active-shooter redirects there): "Run to Safety…" / "Cover and hide if you can't evacuate…" / "Fight only as a last resort." / "Call 9-1-1 when you are safe…"

## 3. Data-priority hook
Each new type gets a base-rank table in DESIGN-disaster-data-priority.md §3 at wire time (not edited here). Slow-onset types (drought, pandemic, cyber) never take the top alert alone; they rank below fast hazards but are never hidden.

## 4. Unsourced summary (do not ship these steps)
Sinkhole (all), Aircraft crash (all), Structural collapse (building/bridge/mine-specific), Water contamination/boil-water (all), Avalanche "caught in a slide", Ice-storm-specific lines, Bioterror point release, Man-made EMP, Gas-leak smell, new Smoke/AQI lines. Follow-ups ENC-SRC-6..11 (browser re-fetch of 403 pages: USGS, CDC, OSHA/MSHA, avalanche.org).

## 5. Open questions
- Q1: 17 new chips + 4 supporting chips (32 total), or supporting ones as cards (28)?
- Q2: Ice storm as its own chip or a card in Winter?
- Q3: International sources: national agencies vary by country; region-specific source sets later (encyclopedia §8).
- Q4: ERG protective distances: confirm PHMSA ERG data can be bundled (licence check).
- Q5: Riot-style team-guidance lines for unsourced types? Only with Chris's per-line approval.

## 6. CAUSE-PAIRED TYPES (Chris, 2026-10-13 via Eve): same damage, different cause, different response
Rule: a display group (one chip/icon family) can hold several **causes**. Each cause has its OWN `causePath` = logic path + shelter guidance + escape strategy + watch-radius rule. Steps are never shared just because the damage looks the same. Steps stay official wording only; gaps are marked UNSOURCED.

### 6.1 Data model
```
Incident { displayGroup, cause: NATURAL | ACCIDENT | ATTACK | UNKNOWN,
           causeSource: OFFICIAL_DECLARATION | FEED_TYPE | CORROBORATED_GROUND | INFERRED,
           causeConfidence 0..1, causePathId }
```
Cause is shown in plain words on every alert: "Cause: attack (FEMA/DHS declared)", "Cause: not confirmed".

### 6.2 Cause-determination (applies to every pair)
Signals, strongest first (all thresholds adjustable):
1. **Official declaration** sets cause outright: NWS/SWPC/USGS product type (natural), utility/NRC/operator event notice (accident), DHS NTAS bulletin, FEMA/IPAWS "attack"/"terrorism" wording, national civil-defence or air-raid alert (attack). Verified-official reporters in the official feed count here.
2. **Feed type**: a SWPC G-scale alert with no attack signal → NATURAL; a GDACS/NWS weather event → NATURAL.
3. **Co-occurrence** (inferred): several unrelated infrastructure failures in one region within a window (default 2 h), an outage with no weather in the area, or an incident near other attack-class incidents → raises ATTACK confidence. Never sets ATTACK alone above `attackInferThreshold` (default 0.6, adjustable).
4. Corroborated ground reports (grid-down rule) can raise confidence; labeled "Ground reports, cause not confirmed".

**Default when the cause is UNKNOWN: SHOW BOTH, LEAD WITH THE MORE PROTECTIVE ACTIONS.** Setting `causeUnknownMode` = SHOW_BOTH_PROTECTIVE_FIRST (default) | MORE_DANGEROUS_ONLY | LESS_DANGEROUS_ONLY.
Justification: (a) the attack/weapon paths mostly ask for *more* sheltering and *more* distance from targets, which is low-cost if the cause turns out to be an accident, while the reverse error (treating an attack as an accident and going outside / toward likely targets) can kill; (b) hiding the other path breaks "nothing is hidden", and officials often take hours to declare cause; (c) where the two paths give opposite *directions* (rare: see per-pair notes), the app shows both side by side with "cause not confirmed, follow official orders first" rather than guessing. Cause flips update the alert in place with a visible "cause updated" line.

### 6.3 Attack-path modifiers (any cause = ATTACK; all adjustable)
- **Follow-on strikes possible:** keep the alert active after the first event, OPEN-ENDED (Chris 2026-10-13 3:45 PM: no 24 h hold; what ends it = open question) (was: `attackHoldHours` default 24 h; it doesn't auto-clear on the first all-clear from a non-official source).
- **Avoid likely targets** in routing suggestions: a user-editable layer (default categories: military bases, government buildings, major infrastructure, large venues), shown as "suggested to avoid", never auto-routed. **Category list = UNSOURCED - needs source** (no public FEMA target list fetched); it's labeled app guidance and every category toggles off.
- **Watch radius:** official perimeter if given; else the larger of the cause defaults × `attackRadiusFactor` (default 1.5, adjustable, labeled est.).
- **Shelter duration:** use the official duration for the hazard (e.g. radiation "first 24 hours"); do not shorten it for attacks.
- **Comms:** expect outages; the app pre-caches offline maps/encyclopedia and uses mesh (grid-down rule).

### 6.4 Pairs
| Display group | Cause paths | Official wording / source | Difference in logic, routing, radius |
|---|---|---|---|
| **Space weather vs EMP** | NATURAL solar storm (SWPC G/S/R) · ATTACK EMP (high-altitude nuclear) | Solar: Ready.gov space-weather steps (§2.14). EMP: **UNSOURCED - needs source** (ready.gov/electromagnetic-pulse 404). If an EMP comes from a nuclear detonation that's seen or felt, the nuclear path applies: https://www.ready.gov/nuclear-explosion | Solar: planetary/latitude band, no attack hold, "keep electricity usage low", stay put. EMP: attack modifiers ON (follow-on strikes possible, avoid targets, assume a long outage and no comms; bug-out plan uses paper/offline maps). Cause: SWPC alert + no attack signal → NATURAL; sudden widespread electronics failure with no SWPC alert, or a national alert → ATTACK. |
| **Radiation: plant failure vs dirty bomb vs nuclear detonation** | ACCIDENT plant release · ATTACK RDD · ATTACK detonation | All three: https://www.ready.gov/nuclear-explosion (same Ready.gov radiation page served for /radiological-dispersion-device and /nuclear-power-plants, fetched 2026-10-13): "Get inside. Stay inside. Stay tuned." Detonation adds: "if you have warning, take cover from the blast behind anything that might offer protection. If you are outside, lie face down to protect exposed skin from the heat and flying debris. After the shockwave passes, go inside the nearest building as quickly as possible." / "you will have 10 minutes or more to find an adequate shelter before fallout arrives." / "Remain in the most protective location (basement or center of a large building) for the first 24 hours…" | Plant: NRC/operator notice sets ACCIDENT; radius from the official EPZ/protective action, plant-centered; no attack hold. RDD: localized; shelter + crosswind; attack modifiers ON. Detonation: blast first (lie face down if outside), then go deep; largest radius; attack modifiers ON. All: RADIATION go-deep branch. Unknown → detonation protective steps shown first only if a blast/flash is reported; otherwise plant/RDD shared steps. |
| **Dam failure: structural vs attack** | ACCIDENT/NATURAL · ATTACK | Both: existing Flood → Dam break steps (NWS, encyclopedia; read-only). | Same escape physics (UPHILL, out of the valley). Attack adds: attack hold, avoid-target layer, larger watch radius (downstream dams in cascade = UNSOURCED - needs source). Cause: NWS "Flash Flood Warning For A Dam Failure" → structural unless DHS/FEMA attack wording. |
| **Chemical leak: accident vs attack** | ACCIDENT (plant, rail, truck) · ATTACK (chemical weapon) | Both: https://www.ready.gov/hazardous-materials-incidents ("Move away immediately, in a direction upwind of the source" etc.; §2.11). Attack-specific public steps: **UNSOURCED - needs source** (ready.gov/chemical-emergencies 404; DHS chemical-attack page not fetched). | Same HEAVY_GAS/UNKNOWN_CHEMICAL branch (up and upwind, upper floor). Attack: attack modifiers ON, possible multiple release points → plume cones from each, longer hold. Cause: operator/railroad/ERG material ID → ACCIDENT; terrorism declaration or mass-casualty pattern at a venue → ATTACK. |
| **Grid outage: weather vs cyber vs attack** | NATURAL (storm/heat/cold) · CYBER · ATTACK (physical/EMP) | All: https://www.ready.gov/power-outages steps. Cyber: https://www.ready.gov/cybersecurity. | Weather: tied to the weather polygon; restoration usually local. Cyber: regional, may hit water/comms too; no physical danger zone; no route change. Attack: attack modifiers ON, avoid substations/targets layer. Cause: outage inside an active weather warning → NATURAL; utility/CISA cyber notice → CYBER; DHS/NTAS or physical-attack report → ATTACK; no weather and widespread → UNKNOWN (show both). |
| **Explosion: accident vs terror** | ACCIDENT (gas, industrial) · ATTACK (bomb) | Both: https://www.ready.gov/explosions (encyclopedia). Terror adds https://www.ready.gov/public-spaces "Run to Safety… Cover and hide… Fight only as a last resort." | Accident: single site, possible fire/gas plume (SMOKE/chemical branch). Terror: secondary devices / follow-on attacks → attack modifiers ON; "Follow law enforcement's instructions and evacuate in the direction they tell you to go." Secondary-device warning wording: **UNSOURCED - needs source**. |
| **Water contamination: natural vs deliberate** | NATURAL/ACCIDENT (flood, main break) · ATTACK | **UNSOURCED - needs source** for both (CDC boil-water page 404/403). | Deliberate: attack modifiers ON (follow utility/health orders, don't use tap water at all until told; wording UNSOURCED). |
| **Structural collapse: failure vs attack** | ACCIDENT · ATTACK | **UNSOURCED - needs source**; attack path links ready.gov/explosions. | Attack: hold + avoid targets. |
| **Pandemic vs bioterror** | NATURAL · ATTACK/ACCIDENT release | Natural: https://www.ready.gov/pandemic. Release: https://www.ready.gov/bioterrorism (Last Updated 02/20/2026): "Biological events can either be accidental or intentional." / "Quickly get away from the area if you notice a suspicious substance." / "Cover your mouth and nose with layers of fabric that can filter the air but still allow you to breath." / "If you have been exposed to a biological agent, remove and bag your clothes and personal items." / "Wash yourself with soap and water and put on clean clothes." / "Contact authorities and seek medical assistance." | Natural: jurisdiction-wide, no route change. Release: point source → move away from the substance; attack modifiers ON if declared. Cause: WHO/CDC outbreak notice → NATURAL; public-health/law-enforcement release notice → ATTACK. (This resolves §2.9's bio-release gap.) |
| **Wildfire: natural vs arson** | NATURAL · ARSON/ATTACK | Same official wildfire steps (encyclopedia). | Escape physics identical. Arson: possible multiple ignition points → multiple fire fronts on the map; attack hold only if declared terrorism. Cause: only set by an official (fire agency/law enforcement); default NATURAL steps (same either way). |
| **Riot vs coordinated attack** | CIVIL UNREST · ATTACK | Riot: approved entry. Attack: ready.gov/public-spaces. | Attack switches to Run/Cover/Fight + attack modifiers. |
| **Aircraft crash: accident vs attack** | ACCIDENT · ATTACK | **UNSOURCED - needs source** (both). | Attack: hold + avoid targets. |

### 6.5 Unsourced from this pass
EMP steps; avoid-target category list; dam-cascade logic; chemical-attack steps; secondary-device warning; water contamination (both causes); structural collapse (both); aircraft crash (both). All are app logic or need a source fetch (DHS/CISA/FEMA pages, browser re-fetch) before any wording ships.

## 7. CHRIS TRIAGE 3:32 PM CT (via Eve, logged by Perseus) — applied, supersedes §2 display notes
**Key principle: severity comes from where the impact lands and how bad it is, not from the type label.** Every type's priority is an adjustable starting value, raised or lowered by impact at the person / on their route / on family locations. No fixed rank by type.
| Type | Display rule now (all thresholds adjustable, warn not clip) |
|---|---|
| Smoke / air quality (§2.17) | Included, low default priority. Promoted only when thick enough to matter: AQI/smoke density at the person or on route ≥ setting (default AQI 151 "Unhealthy", AirNow scale; adjustable). |
| Cyber attack (§2.10, §6.4 grid row) | Included. Worst case = cascading failures stacking disasters: each extra utility/telecom failure in the co-occurrence window raises CYBER confidence AND escalates severity one step (setting). |
| Pandemic (§2.9) | Already in, unchanged. |
| Drought (§2.8) | **Map icon/layer only, not an active incident.** No alert by default (setting can enable). |
| Winter / ice (§2.7) | Included, with real-time icing (NWS CAP) plus ground reports of ice, vehicles in ditches, and police/DOT road reports feeding routing soft/hard excludes (suggest only, never auto-route). |
| Extreme heat (§2.6) | Included, low default priority; raised by context (no power, no AC, vulnerable family members). |
| Sinkhole (§2.5) | **Map pop-up only when it hits a major road** (interstate/US/state highway class, setting) or the person's active route. Otherwise map icon only (backyard sinkholes don't pop up). |

## 8. Decision-logic v0.3 alignment (Ada, 2026-10-13) — see RECONCILE-decision-logic-v0.3.md
Pending Ada's final accept list. Until then §6.2 "official declaration sets cause outright" is read as "very large evidence weight, reversible" (D2), and `attackInferThreshold` maps to the v0.3 attack wording ceiling (D6). Precautions key off the precaution level, not the cause label (Skippy hole 1/2).

## 9. CHRIS TRIAGE #2 (via Eve, 2026-10-13 ~3:36 PM CT)

### 9.1 Location-based relevance / data diet
Icons and the encyclopedia entry ship on every phone (tiny, offline). **Full live data** (feed polling, hazard polygons, slope/DEM tiles, zone maps) downloads only when relevant, or on demand. Nothing hidden: an irrelevant type still shows "not watched here: tap to fetch" in the type list.
| Type | Relevant when (any of; all adjustable) | Relevance data |
|---|---|---|
| Tsunami | user/route/stay/family location inside a tsunami hazard zone, or within `coastBufferMi` (default 10 mi, adj.) of an ocean coast AND below `coastElevFt` (default 100 ft, adj.) | official tsunami evacuation zone maps where published (state/NOAA), else coastline + DEM |
| Avalanche | inside an avalanche-center forecast zone (avalanche.org polygons) during that center's season, or terrain slope ≥ `avySlopeDeg` (default 30°, adj.) within `avyBufferMi` | forecast-zone polygons; slope from cached DEM |
| Landslide / debris flow | inside USGS landslide susceptibility "high", a USGS post-fire debris-flow hazard area, or slope ≥ `slideSlopeDeg` (default 25°, adj.) near route | USGS Landslide Hazards Program layers, burn-area layer |
| Volcano | within `volcanoBufferMi` (default 60 mi, adj.) of a USGS-monitored / GVP Holocene volcano, OR inside a live VAAC ash-fall polygon (ash travels far, so the VAAC check runs everywhere, cheaply) | USGS HANS list, VAAC advisories |
| Sinkhole | (per §7: major road / route only) karst areas from state geological surveys | karst layer |
| Others considered | Hurricane surge (coastal), dam (downstream inundation maps, where public) can use the same rule; tornado/thunderstorm/heat/winter stay everywhere | — |
Evaluated against: current location, active route corridor (`routeBufferMi`, default 10 mi), planned stay location, and opted-in family/friend locations (sealed, same privacy rules).
**On demand:** while connected, the user taps any area ("friend in the Appalachians") → "Fetch hazards for this area" → downloads that area's layers + live feeds for `onDemandTtlH` (default 72 h, adj.), labeled "watching {area} until {time}". Can pin an area to keep it.
**Cache:** per-area budget `relevanceCacheMB` (default 50 MB, adj., warns over budget, never deletes pinned areas silently); expiry per layer (static zone/slope maps 180 days, live feeds per feed cadence); LRU eviction with a visible list. Minimal power: no new fetches unless the user taps; cached layers still show with age.

### 9.2 High wind / dust: high-profile vehicle warnings
- Included (§2.16). New user setting **Vehicle type**: car / pickup / SUV / van / box truck / RV / towing trailer / motorcycle / semi (empty or loaded). Default "car".
- NWS criteria (typical, locally defined; sourced): **High Wind Warning** "sustained winds of 40 mph or greater are forecast for 1 hour or longer, or wind gusts of 58 mph or greater for any duration"; **Wind Advisory** "sustained winds of 30 to 39 mph … for 1 hour or longer, or wind gusts of 46-57 mph for any duration" — https://www.weather.gov/okx/wwa_definitions (NWS directive https://www.weather.gov/media/directives/010_pdfs/pd01005015curr.pdf notes "locally defined"). The app uses the alert as issued, not its own threshold.
- High-profile badge thresholds (Params, starting values from Wyoming DOT, the clearest state DOT guidance found): "Blow-over risk" when "wind gusts are greater than 50 mph"; "Extreme Blow Over Risk" where "wind gusts are 60 mph or more"; WYDOT "Strong Wind: Wind gusts of 40 mph with ANY road condition" — https://dot.state.wy.us/files/live/sites/wydot/files/shared/Public%20Affairs/brochures/blow-over%20brochure.pdf , https://wyoroad.info/highway/definitions.html. Defaults: badge on route segments at gusts ≥ 40 mph (advisory) / ≥ 50 mph (warning) for box truck, RV, trailer, empty semi; lower on icy roads (WYDOT note). All adjustable; other states' DOT closures (511 feeds) override where available.
- Wording (official): WYDOT brochure: "Drivers of such vehicles are advised not to travel when a “blow-over risk” advisory is posted"; WYDOT news: "If strong winds are making it hard to for a motorist to keep control of the vehicle, regardless of its weight or shape, WYDOT recommends pulling over in a safe location like a rest area, parking area, or town to wait for winds to subside." (https://www.dot.state.wy.us/news/wydot-issues-reminders-about-weight-based-wind-closures). NWS: "Keep a distance from high profile vehicles such as trucks, buses and vehicles towing trailers." (https://www.weather.gov/safety/wind-during).
- Routing: suggest only; segment orientation vs wind direction (crosswind) raises the badge (app logic, labeled).

### 9.3 Severe thunderstorm / hail = handled like tornado
Same machinery as tornado: time-to-reach alerting (warning time default 45 min, 25 mi fallback), stay-scaled watch radius, ground reports with credibility weighting and 2-tap report (report kinds: hail with size picker in everyday objects → inches; damaging wind; flooding), radar/official first, "not confirmed by radar" label, grid-down path. Steps unchanged (§2.15).

### 9.4 NEW TYPE: Straight-line winds (damaging thunderstorm winds / derecho)
Split out of §2.16 (which keeps non-thunderstorm high wind + dust).
- **Icon:** three straight parallel horizontal arrows pushing a tilted tree/utility pole; optional small hail-dots badge when hail co-occurs. One color.
- **Scale/source:** NWS: severe = "hail that is an inch or larger or wind gusts over 58 mph" (https://www.weather.gov/safety/thunderstorm); SPC convective outlook categories; measured/estimated gust mph from NWS Severe Thunderstorm Warning tags (CAP `windGust`, `hailSize`). Derecho = SPC/NWS designation after the fact (definition UNSOURCED - needs fetch of SPC derecho page).
- **Radius:** warning polygon + storm motion (same as tornado). Hail = co-type flag on the same incident.
- **Steps** (NWS https://www.weather.gov/safety/wind-during): "Immediately go inside a sturdy building during a high wind warning or severe thunderstorm warning and move to an interior room or basement." / "If you are in a mobile home, move to a sturdy building before the winds pick up or the storm system reaches your location." / "If no shelter is available avoid trees, power lines, and the side of the road." / Ready.gov "When thunder roars, go indoors!"
- High-profile vehicle badge (§9.2) applies. Minimal power: text.

### 9.5 NEW cause path: Meteorite / bolide (space-weather display group, NATURAL)
- **Icon:** a rock with a long straight tail angling down, small burst at the end. One color. (Same group chip as space weather, own path.)
- **Data:** NASA/JPL CNEOS Fireball data API (https://ssd-api.jpl.nasa.gov/fireball.api — bolide energy, location, altitude; lags hours–weeks), American Meteor Society reports (crowd, near-real-time), NASA Planetary Defense/CNEOS close-approach + impact-risk (Sentry) for rare advance warning. Cause discrimination vs explosion/attack: CNEOS/AMS match → NATURAL; sonic boom + flash with no AMS/CNEOS match stays UNKNOWN (§6 rule).
- **Guidance:** sourced only for after-the-fact: AMS: report sightings with "brightness, length across the sky, color, and duration" (https://www.amsmeteors.org/fireballs/faqf/); NASA ARES: "meteorites are not harmful to humans or to any terrestrial life" / "Collect and handle meteorites using clean gloves, tongs, or new aluminum foil." (https://ares.jsc.nasa.gov/meteorite-falls/how-to-handle-meteorites/). **Shelter/airburst guidance (e.g. stay away from windows after a flash): UNSOURCED - needs source** (FEMA/Planetary Defense public guidance not found).
- Display: low priority unless an official impact warning exists; airburst damage reports raise it (impact-over-label rule).

### 9.6 Cyber attack = HIGHEST priority
Full design in **DESIGN-cyber-attack.md**. In this inventory the Cyber type (§2.10) is promoted: highest default priority among INFRA types, and stacking failures escalate it (§7).

## 10. Chris 2026-10-13 3:45 PM — Chris answers (via Eve). Unmentioned calls are NOT confirmed.
- **Attack alerts are open-ended:** no 24 h hold (`attackHoldHours` in §6.3 removed as a default). An attack alert stays up until something ends it; *what* ends it = open question.
- **Storm fast-check speed scales with storm speed** (not a fixed 2 min). Formula = open question.
- **Dam break = its own incident type** (`DAM_BREAK`), not a Flood scenario; sourced steps kept. §1 counts update: existing types 11 (incl. dam), not 10 + scenario.
- **Official-feed photo sharing ON by default** (was off). Consent wording/conflict = open question.
- **75 mi outage radius stays open-ended.** Meaning = open question.
See OPEN-QUESTIONS-FOR-CHRIS.md.

## 11. Chris answers to the 12 blocking questions (2026-10-14 7:25 AM CT) + same-morning corrections — implemented in 0.6.15
Adaptable logic, not hard walls; holes found in real-world testing get flagged and adjusted.
1. Check speed from the storm's actual current/max/average speed (Helios rev 2: interval = 0.10 × time-to-impact, fast cap 120/approach mph, bounds 1-15 min warn).
2. Fast checking at the 45-min warning (exit 60 min).
3. **No fixed minimum radius (Chris 7:30 correction).** R = max(R_reach, R_floor), Helios final formula; 150 mi = danger label only; recalc on move.
4. Grid-down: 2 independent crowd reports ≥ 75% → top alert. **HARD RULE (7:32/7:33):** crowd-only pushes only while official sources are down for that area; otherwise crowd only supports and never pushes.
5. One eyewitness = "possible, 1 ground report" unless strong track record / matching photo / user setting.
6. Unknown cause: both paths, more protective first.
7. Attack alert never silently expires (all-clear, dismissal, or 'still active?' prompt at 6 h / 12 h grid-down).
8. Cyber: 2 = watch, 3+ = warning; water+power or hospital/911 = warning at 2.
9. Feed photos ON by default + one-time explainer; held if faces can't be blurred.
10. One five-level authority system (Guard 5, FEMA 4, State 3, Local 2, Family 1).
11. Cause split from type: GRID_OUTAGE, WATER_OUTAGE, SPACE_WEATHER_EMP (cause ATTACK in the drills); WAR_ATTACK → EXPLOSION (old payloads decode). DAM_BREAK is its own type.
12. Privacy blur 0.6 mi, toggle 0.25 mi.
Also (7:32): public hospital-diversion reports on the map (advisory only; "Emergency? Call 911 or go anyway.").
