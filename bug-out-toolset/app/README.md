# Bug-Out Toolset app: v1 prototype (offline PWA)
Run: `python3 -m http.server -d bug-out-toolset/app 8765`, then open http://localhost:8765. Self-test: open `#selftest` (sets `data-selftest` on body).
- PRIMARY: resource clusters from inventory (supplies green, equipment blue, vehicles amber, skills purple) and the circumstance group's vetted, hazard-avoiding egress route (VETTED/CAUTION/BLOCKED).
- Scenarios: riots, nuclear (worst case, wind plume), pandemic, grid, water, EMP (engine falls back to bike). Tiers: foot, bike, small engine.
- SECONDARY: Family layer toggle (off by default) + People panel.
- Route is a suggestion: Confirm (GO, ground-confirmed, who + age) or Override; Leave group shows the risk but never blocks. Authority tiers A0-A5: main path through the highest authority present (A3 Engine 12 in the sample); if the authority is lost it keeps the last direction ("last authority Nm ago"). A1 Family first overrides the group route for family members. Reports show source, tier and age.
- Drill toggle + D2 route vetting + D8 authority loss / family-first tests. No network deps; service worker caches the app for offline use.
Schematic grid map only. Real tiles and USGS/FEMA hazards are next steps. See ../DESIGN-individual-v1.md.
