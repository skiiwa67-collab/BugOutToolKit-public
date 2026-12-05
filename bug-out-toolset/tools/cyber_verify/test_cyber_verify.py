import random, unittest
from cyber_verify import *

def C(**k): c = dict(CONFIG); c.update(k); return c
def crowd(trust, cell, t=0.0): return {"origin": CROWD, "trust": trust, "cell": cell, "t_min": t}

class A_Confidence(unittest.TestCase):
    def test_threshold_and_weights_exact(self):
        self.assertEqual(CONFIG["serviceDownConfidence"], 0.6)
        self.assertEqual(CONFIG["serviceWeights"], {"WATER": 1.0, "HOSPITAL": 1.0, "POWER": 0.9, "CELL": 0.8, "GAS": 0.7,
                         "FUEL": 0.6, "PAYMENTS": 0.5, "TRAFFIC_LIGHTS": 0.5, "INTERNET": 0.4})
    def test_at_threshold_is_down(self):
        self.assertTrue(is_down(0.6)); self.assertFalse(is_down(0.5999))
    def test_noisy_or_spread_met(self):
        r = [crowd(0.3, 1, 0), crowd(0.3, 2, 5), crowd(0.3, 3, 12)]
        self.assertAlmostEqual(confidence(r), 1 - 0.7 ** 3); self.assertTrue(is_down(confidence(r)))   # 0.657
        r2 = [crowd(0.3, 1, 0), crowd(0.3, 2, 12)]; self.assertAlmostEqual(confidence(r2), 0.51 * 0.8); self.assertFalse(is_down(confidence(r2)))   # 2 cells < 3
    def test_spread_modifier_not_gate(self):
        r = [crowd(0.9, 1, 0)]                       # one cell, no span: 0.9 x 0.8 = 0.72, still down
        self.assertAlmostEqual(confidence(r), 0.72); self.assertTrue(is_down(confidence(r)))
    def test_device_signal_weight(self):
        self.assertAlmostEqual(evidence({"origin": DEVICE, "trust": 1.0}), 0.3)
        self.assertEqual(evidence({"origin": OFFICIAL}), 1.0)
    def test_official_skips_spread(self):
        self.assertEqual(confidence([{"origin": UTILITY, "cell": 1, "t_min": 0}]), 1.0)
    def test_weights_must_not_scale_confidence(self):   # AMBIG-1: the multiply reading makes INTERNET unreachable
        r = [{"origin": OFFICIAL, "cell": 1, "t_min": 0}]
        self.assertFalse(is_down(confidence_if_weighted(r, INTERNET)))   # even an official notice -> never down: unsafe
        self.assertTrue(is_down(confidence(r)))
    def test_stack_score_uses_weights(self):
        self.assertAlmostEqual(stack_score({WATER, POWER, INTERNET}), 2.3)
    def test_out_of_range_warns_not_clamps(self):
        c = C(serviceDownConfidence=1.2); self.assertIn("serviceDownConfidence_out_of_range", warnings(c)); self.assertEqual(c["serviceDownConfidence"], 1.2)

class B_Windows(unittest.TestCase):
    def s(self, end, step=1.0, conf=0.7): return [(t * step, conf) for t in range(int(end / step) + 1)]
    def test_exactly_10_min_confirms(self): self.assertEqual(confirmed_at([(0, 0.7), (10, 0.7)]), 10)
    def test_just_under_10_not(self): self.assertIsNone(confirmed_at([(0, 0.7), (9.99, 0.7)]))
    def test_dip_restarts(self): self.assertIsNone(confirmed_at([(0, .7), (6, .7), (7, .5), (8, .7), (17.9, .7)]))
    def test_dip_then_full(self): self.assertEqual(confirmed_at([(0, .7), (7, .5), (8, .7), (18, .7)]), 18)
    def test_at_threshold_counts(self): self.assertEqual(confirmed_at([(0, 0.6), (10, 0.6)]), 10)
    def test_stack_at_6h_included(self): self.assertEqual(stacked({WATER: 0.0, POWER: 6.0}), {WATER, POWER})
    def test_stack_past_6h_excluded(self): self.assertEqual(stacked({WATER: 0.0, POWER: 6.01}), {POWER})
    def test_stack_just_under(self): self.assertEqual(stacked({WATER: 0.0, POWER: 5.99, CELL: 3}), {WATER, POWER, CELL})
    def test_sliding_from_latest_not_chain(self):   # Ada's chain stacks 0,5,10 h (span 10 h); spec slides from latest
        f = {WATER: 0.0, POWER: 5.0, CELL: 10.0}
        self.assertEqual(stacked(f), {POWER, CELL}); self.assertEqual(stacked_chain(f), {WATER, POWER, CELL})
    def test_empty(self): self.assertEqual(stacked({}), set())

class C_GridDownNeverStricter(unittest.TestCase):
    def test_property_random(self):
        rnd = random.Random(20261014); svcs = [WATER, POWER, HOSPITAL, E911, CELL, GAS, FUEL, PAYMENTS, TRAFFIC, INTERNET]
        origins_pool = [CROWD, OFFICIAL, UTILITY, DEVICE]
        for _ in range(20000):
            down = set(rnd.sample(svcs, rnd.randint(0, len(svcs))))
            org = set(rnd.sample(origins_pool, rnd.randint(0, 4)))
            cfg = C(cyberWatchAt=rnd.randint(1, 4), cyberWarningAt=rnd.randint(2, 6), loneCriticalLevel=rnd.choice([NONE, WATCH, WARNING]),
                    crowdOnlyMaxLevelOfficialsUp=rnd.choice([NONE, WATCH, WARNING]), criticalMinIndependentGroups=rnd.randint(1, 6))
            k = dict(crowd_groups=rnd.randint(0, 8), corroborated=rnd.random() < .3, override=rnd.random() < .2, cfg=cfg)
            up = level(down, org, True, **k); gd = level(down, org, False, **k)
            self.assertGreaterEqual(gd[0], up[0], (down, org, k)); self.assertGreaterEqual(gd[1], up[1], (down, org, k))
    def test_crowd_only_officials_up_caps_watch_no_push(self):
        self.assertEqual(level({WATER, POWER, CELL}, {CROWD}, True), (WATCH, False))
        self.assertEqual(level({WATER, POWER, CELL}, {CROWD}, False), (WARNING, True))
    def test_corroboration_lifts_cap(self):
        self.assertEqual(level({WATER, POWER, CELL}, {CROWD}, True, corroborated=True), (WARNING, True))
    def test_lone_critical(self): self.assertEqual(level({HOSPITAL}, {OFFICIAL}, True), (WATCH, False))

class D_DialBack(unittest.TestCase):
    def test_never_mutes_critical_when_off_random(self):
        rnd = random.Random(7)
        for _ in range(5000):
            cfg = C(userMinSeverity=rnd.randint(0, 6), allowDialBackSilenceCritical=False)
            sev = rnd.randint(0, 5); off = rnd.random() < .5; life = rnd.random() < .5
            if off or life or sev >= cfg["lifeThreatSev"]: self.assertTrue(delivered(sev, off, life, cfg))
    def test_noncritical_dialed_back(self): self.assertFalse(delivered(1, False, False, C(userMinSeverity=3)))
    def test_toggle_on_can_mute_and_warns(self):
        c = C(userMinSeverity=5, allowDialBackSilenceCritical=True)
        self.assertFalse(delivered(3, True, False, c)); self.assertIn("dialback_can_silence_critical", warnings(c))
    def test_default_off(self): self.assertFalse(CONFIG["allowDialBackSilenceCritical"])

if __name__ == "__main__": unittest.main()
