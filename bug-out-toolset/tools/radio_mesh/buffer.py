"""Buffer layer reference (Perseus SPEC §3a-3c at f50a5f8, MESH-PLAN §9). Sits between the protocol core (mesh.py) and the
adapters. Discrete-time simulation (ms) with fake links; defensive, our own harness only.
Helios tuning changes vs Perseus defaults are marked [TUNE-n]; all are settings that warn, never clamp."""
import json, os, random, tempfile
from mesh import encode, decode, verify, Seen, CONFIG as MESH, SOS

BUF = {
    "chunkMaxKB": 64,                     # effective chunk = min(64 KB, adapter maxPayload) - header  [TUNE-1]
    "headerBytes": 16,
    # [TUNE-2] ack timeout per radio (floor) and adaptive: max(floor, rttMult x smoothed RTT)
    "ackTimeoutMs": {"BLE": 1500, "WIFI": 800, "CELL": 4000, "LORA": 30000}, "ackRttMult": 4,
    "chunkRetries": 4, "retryBackoff": 2, "window": 8,
    "downAfterMissedAcks": 3, "flapCount": 3, "flapWindowSec": 120, "flapPenaltySec": 180,
    "debounceSec": 5, "minSwitchGapSec": 15,
    "sosBypassSwitchGap": True,           # [TUNE-3] SOS may switch radios without waiting the 15 s gap
    "climbDwellSec": 60, "climbProbeAcks": 2, "climbAllowMidTransfer": False,
    "partialTtlMin": 60, "persistEveryChunks": 16,
    "reachWindowMin": 30, "reachNeutral": 0.5, "deadEndFails": 3, "demoteMin": 10,
    "loraEnabled": False,
}

def warnings(cfg=BUF):
    w = set()
    if cfg["chunkMaxKB"] * 1024 > 4 * 1024 * 1024: w.add("chunkMaxKB_high")
    if cfg["minSwitchGapSec"] > 30 and not cfg["sosBypassSwitchGap"]: w.add("sos_may_wait_on_switch_gap")
    if cfg["ackTimeoutMs"]["BLE"] < 500: w.add("ble_ack_timeout_low")
    return w

class Link:
    """Fake radio link between two buffers. up_fn(t_ms) -> bool; loss = chunk drop probability."""
    def __init__(self, name, maxPayload, cost, rtt_ms, up_fn=lambda t: True, loss=0.0, useful=True, rng=None):
        self.name, self.maxPayload, self.cost, self.rtt, self.up_fn, self.loss, self.useful = name, maxPayload, cost, rtt_ms, up_fn, loss, useful
        self.rng = rng or random.Random(1); self.sent = 0
    def up(self, t): return self.up_fn(t)

def chunk_size(link, cfg=BUF): return min(cfg["chunkMaxKB"] * 1024, link.maxPayload) - cfg["headerBytes"]

class Receiver:
    def __init__(self, cfg=MESH): self.cfg = cfg; self.partial = {}; self.delivered = []; self.dropped = []; self.seen = Seen(cfg); self.dup_bytes = 0
    def on_chunk(self, tid, off, total, data, now_s):
        p = self.partial.setdefault(tid, {"buf": bytearray(total), "cov": bytearray(total), "t0": now_s})
        for i in range(len(data)):
            if p["cov"][off + i]: self.dup_bytes += 1
        p["buf"][off:off + len(data)] = data; p["cov"][off:off + len(data)] = b"\x01" * len(data)
        if all(p["cov"]):
            blob = bytes(p["buf"]); del self.partial[tid]
            try: e = decode(blob)
            except Exception: self.dropped.append("malformed"); return
            why = verify(e, now_s, self.cfg) or self.seen.check_add(e)
            if why: self.dropped.append(why); return
            self.delivered.append(e)
    def expire(self, now_s, sos_expiry=None, cfg=BUF):
        for tid in [k for k, p in self.partial.items() if now_s - p["t0"] > cfg["partialTtlMin"] * 60]:
            del self.partial[tid]; self.dropped.append("partial_expired")

class Selector:
    """Radio choice with debounce, hysteresis, flap penalty, min switch gap, climb-down dwell + probe acks, Q1 reach, Q2 LoRa."""
    def __init__(self, links, cfg=BUF):
        self.links = {l.name: l for l in links}; self.cfg = cfg; self.cur = None; self.last_switch = -10 ** 9
        self.up_since = {}; self.drops = {n: [] for n in self.links}; self.flap_until = {}; self.probe = {}
        self.fails = {}; self.demoted_until = {}; self.switches = []; self.was_up = {}
    def tick(self, t):
        for n, l in self.links.items():
            u = l.up(t)
            if u and not self.was_up.get(n): self.up_since[n] = t
            if not u and self.was_up.get(n): self.mark_drop(n, t)
            self.was_up[n] = u
    def mark_drop(self, n, t):
        d = self.drops[n]; d.append(t); w = self.cfg["flapWindowSec"] * 1000
        while d and t - d[0] > w: d.pop(0)
        if len(d) >= self.cfg["flapCount"]: self.flap_until[n] = t + self.cfg["flapPenaltySec"] * 1000
        self.up_since[n] = t if self.links[n].up(t) else None; self.probe[n] = 0   # must re-debounce before reuse
        if self.up_since[n] is None: self.up_since.pop(n)
    def usable(self, n, t, sos=False):
        l = self.links[n]
        if n == "LORA" and not self.cfg["loraEnabled"]: return False
        if not l.up(t): return False
        if not sos and t < self.flap_until.get(n, -1): return False
        if not sos and (n not in self.up_since or t - self.up_since[n] < self.cfg["debounceSec"] * 1000): return False
        if not sos and t < self.demoted_until.get(n, -1): return False
        return True
    def score(self, n):   # Q1: cost / usefulness
        return self.links[n].cost / (1.0 if self.links[n].useful else self.cfg["reachNeutral"] / 10)
    def choose(self, t, sos=False, in_transfer=False):
        cand = sorted([n for n in self.links if self.usable(n, t, sos)], key=self.score)
        if not cand: return None
        best = cand[0]; cur_ok = self.cur in cand
        gap_ok = t - self.last_switch >= self.cfg["minSwitchGapSec"] * 1000 or (sos and self.cfg["sosBypassSwitchGap"])
        if cur_ok and best != self.cur:
            if self.score(best) < self.score(self.cur):          # climbing down to cheaper: dwell + probes, not mid-transfer
                dwell = t - self.up_since.get(best, t) >= self.cfg["climbDwellSec"] * 1000
                probes = self.probe.get(best, 0) >= self.cfg["climbProbeAcks"]
                if not (dwell and probes and gap_ok and (not in_transfer or self.cfg["climbAllowMidTransfer"])): return self.cur
            else: return self.cur                                # pricier only when current is down
        if best != self.cur:
            if self.cur is not None and cur_ok is False and not gap_ok: return None   # wait out the gap
            if self.cur is not None and not gap_ok: return self.cur
            self.cur = best; self.last_switch = t; self.switches.append((t, best))
        return self.cur
    def ack_fail(self, n, t):
        self.fails[n] = self.fails.get(n, 0) + 1
        if self.fails[n] >= self.cfg["deadEndFails"] and not self.links[n].useful:
            self.demoted_until[n] = t + self.cfg["demoteMin"] * 60000; self.fails[n] = 0

class Sender:
    def __init__(self, env, sel, rx, cfg=BUF, rng=None, sos=False):
        self.blob = encode(env); self.tid = env["id"][:8]; self.n = len(self.blob); self.sel = sel; self.rx = rx; self.cfg = cfg
        self.acked = bytearray(self.n); self.flight = []; self.rng = rng or random.Random(2); self.sos = sos or env["type"] == SOS
        self.missed = {}; self.srtt = {}; self.sent_chunks = 0; self.retx = 0; self.done = False; self.since_persist = 0
    def timeout(self, l):
        return max(self.cfg["ackTimeoutMs"].get(l.name, 2000), self.cfg["ackRttMult"] * self.srtt.get(l.name, l.rtt))
    def unacked_ranges(self, size):
        busy = set(); [busy.update(range(c["off"], c["off"] + c["len"])) for c in self.flight]
        off = 0
        while off < self.n:
            if self.acked[off] or off in busy: off += 1; continue
            end = off
            while end < self.n and end - off < size and not self.acked[end] and end not in busy: end += 1
            yield off, end - off; off = end
    def step(self, t):
        self.sel.tick(t)
        for c in list(self.flight):                                      # acks / timeouts
            l = self.sel.links[c["r"]]
            if c["ack_at"] is not None and t >= c["ack_at"]:
                self.acked[c["off"]:c["off"] + c["len"]] = b"\x01" * c["len"]; self.flight.remove(c); self.missed[c["r"]] = 0
                self.srtt[l.name] = 0.875 * self.srtt.get(l.name, l.rtt) + 0.125 * l.rtt; self.sel.probe[l.name] = self.sel.probe.get(l.name, 0) + 1
            elif t - c["sent"] >= self.timeout(l) * (self.cfg["retryBackoff"] ** (c["tries"] - 1)) or not l.up(t):
                self.flight.remove(c); self.missed[c["r"]] = self.missed.get(c["r"], 0) + 1; self.retx += 1   # back to buffer, never lost
                self.sel.ack_fail(c["r"], t)
                if self.missed[c["r"]] >= self.cfg["downAfterMissedAcks"]: self.sel.mark_drop(c["r"], t); self.missed[c["r"]] = 0
        if all(self.acked): self.done = True; return
        r = self.sel.choose(t, self.sos, in_transfer=any(self.acked))
        if r is None: return
        l = self.sel.links[r]; size = chunk_size(l, self.cfg)
        for off, ln in self.unacked_ranges(size):
            if len(self.flight) >= self.cfg["window"]: break
            l.sent += 1; self.sent_chunks += 1; self.since_persist += 1
            ok = l.up(t) and l.rng.random() >= l.loss and l.useful
            if ok: self.rx.on_chunk(self.tid, off, self.n, self.blob[off:off + ln], 1_800_000_000 + t // 1000)
            self.flight.append({"off": off, "len": ln, "sent": t, "tries": 1, "r": r, "ack_at": t + l.rtt if ok else None})
    def run(self, until_ms=600_000, dt=100):
        t = 0
        while t <= until_ms and not self.done: self.step(t); t += dt
        return t

# ---------- persistence (atomic write: temp then rename) ----------
def persist(path, sender, rx):
    st = {"acked": sender.acked.hex(), "tid": sender.tid.hex(), "seen": rx.seen.dump(),
          "partial": {k.hex(): {"buf": v["buf"].hex(), "cov": v["cov"].hex(), "t0": v["t0"]} for k, v in rx.partial.items()}}
    d = os.path.dirname(path); fd, tmp = tempfile.mkstemp(dir=d)
    with os.fdopen(fd, "w") as f: json.dump(st, f)
    os.replace(tmp, path)
def restore(path, sender, rx):
    st = json.load(open(path)); sender.acked = bytearray.fromhex(st["acked"]); rx.seen = Seen.load(st["seen"])
    rx.partial = {bytes.fromhex(k): {"buf": bytearray.fromhex(v["buf"]), "cov": bytearray.fromhex(v["cov"]), "t0": v["t0"]} for k, v in st["partial"].items()}
