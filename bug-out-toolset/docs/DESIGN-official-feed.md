# DESIGN: Official-facing feed (Chris 2026-10-13 via Eve) — design only, no code
Agencies (NOAA/NWS, FEMA, state/local EM, other weather services) get a view of end-user reports so they can verify and amplify them, which alerts nearby users.

## What officials see
- Per report/cluster: hazard type, time and age, the **blurred general area only** (snapped to a grid cell, default 1 km, adjustable 0.5–5 km; never a street address, never raw GPS), motion if triangulated, C score and its parts (independent count, weights), a damage description (EF-style picker + short text), and photos **only if the reporter opted in**.
- Clusters, not individuals: no names, phone numbers or account IDs. Reporter ID is a per-incident pseudonym.
- Sort: by C, by recency, or by distance to an area the agency picks. Grid-down label ("radar offline") is shown when it applies.

## Verify and amplify
- Actions: **Verify** (C → default 0.95, label "Confirmed by NWS (in app)"), **Amplify** (broadcast to users within an adjustable radius, default 10 mi, or a drawn polygon), **Dispute** (lowers rank, label "Official: not confirmed"; it never hides the report and never touches an NWS warning).
- Alert text template, editable by the official before sending: "Damage happening now near you, houses are being torn apart, take shelter immediately." Every sent alert shows the agency name and time.
- Audit log of each action (who, credential key ID, time), visible to the agency and to us.

## Official verification (layered, all adjustable, no single absolute gate)
1. **Agency-issued signed credentials (preferred):** the agency (or we, at onboarding) issues an Ed25519 key per official; actions are signed, the app checks the signature against a published agency key list (signed, cached for offline use). Short expiry (default 90 days), revocation list synced whenever online, cached offline.
2. **Domain email check:** a one-time code to a .gov/.mil/agency domain (allowlist editable) gives a provisional tier (verify allowed, amplify needs tier 1 or a 2nd official, default).
3. **Manual onboarding:** we (Chris/Ada) confirm by phone to the agency's public number; this is required before tier 1 by default.
- Tiers and the actions each allows are settings; the current mapping is shown in the official's UI.
- Verified official reporters in the normal user app carry the "verified official" badge and weight (default 0.9) per GRID-DOWN MODE.

## User consent
- Sharing with agencies is **off by default**. Settings toggle "Share my reports with agencies" plus a **per-report choice** on the report screen (one tap: "Share photo with officials? Yes / No", default No). Text reports with blurred area can be shared by a separate toggle (default: on for location cell + hazard, since it's the alerting data; photos stay off). Consent can be withdrawn; withdrawal deletes shared copies on next sync.

## Photos: lean plan unchanged
- 8 KB push thumbnail, 50 KB pull-only full; max 2 per cluster; delete after 2 h; EXIF stripped on device; faces, plates and house numbers blurred on device before any upload. Officials get the same images (no originals exist off the phone).

## Grid-down operation
- Works over mesh and Starlink; reports and official actions queue offline and send when any link appears (signed, so relays can't forge them). Official verification boosts confidence per GRID-DOWN MODE and broadcasts over whatever path is up. Key list and revocations are cached so verification works offline.

## Cost / infrastructure
- Prefer free paths: the feed is a view over the same report data; agencies can use the app itself (official mode unlocked by credential), relayed peer-to-peer/mesh, with no server we pay for.
- **Any server, relay, web dashboard hosting, or push service that costs money = OK-REQUEST to Chris via Eve before anything is set up.** Candidates if needed later: a hosted web dashboard for agencies (OK-REQUEST), a paid push relay (OK-REQUEST). Free tiers would be noted with their limits.

## Open questions
1. Will agencies actually use a third-party app view? Outreach is an external action needing Chris's OK.
2. Grid cell size default (1 km) OK? Smaller helps responders, larger protects privacy.
3. Should text sharing with agencies default on (proposed) or off like photos?
4. Legal/liability review of officials sending alerts through our app (who is responsible for text).
5. Who holds the agency key list signing key (Chris?).

## Tests
- No opt-in → officials see no photo; per-report No overrides global Yes.
- Area shown is the grid cell, never an address; EXIF absent; blurs applied.
- Unsigned or revoked official action rejected; expired key rejected; offline verification works from cache.
- Dispute never hides a report or affects an NWS warning.

## Chris 2026-10-13 3:45 PM — photo sharing default changed
- Chris: official-feed photo sharing is **ON by default** (was "off by default" above, and data-priority SIGHTING PHOTO said opt-in default off). Per-report "No" still overrides. Test "No opt-in → officials see no photo" must change to "default on; per-report No → officials see no photo".
- **Flagged for Chris:** consent wording at first run (and whether text sharing follows the same default, open question 3) is in OPEN-QUESTIONS-FOR-CHRIS.md.
