"""Reference math for SPEC-storm-speed.md (Helios, rev 2 2026-10-14; folds in Chris's no-fixed-minimum radius
answer and tinkabot's 2026-10-14 review). Internal units: miles, mph, minutes; local flat frame x=east, y=north (mi).
Every default is a tunable starting value (CONFIG), never a hard rule. Clamps warn, they don't clip silently."""
import math

CONFIG = {
    "recentMaxWindowMin": 60,    # window for the recent-max storm speed
    "implausibleMph": 150.0,     # above this a reading is flagged suspect (kept, never used to shrink)
    "checkK": 0.10,              # interval = k * time-to-impact
    "fastCheckMi": 2.0,          # fast mode: check at least every time the storm closes this far
    "checkMinMin": 1.0,          # fastest check (warns when it binds)
    "checkMaxMin": 15.0,         # normal check interval (warns when it binds in fast mode)
    "fastModeEtaMin": 45.0,      # Chris (2): enter fast mode at TTI <= 45 min
    "fastExitExtraMin": 15.0,    # hysteresis: leave fast mode only when TTI > 45 + this
    "approachEpsMph": 0.5,       # radial fallback: closing speed below this = not approaching
    "headingErrDeg": 30.0,       # storm heading uncertainty (+/-): lateral spread = sin(err) x distance
    "dangerLabelMi": 150.0,      # label only, never a cap
    "staleAfterMin": 30.0,       # speed data older than this = stale
    "staleWidenPerHour": 1.0,    # stale: speed x (1 + this x hours past staleAfter); smooth, no step
    "missingSpeedMph": 60.0,     # no speed data: ASSUMED speed (UI must say "assumed")
    "easeDownPerMin": 0.05,      # fresh data: radius may shrink at most this fraction of prev per minute
    "recalcMovedMi": 5.0,
    "recalcHeadingDeg": 30.0,
    "routeMarginMin": 15.0,      # route point conflict if storm arrives before user ETA + this
    # cone + severity (rev 3, Ada's alert tree). All starting values.
    "coneSpreadDeg": 30.0,       # cone half-width grows by sin(this) x along-track distance
    "sevBandsMin": [(15.0, 5), (30.0, 4), (60.0, 3), (120.0, 2)],   # TTI <= t -> band; beyond the last -> 1
    "sevOutsideCoreDrop": 1,     # in the cone but outside the core (cross > half-width): band minus this (never below 1)
    "possibleSev": 2,            # D51: at/above = shown on the map as POSSIBLE only (no notification, no push); below = nothing
    "pushMinSev": 3,             # D51: at/above = notification + push (subject to source rules)
    "pushMinSevDefault": 3,
    # Chris 9:07: high-threat exception while officials are up (USER SETTINGS: checkbox + sliders)
    "highThreatExceptionOn": True,   # checkbox
    "highThreatMinSev": 4,           # slider; below 4 warns
    "noTrackRadiusMi": 2.0,          # slider: no heading AND no official/radar track -> push only within this distance      # pushMinSev below this WARNS (never clamps)
    "lifeThreatSev": 4,          # at/above = life-threatening
    "trustedMin": 0.8,           # reporter trust (0..1) at/above = trusted
    "crowdScorePushMin": 3.0,    # grid-down only: crowd score (sev x trust) at/above this pushes
}

def vec(speed, toward_deg):
    r = math.radians(toward_deg); return (speed * math.sin(r), speed * math.cos(r))

# ---------- speed ----------
def recent_max(samples, now_min, cfg=CONFIG):
    """samples: [(t_min, mph)]. Max over the window, ignoring None/NaN/negative."""
    w = [v for t, v in samples if v is not None and v == v and v >= 0 and now_min - t <= cfg["recentMaxWindowMin"]]
    return max(w) if w else None

def speed_used(current, samples=(), now_min=0.0, data_age_min=0.0, cfg=CONFIG):
    """Returns (mph, avg_mph, flags). max(current, recent max); stale -> smooth widening; missing -> assumed."""
    flags = set()
    if current is not None and (current != current or current < 0): current = None
    vals = [v for v in (current, recent_max(samples, now_min, cfg)) if v is not None]
    w = [v for t, v in samples if v is not None and v == v and v >= 0 and now_min - t <= cfg["recentMaxWindowMin"]]
    avg = sum(w) / len(w) if w else current
    if not vals: return cfg["missingSpeedMph"], None, {"missing", "assumed"}
    s = max(vals)
    if s > cfg["implausibleMph"]: flags.add("implausible")
    over = data_age_min - cfg["staleAfterMin"]
    if over > 0:
        s *= 1 + cfg["staleWidenPerHour"] * over / 60.0; flags.add("stale")
    return s, avg, flags

# ---------- closing speed / time to impact ----------
def closing_speed(storm_speed, storm_toward_deg, bearing_storm_to_user_deg, user_speed=0.0, user_toward_deg=0.0):
    """Radial fallback (no outline): storm velocity toward user + user velocity toward storm. >0 = closing."""
    ux, uy = vec(1.0, bearing_storm_to_user_deg)
    sx, sy = vec(storm_speed, storm_toward_deg); px, py = vec(user_speed, user_toward_deg)
    return (sx * ux + sy * uy) - (px * ux + py * uy)

def _inside(pt, poly):
    x, y = pt; c = False
    for i in range(len(poly)):
        (x1, y1), (x2, y2) = poly[i], poly[i - 1]
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1: c = not c
    return c

def _seg_dist(p, a, b):
    ax, ay = a; bx, by = b; px, py = p; dx, dy = bx - ax, by - ay
    L = dx * dx + dy * dy; t = 0 if L == 0 else max(0, min(1, ((px - ax) * dx + (py - ay) * dy) / L))
    return math.hypot(px - ax - t * dx, py - ay - t * dy)

def valid_outline(poly):
    """G5: >=3 finite vertices, nonzero area, no self-crossing edges. Otherwise callers use the radial path."""
    try: pts = [(float(x), float(y)) for x, y in poly]
    except (TypeError, ValueError): return False
    if len(pts) < 3 or any(not math.isfinite(c) for p in pts for c in p): return False
    area = sum(pts[i - 1][0] * pts[i][1] - pts[i][0] * pts[i - 1][1] for i in range(len(pts))) / 2
    if abs(area) < 1e-9: return False
    def cross(o, a, b): return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])
    n = len(pts)
    for i in range(n):
        a, b = pts[i - 1], pts[i]
        for j in range(i + 1, n):
            c, d = pts[j - 1], pts[j]
            if len({a, b, c, d}) < 4: continue          # adjacent edges share a vertex
            if cross(a, b, c) * cross(a, b, d) < 0 and cross(c, d, a) * cross(c, d, b) < 0: return False
    return True

def outline_impact(poly, storm_v, user_pt=(0.0, 0.0), user_v=(0.0, 0.0), cfg=CONFIG):
    """Closest approach of the storm OUTLINE (polygon, mi) moving at storm_v (mph vector) to a user moving at user_v.
    Returns (tti_min or None, approach_speed_mph, miss_mi). Works for storms passing sideways.
    G1: relative speed below approachEpsMph = not approaching (tti None). G3: approach is 0 on a miss/None.
    Raises ValueError on an invalid outline; use storm_impact() for automatic radial fallback (G5)."""
    if not valid_outline(poly): raise ValueError("invalid outline")
    if _inside(user_pt, poly): return 0.0, math.hypot(storm_v[0] - user_v[0], storm_v[1] - user_v[1]), 0.0
    rx, ry = user_v[0] - storm_v[0], user_v[1] - storm_v[1]          # user motion relative to storm
    sp = math.hypot(rx, ry)
    best = None
    if sp >= cfg["approachEpsMph"]:
        for i in range(len(poly)):
            (ax, ay), (bx, by) = poly[i - 1], poly[i]
            ex, ey = bx - ax, by - ay; den = rx * ey - ry * ex
            if abs(den) < 1e-12: continue
            qx, qy = ax - user_pt[0], ay - user_pt[1]
            t = (qx * ey - qy * ex) / den; u = (qx * ry - qy * rx) / den
            if t >= 0 and 0 <= u <= 1 and (best is None or t < best): best = t
    if best is not None: return 60.0 * best, sp, 0.0
    # miss: smallest distance between the relative path (ray) and the outline
    miss = min(_seg_dist(user_pt, poly[i - 1], poly[i]) for i in range(len(poly)))
    if sp > 1e-9:
        far = (user_pt[0] + rx * 1e3, user_pt[1] + ry * 1e3)
        miss = min([miss] + [_seg_dist(v, user_pt, far) for v in poly])
    return None, 0.0, miss

def storm_impact(poly, storm_v, user_pt=(0.0, 0.0), user_v=(0.0, 0.0), dist_to_edge_mi=None,
                 bearing_storm_to_user_deg=None, cfg=CONFIG):
    """Outline path when the outline is valid, else radial fallback (G5). Returns (tti, approach_mph, source).
    approach is 0 whenever tti is None (G3); None only if nothing is known (radial inputs missing)."""
    if poly is not None and valid_outline(poly):
        t, a, _ = outline_impact(poly, storm_v, user_pt, user_v, cfg); return t, a, "outline"
    if dist_to_edge_mi is None or bearing_storm_to_user_deg is None: return None, None, "unknown"
    s = math.hypot(*storm_v); st = math.degrees(math.atan2(storm_v[0], storm_v[1]))
    u = math.hypot(*user_v); ut = math.degrees(math.atan2(user_v[0], user_v[1]))
    vc = closing_speed(s, st, bearing_storm_to_user_deg, u, ut)
    t = time_to_impact_min(dist_to_edge_mi, vc, cfg)
    return t, (max(0.0, vc) if t is not None else 0.0), "radial"

def time_to_impact_min(dist_to_edge_mi, v_close, cfg=CONFIG):
    """Radial fallback when no outline is available."""
    if dist_to_edge_mi <= 0: return 0.0
    if v_close is None or v_close < cfg["approachEpsMph"]: return None
    return 60.0 * dist_to_edge_mi / v_close

# ---------- check interval ----------
def check_interval_min(tti_min, approach_mph, prev_fast=False, last_interval_min=None, stale=False, cfg=CONFIG):
    """Returns (interval_min, fast, warnings). Hysteresis on fast-mode exit; never lengthens while stale/missing;
    bounds warn when they bind."""
    warn = set()
    if tti_min is None:
        raw, fast = cfg["checkMaxMin"], False
    else:
        enter = tti_min <= cfg["fastModeEtaMin"]
        stay = prev_fast and tti_min <= cfg["fastModeEtaMin"] + cfg["fastExitExtraMin"]
        fast = enter or stay
        raw = cfg["checkK"] * tti_min
        if fast and approach_mph and approach_mph > 0: raw = min(raw, 60.0 * cfg["fastCheckMi"] / approach_mph)
    iv = raw
    if raw < cfg["checkMinMin"]: iv = cfg["checkMinMin"]; warn.add("at_min_interval")   # storm closing faster than settings allow
    if raw > cfg["checkMaxMin"]:
        iv = cfg["checkMaxMin"]
        if fast: warn.add("at_max_interval")
    if stale and last_interval_min is not None and iv > last_interval_min:
        iv = last_interval_min; warn.add("held_while_stale")
    return iv, fast, warn

# ---------- watch radius ----------
def watch_radius_mi(speed, approach_mph, horizon_h, data_age_min, interval_min, user_speed=0.0,
                    half_width_mi=0.0, prev_radius_mi=None, minutes_since_prev=0.0, flags=frozenset(), cfg=CONFIG,
                    user_toward_storm_mph=None):
    """Chris 2026-10-14: no fixed minimum.  speed = speed_used() output (already stale-widened);
    approach_mph = outline approach speed or radial closing speed (None = unknown -> assume head-on).
    G4: user_toward_storm_mph = signed user velocity component toward the storm; <= 0 (moving away) drops the
    user_speed*I term. None = direction unknown -> keep it (conservative).
    Returns (radius, flags, reach, floor)."""
    flags = set(flags)
    vc = speed if approach_mph is None else approach_mph
    reach = max(0.0, vc) * horizon_h + (half_width_mi or 0.0)
    floor = (speed * (data_age_min + interval_min) / 60.0 + (0.0 if user_toward_storm_mph is not None and user_toward_storm_mph <= 0 else user_speed) * interval_min / 60.0
             + math.sin(math.radians(cfg["headingErrDeg"])) * speed * horizon_h)
    r = max(reach, floor)
    if prev_radius_mi is not None:
        if flags & {"stale", "missing"}: r = max(r, prev_radius_mi)
        else: r = max(r, prev_radius_mi * max(0.0, 1 - cfg["easeDownPerMin"] * minutes_since_prev))
    if r > cfg["dangerLabelMi"]: flags.add("danger")
    return r, flags, reach, floor

# ---------- several storms / route ----------
def worst_of(results):
    """results: [{'tti','interval','radius','fast','warnings'}] per storm -> worst case."""
    if not results:   # G6: no storms -> safe 'no storm' result
        return {"tti": None, "interval": CONFIG["checkMaxMin"], "radius": 0.0, "fast": False,
                "warnings": set(), "no_storm": True}
    ttis = [r["tti"] for r in results if r["tti"] is not None]
    return {"tti": min(ttis) if ttis else None, "interval": min(r["interval"] for r in results),
            "radius": max(r["radius"] for r in results), "fast": any(r["fast"] for r in results),
            "warnings": set().union(*[r["warnings"] for r in results]), "no_storm": False}

def route_timing(route, poly, storm_v, cfg=CONFIG):
    """route: [(x, y, user_eta_min)]. Storm arrival at each (fixed) route point vs when the user is there.
    Returns (earliest_storm_arrival_min, conflicts=[(idx, storm_min, user_eta)])."""
    earliest, conflicts = None, []
    for i, (x, y, eta) in enumerate(route):
        t, _, _ = outline_impact(poly, storm_v, (x, y), cfg=cfg)
        if t is None: continue
        earliest = t if earliest is None else min(earliest, t)
        if t <= eta + cfg["routeMarginMin"]: conflicts.append((i, t, eta))
    return earliest, conflicts

def needs_recalc(moved_mi, heading_change_deg, cfg=CONFIG):
    h = abs((heading_change_deg + 180) % 360 - 180)
    return moved_mi >= cfg["recalcMovedMi"] or h >= cfg["recalcHeadingDeg"]


# ---------- cone + severity (rev 3) ----------
def cone(user_pt, storm_center, storm_v, half_width_mi, user_v=(0.0, 0.0), tti_min=None, cfg=CONFIG):
    """Is the user in the storm's forward cone, and how bad. Returns dict(in_cone, along, cross, closing, core, tti, severity).
    along = distance ahead of the storm centre on its track (mi, >0 = ahead); cross = distance off the track.
    In cone: ahead AND closing > 0 AND cross <= half_width + sin(coneSpreadDeg) x along. Otherwise severity 0.
    tti: pass the outline TTI if known; else (along - half_width)/closing."""
    sp = math.hypot(*storm_v)
    dx, dy = user_pt[0] - storm_center[0], user_pt[1] - storm_center[1]
    out = {"in_cone": False, "along": None, "cross": None, "closing": 0.0, "core": False, "tti": tti_min, "severity": 0}
    if sp < cfg["approachEpsMph"]: return out                                   # no track -> no cone (radius logic still applies)
    hx, hy = storm_v[0] / sp, storm_v[1] / sp
    along = dx * hx + dy * hy; cross = abs(dx * hy - dy * hx)
    closing = sp - (user_v[0] * hx + user_v[1] * hy)                            # along-track closing speed
    out.update(along=along, cross=cross, closing=closing)
    if along <= 0 or closing <= 0: return out                                   # behind the storm or outrunning it
    edge = half_width_mi + math.sin(math.radians(cfg["coneSpreadDeg"])) * along
    if cross > edge: return out
    core = cross <= half_width_mi
    t = tti_min if tti_min is not None else 60.0 * max(0.0, along - half_width_mi) / closing
    sev = 1
    for lim, band in cfg["sevBandsMin"]:
        if t <= lim: sev = band; break
    if not core: sev = max(1, sev - cfg["sevOutsideCoreDrop"])
    out.update(in_cone=True, core=core, tti=t, severity=sev)
    return out

def alert_decision(severity, trust, official, officials_up=True, grid_down=False, cfg=CONFIG,
                   high_threat=False, in_cone=False, closing_mph=0.0, track_known=True, dist_mi=None):
    """D51 + Chris 9:07. score = severity x trust. Returns (action, score, warnings);
    action: 'none' | 'map_possible' | 'support' | 'push'.
    - severity < possibleSev (2): none.  possibleSev..pushMinSev-1: map_possible (map POSSIBLE only, no notify/push).
    - severity >= pushMinSev: official -> push.
    - crowd while officials up (not grid-down): support only, EXCEPT high-threat (tornado, fire, threat to life/property)
      heading toward the recipient: any report, even trust 0, pushes by location when highThreatExceptionOn AND
      severity >= highThreatMinSev AND (track known: in_cone and closing > 0; no track from report, official or radar:
      dist_mi <= noTrackRadiusMi).  Caller supplies the official/radar track when the report has no heading.
    - grid-down: trusted + life-threatening -> push now; else push when score >= crowdScorePushMin; else support.
    Minimums warn, never clamp."""
    warn = set()
    if cfg["pushMinSev"] < cfg["pushMinSevDefault"]: warn.add("push_min_below_default")
    if cfg["pushMinSev"] <= cfg["possibleSev"]: warn.add("push_min_not_above_possible")
    if cfg["highThreatMinSev"] < 4: warn.add("high_threat_min_below_default")
    score = severity * max(0.0, min(1.0, trust))
    if severity < cfg["possibleSev"]: return "none", score, warn
    if severity < cfg["pushMinSev"]: return "map_possible", score, warn
    if official: return "push", score, warn
    if officials_up and not grid_down:
        if cfg["highThreatExceptionOn"] and high_threat and severity >= cfg["highThreatMinSev"]:
            if track_known and in_cone and closing_mph > 0: return "push", score, warn | {"high_threat_exception"}
            if not track_known and dist_mi is not None and dist_mi <= cfg["noTrackRadiusMi"]:
                return "push", score, warn | {"high_threat_exception", "no_track_radius"}
        return "support", score, warn
    if trust >= cfg["trustedMin"] and severity >= cfg["lifeThreatSev"]: return "push", score, warn
    return ("push" if score >= cfg["crowdScorePushMin"] else "support"), score, warn
