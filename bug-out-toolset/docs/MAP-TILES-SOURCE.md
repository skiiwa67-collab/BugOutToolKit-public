# Where the map tiles come from (0.6.34, tinkabot cleanup)

- The app reads one file, `dfw.pmtiles` (`PMTILES_NAME` in MapView.kt), from
  `/sdcard/Android/data/com.skiiwa.bugout/files/`. It is pushed by USB/adb or the transfer flow and is **not** in the APK or the repo.
- On the box the builds are in `/workspace/pmt/`:
  dfw-z12 (10 MB), **dfw-z14 (74.9 MB, the one shipped as dfw.pmtiles)**, and dfw-z15 (185 MB).
  dfw-z14 sha256 = `171f8c172f9b873c0cfd97d3c8a9ec0ea388ee5ee387250ab256dd0948a573d5`.
- Format and tooling: a Protomaps PMTiles v3 basemap extract, using the protomaps go-pmtiles CLI (BSD-3) found alongside it in /workspace/pmt.
  The basemap data is OpenStreetMap (ODbL), so the map must show the © OpenStreetMap attribution.
  The style (`assets/dfw-style*.json`) is the Protomaps basemap style. Glyphs and sprites come from protomaps.github.io.
- Open: the exact `pmtiles extract` source build and bbox were not recorded. This is logged in /workspace/bugout-sec/RESEARCH-asks.md.
