# BugOutToolKit

BugOutToolKit is an Android mapping and navigation app. It has several travel modes; trucking is one of them, not the whole product.

Chris Olsen owns the project. A team of Grok Bots does the coding. Chris tests debug builds on his Moto Razr Ultra, including on-road confirmation.

This app is **not an emergency service**. It does not replace 911 and it does not connect to the 911 system today. ( This is the ultimate goal though. A mapping program that everyone wants to use and can get the user and their family out of a bad situation when needed. It's also designed to incorporate Rescue services into a hazard zone and to maintain the flow of civilians out and rescue in including hardware irraspective of cell towers. Thats what the mesh system is for.) 
The goal is to make it very nice looking and very intuitive to everyone wants to use it.

## Travel modes

The app uses one travel mode at a time (Foot, Bike, Car, or Semi):

- **On foot**
- **By bike**
- **By car**
- **By semi** (the trucking mode): hazmat routing, plus height, weight, and low-clearance warnings for the rig

Online hazmat routing uses TomTom Calculate Route (`travelMode=truck`). Offline, it falls back to Valhalla with hazmat routing enabled. API keys are not stored in this repository. They are loaded at runtime from local secrets config, or entered on the phone and kept in the app’s secure store. Debug builds may also read untracked local config. Do not commit keys.

## The map

The map is built with MapLibre and has an always-on **3D / 2D** toggle. Routing aims to avoid hazards on the way. You can also download map areas for offline use.

## Long-term vision

BugOutToolKit is the beginning of a modern 911 system built from the user out: first the individual, then families and groups. That is a direction, not a current capability. The earlier Cellular Disaster Logistics Project (CDLP), which Chris started in 2013, lives in `cdlp-2013/` as historical background.

## Repo layout

- `bug-out-toolset/` — the Android app (Kotlin, Jetpack Compose, MapLibre) and its design docs
- `cdlp-2013/` — original 2013 CDLP documents
- `docs/` — additional notes and backups

## About this public copy

This repository is a clean snapshot of the app code with a fresh history. Internal notes, bot session backups, large map and research data, and files containing personal contact details were left out. Some tests and docs are therefore missing, and the app will not build to full feature parity without those data packs. No API keys are included. To build, supply your own keys through local config (never commit them).
