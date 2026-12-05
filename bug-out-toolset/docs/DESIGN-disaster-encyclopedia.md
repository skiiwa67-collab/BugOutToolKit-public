# DESIGN: Offline Disaster Encyclopedia (Bug-Out Toolset)

Status: DESIGN ONLY. No code. Target: after 0.6.15 (backlog item, Perseus tracking). Author: Ada, 2026-10-13.
Scope change (Chris, 2026-10-13): multilingual support is not required now. English content first, with strings externalized.

> Every entry shows: "General guidance. Not a substitute for instructions from local authorities. Follow official orders first."

## 0. Goal
Someone who doesn't know what to do taps **Encyclopedia** (in the ⋮ menu and in the "?" on every incident chip) and gets one screen of simple steps, plus a suggested direction they can read off the map. Works fully offline, uses little storage, and leads with pictures.

Types: earthquake, hurricane, tornado, power plant failure, war/terror attack, riot, radiation (dirty bomb / nuclear weapon / plant release, e.g. Fukushima). Phase 2: flood, wildfire, tsunami, chemical release, winter storm, extreme heat.

## 1. Sources and licensing (checked 2026-10-13)
Rule: we **paraphrase and summarize** guidance into our own plain text and cite the source. We don't present it as official material, use agency logos, or imply endorsement. Wherever a license is unconfirmed, we only paraphrase facts (facts aren't copyrightable), we never copy text or images verbatim, and the item stays flagged until someone checks it.

| Source | License status | Evidence (fetched 2026-10-13) | Conditions |
|---|---|---|---|
| NOAA / NWS | **CONFIRMED public domain** | https://www.weather.gov/disclaimer | Don't claim it as your own. Don't imply endorsement. Don't present modified content as official. NWS name/logo is trademarked. 17 USC 403 notice required. Third-party imagery is excluded. |
| CDC / ATSDR (radiation emergencies, extreme heat) | **CONFIRMED mostly public domain, with conditions** | https://www.cdc.gov/other/agencymaterials.html | Attribution ("Source: CDC"), a non-endorsement disclaimer, no change to substantive content, and a statement that the material is available free on the CDC site. Some images belong to contractors or third parties. No logos. Because "don't change the substance" conflicts with summarizing, we paraphrase and cite rather than republishing. |
| UK (gov.uk "Prepare", NaCTSO "Run Hide Tell") | **OGL v3 terms CONFIRMED. Whether those specific pages are OGL is UNVERIFIED.** | https://www.nationalarchives.gov.uk/doc/open-government-licence/version/3/ | Commercial use and adaptation allowed, with attribution: "Contains public sector information licensed under the Open Government Licence v3.0." Logos are excluded. "Run Hide Tell" may be trademarked or excluded, so check. |
| FEMA / Ready.gov | **UNVERIFIED** (US federal work is generally not copyrighted under 17 USC 105, but no reuse page was confirmed. The page fetched was only the privacy policy, https://www.fema.gov/about/website-information/privacy-policy) | n/a | Assume the same as NWS/CDC (no logos, no endorsement). Images may be third-party. |
| DHS CISA / NCTC (terror guidance) | UNVERIFIED | n/a | Same as FEMA. |
| WHO | UNVERIFIED (many WHO publications appear to be CC BY-NC-SA 3.0 IGO, which is **non-commercial**, so check each document; the fetch timed out) | https://www.who.int/about/policies/publishing/copyright | If NC applies, paraphrase only. |
| IAEA | UNVERIFIED | n/a | Paraphrase only. Cite EPR/public pages. |
| IFRC / Red Cross (incl. "Public awareness and public education" key messages) | UNVERIFIED | n/a | Paraphrase only. The Red Cross emblem is legally protected (Geneva Conventions), so **never use it**. |
| UN OCHA / ReliefWeb | UNVERIFIED (ReliefWeb content often belongs to third parties) | n/a | Paraphrase only. |
| Japan (Cabinet Office, JMA, NRA) | UNVERIFIED (Japanese gov sites often use the "Public Data License"/CC BY-compatible terms, not confirmed) | n/a | Paraphrase only. |
| EU (ECHO/JRC) | UNVERIFIED (Commission reuse decision 2011/833/EU, often CC BY 4.0, not confirmed) | n/a | Paraphrase only. |
| Canada (GetPrepared.gc.ca) | UNVERIFIED (Crown copyright / OGL–Canada, not confirmed) | n/a | Paraphrase only. |
| Australia (AIDR Knowledge Hub, state SES) | UNVERIFIED (often CC BY 4.0, not confirmed) | n/a | Paraphrase only. |
| India (NDMA) | UNVERIFIED | n/a | Paraphrase only. |

Note: web search failed during this session (interrupted), so the unverified rows need a follow-up pass (open item **ENC-LIC-1**). Every row records its URL, retrieval date, and license text excerpt in `sources.json`.

## 2. Content model
Content ships as versioned JSON in `assets/encyclopedia/` (no network needed). One record per type:

```
EncyclopediaEntry {
  id: "earthquake" | "hurricane" | ... ,
  version, reviewedOn: "2026-10-13", reviewDueOn (default reviewedOn + 12 months, adjustable),
  iconRef: "ic_incident_earthquake",     // reuse Da Vinci incident-icons-v2
  doNow: [Step{ textKey, diagramRef? }]   // max ONE screen, 3–6 steps, verbs first
  whichWay: DirectionRule                // see §3
  dont: [textKey]
  shelterOrGo: { shelterWhen:[...], evacuateWhen:[...], defaultAdvice }
  detail: [Section{ titleKey, bodyKey, diagramRef? }]
  sources: [SourceRef{ id, url, retrieved, licenseStatus }]
  disclaimerKey: "enc.disclaimer.local_authority"
  distances: [Distance{ id, valueMiles, adjustable:true }]  // never literal text
}
```

**Distances are never written into text.** The text uses placeholders like `{dist:dirty_bomb_default}`, and the formatter renders them in the app's unit setting (mi by default, km when chosen) using the same unit formatter as the map. The defaults are the adjustable Settings values already defined in 0.6.14 (dirty bomb ~15 mi, nuclear ~75 mi, est.). A unit test checks that no entry string contains a raw number+unit.

Per-type summary (abridged; final text gets written from the sources):

| Type | Do now (gist) | Which way | Shelter vs go |
|---|---|---|---|
| Earthquake | Drop, Cover, Hold On. After shaking stops, check for gas, then go outside away from buildings. | Away from structures and power lines. Coast plus long/strong shaking means go to high ground (tsunami). | Shelter during shaking, move out after. |
| Hurricane | Follow evacuation orders, go before landfall. | Inland and uphill, away from the surge zone. | Evacuate if ordered or in a surge zone, otherwise an interior room. |
| Tornado | Go to the lowest floor, an interior room, and cover your head. | Don't try to outrun it in a city. In open country, move at right angles to its path if there's time. | Shelter. |
| Power plant failure | Non-nuclear: stay home and conserve. Nuclear: see Radiation. | n/a, or Radiation rule. | Mostly shelter. |
| War / terror attack | Run if there's a safe path, hide if not, call or tell authorities when safe. | Away from the incident point, using cover. Don't gather near the scene. | Depends; follow officials. |
| Riot | Leave calmly, avoid crowds and police lines. | Away from the crowd's direction of movement, toward open exits. | Shelter indoors if you can't leave safely. |
| Radiation | Get inside, stay inside, stay tuned. Take off outer clothing. | **Crosswind**, then away from the plume. Never downwind. | Shelter by default (the first 24 h matter most). Evacuate only if ordered or the plume is clearly heading your way and a crosswind route exists. |
| Phase 2 | Flood/tsunami: uphill/inland. Wildfire: away from and crosswind to the fire front, never uphill toward it. Chemical: go crosswind and to higher ground (many toxic gases are heavier than air and pool in low areas). Winter/heat: shelter-centric. | | |

## 3. Map tie-in ("Which way" overlay)
- **Suggest only, never auto-route** (existing app rule). It's a translucent arrow fan drawn on MapLibre from the incident point, with a label like "Suggested: go crosswind (NW or SE) · wind data 42 min old".
- Inputs: incident location (the alert), last known wind (cached NWS/Open-Meteo already in the app), cached DEM/terrain if available, and the user's location.
- `DirectionRule` kinds: `CROSSWIND` (plume: radiation, chemical, wildfire smoke), `AWAY_RADIAL` (blast, riot, terror), `UPHILL` (flood, tsunami, using DEM tiles), `INLAND` (hurricane surge, using the coastline distance), `NONE` (shelter-only types).
- Data age is always shown. If the wind data is older than a threshold (Settings, default 3 h, adjustable), the arrow goes **grey and dashed** with "wind data stale, may have shifted". If there's no wind data, no arrow is drawn and a text rule ("move crosswind; check which way smoke or flags blow") appears. This is never a silent skip.
- The radius ring reuses the 0.6.14 chip radius (reported > USGS/feed > est. default), in user units.
- Tapping the arrow opens the encyclopedia's "Which way" section. Accessibility: the arrow is announced as "Suggested direction northwest, crosswind, wind data 42 minutes old".

## 4. Languages (reduced scope)
- **Now:** every user-visible string lives in `strings.xml`/content keys. Nothing is hardcoded in Compose. Layouts use start/end (RTL-safe) and allow ~40% text expansion. Diagrams carry no baked-in text (labels are overlaid from strings).
- **Future note:** add languages later as downloadable packs. Use official translations where they exist, machine translation otherwise with a visible "machine-translated, not reviewed" flag. Add Noto font subsets per script, a priority list (UN six + top languages + device locale), and a picture-first fallback. Not designed further now.

## 5. Footprint budget (English)
| Part | Estimate |
|---|---|
| Text JSON, 13 types (~2–3k words each), gzipped | ~0.15–0.3 MB |
| ~45 VectorDrawable diagrams @ 5–25 KB | ~0.5–1 MB |
| sources.json + licenses | <0.05 MB |
| Offline TTS | 0 MB (uses the system TTS voice already on the device) |
| **Total target** | **under 2 MB, hard review flag at 5 MB** (adjustable budget, not a cap) |
No raster photos in the base install. If future photo packs are added, they're optional downloads.

## 6. Diagram list for Da Vinci (SVG + VectorDrawable, no text baked in, white-fill tintable like incident-icons-v2)
1. Drop-Cover-Hold On (3 panels) 2. Safe spots indoors (earthquake) 3. Post-quake gas/power check 4. Tsunami: high ground arrow, "if shaking is strong/long" 5. Hurricane surge zone vs inland/uphill 6. Interior-room shelter (tornado/hurricane) 7. Tornado lowest floor / crouch pose 8. Tornado: right-angle escape in open country 9. Radiation: Get inside / stay inside / stay tuned 10. Plume + wind: crosswind escape fan (key diagram) 11. Shielding: distance/mass/time (deeper inside is better) 12. Decontamination: remove outer clothing, wash 13. Blast: distance rings + "away from windows" 14. Run / Hide / Tell (avoid trademarked artwork) 15. Riot: move away from the crowd flow, toward exits 16. Power outage: generator outdoors, CO warning 17. Flood: "Turn around, don't drown" depth vs car 18. Wildfire: crosswind, don't go uphill ahead of the fire 19. Chemical: crosswind and higher ground 20. Winter: car kit / stay with the vehicle 21. Heat: cool spot, hydrate, warning signs 22. Shelter-vs-go decision card (generic) 23. Map legend for the direction arrow (fresh vs stale) 24. Compass/wind-reading aid ("wind FROM vs TO").
Also needed: thumbnail versions of the 7 incident icons (reused).

## 7. Accessibility
- Offline read-aloud uses Android `TextToSpeech` with the installed voice. A "Read aloud" button sits on each screen. If no voice is installed, we show a one-line notice (not a silent failure).
- Supports system font scale up to 200% without clipping (reuse the 0.6.14 never-cut-off chip rules). There's an in-app large-text toggle and high contrast.
- Every diagram has a content description. Steps are numbered and work with TalkBack. Color is never the only signal.

## 8. Risks
| Risk | Mitigation |
|---|---|
| Outdated guidance | `reviewedOn`/`reviewDueOn` are shown on each entry. When an entry is past due it shows "Guidance last reviewed {date}". Yearly review on the backlog. |
| Wrong direction (stale wind, local terrain) | Data age is always shown, stale data turns the arrow grey, wording says "suggested", and there's no auto-route. |
| Harmful mistranslation (future) | Machine-translation flag, human review before a pack is marked reviewed. Picture-first fallback. |
| Liability / looking official | A disclaimer on every screen, no agency logos or emblems (Red Cross), paraphrase plus citation, and the NWS 17 USC 403 notice in About. |
| License error | ENC-LIC-1: verify each unverified row before content from that source ships. Until then, paraphrase facts only. |
| Regional differences (e.g. JP vs US tsunami practice) | Keep advice general, note "local rules may differ", and let the source set vary by region later. |

## 9. Phased plan
- **P0 (design + review):** this doc, a review round, ENC-LIC-1 license pass, Da Vinci diagram sketches.
- **MVP:** 7 core types in English, with picture-first steps, the content JSON, the disclaimer, sources, units-aware distances, TTS, and large text. Map arrow for CROSSWIND and AWAY_RADIAL. Phone-tested on the Moto G.
- **Phase 2:** 6 extra types, plus UPHILL/INLAND arrows using cached DEM/coastline.
- **Phase 3 (future):** language packs per §4.
No clock on any phase. Each phase ships when review finds no real problems.

## Power budget (Chris, 2026-10-13 via Eve) — priority: low power > readability > looks
- No animations (no transitions, spinners, parallax); instant screen swaps only. Direction arrow is static, redrawn only on wind-data change.
- Restrained color: dark/OLED theme default (true black #000 background, off-white text), small accent color on diagrams only.
- Readable at lowered brightness: high contrast (WCAG AAA 7:1 target), large type (18sp+ body, scales with system font), simple single-column layout.
- No background work while reading: no polling, no GPS while in encyclopedia unless the arrow screen is open; screen-on only by user choice.
- Diagrams are static vector drawables (no runtime rendering effects).

## Minimal-power mode (Chris, 2026-10-13 via Eve) — HARD
- Encyclopedia is NEVER disabled or reduced in the app's lowest minimal-power mode; it is exempt from every power-mode feature cut.
- In that mode: plain text + simple monochrome-safe images (diagrams must still read without color); map arrow falls back to a text bearing ("move NE, crosswind").
- Test gate: every entry verified on the Moto G in lowest power mode (and Android Battery Saver) before ship; add an automated test asserting the encyclopedia route stays enabled in every power mode.

## Readability is non-negotiable (Chris, 2026-10-13 via Eve)
- The first art pass was judged not readable enough. Every screen I wire needs larger text (body 20sp+, headings 26sp+), higher contrast, a simpler layout (one idea per screen, at most 3-5 steps) and less clutter (labels stay off diagrams unless essential).
- The rest of the art waits until Chris approves the reworked #10 template.

## tinkabot review accepted (2026-10-13): /workspace/agent-backups/Tinkabot/2026-10-13-encyclopedia-design-review.md
All 16 items accepted:
- Wind direction is where it blows FROM.
- Pick the crosswind side the user is already on.
- Wind data falls back in a chain, each step labeled with source and age.
- Calm wind gets a wider fan.
- Warn when the weather station is far away.
- Use the observation time.
- Direction rules per incident type.
- Step limits warn instead of cutting text.
- Wider units test.
- Content stays in versioned JSON with signed manifests.
- Diagrams are vectors.
- Earthquake advice is fixed to stay inside unless there's damage, gas, fire or a tsunami (verify against Ready.gov).
- Body text is 20sp.

## WIND-ARROW SAFETY FIX (tinkabot HIGH 1-4, Chris 2026-10-13) — supersedes earlier arrow text
Bug: NOAA reports wind as the direction it blows FROM, but an arrow is read as TOWARD. If the app drew the reported angle as-is, it would point people INTO the plume.
Fix:
1. Data model: store `windFromDeg` (NOAA, raw) and derive `plumeTowardDeg = (windFromDeg + 180) % 360` in exactly one function. Nothing else may draw from windFromDeg directly. Unit tests: wind from 270 (W) gives a plume pointing E, the escape arrow never points E, and every angle is checked so the escape direction always differs from the plume direction by at least 60 degrees.
2. The map never shows a bare wind arrow. Three marks, each with its own shape (they read in one color, without words):
   - PLUME: a hatched or dotted cone shape (a smoke fan) spreading downwind from the incident. No arrowhead.
   - WIND: small streamlines inside the cone, flowing away from the incident, so it's obvious which way the stuff is going.
   - ESCAPE: a big solid arrow starting at the user, with a running-person glyph, pointing crosswind to the side the user is already on, then a short dashed upwind leg to SAFE (crosswind first, then upwind, per Chris).
3. Escape side: pick the crosswind side the user is already on. If they're upwind, show a STAY/SHELTER house glyph. If they're inside the cone, shelter first (house glyph), then the crosswind arrow.
4. Wind data chain, with source and age shown, from best to worst:
   - fresh observation
   - cached forecast
   - stale data (grey, dashed, wider cone)
   - the user's own tap: "which way is smoke blowing?"
   - the text rule only
   Calm wind under 3 mph (adjustable) shows a full circle of risk around the incident plus the shelter glyph. A weather station more than 10 mi from the incident (adjustable) shows a warning.
5. Text and voice fallback, relative to the user: "Smoke moving toward you from the west. Go north, crosswind." The cardinal word comes second.

## HAZARD-TYPE SHELTER BRANCHES (Chris, 2026-10-13 via Eve; sources checked 2026-10-13) — design only

Rule: airborne-hazard advice ALWAYS branches on `hazardClass`. Never reuse one "go low / go deep" rule across classes. Every branch still says "Follow official orders first."

### Decision table
| hazardClass | Shelter vs move | Go low or high | Direction if moving | Indoors where |
|---|---|---|---|---|
| RADIATION (nuclear, dirty bomb, plant release) | **Shelter first** (get inside, stay inside ≥24 h, stay tuned). Move only if ordered or immediate threat (fire, gas leak, collapse). | **Low and deep** = shielding (basement or middle of building, away from walls/roof). | Crosswind, never downwind (existing rule). | Basement, or center of a large brick/concrete building. |
| SMOKE (wildfire, structure fire) | Building fire: get out. Wildfire smoke, not ordered out: shelter in a closed-off clean room. | **Low** only when moving through smoke (crawl under it). | Wildfire: away from + crosswind to the front, never uphill toward it. | Closed room, filtered air, N95 if any. |
| HEAVY_GAS (CO2, chlorine, propane, hydrogen sulfide, ammonia not included — ammonia is lighter than air) | Outside: **move crosswind (sideways to the wind), then upwind, and to the highest ground**; shelter in nearest building if you can't get clear air. Inside: shelter in an above-ground sealed room. | **HIGH. Never low.** No ditches, basements, underpasses, low ground. | Crosswind (sideways to the wind) first, then upwind. Never downwind. | Interior room, **highest floor possible**, few windows, sealed. |
| UNKNOWN_CHEMICAL | Same as HEAVY_GAS. | HIGH. | Crosswind first, then upwind. | Upper-floor interior sealed room. |

Notes:
- "Shelter first when wind carries the hazard" holds for RADIATION and for anyone already indoors with a chemical. For a person **outdoors** at a chemical release, Ready.gov says move away upwind; the app rule (0.6.29, Chris/Da Vinci) is move crosswind (sideways to the wind), then upwind, then shelter in the closest building — the app must show MOVE then SHELTER for that case, not shelter-in-a-ditch.
- Propane is also flammable: add "no flames, no switches, no engine start in the cloud".

### Citations (fetched 2026-10-13)
- CDC, Get Inside — https://www.cdc.gov/radiation-emergencies/response/get-inside.html : "Once inside, go to the basement or the middle of the building. Radioactive material settles on the outside of buildings." / "Brick or concrete multi-story building or basement are best, but being inside any building is safer than being outside."
- CDC, Preparing for a Radiation Emergency — https://www.cdc.gov/radiation-emergencies/safety/index.html : "The best way to protect yourself in a radiation emergency is to get inside, stay inside, and stay tuned." / "staying inside for at least 24 hours"
- Ready.gov Radiation — https://www.ready.gov/radiation : "shield yourself from radiation by going deep inside a sturdy building" / "Remain in the most protective location (basement or center of a large building) for the first 24 hours unless threatened by an immediate hazard (e.g., fire, gas leak, building collapse, or serious injury)" / blast only: "If you are outside, lie face down to protect exposed skin from the heat and flying debris. After the shockwave passes, go inside the nearest building as quickly as possible."
- Ready.gov Home Fires — https://www.ready.gov/home-fires : "Drop down to the floor and crawl low, under any smoke to your exit. Heavy smoke and poisonous gases collect first along the ceiling."
- Ready.gov Wildfires — https://www.ready.gov/wildfires : "Use an N95 mask to protect yourself from smoke inhalation" / "Choose a room to close off from outside air and set up a portable air cleaner or filter"
- Ready.gov Chemicals — https://www.ready.gov/chemical : "Move away immediately, in a direction upwind of the source." / "Find the closest building to shelter-in-place." / "Identify an above-ground shelter room with as few openings as possible."
- CDC Chlorine — https://www.cdc.gov/chemical-emergencies/chemical-fact-sheets/chlorine.html : "If you cannot get away, go to the highest ground possible because chlorine is heavier than air and will sink." (older CDC text: "will sink to low-lying areas")
- CDC Shelter in Place (chemical) — https://www.cdc.gov/chemical-emergencies/response/shelter-in-place.html : safe room "Is on the highest floor possible" / "at the highest point in the building"
- Supporting (state): CDPH — https://www.cdph.ca.gov/Programs/EPO/Pages/BP_Individuals-and-Families_When-and-How-to-Shelter-in-Place.aspx : "an above-ground shelter-in-place is better because some chemicals are heavier than air and may seep into basements even if the windows are closed."
- OPEN (ENC-SRC-2): CO2, propane, H2S per-agent pages (NIOSH/ATSDR/ERG) not yet fetched; CDC and Ready.gov pages fetch only intermittently from the box (CDC quotes above came via search-index copies of the live pages). Re-verify before ship.

### Where official guidance differs from Chris's wording
1. **Radiation "ditch outside"** — not in CDC or Ready.gov. Official outdoor advice is "get inside the nearest building"; the only outdoor posture is "lie face down" during a blast/shockwave, then go inside. Proposed wording: "Get inside any building now. Caught in the open at a blast flash: lie face down, then go inside after the shock passes." Drop the ditch (or keep it only as an unsourced last-resort line Chris must approve).
2. **Radiation "get low"** — official reason is shielding (basement/middle of building, away from walls and roof), not air. Wording: "Go deep: basement or middle of the building."
3. **Smoke "get low"** — official for crawling out of a burning building. For outdoor wildfire smoke the official advice is a closed clean room / N95, not lying low. Wording: "Moving through smoke? Crawl low. Smoke outside? Close up in a clean room."
4. **Heavy gas** — matches officials. "Shelter on an upper floor" = CDC "highest floor possible". Outdoors, Ready.gov says upwind; the app says move crosswind (sideways to the wind), then upwind, then nearest building; so "shelter first" does not apply to someone outside at a chemical release.
5. **Unknown chemical = heavy** — not stated verbatim by officials, but consistent with Ready.gov/CDC above-ground shelter for all chemical events. Safe to keep.

### Contradictions in this doc (to fix in the next doc pass)
- §Direction table, Phase 2 chemical row: "Go crosswind and to higher ground" → change to "Move crosswind (sideways to the wind), then upwind, to the highest ground; never into low ground."
- §Diagram list #11 "deeper inside is better" — radiation only. Must not appear on chemical entries (deep = basement = wrong for heavy gas).
- §Diagram list #19 "Chemical: crosswind and higher ground" → "crosswind, then upwind and higher ground / upper-floor room".
- §Wind-arrow fix item 3 "If inside the cone, shelter first (house glyph)" — shelter glyph must carry the class variant (basement vs upper floor); for an outdoor chemical user, show MOVE (crosswind, then upwind) first, house second.
- §Direction table, Tornado "lowest floor" is correct for tornado but the shared "interior room" diagram #6 must not be reused for chemical shelter.
- `DirectionRule` lists chemical under CROSSWIND; add `CROSSWIND_THEN_UPWIND_HIGH` for HEAVY_GAS/UNKNOWN_CHEMICAL.

### Visual requirements per branch (Da Vinci) — one color, no English needed, OLED-safe
- **Shared house cutaway** (3 floors + basement) as the base glyph; the safe spot is a solid filled block, unsafe spots are hatched + ✕.
- RADIATION: downward arrow into basement / center room; thick-wall shading around person; a small "24h" clock-face icon (numeral only). Outdoor blast panel: figure lying face down → arrow into building. No ditch.
- SMOKE (building): crawling figure under a hatched smoke band that hugs the ceiling; arrow to door. Wildfire-smoke panel: closed room with filter/fan box + mask on face.
- HEAVY_GAS: hatched gas pooling at the bottom (filling ditch and basement), basement and ditch marked ✕; upward arrow to top-floor room (filled); outdoor panel: running figure going uphill and upwind (streamlines flow away from figure), ditch ✕.
- UNKNOWN_CHEMICAL: same as HEAVY_GAS plus a "?" in the hazard-source symbol, so it reads as "unknown → treat as heavy".
- Propane add-on: flame/spark glyph with ✕.
- The up-arrow (chemical) and down-arrow (radiation) must differ in more than direction: chemical arrow ends at a top-floor sealed-room glyph (taped window), radiation arrow ends at a basement thick-wall glyph — so mis-rotation or color loss can't swap them.
- All glyphs ≥ 48dp, stroke-only + hatch (no fill-color meaning), readable at low brightness; labels overlaid from strings only.

- DECIDED (Chris 2026-10-13): radiation ditch DROPPED entirely. Outdoor guidance = get inside any building; caught outside at blast, lie face down, then get inside.

## SOURCED ENTRY TEXT (Ada, 2026-10-13, for the 6 pending entries) — design only, not yet in the app JSON
Rule kept: app text = these quotes (lightly trimmed only where marked "…"), each with its URL. All pages below were fetched live on 2026-10-13 (WebFetch, HTTP 200) unless marked RECHECK. Every entry still starts with the disclaimer and "Follow official orders first."

### Earthquake — https://www.ready.gov/earthquakes (fetched 2026-10-13)
1. "Drop where you are onto hands and knees." (Drop)
2. "Cover your head and neck with one arm and hand. If a sturdy table or desk is nearby, crawl underneath it for shelter. If no shelter is nearby, crawl next to an interior wall (away from windows)." (Cover)
3. "Hold until the shaking stops." … "If you are inside, stay and do not run outside; avoid doorways." / "If you're outside, stay there. Move to an open area away from buildings, trees, streetlights and power lines."
4. "If you are in a damaged building, go outside and quickly move away from the building. Do not enter damaged buildings."
5. "If you are in an area that may experience tsunamis, go inland or to higher ground immediately after the shaking stops."
- Matches the "stay inside unless damage / tsunami" rule. **Gap:** the page lists "leaking gas" and fire as hazards but gives no explicit "leave if you smell gas / see fire" instruction. So "gas/fire" is NOT sourced here (ENC-SRC-4: find a Ready.gov/FEMA/CDC line, e.g. ready.gov/home-fires or a gas-leak page, before adding it).
- Cane/walker/wheelchair variants are on the same page ("LOCK your wheels…") — add as an accessibility note later.

### Hurricane — https://www.ready.gov/hurricanes (fetched 2026-10-13, page "Last Updated: 09/24/2026")
1. "If you live in a mandatory evacuation zone and local officials tell you to evacuate, do so immediately."
2. "Take refuge in a designated storm shelter or an interior room for high winds."
3. "Go to the highest level of the building if you are trapped by flooding. Do not climb into a closed attic. You may become trapped by rising flood water."
4. "Do not walk, swim or drive through flood waters." … "Just six inches of fast-moving water can knock you down, and one foot of moving water can sweep your vehicle away."
5. "Do not wade in flood water, which can contain dangerous pathogens … Underground or downed power lines can electrically charge the water." (after)
- Distances: "six inches" / "one foot" become `{dist:…}` placeholders rendered through the unit formatter (the no-raw-units test would flag them otherwise).

### Tornado — https://www.ready.gov/tornadoes (fetched 2026-10-13, "Last Updated: 06/02/2026")
1. "Immediately go to a safe location that you have identified."
2. "…a safe room built using FEMA criteria or a storm shelter built to ICC 500 standards. The next best protection is a small, interior, windowless room or basement on the lowest level of a sturdy building."
3. "Stay away from windows, doors, and outside walls." / "Protect yourself by covering your head or neck with your arms and putting materials such as furniture and blankets around or on top of you."
4. In a car: "If the tornado is visible, far away, and the traffic is light, you may be able to drive out of its path by moving at right angles to the tornado." … "Stay in the car with the seat belt on. Put your head down below the windows…"
5. "Avoid seeking shelter under bridges, which can create deadly traffic hazards while offering little protection against flying debris."
- **Not for chemicals:** the "lowest level / basement" shelter here is tornado-only. It must never be reused for HEAVY_GAS / UNKNOWN_CHEMICAL (those go to the highest floor; see HAZARD-TYPE SHELTER BRANCHES). Unit test planned: the tornado and chemical entries never share a shelter step or a diagram.

### Flood — https://www.ready.gov/floods (fetched 2026-10-13) + https://www.weather.gov/safety/flood-turn-around-dont-drown (fetched 2026-10-13)
1. "Evacuate immediately, if told to do so. Never drive around barricades."
2. "Do not walk, swim or drive through flood waters." (Ready.gov)  → slogan see licence note
3. "Remember, just six inches of moving water can knock you down, and one foot of moving water can sweep your vehicle away." / "Stay off bridges over fast-moving water."
4. "Stay inside your car if it is trapped in rapidly moving water. Get on the roof if water is rising inside the car."
5. "Get to the highest level if trapped in a building. Only get on the roof if necessary and once there, signal for help. Do not climb into a closed attic to avoid getting trapped by rising floodwater."
- **Licence note (ENC-LIC-TADD):** "Turn Around Don't Drown®" is an NWS registered trademark. NWS policy: printed use must carry ®, and use "in … electronic storage media (e.g., … web page)" by external parties needs a written request and a NOAA licence agreement. Ready.gov prints the phrase, but our app is an external party. Until Chris decides (request the licence, or omit), the app shows the Ready.gov sentence in step 2 without the slogan.

### War / terror attack — https://www.ready.gov/public-spaces ("Mass Gathering Incidents", fetched 2026-10-13, "Last Updated: 05/13/2026") + https://www.ready.gov/explosions (fetched 2026-10-13)
1. "Run to Safety - Seek safety. Getting away from the attacker is the top priority." … "Leave your belongings behind and get away."
2. "Cover and hide if you can't evacuate. Find a place to hide out of view of the attacker and put a solid barrier between yourself and the threat if possible." … "Lock and block the doors, close blinds and turn off lights." "Keep silent."
3. "Fight only as a last resort." (Defend, Disrupt, Fight)
4. "Call 9-1-1 when you are safe and describe the attacker, location and weapons." / "Keep hands visible and empty." / "Follow law enforcement's instructions and evacuate in the direction they tell you to go."
5. Explosion: "If things are falling around you, get under a sturdy table or desk." … "If it is safe to do so, leave the area as quickly as possible." … "Check for fire and other hazards. Stay low if there is smoke." "Do not use elevators." (ready.gov/explosions)
- **Wording change found:** the old URL https://www.ready.gov/attacks-public-places returns 404. Ready.gov now says "Run to Safety / Cover and hide / Defend, Disrupt, Fight", not the literal "Run, Hide, Fight". Use the current Ready.gov words. "Stay low if there is smoke" is the evacuating-through-smoke case only, consistent with the SMOKE branch.
- Nuclear detonation stays under Radiation (CROSSWIND, go deep). This entry is for weapons/explosions only.

### Riot / civil unrest — FLAGGED: no official public guidance found
- Searched 2026-10-13: Ready.gov has no riot or civil-unrest page. FEMA's U.S. Fire Administration "Civil Unrest Response" pages (https://www.usfa.fema.gov/a-z/civil-unrest-response/) are written for fire/EMS responders, not the public. The DOJ "21st Century Protest Response" is for law enforcement. None of these give public safety steps.
- Closest official text (Ready.gov Mass Gathering Incidents, which lists "Fights" and "Crowd-crushes or stampedes" among its risks): "Stay alert. Always be aware of your environment and any possible dangers." / "Have an exit plan. Identify exits and areas to hide wherever you go." / "Follow law enforcement's instructions and evacuate in the direction they tell you to go."
- Proposal: ship Riot with these 3 lines only, labeled "from Ready.gov Mass Gathering Incidents guidance", **after Chris approves**. Otherwise keep it pending. Do not add "avoid police lines / move away from the crowd's flow" (from §2 of this doc); it has no official source.

### Open items from this pass
- ENC-SRC-4 earthquake gas/fire line; ENC-LIC-TADD trademark licence; ENC-RIOT approval.
- ENC-LIC-1 still applies to FEMA/Ready.gov reuse terms (17 USC 105 covers federal works generally, but no reuse page is confirmed; paraphrase/quote with citation, no logos).
- RECHECK before ship: none of the pages above were blocked this time. CDC pages from the earlier pass still need a live re-fetch (ENC-SRC-2).

## RIOT entry: APPROVED by Chris 2026-10-13
Steps: 1) Stay alert to what's around you. 2) Have an exit plan. 3) Follow police directions. 4) Trust your gut, and use your better judgment on what your next move should be.
Source label: "Ready.gov crowd safety (ready.gov/public-spaces) + team guidance". Step 4 is team guidance, not official wording, and is marked that way in the app.
## Also decided (Ada): earthquake gas/fire clause dropped until sourced; "Turn Around Don't Drown" slogan omitted (NWS trademark), using Ready.gov wording; quake radius uses Bakun & Wentworth eq (5) for M>5.5, eq (4) below, with the comment fixed to epicentral distance and still labeled est.

## Flood → Dam break / flash flood scenario (Ada, 2026-10-13, per Chris via Eve)
**Decision:** a clearly marked scenario inside FLOOD, not its own incident type. Why: NWS treats dam/levee failure as flash flooding (downstream products are Flash Flood Warnings, including "Flash Flood Warning For A Dam Failure"; NWS Nashville: "Dam breaks are often considered flash flooding"), so it uses the same FLOOD layers, UPHILL direction rule and alerts. It appears as its own headed card "Dam break / flash flood: a valley can be wiped out" in the Flood entry and is selectable from the Flood chip. Revisit if Chris wants a separate chip.

Steps (official wording, verified by live fetch 2026-10-13):
1. "Get out of the danger zone and move to higher ground immediately!" — NWS Flagstaff, https://www.weather.gov/fgz/FlashFlood
2. "Don't waste time trying to save personal property" / "Act quickly! Your margin of safety may be counted in seconds" — same page
3. "You may hear a roaring sound upstream that may be a flood wave moving rapidly toward you. Head immediately for higher ground." — NWS flood brochure, https://www.weather.gov/media/bis/Floods.pdf
4. "Do not cross rain-swollen streams!" — https://www.weather.gov/fgz/FlashFlood ; "Do not walk, swim or drive through flood waters." — https://www.ready.gov/floods
5. "If the vehicle stalls, leave it immediately and move to higher ground." — https://www.weather.gov/media/bis/Floods.pdf
- Context line (NWS brochure): flash floods come from "heavy rain, dam break, levee failure, rapid snowmelt, and ice jams."
- No "Turn Around Don't Drown" slogan (ENC-LIC-TADD).
- **Unsourced / gaps:** no Ready.gov or FEMA public dam-failure steps page found (ready.gov/dam-safety 404; fema.gov dam-safety returned 403 to the fetch, recheck in browser = ENC-SRC-5). Nothing about "which way is up-valley vs across-valley" is sourced; the app's UPHILL arrow is our routing, labeled as app guidance. Step 5 (leave stalled car) differs from Ready.gov step 4 for cars in *rapidly moving water* ("Stay inside your car… get on the roof"); show both with their conditions: stalled in rising water → leave to high ground; swept in fast water → stay in, roof if water rises inside.

## Cross-reference: cause-paired types (Ada, 2026-10-13)
Same damage, different cause, different response. Radiation (plant vs dirty bomb vs detonation), Chemical (accident vs attack), Explosion (accident vs terror), Flood/dam (structural vs attack) and others each carry their own cause path. See DESIGN-disaster-type-inventory.md §6. The existing Flood/dam and grid-down sections above are unchanged.

## DAM BREAK = ITS OWN INCIDENT TYPE (Chris 2026-10-13 3:45 PM) — supersedes "scenario inside FLOOD" above
- Dam break is now a separate incident type (`DAM_BREAK`), with its own chip, icon (Da Vinci), entry and alerts. It is no longer a card inside Flood.
- Steps stay exactly as sourced in "Flood → Dam break / flash flood scenario" above (NWS Flagstaff, NWS flood brochure, Ready.gov floods; live fetch 2026-10-13). No new wording. Unsourced gaps unchanged (ENC-SRC-5; up-valley vs across-valley routing = app guidance).
- Flood keeps a one-line cross-link: "Dam or levee failure? See Dam break."
- Direction rule: UPHILL (same as flood). Cause paths: structural vs attack (inventory §6.4).
