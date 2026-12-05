# Public data sources by hotspot category — DFW box
Bbox: lon -97.85..-96.20, lat 31.98..33.25. Verified anchors: Weatherford 32.76,-97.80; Denton 33.21,-97.13; Terrell 32.74,-96.28; Hillsboro 32.01,-97.12; Corsicana 32.10,-96.47 (all inside).

## Licenses quick ref
- OSM: ODbL 1.0 — attribution required; a derived *database* shared publicly must be ODbL too.
- US federal (NCES, EIA, USGS, CMS, EPA, FEMA): public domain (17 USC 105), cite source.
- HIFLD Open: was public; the HIFLD Open portal was retired in 2025 and layers migrated to individual agency hosts — the old ArcGIS endpoints (services1.arcgis.com/Hp6G80Pky0om7QvQ) returned "Invalid URL"/"Token required" on 2026-10-13. Treat as unavailable unless re-hosted.
- County/city open data: varies (often public domain or CC-BY; check each portal's terms).

| Category | Sources | Caveats |
|---|---|---|
| Fire stations | OSM `amenity=fire_station`; HIFLD Fire Stations (retired/inaccessible); county 911/GIS address points; NCTCOG regional GIS | Volunteer depts in Hill/Navarro/Kaufman may be missing in OSM. |
| Police | OSM `amenity=police`; HIFLD Local Law Enforcement (retired); city portals (Dallas OpenData, Fort Worth open data) | Some OSM entries are substations/offices. |
| Hospitals | OSM `amenity=hospital`; CMS Provider of Services / Hospital General Information (data.cms.gov, public domain, addresses not coords — geocode); HHS/HIFLD Hospitals (retired); Texas DSHS licensed hospital list | OSM includes some clinics/campus buildings; CMS needs geocoding. |
| Schools | NCES EDGE public school geocodes (used; public domain); NCES private school (PSS) geocodes; OSM `amenity=school`; TEA AskTED | Schools = Red Cross shelter sites in many counties. |
| Places of worship | OSM `amenity=place_of_worship`; ARDA/US religion census (county counts only) | No authoritative federal point layer; OSM is the main source. |
| Power plants / substations | EIA-860 power plants (used, public domain); EIA/HIFLD Electric Substations (retired); OSM `power=plant`,`power=substation` | Substation coverage is partial and intentionally sparse in public data (CII sensitivity). |
| Water/wastewater/pumping | OSM `man_made=water_works|wastewater_plant|pumping_station|water_tower`; EPA SDWIS (systems, not points); EPA FRS / ECHO NPDES facilities (wastewater, with coords); TCEQ Water Utility Database; TWDB | Drinking-water intakes and pump stations are deliberately withheld (EPA/DHS security policy) — OSM is sparse and is the only point source. |
| Lakes/reservoirs | USGS NHD / NHDPlus HR waterbodies (public domain); OSM `water=lake|reservoir`; TWDB reservoir data | Not potable; OSM includes many small named ponds. |
| Official shelters | FEMA National Shelter System (NSS) — open-shelter feed is public during events via FEMA GIS/Open Shelters layer but the hosted layer required a token on 2026-10-13; Red Cross shelter map (no bulk license); OSM `emergency=shelter` (mostly picnic/bus shelters — weak) | Pre-designated shelters are not published in bulk; get from county OEMs. |
| Community / rec centers | OSM `amenity=community_centre`, `leisure=sports_centre`; city parks & rec open data (Dallas, Fort Worth, Arlington, Plano, Denton) | — |
| Big-box stores | OSM `shop=supermarket|department_store|wholesale|doityourself`, branded hardware | Brand-tag coverage is good in DFW via NSI. |
| Stadiums / fairgrounds | OSM `leisure=stadium`, `landuse=fairground` | Includes high-school stadiums. |
| Cooling/warming centers | City/county announcements only (Dallas OEM, Fort Worth, Tarrant County, 211 Texas) — event-specific, no standing dataset | Gap: none in the database. Must be fed live (NWS/211/city feeds) during events. |

County/regional portals to pull next: Tarrant (tarrantcounty.com GIS), Dallas County & City of Dallas OpenData (dallasopendata.com), Denton County GIS, Collin County GIS, Parker, Johnson, Ellis, Kaufman, Rockwall, Hill, Navarro county appraisal/GIS sites (smaller ones have limited downloads), and NCTCOG Regional Data Center (data-nctcoggis.opendata.arcgis.com: regional roads, land use, hazard data).

## Where people actually gather in disasters
- Official mass-care shelters, usually schools, churches and civic centers, run by Red Cross/county (FEMA Mass Care/ESF-6; Red Cross shelter agreements). https://www.fema.gov/emergency-managers/national-preparedness/mass-care
- Large venues become megashelters: Superdome and Astrodome after Katrina (2005); Dallas Kay Bailey Hutchison Convention Center and Reunion Arena hosted Katrina and Harvey evacuees. https://www.dallasnews.com (Harvey 2017 coverage)
- Churches/faith organizations are among the first and longest-running ad-hoc shelters and food points (FEMA Faith-Based & Neighborhood Partnerships). https://www.fema.gov/about/offices/faith
- Big-box stores and grocery chains are de facto supply and charging points; Walmart/Home Depot reopened fast after Katrina (Horwitz, "Wal-Mart to the Rescue", Cato Regulation 2009). https://www.cato.org/sites/cato.org/files/serials/files/regulation/2009/4/v32n1-1.pdf
- Warming centers, libraries, rec centers, and even police stations and hotels during Texas Winter Storm Uri (Feb 2021) when the grid failed. https://www.texastribune.org/2021/02/15/texas-warming-centers/
- Hospitals and fire stations draw people seeking help, power, and information (well documented in Uri and Hurricane Maria reporting).
Citation URLs were not all re-fetched in this pass; verify before publishing.
