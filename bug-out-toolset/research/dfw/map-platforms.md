# Offline map stacks for phones — comparison (researched 2026-10-13)

| Stack | License | Offline | Typical size | Routing foot/bike/motor | Platforms | Notes |
|---|---|---|---|---|---|---|
| OpenStreetMap data | ODbL 1.0 (attribution + share-alike on derived DBs) | n/a (source data) | Texas .osm.pbf ≈ 0.6–0.7 GB (Geofabrik) | data supports all | n/a | The base for everything below. |
| MapLibre Native / GL JS | BSD-2 | Yes with local style + local tiles (MBTiles/PMTiles via `pmtiles://` or file source) | renderer only | none built in | Android, iOS, Linux, Windows/macOS (Native); web (GL JS) | Vector renderer, open fork of Mapbox GL. Best fit for KMP (maplibre-compose). |
| Protomaps PMTiles + basemap | BSD-3 tooling; basemap data ODbL | Single-file archive, no server needed | Metro region z0–14 ≈ 50–150 MB; DFW bbox est. 150–350 MB | none | any MapLibre client | `pmtiles extract` cuts a bbox from the daily planet build. |
| OpenMapTiles schema + Planetiler | Planetiler Apache-2.0; OpenMapTiles schema BSD/CC-BY (requires attribution) | Output MBTiles/PMTiles | similar to Protomaps | none | any MapLibre client | Build your own tiles from the Texas PBF in minutes on a laptop. |
| osmdroid | Apache-2.0 | Yes (raster tile cache, MBTiles) | raster: large (z17 metro = GBs) | none (pair with OSMBonusPack/GraphHopper) | Android only | Mature but raster; poor for low-power vector + zoom-to-tree. |
| Mapsforge | LGPL-3.0 | Yes, own vector .map format | Texas ≈ 300–400 MB | none (pair with GraphHopper/BRouter) | Android, Java desktop | Very battery-efficient; non-standard format, no iOS. |
| Organic Maps / MAPS.ME engine | Apache-2.0 | Yes, .mwm per region with built-in search + routing | Texas regions ≈ several hundred MB total | foot, bike, car (built-in) | Android, iOS, (Linux/mac desktop dev builds) | Great reference; C++ engine hard to embed as a library. |
| OsmAnd | GPL-3.0 (app); OBF data | Yes, .obf per region | Texas ≈ 0.6 GB+ | foot, bike, car, custom profiles | Android, iOS | GPL copyleft; not designed for embedding. |
| GraphHopper | Apache-2.0 | Yes, on-device (Android works) or server | DFW graph est. 100–300 MB | foot, bike, car, custom models | JVM (Android/desktop) | Best fit for Kotlin; custom models can weight hazards. |
| Valhalla | MIT | Yes (tiled graph, mobile builds exist) | DFW est. 100–300 MB | pedestrian, bicycle, auto, motor_scooter | C++ (Android/iOS via NDK) | Dynamic costing + avoid polygons — ideal for hazard avoidance; heavier to embed. |
| OSRM | BSD-2 | Server-oriented; memory-hungry | large | per-profile build | C++ server | Not recommended on-device. |
| BRouter | MIT | Yes, offline Android app/lib, 5°x5° .rd5 segments | ~50–150 MB per segment | foot, bike (excellent), car basic | Android/Java | Great bike profiles; no iOS. |

## Recommendation
MapLibre Native (via maplibre-compose for Kotlin Multiplatform) rendering a Protomaps/Planetiler-built PMTiles extract of the DFW box, with all fonts/sprites bundled, and USGS NAIP/NAIP-derived public-domain imagery as the optional raster pack. Offline routing: GraphHopper on-device for foot/bike/small-engine profiles (Kotlin/JVM native fit, custom models for hazard penalties); keep Valhalla as the fallback if dynamic avoid-polygons prove essential on iOS. Show "© OpenStreetMap contributors" attribution on the map at all times (ODbL).
Size estimates above are approximate and should be confirmed by actually extracting the DFW box (Tinkabot's task).
