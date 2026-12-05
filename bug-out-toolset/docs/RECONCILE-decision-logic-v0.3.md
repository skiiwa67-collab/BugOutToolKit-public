# Reconcile: team decision-logic v0.3 vs DESIGN-disaster-type-inventory.md (§5, §6, §7 impact)
Ada, 2026-10-13. Their file (agent-backups/Team/bugout-decision-logic-PROPOSAL.md) is NOT edited. Recommendations only; Ada decides.

## Agreements (no change needed)
- Cause separate from type; each pair = own logic path (their §3.1/§5, our §6). All 12 of our pairs are present (5.1-5.8).
- Ambiguity: protective-first + show both (D3 = our §6.2 default).
- UNSOURCED rows = classifier only, no steps (D4, D10 = our §0/§4 rule).
- Our cause set ACCIDENT/NATURAL · ATTACK is the pack's source of truth, with sourced/UNSOURCED flag carried to the UI gate (D9).
- Undeclared arson: multi-front map, no attack hold (D8 = our §6.4 wildfire row).
- Impact over label (their §12.3 = our §7).
- Everything a Param, warn not clip; nothing skipped silently.

## Conflicts and recommendations
| # | Item | Ours | Theirs | Rec |
|---|---|---|---|---|
| 1 | Official declaration | "sets cause outright" (§6.2) | D2: evidence, LR 50, reversible; unverified = "claimed", LR 1 | **Accept D2**; amend our §6.2 wording (done as interim note §8). |
| 2 | Attack threshold | attackInferThreshold 0.6, co-occurrence can't pass it alone | D6: wording ceiling 0.5/mode, may rise in grid-down; precautions at 0.3 | **Accept D6**; retire 0.6 or map it to the ceiling; drills #2/#7/#14/#32 tune it. |
| 3 | Cause math | 4-step signal ladder | D1 log-odds engine, ladder = default LR order | **Accept D1.** |
| 4 | Grid-down radius | data-priority: stay × speed, 25 mi min, 150 mi max | D7: no shrink; "+ buffer (75 mi+)", max warns never clips | **Modify:** accept no-shrink and warn-not-clip; reject the new "75 mi+" buffer unless sourced/justified; keep locked 25/150 as starting values. |
| 5 | Grid-down entry/exit | fixed staleness minutes; 10-min exit hold | §7.1: learned cadence × multiplier; exit = N consecutive fresh scans; per-HazardType thresholds | **Accept** (amend data-priority GRID-DOWN later). |
| 6 | Verified-official sighting | can fire grid-down top alert | §7.1#2: existence yes, cause no; provisional tier shouldn't solo-fire | **Accept**; tier question = their §13 Q3. |
| 7 | 0.75 boundary | C ≥ 0.75 | C ≥ threshold − ε (Param) | **Accept.** |
| 8 | Attack modifiers trigger | cause = ATTACK | key off precaution level; effect-based steps never wait on cause (Skippy holes 1-2) | **Accept.** |
| 9 | Person priors | none | H4 context multiplier "near a likely target" | **Accept, modify:** depends on our avoid-target list, which is UNSOURCED; label app guidance. |
| 10 | Bad-signature pack | — | H5 reject, keep last good, warn + pack age in data-age strip | **Accept.** |
| 11 | Extra pairs (quake/blast, tsunami source, smoke source, jamming) | not in §6.4 | D4 UNSOURCED pack entries | **Accept.** |
| 12 | Feeds (§9) | GDACS, VAAC, avalanche.org, USDM, ERG, NHC/JMA | NWS CAP, SWPC, USGS, HANS, tsunami.gov, AirNow (key), CDC, CISA, NWPS, NRC, IPAWS/NTAS; FRA/NTSB/PHMSA lagged | **Merge both lists.** Note FRA/PHMSA/NTSB are base-rate only (our §2.11 relies on NWS HMW + local EM, ok). AirNow key → runtime Keystore, same rules as TomTom key. IPAWS needs FEMA MOA (open). ERG bundling licence still open. |
| 13 | Code finding Data.kt:100-104 | — | GRID/WATER/EMP = WAR_ATTACK; NUCLEAR = POWER_PLANT_FAILURE | **Accept**; logged as 0.6.15 intake item 11. |
| 14 | Chris triage §12.3 | §2 display notes | matches Chris 3:32 PM | **Accept**; applied as inventory §7. Smoke threshold default AQI 151 is my starting value, flag for review. |

## Their §13 Chris questions — Ada's recommended answer
1. Rule-pack signing key holder: same as the release/agency key (Chris), P-256.
2. Attack precautions at "possible" (0.3) labeled "not confirmed": **yes**.
3. Only full-tier officials solo-fire grid-down top alert: **yes by default** (Param).
4. Opt-in smaller grid-down radius: **off by default, labeled** (Chris call).
5. Attack in one region raises nearby priors: **yes, small Param, shown**, decays over time.
