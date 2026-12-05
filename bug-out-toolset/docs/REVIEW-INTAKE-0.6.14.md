# Review intake 0.6.14 (Ada, 2026-10-13)

Source: tinkabot, /workspace/agent-backups/Tinkabot/2026-10-13-bugout-0614-review.md. Verdict: good progress, not signed off. Reviewers suggest; Ada decides. All items accepted.

## 0.6.15 code list (no code written yet)
1. Commit the Gradle wrapper (`gradlew` + wrapper jar/properties) so tests are reproducible.
2. Radius priority fix (H1): reported > fresh USGS > cached USGS (with age shown) > formula/Settings value. No cached *estimates*; the cache must respect Settings changes.
3. Bakun & Wentworth (H2): comment says epicentral distance; add a regional-model warning ("est., model for {region}, may differ"); MMI 6 threshold becomes a setting.
4. Storm lead-time rule + stay-scaled watch radius (H3, Chris): time-to-reach under the warning time (default 45 min), distance fallback (25 mi); watch radius = stay hours × storm speed (6 h, 30 mph, 25–150 mi), all adjustable.
5. Warn, don't clamp (M4): remove the silent Tunables clamps; out-of-range values show a warning instead.
6. Remaining hardcodes → settings: Routing.kt:179, Routing.kt:273, Family.kt:160, Hotspots.kt:58.
7. ShakeMap radius halving bug: fix and add a unit test.
8. Remove the traffic key from the debug adb intent (MainActivity.kt:77-81, M7). Settings entry only; debug load via stdin, never the adb command line.
9. V0614.kt: fix the comment and item B1.
10. Merge the two authority tier systems into one.

11. (Skippy code finding, decision-logic v0.3 §1) Data.kt:102-104 hard-types GRID, WATER, EMP as `WAR_ATTACK`; Data.kt:100 types NUCLEAR as `POWER_PLANT_FAILURE` (radius 10.0). Split cause from type per inventory §6 before any cause-pair UI ships. IncidentRadius.pick (Incident.kt:103-110) overlaps item 2.

12. (Chris-approved; Skippy's power-saving spec, accepted as-is, relayed verbatim 2026-10-13) Storm polling + watch area:
    1) storm checks default 15 min, user setting, warn (don't clamp) below 5 or above 60 min.
    2) Immediate check on new official alert or user refresh; a storm with ETA on route < 2 intervals switches to fast checks until it passes.
    3) Reduced watch area is OPT-IN, default off; radius is a setting; persistent label 'Watching only N mi to save battery. Tap to widen.'; storms just outside get a dim edge marker.
    4) Save power via fewer map redraws/less detail, never by shrinking the safety radius.
    5) Data-age strip shows 'storms checked 12 min ago'.
    All numbers are rules-pack starting values. Replaces the 30 s hardcoded poll.
    Consistency check (Ada): default watch radius still = stay-put hours × storm speed (6 h × 30 mph, 25–150 mi starting values, warn not clip; v0.3 D7), so the default safety radius is unchanged; opt-in reduction matches v0.3 §13 Q4 (now answered). On-time alerts: with a 45 min warning time, a 15 min poll alone could notice a storm up to 15 min late; rule 2 (fast checks when ETA < 2 intervals = 30 min) plus immediate check on any new official alert/WEA covers it. Proposed addition (adjustable): fast-check interval scales with storm speed (Chris 2026-10-13 3:45 PM; formula = open question, replaces fixed 2 min), and also enter fast mode when any storm's ETA to the user/route/stay point < warning time + one normal interval (45 + 15 = 60 min), not only ETA < 2 intervals. Reason: with only rule 2, a storm seen at ETA 31 min is next checked at ETA ~16 min, already inside the 45 min warning time; the poll itself would make the alert late. Drill: storm at 70 mph entering the watch area just after a poll must alert ≥ warning time − one fast interval before arrival.

## From Perseus's 0.6.14 review (REVIEW-0.6.14-perseus.md), accepted 2026-10-13
13. SpeedGate 10 s live-speed cutoff is hardcoded → setting (warn, don't clamp).
14. `ShareThrottle` defaults 30 s / 150 m / 10% are hardcoded and metric → settings, stored metric internally, shown in miles/feet.
15. 5 mi "nearby" radius (`Tunables.ALL_NEARBY_MI`) hardcoded → setting. Same review also lists `LOW_RANK` and `Traffic.OPACITY` as hardcoded → settings.
16. Tunables silent caps (`coerceIn`: radiation 300 mi, walk 10 mi, and the other ranges) → warn instead of clamp (same fix as item 5).
17. `RouteGen.next()` (`++current` on a @Volatile) → AtomicLong so two simultaneous routes can't share a generation.
18. Lost Keystore key (backup/restore or reset): `TrafficKey.get` returns "" and caches it → show a plain "re-enter key" prompt, don't cache the empty value.
19. Venue staff alert payloads still pipe-delimited (MainActivity:313 `substringAfterLast('|')`) → structured, versioned JSON via the shared encoder.
20. Test that the traffic key never appears in a logged error or stack trace (Traffic.kt `redact()` must cover the tile URL query).

## Pending
- tinkabot decision-logic v0.3: received; reconciliation in RECONCILE-decision-logic-v0.3.md, awaiting Ada's accept list.
- Key carry-over doc corrections done 2026-10-13 (DESIGN-key-carryover.md: P-256, stdin only, mask last 2, no assumed fingerprint/PIN, SAS from pairing key k).
