# Cyber attack: questions for Chris

**PARKED by Chris 2026-10-14 7:31 CT, not to be raised until Chris starts the cyber project.**

Deduplicated from Perseus, Skippy, tinkabot, Saxon and Helios (Da Vinci: no review found). Companion to DESIGN-cyber-attack-v2.md. Each has a recommended default that the design uses provisionally. "Blocks coding" means that piece would not be coded until answered, once the cyber project starts.

1. **Water + power counting twice.** Power loss often causes water loss (pumps). Should water+power still jump to a warning at 2? (tinkabot, Skippy)
   - A: Yes, always. B: Warning for the outage, but it adds no "cyber" evidence when water follows power. C: Only if water fails on its own, not right after power.
   - **Recommended: B.** Blocks coding of the critical-combo rule.
2. **Can a crowd-only cyber stack reach WARNING on the map while officials are up?** (Skippy, Helios, Saxon) Push is already decided (Chris 7:33 CT): no crowd-only push while officials are up; grid-down ground reports can push.
   - A: Yes. B: Crowd-only tops out at watch on the map. C: Warning only if enough attested phones back it.
   - **Recommended: C.** Blocks coding of crowd-only map escalation.
3. **One critical service down alone (hospital or 911).** (Perseus, Saxon)
   - A: Warning. B: Watch. **Recommended: B (watch).** Blocks the lone-critical rule.
4. **Readiness nudges: stored water before the utility says anything, small-bills cash, calm-time prompts.** (Helios A, Perseus, Saxon)
   - A: All on. B: Shown only at watch or higher. C: All off until turned on. **Recommended: B**, plus calm-time prompts off by default. Does not block.
5. **Cyber reports to the official feed by default** (photos are already ON). (Perseus, Saxon, Helios B, tinkabot)
   - A: ON like photos, with per-report off. B: OFF. **Recommended: A, but photos of ransom screens OFF.** Blocks the official-feed upload for cyber.
6. **Too few reports to show safely (privacy floor).** (tinkabot)
   - A: Hide. B: Fold into a bigger area/county count. **Recommended: B.** Does not block.
7. **How long services can stack.** (tinkabot, Skippy, Perseus)
   - A: 2 h. B: 6 h from the latest failure. **Recommended: B.** Does not block (setting).
8. **Privacy "never upload" rules** (device IDs, ransom text, screenshots...) as fixed rules, despite "no absolutes"? (tinkabot)
   - A: Fixed rules. B: Settings. **Recommended: A.** Blocks the upload format.
9. **Text-message fallback for reports when data is down** (may cost carrier charges). (Perseus)
   - A: Opt-in. B: Off/not built. **Recommended: A.** Does not block the rest.
10. **Who sees the "what happened to my systems" categories?** (Helios, Saxon) Hospital diversion is decided: public (Chris 7:32 CT).
    - A: Public map. B: Authorities and family only. **Recommended: B.** Blocks that map layer.
11. **One company's outage (one ISP or bank) on the public map?** (Perseus)
    - A: Yes, labeled. B: Only in your own area summary. **Recommended: A, labeled "one provider".** Does not block.
