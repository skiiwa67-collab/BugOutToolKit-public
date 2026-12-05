# Perseus review: DESIGN-cyber-attack.md (BugOutToolKit), 2026-10-14 7:29 AM CT
These are suggestions only; Ada decides. The design is strong: crowd-first, privacy by categories, dependency chains, cause hypotheses. Items are in priority order.

## A. Align with the 0.6.15 lane spec (SPEC-0.6.15-answers-8-12-perseus.md)
1. **Blur:** §2 says "default 1 km". Change it to the shared `privacy.blurMi = 0.6` (toggle 0.25 mi), shown in miles, so cyber, photos, sightings and the official feed use one value.
2. **Critical combos:** §5 writes them as prose. Make them the config list `cyber.criticalCombos = [[WATER,POWER],[HOSPITAL],[E911]]` so new combos (for example water plus cell during heat) need no code.
3. **Windows:** §5 `stackWindow` is 2 h, but the spec and Skippy use a 10 min / 1 mi area for "service down". Keep both as separate Params:
   - `serviceDownWindowMin = 10`: how quickly reports confirm one service is down.
   - `stackWindowH = 2`: how long services can overlap to stack.
4. **Cause split from type:** the type is `INFRA_OUTAGE` (display group). CYBER, PHYSICAL ATTACK, WEATHER, ACCIDENT and UNKNOWN are `Cause` values, not types. The chip says "Multiple systems down · Cause: not confirmed".
5. **Authority:** a "declaration" in §6 must come from level 2-5 with tier-1 verification (five-level model). A utility notice is a LOCAL-level source.

## B. Top risks and gaps
1. **The reporting system itself is the attack surface.** A cyber attacker can flood false "everything's down" reports to cause panic, or spoof "all fine" to hide a real event. Add:
   - Burst detection on new keys (collapse to 1, labeled "unusual burst").
   - Per-key and per-cell rate limits.
   - Proof of presence (the device's own GPS track).
   - Play Integrity attestation as a *weight*, not a gate, so de-Googled phones still count.
   - Cyber-mode drills with a simulated Sybil flood.
   - Counter-reports ("works for me") as evidence that can lower crowd confidence only, never official notices.
2. **Mistaking an ordinary ISP or app outage for an attack.** Many "down" reports are one carrier, one ISP, one card network or one bank app. Ask an optional third tap: "Which provider?", picked from a cached list of categories, with no account data. If reports concentrate on one provider, treat it as a single root (ACCIDENT/provider outage) and don't stack it. When online, check the provider's status page.
3. **The same root failure counted as several services.** §5 handles parent-to-child chains. Extend it to a dependency map stored as data (rule pack): power → cell → payments/fuel/911 call delivery; internet → payments; power → water pressure → hospital.
   - Stack count = number of **distinct root systems** whose failures aren't explained by a parent that is down.
   - Show "3 services down, 1 likely root (power)".
4. **The app or its backend is a target.** Design for zero trust in our own relays:
   - Signed deltas already help.
   - On-device aggregation must not depend on any server.
   - Keep rule-pack and agency-key-list signing offline.
   - If the sync relay serves bad data, the app keeps the last good signed pack and says so.
   - If the app's own sync is down, add a "feed unreachable" line, never "all clear".
5. **Comms down.** Report order of preference: mesh → SMS fallback (a compact signed text format to family, opt-in, carrier charges noted) → queue. The cached playbook and map work fully offline. Cell and internet down are expected inputs, not errors.
6. **Panic and misinformation wording.**
   - Always lead with "what to do now".
   - Never write "attack" without a declaration.
   - Use counts and ages, not adjectives ("14 reports, last 6 min").
   - Every warning carries "Officials: unreachable / no notice yet / notice issued (source)".
   - Don't relay ransom text or rumors. Free text never goes to the public map.
7. **Privacy of the 2-tap report.**
   - The coarse cell is computed on the device before upload.
   - Timestamps are rounded (Param, default 5 min) so time plus cell can't single out one home.
   - Never offer a home cell as a report location when a home is set.
   - The k-anonymity floor (3) applies per service *and* per time bucket.
   - "What happened to my systems" stays on the device unless the user taps send.
8. **Accessibility.**
   - Service tiles need text labels as well as glyphs and a 48 dp minimum touch target, and must work with TalkBack, large text and a high-contrast theme.
   - The status mark (slash/wave/!) can't be the only signal, because color and shape alone fail for some users.
   - Offer a one-tap haptic and voice summary in minimal power.

## C. Ideas Chris may not have considered
- **Cached offline playbook** per service (water, payments, fuel, traffic lights, 911), downloaded ahead of time. It stays labeled UNSOURCED until sourced and shows only official text as steps.
- **"Readiness" prompts in calm times** (adjustable, off-able): cash on hand, stored water, a charged power bank, fuel level, written-down phone numbers. Show "Your readiness" checks before any event.
- **Official correlation when online:**
  - CISA advisories/KEV and ICS advisories.
  - Utility outage pages and the state 511.
  - Carrier/ISP status pages: these discriminate, they don't declare.
  - Show them as "Official sources: no notice found (checked 4 min ago)".
- **Root-system dependency map** (B3), maintained as data and editable without code.
- **911 alternatives:** cached non-emergency and text-to-911 info (UNSOURCED until sourced; matches Skippy's question).
- **Family check-in burst:** when stack ≥ watch, offer a one-tap "I'm OK" to family over the sealed channel.

## D. Questions for Chris (ambiguous; via Eve)
1. Do cyber reports go to verified agencies by default, like photos (on, with a per-report off)? This is Ada's question 30.
2. Should provider-specific outages (one ISP or one bank) show on the public map at all, or only in your own area summary?
3. Opt-in SMS fallback for reports when data is down: OK, given possible carrier charges?
4. Should calm-time readiness prompts (cash and water) be on by default, and how often?
5. Is a single critical service down (911 or hospital) a WARNING by itself? This is the same as spec question 5.
