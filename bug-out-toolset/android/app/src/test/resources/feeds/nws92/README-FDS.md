# Raw live samples, FDS alert review (REAL data, not synthetic)
Fetched by FDS from the box on Tue Oct 27 2026, 6:04–6:07 AM CT (11:04–11:07 UTC).
User-Agent: `BugOutToolKit-FDS/0.1 (data review; skiiwa bug-out-toolset)`. No API keys (none needed). Each .hdr = response headers incl. server `date:`.

| file | URL | fetched (CT) |
|---|---|---|
| active-nationwide.json | https://api.weather.gov/alerts/active (NO filter = what the app pulls when it has no location) | 6:04 AM |
| active-area-TX.json | /alerts/active?area=TX | 6:04 AM |
| active-marine-GM.json | /alerts/active?area=GM | 6:04 AM |
| active-point-dallas.json | /alerts/active?point=32.7767,-96.7970 (downtown Dallas, public) → 0 alerts | 6:04 AM |
| active-point-wheeler.json | ?point=35.4459,-100.2712 (Wheeler TX town) → zone-only Dense Fog Advisory (null geometry) | 6:06 AM |
| active-point-presidio-city.json | ?point=29.5608,-104.3722 (Presidio TX city) → Flood Warning ETN 0013 (inside polygon) | 6:06 AM |
| active-point-marfa.json | ?point=30.3094,-104.0206 (Marfa, same county, outside both polygons) → 0 alerts | 6:06 AM |
| active-zone-TXC377.json | /alerts/active/zone/TXC377 (Presidio County) → both Flood Warnings 0012 + 0013 | 6:06 AM |
| recent-TX-all.json | /alerts?area=TX&limit=200 (history incl. Cancel/EXP) | 6:07 AM |
| recent-cancel-TX.json | /alerts?area=TX&message_type=cancel&limit=20 | 6:07 AM |
| points-dallas-downtown.json | /points/32.7767,-96.797 → forecastZone TXZ119, county TXC113 | 6:05 AM |
| zone-forecast-TXZ119.json, zone-county-TXC113.json | /zones/forecast/TXZ119, /zones/county/TXC113 (Dallas) | 6:05 AM |
| zone-forecast-GMZ335.json | /zones/forecast/GMZ335 (Galveston Bay, marine MultiPolygon, 0.9 MB) | 6:05 AM |
| ipaws-eas-feed.xml | https://apps.fema.gov/IPAWSOPEN_EAS_SERVICE/rest/feed | 6:07 AM |
| ipaws-eas-300133858236.xml | the CAP message one TX entry links to (El Paso County LAE) | 6:07 AM |
| ipaws-eas-300133860479.xml | RWT weekly test entry link → HTTP 403 (kept as-is) | 6:07 AM |
| docs/openapi.json | https://api.weather.gov/openapi.json (v3.12.2) | 6:05 AM |
| docs/vtec.pdf | NWSI 10-1703 VTEC, Apr 6 2021 (weather.gov/media/directives/010_pdfs/pd01017003curr.pdf) | 6:05 AM |
| docs/cap12.html | OASIS CAP v1.2 (docs.oasis-open.org/emergency/cap/v1.2/CAP-v1.2-os.html) | 6:06 AM |

Public places only (Dallas, Wheeler, Presidio, Marfa, El Paso). Nothing private.
| zone-forecast-TXZ015.json, zone-county-TXC377.json, points-wheeler-town.json | /zones/forecast/TXZ015, /zones/county/TXC377, /points/35.4459,-100.2712 | 6:08 AM |
| zone-forecast-TXZ019.json, zone-forecast-TXZ020.json | /zones/forecast/TXZ019, TXZ020 | 6:09 AM |
