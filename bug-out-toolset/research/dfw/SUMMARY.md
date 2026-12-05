# DFW hotspot research — summary (2026-10-13)
Database: `dfw_hotspots.sqlite` (table `hotspots`: name, category, lat, lon, address, source, source_id, license) + `geojson/<category>.geojson`. 10,848 real entries, nothing invented. Rebuild: `python3 build_db.py` (raw inputs in `raw/`, query in `raw/q.txt`). OSM snapshot 2026-10-13 14:25 UTC.

| Category | OSM | Gov | Total |
|---|---|---|---|
| Places of worship | 3,635 | – | 3,635 |
| Schools | 444 (non-dup) | NCES 2,216 | 2,660 |
| Big-box stores | 1,282 | – | 1,282 |
| Substations | 767 | – | 767 |
| Community/rec centers | 554 | – | 554 |
| Lakes/reservoirs (named) | 455 | – | 455 |
| Water towers | 412 | – | 412 |
| Fire stations | 357 | – | 357 |
| Hospitals | 158 | – | 158 |
| Stadiums/fairgrounds | 147 | – | 147 |
| Police | 135 | – | 135 |
| Power plants | 39 (non-dup) | EIA 79 | 118 |
| Wastewater plants | 65 | – | 65 |
| Pumping stations | 52 | – | 52 |
| Water works | 46 | – | 46 |
| Shelters | 5 | – | 5 |
| Cooling/warming centers | 0 | 0 | 0 |

Dedup: gov record kept when an OSM point of same category is within 200 m (schools, 1,856 OSM dropped) or 1 km (power plants, 35 dropped); same-name OSM points within 100 m merged.

Sources that failed: HIFLD Open (fire, hospitals, police, substations) — retired, endpoints invalid/token-required; FEMA NSS shelter layer — token required. Overpass needed one retry (busy).

Gaps: official shelters (5, mostly not real mass-care), cooling/warming centers (none — event-only, needs live city/211 feed), drinking-water intakes/pump stations (withheld for security), substations partial, hospitals not yet cross-checked with CMS, private schools (NCES PSS) not pulled, county OEM shelter lists not pulled.

Recommended stack: MapLibre Native via maplibre-compose + PMTiles DFW extract (Protomaps/Planetiler), USGS NAIP imagery as optional pack, GraphHopper on-device routing (foot/bike/small engine), Valhalla as fallback. See map-platforms.md.
