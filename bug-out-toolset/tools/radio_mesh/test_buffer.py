import os, random, tempfile, unittest
from mesh import Key, make, REPORT, SOS, MAP_DELTA, encode
from buffer import *

NOW = 1_800_000_000
def env(t=REPORT, size=20000, seed=0): return make(Key(), t, random.Random(seed).randbytes(size), "c", NOW)
def links(**over):
    d = {"BLE": Link("BLE", 512, 1, 80), "WIFI": Link("WIFI", 4096, 3, 20), "CELL": Link("CELL", 16384, 5, 300)}
    d.update(over); return d
def go(e, ls, cfg=BUF, until=900_000, sos=False):
    rx = Receiver(); sel = Selector(list(ls.values()), cfg); s = Sender(e, sel, rx, cfg, sos=sos); s.run(until); return s, rx, sel

class Tuning(unittest.TestCase):
    def test_tune1_chunk_is_min_of_64k_and_maxPayload(self):
        self.assertEqual(chunk_size(Link("BLE", 512, 1, 80)), 496)
        self.assertEqual(chunk_size(Link("CELL", 1 << 20, 5, 300)), 64 * 1024 - 16)
    def test_tune2_ack_timeout_per_radio_and_adaptive(self):
        s = Sender(env(size=10), Selector([]), Receiver())
        self.assertEqual(s.timeout(Link("WIFI", 4096, 3, 20)), 800); self.assertEqual(s.timeout(Link("CELL", 1, 5, 300)), 4000)
        self.assertEqual(s.timeout(Link("CELL", 1, 5, 2000)), 8000)          # slow cell: 4 x RTT wins
    def test_tune3_sos_bypasses_switch_gap(self):
        ls = {"WIFI": Link("WIFI", 4096, 3, 20), "CELL": Link("CELL", 16384, 5, 300)}
        sel = Selector(list(ls.values())); sel.tick(10_000); sel.cur = "WIFI"; sel.last_switch = 9_000
        ls["WIFI"].up_fn = lambda t: False; sel.tick(10_100)
        self.assertIsNone(sel.choose(10_100))                               # normal waits out the 15 s gap
        self.assertEqual(sel.choose(10_100, sos=True), "CELL")             # SOS goes now
    def test_warn_not_clamp(self):
        c = dict(BUF, minSwitchGapSec=60, sosBypassSwitchGap=False); self.assertIn("sos_may_wait_on_switch_gap", warnings(c))

class Drills(unittest.TestCase):
    def test_d1_30pct_loss_exactly_once(self):
        ls = links(WIFI=Link("WIFI", 4096, 3, 20, loss=0.3, rng=random.Random(9)))
        e = env(); s, rx, _ = go(e, {"WIFI": ls["WIFI"]})
        self.assertTrue(s.done); self.assertEqual(len(rx.delivered), 1); self.assertGreater(s.retx, 0)
    def test_d2_handoff_wifi_to_ble_rechunk(self):
        ls = links(WIFI=Link("WIFI", 4096, 3, 20, up_fn=lambda t: t < 6000)); ls.pop("CELL")
        ls["BLE"].cost = 4                                                  # make Wi-Fi the first choice
        e = env(size=300000); s, rx, sel = go(e, ls, dict(BUF, window=2))
        self.assertEqual(len(rx.delivered), 1); self.assertGreater(ls["BLE"].sent, 0); self.assertGreater(ls["WIFI"].sent, 0)
        self.assertEqual([r for _, r in sel.switches], ["WIFI", "BLE"])
    def test_d3_cross_radio_dedup(self):
        e = env(size=3000); rx = Receiver(); b = encode(e); tid = e["id"][:8]
        for size in (496, 4080):
            for off in range(0, len(b), size): rx.on_chunk(tid, off, len(b), b[off:off + size], NOW)
        self.assertEqual(len(rx.delivered), 1); self.assertIn("duplicate", rx.dropped)
    def test_d4_tampered_chunk_whole_drop(self):
        e = env(size=3000); rx = Receiver(); b = bytearray(encode(e)); b[600] ^= 1; tid = e["id"][:8]
        for off in range(0, len(b), 496): rx.on_chunk(tid, off, len(b), bytes(b[off:off + 496]), NOW)
        self.assertEqual(rx.delivered, []); self.assertTrue(rx.dropped)
    def test_d5_flap_penalty_and_gap(self):
        flap = Link("WIFI", 4096, 1, 400, up_fn=lambda t: (t // 5000) % 2 == 0)
        e = env(size=400000); s, rx, sel = go(e, {"WIFI": flap, "CELL": Link("CELL", 16384, 5, 3000)}, dict(BUF, window=1))
        self.assertGreater(sel.flap_until.get("WIFI", 0), 0); self.assertEqual(len(rx.delivered), 1)
        ts = [t for t, _ in sel.switches]; self.assertTrue(all(b - a >= 15000 for a, b in zip(ts, ts[1:])), ts)
    def test_d6_blip_ignored_dwell_and_probes(self):
        sel = Selector([Link("BLE", 512, 1, 80, up_fn=lambda t: 20_000 <= t < 23_000 or t >= 30_000), Link("WIFI", 4096, 3, 20)])
        for t in range(0, 6000, 100): sel.tick(t)
        self.assertEqual(sel.choose(6000), "WIFI")
        for t in range(6000, 23_100, 100): sel.tick(t); self.assertEqual(sel.choose(t), "WIFI")     # 3 s blip ignored
        for t in range(23_100, 95_000, 100): sel.tick(t)
        sel.probe["BLE"] = 2; self.assertEqual(sel.choose(95_000, in_transfer=True), "WIFI")      # not mid-transfer
        sel.probe["BLE"] = 1; self.assertEqual(sel.choose(95_000), "WIFI")                        # needs 2 probe acks
        sel.probe["BLE"] = 2; self.assertEqual(sel.choose(95_000), "BLE")                         # 65 s up + 2 probes
    def test_d7_persist_restart_resume(self):
        d = tempfile.mkdtemp(); path = os.path.join(d, "mesh.json"); e = env(size=20000)
        ls = {"WIFI": Link("WIFI", 4096, 3, 200)}; c = dict(BUF, window=1); rx = Receiver(); s = Sender(e, Selector(list(ls.values()), c), rx, c); s.run(6_000)
        got = sum(s.acked); self.assertTrue(0 < got < s.n); persist(path, s, rx)
        rx2 = Receiver(); s2 = Sender(e, Selector(list(ls.values())), rx2); restore(path, s2, rx2); self.assertEqual(sum(s2.acked), got)
        s2.run(); self.assertEqual(len(rx2.delivered), 1)
        rx2.on_chunk(e["id"][:8], 0, s.n, encode(e), NOW)   # full replay after restart
        self.assertEqual(len(rx2.delivered), 1); self.assertIn("duplicate", rx2.dropped)
        self.assertEqual([f for f in os.listdir(d) if f != "mesh.json"], [])   # atomic: no temp files left
    def test_d8_dead_end_demoted(self):
        dead = Link("BLE", 512, 1, 80, useful=False); good = Link("WIFI", 4096, 3, 20)
        e = env(size=5000); s, rx, sel = go(e, {"BLE": dead, "WIFI": good})
        self.assertEqual(len(rx.delivered), 1); self.assertIn("WIFI", [r for _, r in sel.switches])
    def test_d9_lora_off_by_default(self):
        lora = Link("LORA", 200, 0.5, 2000); wifi = Link("WIFI", 4096, 3, 20)
        e = env(size=150); s, rx, sel = go(e, {"LORA": lora, "WIFI": wifi}); self.assertEqual(lora.sent, 0)
        lora2 = Link("LORA", 200, 0.5, 2000); s, rx, sel = go(env(size=50, seed=3), {"LORA": lora2, "WIFI": Link("WIFI", 4096, 3, 20)}, dict(BUF, loraEnabled=True))
        self.assertGreater(lora2.sent, 0); self.assertEqual(len(rx.delivered), 1)
    def test_d10_sos_under_flap_bypasses_penalty(self):
        flap = Link("BLE", 512, 1, 80, up_fn=lambda t: (t // 5000) % 2 == 0)
        sel = Selector([flap]); sel.flap_until["BLE"] = 10 ** 9; sel.tick(0)
        self.assertIsNone(sel.choose(0)); self.assertEqual(sel.choose(0, sos=True), "BLE")
        e = env(SOS, size=400); rx = Receiver(); s = Sender(e, sel, rx); s.run(60_000); self.assertEqual(len(rx.delivered), 1)

if __name__ == "__main__": unittest.main()
