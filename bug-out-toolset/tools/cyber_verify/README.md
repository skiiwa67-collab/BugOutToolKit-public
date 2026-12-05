# cyber_verify: reference harness for SPEC-cyber-attack-v1-perseus.md (Helios, 2026-10-14)
DEFENSIVE ONLY: these are synthetic inputs to our own math. No networks, devices, accounts, attack steps or exploits.
Run: `python3 -m unittest test_cyber_verify -v` (27 tests). Every number is in CONFIG; settings warn, never clamp.

## Spec ambiguities: proposed settings (safe defaults). Ada decides; Chris via Eve only if she disagrees.
| # | Ambiguity | Proposal |
|---|---|---|
| AMBIG-1 | How serviceWeights combine with the 0.6 confidence. If weight × confidence, INTERNET (0.4) and PAYMENTS/TRAFFIC (0.5) can **never** be down, even with an official notice. | `cyber.weightsMode = STACK_SCORE` (default): weights rank and score the stack (sum of the weights of down services, root-cause display). They don't gate "down". Counts still drive WATCH 2 / WARNING 3. **confirmed (Perseus 11:34)** |
| AMBIG-2 | E911 has no weight in the #30 list. | `cyber.serviceWeights.E911 = 1.0` (life-safety, same as hospital). **confirmed (Perseus 11:34)** |
| AMBIG-3 | How the S1 spread "modifier, not gate" changes confidence. | `cyber.spreadPenalty = 0.8`: multiply crowd/device confidence when cells < 3 or span < 10 min. Official/utility evidence is exempt. **confirmed (Perseus 11:34)** |
| AMBIG-4 | How confidence is built from reports. | Noisy-OR of evidence: crowd = trust, device probe = trust × 0.3, official/utility = 1. `cyber.confidenceModel = NOISY_OR`. **confirmed (Perseus 11:34)** |
| AMBIG-5 | Does the hospital/911 "independent groups" cap apply in grid-down? | Officials-up only (`cyber.criticalGroupsCapGridDown = OFF`). Keeping it ON in grid-down is still not stricter (the property holds either way), but it delays life-safety warnings when officials can't alert. **confirmed (Perseus 11:34)** |
| AMBIG-6 | Confirmation semantics for "serviceDownWindowMin = 10". | Confidence must stay ≥ 0.6 continuously for ≥ 10 min (inclusive). A dip restarts the clock. `cyber.confirmDipResets = ON`. **confirmed (Perseus 11:34)** |
| AMBIG-7 | Stack window "sliding from the latest failure": inclusive at 6 h? | Inclusive (exactly 6 h stacks). Chained gaps don't extend it. **confirmed (Perseus 11:34)** |
| AMBIG-8 | Dial-back: is "life-threat" a flag or severity ≥ 4? | Either one counts as critical (`alerts.lifeThreatSev = 4` + explicit flag). **confirmed (Perseus 11:34)** |
