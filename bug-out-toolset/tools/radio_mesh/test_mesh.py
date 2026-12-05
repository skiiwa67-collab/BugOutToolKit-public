import unittest
from mesh import *

BIGBLE = dict(CONFIG, **{"payload.bleMaxMessageBytes": 10 ** 6})   # chunked BLE (CONFLICT-2 test setting)
def net(n, chain=True, radios=CHAIN, **k):
    N = Net(); nodes = [Node(chr(65 + i), N, **k) for i in range(n)]
    for i in range(n - 1):
        if chain: N.link(nodes[i], nodes[i + 1], radios)
    return N, nodes
def env(node, t=REPORT, payload=b"water out", **k): return make(node.key, t, payload, "c:32.7,-97.1|b:0", node.net.now, **k)
def ids(n): return [e["id"] for e in n.delivered]

class Envelope(unittest.TestCase):
    def setUp(self): self.N, (self.a,) = net(1)
    def test_roundtrip(self): self.assertIsNone(verify(env(self.a), self.N.now))
    def test_field_tamper(self):
        for k, v in (("payload", b"x"), ("cell", "c:0,0"), ("tier", "GUARD"), ("expires", 1)):
            e = env(self.a); e[k] = v; self.assertIn(verify(e, self.N.now), ("bad_signature", "id_mismatch"))
    def test_hops_raise_rejected(self):   # RT-1: relay sets hops_left above the signed max
        e = env(self.a); e["hops_left"] = e["max_hops"] + 1; self.assertEqual(verify(e, self.N.now), "hops_out_of_bounds")
    def test_signed_max_hops_tamper(self):
        e = env(self.a); e["max_hops"] = 3; self.assertEqual(verify(e, self.N.now), "bad_signature")
    def test_max_hops_above_class(self):
        self.assertEqual(verify(env(self.a, max_hops=9), self.N.now), "max_hops_above_class")
    def test_sos_prio_on_report_rejected(self):   # RT-2
        e = env(self.a); e["prio"] = 0; self.assertEqual(verify(e, self.N.now), "prio_mismatch")
    def test_expired_future_version(self):
        e = env(self.a); self.assertEqual(verify(e, e["expires"]), "expired"); self.assertIsNone(verify(e, e["expires"] - 1))
        f = make(self.a.key, REPORT, b"x", "c", self.N.now + 15 * 60 + 1); self.assertEqual(verify(f, self.N.now), "future")
        g = make(self.a.key, REPORT, b"x", "c", self.N.now + 15 * 60); self.assertIsNone(verify(g, self.N.now))
        e2 = env(self.a); e2["v"] = 2; self.assertEqual(verify(e2, self.N.now), "version")
    def test_id_must_match_content(self):   # RT-6: a signer can't pick someone else's id to suppress it
        e = env(self.a); other = env(self.a, payload=b"other")
        e["id"] = other["id"]; e["sig"] = self.a.key.sk.sign(signed_bytes(e)); self.assertEqual(verify(e, self.N.now), "id_mismatch")

class Relay(unittest.TestCase):
    def test_two_device_direct(self):
        N, (a, b) = net(2); a.send(env(a)); N.run([a, b]); self.assertEqual(len(b.delivered), 1)
    def test_three_hop_line(self):
        N, (a, b, c) = net(3); e = env(a); a.send(e); N.run([a, b, c])
        self.assertEqual(ids(c), [e["id"]]); self.assertEqual(c.delivered[0]["hops_left"], e["max_hops"] - 1)   # one relay (B) decremented
    def test_dedup_back_flow(self):   # C relays back to B: B drops duplicate, A gets it once
        N, (a, b, c) = net(3); e = env(a); a.send(e); N.run([a, b, c])
        self.assertEqual(ids(b).count(e["id"]), 1); self.assertTrue(any(w == "duplicate" for _, w in b.dropped))
    def test_ttl_edges(self):
        for mh in (0, 1, 2, 3):   # hops_left = relays allowed after the first hop: receivers = 1 + mh
            N, nodes = net(6); e = env(nodes[0], max_hops=mh); nodes[0].send(e); N.run(nodes)
            self.assertEqual(sum(1 for n in nodes[1:] if e["id"] in ids(n)), 1 + mh, mh)
    def test_time_ttl_expiry_in_transit(self):
        N, (a, b) = net(2); e = env(a); N.now = e["expires"]; a.send(e); N.run([a, b]); self.assertEqual(b.delivered, [])
    def test_replay_after_restart(self):
        N, (a, b) = net(2); e = env(a); a.send(e); N.run([a, b])
        b.seen = Seen.load(b.seen.dump()); a.send(e); N.run([a, b]); self.assertEqual(len(b.delivered), 1)
    def test_replay_across_cells_keeps_signed_cell(self):   # RT-5: replay in another area can't relabel the area
        N, (a, b) = net(2); e = env(a); e2 = dict(e); e2["cell"] = "c:40.0,-75.0|b:0"
        b.on_envelope(e2, N.now); self.assertEqual(b.delivered, []); b.on_envelope(e, N.now); self.assertEqual(b.delivered[0]["cell"], e["cell"])
    def test_seen_eviction_floor_blocks_replay(self):   # RT-4: storm fills the cache; evicted ids still can't replay
        cfg = dict(CONFIG, **{"seen.max": 50}); N = Net(); b = Node("B", N, cfg=cfg); a = Node("A", N, cfg=cfg)
        old = env(a); b.on_envelope(old, N.now)
        for i in range(60): N.now += 1; b.on_envelope(make(Key(), REPORT, bytes([i]), "c", N.now), N.now)
        self.assertNotIn(old["id"], b.seen.ids); b.on_envelope(old, N.now)
        self.assertEqual(sum(1 for x in b.delivered if x["id"] == old["id"]), 1); self.assertIn("replay_floor", [w for _, w in b.dropped])
    def test_priority_order(self):
        N, (a, b) = net(2); b.adapters["BLE"].up = b.adapters["WIFI"].up = b.adapters["CELL"].up = False
        for t in (MAP_DELTA, REPORT, CHECKIN_OK, SOS, ALERT_OFFICIAL_RELAY): a.on_envelope(env(a, t), N.now)
        order = [heapq.heappop(a.queue)[3]["type"] for _ in range(5)]
        self.assertEqual(order[0], SOS); self.assertEqual(order[1], ALERT_OFFICIAL_RELAY); self.assertEqual(order[-1], MAP_DELTA)
    def test_flood_rate_cap_sos_survives(self):
        N, (a, b) = net(2); flood = Key()
        for i in range(1000): b.on_envelope(make(flood, REPORT, i.to_bytes(2, "big"), f"c{i}", N.now), N.now)
        self.assertEqual(len(b.delivered), 6)
        b.on_envelope(env(a, SOS), N.now); self.assertEqual(b.delivered[-1]["type"], SOS)
    def test_sos_abuse_rate_per_key(self):   # RT-3
        N, (a, b) = net(2)
        for i in range(10): b.on_envelope(make(a.key, SOS, bytes([i]), "c", N.now), N.now)
        self.assertEqual(sum(1 for e in b.delivered if e["type"] == SOS), 3)
    def test_sos_rotating_keys_capped_per_link(self):   # RT-3: Sybil SOS through one link
        N, (a, b) = net(2)
        for i in range(50): b.on_envelope(make(Key(), SOS, bytes([i]), "c", N.now), N.now, link="L1")
        self.assertEqual(len(b.delivered), 10)
        b.known.add(a.key.pub); b.on_envelope(env(a, SOS), N.now, link="L1"); self.assertEqual(b.delivered[-1]["sender_pub"], a.key.pub)
    def test_battery_budget_exempts_life_threat(self):
        cfg = dict(CONFIG, **{"budget.relaysPerMin": {"normal": 2, "saver": 2, "griddown": 2}})
        N = Net(); b = Node("B", N, cfg=cfg)
        for i in range(5): b.on_envelope(make(Key(), REPORT, bytes([i]), "c", N.now), N.now)
        b.on_envelope(make(Key(), SOS, b"s", "c", N.now), N.now)
        self.assertEqual(len(b.queue), 3); self.assertEqual(heapq.heappop(b.queue)[3]["type"], SOS)
    def test_delivery_estimate(self):
        p, lat = delivery_estimate(3, "BLE"); self.assertAlmostEqual(p, (0.9 * 0.65) ** 3); self.assertEqual(lat, 6.0)
        self.assertGreater(delivery_estimate(3, prio=0)[0], p); self.assertGreater(delivery_estimate(3, paths=3)[0], p)
    def test_warn_not_clamp(self):
        cfg = dict(CONFIG, **{"seen.max": 100}); self.assertIn("seen.max_low_for_storms", warnings(cfg)); self.assertEqual(cfg["seen.max"], 100)

class Protocol(unittest.TestCase):
    def big(self, a): return env(a, MAP_DELTA, payload=os.urandom(3000))
    def test_chunks_fit_mtu(self):
        N, (a, b) = net(2, radios=("BLE",), cfg=BIGBLE); e = env(a, payload=os.urandom(1500)); a.send(e); N.run([a, b])
        self.assertEqual(ids(b), [e["id"]]); self.assertGreater(a.adapters["BLE"].sent, 3)
    def test_handoff_ble_to_wifi_mid_message(self):
        N, (a, b) = net(2, radios=("BLE", "WIFI"), cfg=BIGBLE); e = env(a, payload=os.urandom(2500))
        a.send(e, fail_after=("BLE", 2)); N.run([a, b])
        self.assertEqual(ids(b), [e["id"]]); self.assertEqual(a.adapters["BLE"].sent, 2); self.assertGreater(a.adapters["WIFI"].sent, 0)
        self.assertIsNone(verify(b.delivered[0], N.now))
    def test_same_message_two_radios_delivered_once(self):
        N, (a, b) = net(2, radios=("BLE", "WIFI")); e = env(a, SOS, payload=os.urandom(800)); a.send(e); N.run([a, b])
        self.assertGreater(a.adapters["BLE"].sent, 0); self.assertGreater(a.adapters["WIFI"].sent, 0)
        self.assertEqual(ids(b).count(e["id"]), 1)
    def test_tampered_chunk_drops_whole_message(self):
        N, (a, b) = net(2, radios=("BLE",), cfg=BIGBLE); e = env(a, payload=b"A" * 1200)
        orig = N.deliver
        def evil(peer, radio, frame):
            if b"414141" in frame: frame = frame.replace(b"414141", b"424242", 1)
            orig(peer, radio, frame)
        N.deliver = evil; a.send(e); N.run([a, b])
        self.assertEqual(b.delivered, []); self.assertTrue({"bad_signature", "id_mismatch"} & {w for _, w in b.dropped})
    def test_partial_reassembly_times_out(self):
        N, (a, b) = net(2, radios=("BLE",)); e = env(a, payload=os.urandom(1500))
        fr = frames(e, 512); b.on_frame("BLE", fr[0][1], N.now)
        b.expire_partials(N.now + 120); self.assertEqual(len(b.partial), 1)
        b.expire_partials(N.now + 121); self.assertEqual(b.partial, {}); self.assertIn("reassembly_timeout", [w for _, w in b.dropped])
        for _, f in fr[1:]: b.on_frame("BLE", f, N.now + 122)
        self.assertEqual(b.delivered, [])
    def test_no_user_choice_chain(self):
        N, (a, b) = net(2, radios=("WIFI", "CELL")); e = env(a); self.assertEqual(a.pick(e, 100), ["WIFI"])
        a.adapters["WIFI"].up = False; self.assertEqual(a.pick(e, 100), ["CELL"])
        self.assertEqual(a.pick(env(a, SOS), 100), ["CELL"])
        a.adapters["WIFI"].up = True; self.assertEqual(a.pick(env(a, SOS), 100), ["WIFI", "CELL"])
    def test_bulk_skips_ble(self):
        N, (a, b) = net(2); self.assertEqual(a.pick(self.big(a), 513), ["WIFI"]); self.assertEqual(a.pick(env(a), 512), ["BLE"])
    def test_no_radio_queues(self):
        N, (a, b) = net(2, radios=()); a.send(env(a)); self.assertEqual(len(a.queue), 1)

if __name__ == "__main__": unittest.main()

import sys, os as _os
sys.path.insert(0, _os.path.join(_os.path.dirname(__file__), "..", "storm_speed"))
from storm_speed import alert_decision

class Alignment(unittest.TestCase):
    def test_adapter_interface_names(self):
        N, (a,) = net(1)
        for ad in a.adapters.values():
            for m in ("isAvailable", "peersVisible", "cost", "maxPayload", "send", "onReceive"): self.assertTrue(hasattr(ad, m), m)
    def test_fast_chain_within_target(self):
        self.assertEqual(chain_time({"BLE": True}), ("BLE", 20)); self.assertEqual(chain_time({"WIFI": True}), ("WIFI", 60))
        self.assertEqual(chain_time({"CELL": True}), ("CELL", 75)); self.assertEqual(chain_time({}), ("WIFI_STORE_FORWARD", 75))
        self.assertLessEqual(chain_time({})[1], CONFIG["sel.targetSec"]); self.assertNotIn("sel.chain_over_target", warnings())
        self.assertIn("sel.chain_over_target", warnings(dict(CONFIG, **{"sel.windowSec": {"BLE": 60, "WIFI": 60, "CELL": 60}})))
    def test_rechecks_nonblocking_and_backoff(self):
        self.assertEqual(sorted(rechecks_due({"BLE": 0, "WIFI": 0, "CELL": 0}, 180)), ["BLE", "CELL"])
        self.assertEqual(rechecks_due({"BLE": 0, "WIFI": 0, "CELL": 0}, 180, battery_pct=10, charging=False), [])
        self.assertEqual(rechecks_due({"BLE": 0}, 360, battery_pct=10, charging=False)[0], "BLE")
    def test_cheapest_capable(self):
        N, (a, b) = net(2, radios=("WIFI", "CELL")); self.assertEqual(a.pick(env(a), 100), ["WIFI"])
        a.adapters["WIFI"].cost = 9; self.assertEqual(a.pick(env(a), 100), ["CELL"])
        a.adapters["WIFI"].cost = 5; self.assertEqual(a.pick(env(a), 100), ["WIFI"])     # tie -> tieOrder
    def test_climb_back_to_cheaper(self):
        N, (a, b) = net(2); a.adapters["BLE"].up = False; self.assertEqual(a.pick(env(a), 100), ["WIFI"])
        a.adapters["BLE"].up = True; self.assertEqual(a.pick(env(a), 100), ["BLE"])
    def test_parallel_uplink_with_peer_radio(self):
        N, (a, b) = net(2, radios=("BLE",)); e = env(a); b.on_envelope(e, N.now)
        self.assertEqual(b.uplink(False), 0); b.uplink(True); self.assertIn(e, b.uplinked)
        self.assertEqual(b.pick(env(b), 100), ["BLE"])        # peer transport unchanged while uplinking
    def test_unknown_sos_gridddown_x3(self):
        N, (a, b) = net(2); b.grid_down = True
        for i in range(50): b.on_envelope(make(Key(), SOS, bytes([i]), "c", N.now), N.now, link="L1")
        self.assertEqual(len(b.delivered), 30)
    def test_collapse_keeps_3_per_window(self):
        N, (a, b) = net(2)
        for i in range(5): b.on_envelope(make(a.key, ALERT_CROWD, bytes([i]), "c1", N.now), N.now)
        self.assertEqual(len(b.delivered), 3); self.assertEqual([w for _, w in b.dropped].count("collapsed"), 2)
        b.on_envelope(make(a.key, ALERT_CROWD, b"z", "c2", N.now), N.now); self.assertEqual(len(b.delivered), 4)   # other cell
        N.now += 600; b.on_envelope(make(a.key, ALERT_CROWD, b"y", "c1", N.now), N.now); self.assertEqual(len(b.delivered), 5)  # next bucket
    def test_collapse_never_applies_to_sos(self):
        N, (a, b) = net(2)
        for i in range(3): b.on_envelope(make(a.key, SOS, bytes([i]), "c1", N.now), N.now)
        self.assertEqual(len(b.delivered), 3)
    def test_sos_store_share_warns_never_evicts_sos(self):
        N = Net(); b = Node("B", N); b.store_max = 8
        for i in range(3): b._enqueue(make(Key(), SOS, bytes([i]), "c", N.now))
        self.assertIn("sos_store_share_exceeded", b.warn)
        for i in range(10): b._enqueue(make(Key(), REPORT, bytes([i]), "c", N.now))
        self.assertEqual(len(b.queue), 8); self.assertEqual(sum(1 for it in b.queue if it[3]["type"] == SOS), 3)

class AlertParity(unittest.TestCase):
    def setUp(self): self.N, (self.a,) = net(1)
    def src(self, t, **k): e = env(self.a, t); e.update(k); return tree_source(e)
    def test_crowd_mesh_never_pushes_alone_officials_up(self):
        s = self.src(ALERT_CROWD); self.assertFalse(s["official"])
        self.assertEqual(alert_decision(5, 1.0, s["official"], officials_up=True)[0], "support")
    def test_grid_down_crowd_can_push(self):
        self.assertEqual(alert_decision(5, 0.9, self.src(ALERT_CROWD)["official"], officials_up=False)[0], "push")
    def test_high_threat_exception(self):
        self.assertEqual(alert_decision(4, 0.0, False, officials_up=True, high_threat=True, in_cone=True, closing_mph=20)[0], "push")
    def test_official_relay_needs_feed_verification(self):   # RT-7
        self.assertFalse(self.src(ALERT_OFFICIAL_RELAY)["official"]); self.assertTrue(self.src(ALERT_OFFICIAL_RELAY, feed_verified=True)["official"])
    def test_guard_tier_crowd_is_still_crowd(self):
        self.assertFalse(self.src(ALERT_CROWD, tier="GUARD")["official"])
