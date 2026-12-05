import math, unittest
from storm_speed import *

def box(x0, x1, y0, y1): return [(x0, y0), (x1, y0), (x1, y1), (x0, y1)]

class Speed(unittest.TestCase):
    def test_recent_max_window(self):
        self.assertEqual(recent_max([(0, 50), (50, 30), (100, 35)], 100), 35)   # 50 is >60 min old
    def test_speed_used_max_and_avg(self):
        s, avg, f = speed_used(30, [(40, 45), (90, 30)], 100); self.assertEqual(s, 45); self.assertAlmostEqual(avg, 37.5); self.assertEqual(f, set())
    def test_implausible_flagged_kept(self):
        s, _, f = speed_used(180); self.assertEqual(s, 180); self.assertIn("implausible", f)
    def test_missing_assumed(self):
        s, _, f = speed_used(None); self.assertEqual(s, 60); self.assertEqual(f, {"missing", "assumed"})
    def test_stale_smooth(self):
        a = speed_used(40, data_age_min=30)[0]; b = speed_used(40, data_age_min=31)[0]; c = speed_used(40, data_age_min=60)[0]
        self.assertEqual(a, 40); self.assertLess(b - a, 1.0); self.assertAlmostEqual(c, 60)   # no 1.0x->1.5x jump

class Impact(unittest.TestCase):
    def test_radial(self):
        self.assertAlmostEqual(closing_speed(40, 90, 90), 40, 6); self.assertAlmostEqual(closing_speed(40, 30, 90), 20, 6)
        self.assertAlmostEqual(closing_speed(40, 90, 90, 30, 270), 70, 6); self.assertAlmostEqual(closing_speed(40, 270, 90), -40, 6)
        self.assertAlmostEqual(time_to_impact_min(30, 40), 45); self.assertIsNone(time_to_impact_min(30, -5))
    def test_outline_head_on(self):   # storm edge 30 mi west, moving east 40 mph
        t, sp, _ = outline_impact(box(-40, -30, -5, 5), vec(40, 90)); self.assertAlmostEqual(t, 45); self.assertAlmostEqual(sp, 40)
    def test_outline_sideways_line(self):   # tinkabot: 60-mi-wide line, 5 mi away, moving perpendicular to the nearest-point bearing
        self.assertIsNone(time_to_impact_min(5, closing_speed(40, 0, 90)))          # radial says never
        t, sp, miss = outline_impact(box(-30, 30, -10, -5), vec(40, 0)); self.assertAlmostEqual(t, 7.5)  # 60-mi line 5 mi south moving north
    def test_outline_true_sideways(self):   # nearest outline point due west (radial = 0) but the slanted body sweeps over the user
        poly = [(-5, 0), (-40, 0), (-40, -80), (30, -80), (30, -45), (-5, -10)]
        self.assertIsNone(time_to_impact_min(5, closing_speed(40, 0, 90)))
        t, _, _ = outline_impact(poly, vec(40, 0)); self.assertAlmostEqual(t, 22.5)
    def test_outline_crosswise_line_passing_over(self):   # line oriented along motion, offset, sweeps across user
        t, _, _ = outline_impact([(-20, -6), (-10, -6), (-10, 6), (-20, 6)], vec(30, 90)); self.assertAlmostEqual(t, 20)
    def test_outline_miss(self):
        t, _, miss = outline_impact(box(-40, -30, 10, 20), vec(40, 90)); self.assertIsNone(t); self.assertAlmostEqual(miss, 10)
    def test_outline_inside(self): self.assertEqual(outline_impact(box(-1, 1, -1, 1), vec(10, 0))[0], 0.0)
    def test_outline_user_driving_into_stationary(self):
        t, sp, _ = outline_impact(box(10, 20, -5, 5), (0, 0), user_v=vec(60, 90)); self.assertAlmostEqual(t, 10); self.assertAlmostEqual(sp, 60)

class Interval(unittest.TestCase):
    def test_far_normal(self): self.assertEqual(check_interval_min(150, 40), (15.0, False, set()))
    def test_mid(self): self.assertEqual(check_interval_min(75, 40), (7.5, False, set()))
    def test_fast_70(self):
        iv, f, w = check_interval_min(60*30/70, 70); self.assertTrue(f); self.assertAlmostEqual(iv, 120/70); self.assertEqual(w, set())
    def test_min_bound_warns(self):
        iv, f, w = check_interval_min(0.6, 100); self.assertEqual(iv, 1.0); self.assertIn("at_min_interval", w)
    def test_away(self): self.assertEqual(check_interval_min(None, None), (15.0, False, set()))
    def test_hysteresis(self):
        self.assertFalse(check_interval_min(50, 40, prev_fast=False)[1])   # not yet fast
        self.assertTrue(check_interval_min(50, 40, prev_fast=True)[1])     # stays fast until > 60
        self.assertFalse(check_interval_min(61, 40, prev_fast=True)[1])
    def test_max_bound_warns_in_fast(self):
        iv, f, w = check_interval_min(55, 0.1, prev_fast=True, cfg={**CONFIG, "checkK": 0.5}); self.assertEqual(iv, 15); self.assertIn("at_max_interval", w)
    def test_never_lengthen_stale(self):
        iv, f, w = check_interval_min(None, None, last_interval_min=3, stale=True); self.assertEqual(iv, 3); self.assertIn("held_while_stale", w)

class Radius(unittest.TestCase):
    def test_ex1_toward_parked(self):
        r, f, reach, fl = watch_radius_mi(40, 40, 3, 5, 3, half_width_mi=5)
        self.assertAlmostEqual(reach, 125); self.assertAlmostEqual(fl, 40*8/60 + 60); self.assertAlmostEqual(r, 125)
    def test_ex2_away_floor(self):
        r, f, reach, fl = watch_radius_mi(40, -40, 3, 5, 15); self.assertEqual(reach, 0); self.assertAlmostEqual(r, 40*20/60 + 60)
    def test_ex3_stationary_user_driving(self):
        r, f, reach, fl = watch_radius_mi(0, 60, 1, 5, 2, user_speed=60); self.assertAlmostEqual(r, 60); self.assertAlmostEqual(fl, 2)
    def test_no_fixed_minimum(self):
        self.assertEqual(watch_radius_mi(0, 0, 3, 5, 15)[0], 0); self.assertAlmostEqual(watch_radius_mi(30, 30, 0.25, 2, 3)[0], 7.5)
        self.assertNotIn("watchMinMi", CONFIG)
    def test_danger_label_not_cap(self):
        r, f, *_ = watch_radius_mi(50, 50, 4, 5, 15); self.assertAlmostEqual(r, 200); self.assertIn("danger", f)
        self.assertNotIn("danger", watch_radius_mi(50, 50, 3, 0, 0)[1])   # exactly 150 = not above
    def test_stale_widens_and_holds(self):
        s, _, f = speed_used(40, data_age_min=45)
        r, f2, *_ = watch_radius_mi(s, -40, 2, 45, 15, flags=f); self.assertIn("stale", f2); self.assertAlmostEqual(r, 50*1.0 + 0.5*50*2)
        self.assertEqual(watch_radius_mi(10, 10, 1, 45, 15, prev_radius_mi=90, flags={"stale"})[0], 90)
    def test_ease_down_on_fresh(self):
        r = watch_radius_mi(10, 10, 1, 0, 1, prev_radius_mi=200, minutes_since_prev=2)[0]; self.assertAlmostEqual(r, 180)   # not 10
        self.assertAlmostEqual(watch_radius_mi(10, 10, 1, 0, 1, prev_radius_mi=200, minutes_since_prev=30)[0], 10)
    def test_missing_assumed(self):
        s, _, f = speed_used(None); r, f2, *_ = watch_radius_mi(s, None, 3, 0, 15, flags=f); self.assertAlmostEqual(r, 180); self.assertIn("assumed", f2)

class Multi(unittest.TestCase):
    def test_worst_storm(self):
        w = worst_of([{"tti": 90, "interval": 9, "radius": 40, "fast": False, "warnings": set()},
                      {"tti": 30, "interval": 3, "radius": 20, "fast": True, "warnings": {"at_min_interval"}},
                      {"tti": None, "interval": 15, "radius": 70, "fast": False, "warnings": set()}])
        self.assertEqual((w["tti"], w["interval"], w["radius"], w["fast"]), (30, 3, 70, True)); self.assertIn("at_min_interval", w["warnings"])
    def test_route_timing(self):   # storm 20 mi west moving east 30 mph; route goes west
        e, c = route_timing([(0, 0, 0), (-10, 0, 10), (-40, 0, 40)], box(-30, -20, -5, 5), vec(30, 90))
        self.assertAlmostEqual(e, 20.0)                     # pt1 hit at 20 min; pt2 is behind the storm (never)
        self.assertEqual([i for i, *_ in c], [1])            # pt0: storm 40 min > user 0 + 15; pt1: 20 <= 25
        e2, c2 = route_timing([(0, 0, 60), (30, 0, 120)], box(-30, -20, -5, 5), vec(30, 90))
        self.assertAlmostEqual(e2, 40); self.assertEqual([i for i, *_ in c2], [0, 1])   # pt0 40<=75, pt1 100<=135
    def test_recalc(self):
        self.assertTrue(needs_recalc(5, 0)); self.assertTrue(needs_recalc(0, 330)); self.assertFalse(needs_recalc(4.9, 20))

class ReviewG(unittest.TestCase):   # tinkabot 2026-10-14 review G1-G6
    U = [(-20, -40), (20, -40), (20, -10), (5, -10), (5, -20), (-5, -20), (-5, -10), (-20, -10)]   # U, notch opens north
    def test_g1_outline_near_zero_speed(self):
        t, a, _ = outline_impact(box(-40, -30, -5, 5), vec(0.01, 90)); self.assertIsNone(t); self.assertEqual(a, 0.0)
    def test_g1_outline_just_above_eps(self):
        t, _, _ = outline_impact(box(-40, -30, -5, 5), vec(0.6, 90)); self.assertAlmostEqual(t, 3000)
    def test_g2_concave_notch(self):   # user above the notch; arms pass beside, notch floor hits at 20 mi -> 30 min
        t, sp, _ = outline_impact(self.U, vec(40, 0)); self.assertAlmostEqual(t, 30); self.assertAlmostEqual(sp, 40)
    def test_g2_concave_arm(self):     # user over an arm hits at 10 mi -> 15 min
        self.assertAlmostEqual(outline_impact(self.U, vec(40, 0), user_pt=(12, 0))[0], 15)
    def test_g2_concave_inside_notch_not_inside(self):
        self.assertAlmostEqual(outline_impact(self.U, vec(40, 0), user_pt=(0, -15))[0], 7.5)
    def test_g3_miss_approach_zero(self):
        t, a, _ = outline_impact(box(-40, -30, 10, 20), vec(40, 90)); self.assertIsNone(t); self.assertEqual(a, 0.0)
        r, _, reach, fl = watch_radius_mi(40, a, 3, 5, 15); self.assertEqual(reach, 0); self.assertAlmostEqual(r, fl)
    def test_g4_user_away_drops_term(self):
        a = watch_radius_mi(0, 0, 1, 0, 6, user_speed=60)[3]; self.assertAlmostEqual(a, 6)
        self.assertAlmostEqual(watch_radius_mi(0, 0, 1, 0, 6, user_speed=60, user_toward_storm_mph=-60)[3], 0)
        self.assertAlmostEqual(watch_radius_mi(0, 0, 1, 0, 6, user_speed=60, user_toward_storm_mph=20)[3], 6)
    def test_g5_invalid_outlines(self):
        for bad in ([], [(0, 0)], [(0, 0), (1, 1)], [(0, 0), (1, 0), (2, 0)], [(0, 0), (2, 2), (2, 0), (0, 2)],
                    [(0, 0), (float("nan"), 1), (1, 0)], None):
            if bad is not None: self.assertFalse(valid_outline(bad))
            t, a, src = storm_impact(bad, vec(40, 90), dist_to_edge_mi=30, bearing_storm_to_user_deg=90)
            self.assertEqual(src, "radial"); self.assertAlmostEqual(t, 45); self.assertAlmostEqual(a, 40)
        with self.assertRaises(ValueError): outline_impact([], vec(40, 90))
    def test_g5_valid_uses_outline_and_unknown(self):
        self.assertEqual(storm_impact(box(-40, -30, -5, 5), vec(40, 90))[2], "outline")
        self.assertEqual(storm_impact([], vec(40, 90)), (None, None, "unknown"))
    def test_g5_radial_away_zero_approach(self):
        t, a, _ = storm_impact(None, vec(40, 270), dist_to_edge_mi=30, bearing_storm_to_user_deg=90); self.assertIsNone(t); self.assertEqual(a, 0.0)
    def test_g6_worst_of_empty(self):
        w = worst_of([]); self.assertTrue(w["no_storm"]); self.assertIsNone(w["tti"]); self.assertEqual(w["radius"], 0.0)
        self.assertEqual(w["interval"], 15); self.assertFalse(w["fast"])


class ConeSeverity(unittest.TestCase):   # storm centre 10 mi west moving east 40 mph, half-width 5
    def c(self, user, **k): return cone(user, (-10, 0), vec(40, 90), 5, **k)
    def test_core_close_sev5(self):
        r = self.c((0, 0)); self.assertTrue(r["in_cone"] and r["core"]); self.assertAlmostEqual(r["tti"], 7.5); self.assertEqual(r["severity"], 5)
    def test_cone_edge_outside_core_drops(self):
        r = self.c((0, 9)); self.assertTrue(r["in_cone"]); self.assertFalse(r["core"]); self.assertEqual(r["severity"], 4)   # edge 5+0.5*10=10
    def test_outside_cone(self): self.assertEqual(self.c((0, 11))["severity"], 0)
    def test_behind_storm(self): self.assertEqual(self.c((-20, 0))["severity"], 0)
    def test_outrunning(self): self.assertEqual(self.c((0, 0), user_v=vec(50, 90))["severity"], 0)
    def test_far_sev1(self):
        r = cone((150, 0), (-10, 0), vec(40, 90), 5); self.assertEqual(r["severity"], 1)   # 155/40 h = 232 min
    def test_tti_override_and_stationary(self):
        self.assertEqual(self.c((0, 0), tti_min=50)["severity"], 3)
        self.assertEqual(cone((0, 0), (-10, 0), (0, 0), 5)["severity"], 0)
    def test_alert_rules(self):
        self.assertEqual(alert_decision(1, 1.0, True)[0], "none")
        self.assertEqual(alert_decision(2, 1.0, True)[0], "map_possible")                 # D51: map POSSIBLE only
        self.assertEqual(alert_decision(3, 0.5, True)[0], "push")
        self.assertEqual(alert_decision(5, 1.0, False)[0], "support")                    # officials up: crowd never pushes alone
        self.assertEqual(alert_decision(5, 0.9, False, officials_up=False)[0], "push")    # grid-down, trusted, life-threat
        self.assertEqual(alert_decision(4, 0.5, False, grid_down=True)[0], "support")     # score 2 < 3
        self.assertEqual(alert_decision(3, 1.0, False, grid_down=True)[0], "push")        # score 3
        self.assertAlmostEqual(alert_decision(4, 0.5, False)[1], 2.0)
        self.assertEqual(alert_decision(3, 1.0, True)[2], set())
    def test_high_threat_exception(self):   # Chris 9:07, officials up, crowd, trust 0
        ad = lambda **k: alert_decision(k.pop("sev", 4), 0.0, False, high_threat=True, **k)[0]
        self.assertEqual(ad(in_cone=True, closing_mph=30), "push")
        self.assertEqual(ad(in_cone=False, closing_mph=30), "support")
        self.assertEqual(ad(in_cone=True, closing_mph=-5), "support")
        self.assertEqual(ad(sev=3, in_cone=True, closing_mph=30), "support")
        self.assertEqual(alert_decision(5, 0.0, False, in_cone=True, closing_mph=30)[0], "support")   # not high-threat
        self.assertEqual(ad(track_known=False, dist_mi=1.5), "push")
        self.assertEqual(ad(track_known=False, dist_mi=3.0), "support")
        self.assertEqual(ad(track_known=False), "support")
        self.assertEqual(alert_decision(4, 0.0, False, cfg=dict(CONFIG, highThreatExceptionOn=False), high_threat=True, in_cone=True, closing_mph=30)[0], "support")
        a, _, w = alert_decision(3, 0.0, False, cfg=dict(CONFIG, highThreatMinSev=3), high_threat=True, in_cone=True, closing_mph=30)
        self.assertEqual(a, "push"); self.assertIn("high_threat_min_below_default", w)
    def test_min_warns_not_clamps(self):
        cfg = dict(CONFIG, pushMinSev=2); a, _, w = alert_decision(2, 1.0, True, cfg=cfg)
        self.assertEqual(a, "push"); self.assertIn("push_min_below_default", w); self.assertIn("push_min_not_above_possible", w)


if __name__ == "__main__": unittest.main()
