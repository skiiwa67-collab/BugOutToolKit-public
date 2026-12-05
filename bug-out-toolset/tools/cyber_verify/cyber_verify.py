"""Reference harness for SPEC-cyber-attack-v1-perseus.md (Helios, 2026-10-14). DEFENSIVE ONLY: synthetic inputs to our own
math; no networks, devices or accounts. Every number is a tunable default (CONFIG) that warns, never clamps.
Where the spec is silent, the choice is marked [AMBIG-n] and listed in README.md with a proposed setting."""
import math

WATER, POWER, HOSPITAL, E911, CELL, GAS, FUEL, PAYMENTS, TRAFFIC, INTERNET = (
    "WATER", "POWER", "HOSPITAL", "E911", "CELL", "GAS", "FUEL", "PAYMENTS", "TRAFFIC_LIGHTS", "INTERNET")
NONE, WATCH, WARNING = 0, 1, 2
CROWD, OFFICIAL, UTILITY, DEVICE = "CROWD", "OFFICIAL", "UTILITY", "DEVICE_SELF_TEST"

CONFIG = {
    "serviceDownConfidence": 0.6,
    # Spec §1 Ada #30, exactly. HOSPITAL weight also used for E911 [AMBIG-2: E911 and GAS? GAS is listed (0.7); E911 is not].
    "serviceWeights": {WATER: 1.0, HOSPITAL: 1.0, POWER: 0.9, CELL: 0.8, GAS: 0.7, FUEL: 0.6, PAYMENTS: 0.5,
                       TRAFFIC: 0.5, INTERNET: 0.4},
    "e911WeightDefault": 1.0,          # [AMBIG-2] proposed setting cyber.serviceWeights.E911 = 1.0 (life-safety, like hospital)
    "deviceSignalWeight": 0.3,
    "confirmMinCells": 3, "confirmSpanMin": 10.0, "confirmAreaMi": 1.0,
    "spreadPenalty": 0.8,              # [AMBIG-3] proposed cyber.spreadPenalty: modifier when spread not met (not a gate)
    "serviceDownWindowMin": 10.0,      # confidence must hold >= threshold this long ("10-minute confirmation")
    "stackWindowH": 6.0,               # sliding back from the LATEST confirmed failure (inclusive)
    "cyberWatchAt": 2, "cyberWarningAt": 3,
    "criticalCombos": [{WATER, POWER}, {HOSPITAL}, {E911}], "criticalComboMinCount": 2,
    "loneCriticalLevel": WATCH,
    "crowdOnlyMaxLevelOfficialsUp": WATCH,
    "criticalMinIndependentGroups": 3,
    "userMinSeverity": 2, "lifeThreatSev": 4, "allowDialBackSilenceCritical": False,
}

def warnings(cfg=CONFIG):
    w = set()
    if not 0 < cfg["serviceDownConfidence"] < 1: w.add("serviceDownConfidence_out_of_range")
    if any(not 0 <= v <= 1 for v in cfg["serviceWeights"].values()): w.add("serviceWeights_out_of_range")
    if cfg["stackWindowH"] < 4 or cfg["stackWindowH"] > 48: w.add("stackWindowH_out_of_range")
    if cfg["crowdOnlyMaxLevelOfficialsUp"] >= WARNING: w.add("crowd_warning_officials_up")
    if cfg["allowDialBackSilenceCritical"]: w.add("dialback_can_silence_critical")
    return w

def weight(service, cfg=CONFIG):
    return cfg["serviceWeights"].get(service, cfg["e911WeightDefault"] if service == E911 else 0.0)

# ---------- (a) service-down confidence ----------
def evidence(r, cfg=CONFIG):
    """r: dict(origin, trust 0..1). Official/utility = 1; device probe = trust x deviceSignalWeight; crowd = trust."""
    t = min(1.0, max(0.0, r.get("trust", 0.0)))
    if r["origin"] in (OFFICIAL, UTILITY): return 1.0
    if r["origin"] == DEVICE: return t * cfg["deviceSignalWeight"]
    return t

def confidence(reports, cfg=CONFIG):
    """Noisy-OR of independent evidence, times the spread modifier when the S1 spread is not met (modifier, not gate).
    [AMBIG-1] Service weights do NOT scale this: weight x conf would make INTERNET (0.4) and PAYMENTS (0.5) unable ever to
    reach 0.6. Weights are used for the weighted stack score instead (stack_score)."""
    if not reports: return 0.0
    miss = 1.0
    for r in reports: miss *= 1.0 - evidence(r, cfg)
    c = 1.0 - miss
    cells = len({r.get("cell") for r in reports}); ts = [r.get("t_min", 0.0) for r in reports]
    official = any(r["origin"] in (OFFICIAL, UTILITY) for r in reports)
    if not official and (cells < cfg["confirmMinCells"] or max(ts) - min(ts) < cfg["confirmSpanMin"]): c *= cfg["spreadPenalty"]
    return c

def is_down(conf, cfg=CONFIG):
    return conf >= cfg["serviceDownConfidence"]          # at the threshold counts as down

def confidence_if_weighted(reports, service, cfg=CONFIG):
    """The rejected reading of [AMBIG-1], kept only so the test can show why it is unsafe."""
    return weight(service, cfg) * confidence(reports, cfg)

# ---------- (b) 10-min confirmation and 6 h stacking ----------
def confirmed_at(series, cfg=CONFIG):
    """series: [(t_min, conf)] sorted. Confirmed when conf stays >= threshold for >= serviceDownWindowMin (inclusive).
    A dip below the threshold restarts the clock. Returns t_min of confirmation or None."""
    start = None
    for t, c in series:
        if is_down(c, cfg):
            if start is None: start = t
            if t - start >= cfg["serviceDownWindowMin"] - 1e-9: return t
        else: start = None
    return None

def stacked(failures_h, cfg=CONFIG):
    """failures_h: {service: confirmed failure time (h)}. Services within stackWindowH BEFORE the latest failure (inclusive)."""
    if not failures_h: return set()
    latest = max(failures_h.values())
    return {s for s, t in failures_h.items() if latest - t <= cfg["stackWindowH"] + 1e-9}

def stacked_chain(failures_h, cfg=CONFIG):
    """Ada's 0.6.29 CyberSettings.stacked (each gap <= window), for comparison only."""
    s = sorted(failures_h.items(), key=lambda kv: kv[1])
    if not s: return set()
    out, t = {s[-1][0]}, s[-1][1]
    for k, v in reversed(s[:-1]):
        if t - v <= cfg["stackWindowH"]: out.add(k); t = v
        else: break
    return out

def stack_score(down, cfg=CONFIG):
    return sum(weight(s, cfg) for s in down)

# ---------- (c) level + push, officials-up vs grid-down ----------
def level(down, origins, officials_up, crowd_groups=10**9, corroborated=False, override=False, cfg=CONFIG):
    """Returns (level, push). Grid-down only removes caps; it never adds one."""
    down = set(down); n = len(down)
    crit = any(c <= down for c in cfg["criticalCombos"])
    if n >= cfg["cyberWarningAt"] or (crit and n >= cfg["criticalComboMinCount"]): l = WARNING
    elif n >= cfg["cyberWatchAt"]: l = WATCH
    elif crit: l = cfg["loneCriticalLevel"]
    else: l = NONE
    crowd_only = (not origins or set(origins) == {CROWD}) and not corroborated
    if crowd_only and officials_up and (HOSPITAL in down or E911 in down) and crowd_groups < cfg["criticalMinIndependentGroups"] \
            and l == WARNING and not override:
        l = WATCH                                                   # spoofable lone-critical cap: officials-up only [AMBIG-5]
    if crowd_only and officials_up and not override: l = min(l, cfg["crowdOnlyMaxLevelOfficialsUp"])
    push = l == WARNING and (not crowd_only or not officials_up or override)
    return l, push

# ---------- (d) dial-back ----------
def delivered(severity, official, life_threat, cfg=CONFIG):
    """True = the alert still reaches the user after the dial-back filter (alerts.userMinSeverity)."""
    critical = official or life_threat or severity >= cfg["lifeThreatSev"]
    if critical and not cfg["allowDialBackSilenceCritical"]: return True
    return severity >= cfg["userMinSeverity"]
