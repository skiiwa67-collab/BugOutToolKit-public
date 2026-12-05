
## Perseus spec pointer (2026-10-14 7:25 AM CT)
Spec: /workspace/bugout-sec/SPEC-0.6.15-answers-8-12-perseus.md (also bug-out-toolset/docs/ on one-to-many, d6ce0e7). Sections: five level definitions (scope, verification, declare/override) + enum mapping in answer 10; cause/type mapping table in answer 11; "Other changes" section; 5 ambiguous points for Chris.

## Ada implementation stub (0.6.15, 2026-10-14) — appended, pointer above kept
Code: `LaneConfig.kt` (`LaneFeed`, `Cause`), `Authority.kt` (`AuthLevel`, `Verification`), `PhotoShare.kt`, `Incident.kt` (types), `Data.kt` (scenarios).
- A8 `LaneFeed`: cyberWatchAt 2, cyberWarningAt 3, criticalCombos [[WATER,POWER],[HOSPITAL],[E911]], criticalComboMinCount 2 (Q5 open), serviceDownConfidence 0.6. TODO: areaMi/windowMin/serviceWeights/mapPrivacyFloorReports, `Cyber.kt` ServiceStatus.
- A9 `PhotoShare`: consent, per-photo off, EXIF (APP1) strip, HELD when detector missing. TODO: ML Kit face-detection adapter + Gradle dep (size/licence check), blur render, plate blur (Q4), queue cancel on OFF.
- A10 `AuthLevel` FAMILY1..NATIONAL_GUARD5 + `fromCode` mapping (A0-A2/CIVILIAN→FAMILY, A3/A4/FIRE_EMS→LOCAL, A5→LOCAL pending Q1, FEMA_IC→FEMA); SyncPayload schema 3 adds `level`; isA3Plus = Local+ & verified. TODO: replace AuthorityTier/ATier usages everywhere, state-agency A4→STATE.
- A11 `Cause` {NATURAL, ACCIDENT, ATTACK, CYBER, ARSON, UNREST, UNKNOWN}; `Incident.cause/causeSource`; WAR_ATTACK→EXPLOSION (`IncidentType.decode` keeps old payloads); GRID_OUTAGE, WATER_OUTAGE, SPACE_WEATHER_EMP, DAM_BREAK (no icons until Da Vinci art is approved). Q3 POWER_PLANT_FAILURE unchanged.
- A12 `LaneFeed.blurMi` 0.6 / 0.25 toggle (other values warn), `blurCell` fixed-grid snap. TODO: sparse widen, home-never-at-center.
- Settings caps → warnings (radiation warns >150 mi).
