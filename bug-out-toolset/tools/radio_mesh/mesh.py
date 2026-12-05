"""Reference for docs/SPEC-mesh-protocol.md (Helios, 2026-10-14, branch radio-mesh). DEFENSIVE, civilian use; fake radios only.
Envelope fields follow Perseus SPEC-mesh-envelope-relay-v1 §1, plus the Helios red-team fixes marked [RT-n].
Every number is a setting in CONFIG (mesh.*); limits warn (see warnings()), never clamp."""
import hashlib, heapq, json, os, struct
from collections import OrderedDict, deque
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey, Ed25519PublicKey
from cryptography.hazmat.primitives import serialization
from cryptography.exceptions import InvalidSignature

SOS, ALERT_OFFICIAL_RELAY, ALERT_CROWD, CHECKIN_OK, REPORT, MAP_DELTA, OWN_DEVICE_SYNC = range(7)
PRIO = {SOS: 0, ALERT_OFFICIAL_RELAY: 1, ALERT_CROWD: 1, CHECKIN_OK: 2, REPORT: 3, MAP_DELTA: 4, OWN_DEVICE_SYNC: 2}
CLASS = {0: "sos", 1: "alert", 2: "checkin", 3: "report", 4: "bulk"}
TIERS = {"GUARD": 5, "FEMA": 4, "STATE": 3, "LOCAL": 2, "FAMILY": 1}   # existing five-tier model; rank = priority, not access

CONFIG = {
    "ttl.hops": {"sos": 12, "alert": 7, "checkin": 7, "report": 7, "bulk": 7},
    "ttl.timeH": {"sos": 24, "alert": 6, "checkin": 12, "report": 6, "bulk": 48},
    "clockSkewMin": 15, "seen.max": 20000,
    "seen.evictFloor": True,             # [RT-4] after evicting an id, reject envelopes created at/before the evicted one
    "rate.perHour": {"report": 6, "checkin": 12}, "rate.sosPer10Min": 3,
    "rate.unknownSosPerLinkPer10Min": 10, # [RT-3] rotating keys can't flood SOS through one link
    "gossip.p": 0.65, "gossip.dupThreshold": 3,
    "budget.relaysPerMin": {"normal": 60, "saver": 15, "griddown": 120},   # per-hop battery/rate budget; prio 0-1 exempt
    "store.max": 2000,
    "reassemblyTimeoutSec": 120,
    "chunkHeaderBytes": 16,          # 8-byte msg id prefix + u32 offset + u32 total
    "rate.unknownSosGridDownMult": 3,   # Chris-approved default: x3 in grid-down
    "collapse.keep": 3,                 # same sender+type+cell within one 10-min bucket: keep up to 3
    "collapse.bucketMin": 10,
    "store.sosMaxFrac": 0.25,           # SOS may use at most this share of the store; warns when exceeded (never evicts SOS early)
    "payload.bleMaxMessageBytes": 512,  # Perseus §3: bigger than one BLE GATT write skips BLE
    "sel.windowSec": {"BLE": 20, "WIFI": 40, "CELL": 15}, "sel.targetSec": 90,
    "sel.recheckSec": {"BLE": 120, "WIFI": 300, "CELL": 180}, "energy.lowBackoff": 3, "energy.lowPct": 20,
    "sel.tieOrder": ["BLE", "WIFI", "CELL"],
    "hopSuccess": 0.9, "hopLatencySec": {"BLE": 2.0, "WIFI": 1.0, "CELL": 0.5},
}

def warnings(cfg=CONFIG):
    w = set()
    if any(v > 32 for v in cfg["ttl.hops"].values()): w.add("ttl.hops_high")
    if cfg["ttl.hops"]["sos"] < max(cfg["ttl.hops"][k] for k in cfg["ttl.hops"] if k != "sos"): w.add("sos_hops_below_others")
    if cfg["seen.max"] < 5000: w.add("seen.max_low_for_storms")
    if sum(cfg["sel.windowSec"].values()) > cfg["sel.targetSec"]: w.add("sel.chain_over_target")
    if cfg["store.sosMaxFrac"] > 0.5: w.add("store.sosMaxFrac_high")
    if not 0 < cfg["gossip.p"] <= 1: w.add("gossip.p_out_of_range")
    return w

def cls(t): return CLASS[PRIO[t]]

# ---------- keys / envelope ----------
class Key:
    def __init__(self): self.sk = Ed25519PrivateKey.generate()
    @property
    def pub(self): return self.sk.public_key().public_bytes(serialization.Encoding.Raw, serialization.PublicFormat.Raw)

SIGNED = ("v", "id", "type", "prio", "max_hops", "created", "expires", "cell", "sender_pub", "enc", "nonce", "tier", "payload")

def calc_id(sender_pub, created, nonce, payload):
    return hashlib.sha256(sender_pub + str(created).encode() + nonce + hashlib.sha256(payload).digest()).digest()[:16]

def signed_bytes(e):
    d = {k: (e[k].hex() if isinstance(e[k], bytes) else e[k]) for k in SIGNED}
    return json.dumps(d, sort_keys=True, separators=(",", ":")).encode()

def make(key, mtype, payload, cell, now, tier="FAMILY", enc=0, cfg=CONFIG, max_hops=None):
    c = cls(mtype); nonce = os.urandom(8)
    e = {"v": 1, "type": mtype, "prio": PRIO[mtype], "created": int(now), "expires": int(now + cfg["ttl.timeH"][c] * 3600),
         "cell": cell, "sender_pub": key.pub, "enc": enc, "nonce": nonce, "tier": tier, "payload": payload,
         "max_hops": cfg["ttl.hops"][c] if max_hops is None else max_hops}       # [RT-1] max hops is SIGNED
    e["id"] = calc_id(key.pub, e["created"], nonce, payload)
    e["hops_left"] = e["max_hops"]                                             # mutable, unsigned, bounded by max_hops
    e["sig"] = key.sk.sign(signed_bytes(e))
    return e

def encode(e):
    d = {k: (v.hex() if isinstance(v, bytes) else v) for k, v in e.items()}; return json.dumps(d, sort_keys=True).encode()
def decode(b):
    d = json.loads(b)
    for k in ("id", "sender_pub", "nonce", "payload", "sig"): d[k] = bytes.fromhex(d[k])
    return d

def verify(e, now, cfg=CONFIG):
    """Returns None if OK, else the drop reason. Relays and endpoints run the same check."""
    try:
        if e.get("v") != 1: return "version"
        if e["type"] not in PRIO or e["prio"] != PRIO[e["type"]]: return "prio_mismatch"    # [RT-2] SOS prio only on SOS type
        if e["id"] != calc_id(e["sender_pub"], e["created"], e["nonce"], e["payload"]): return "id_mismatch"   # [RT-6]
        Ed25519PublicKey.from_public_bytes(e["sender_pub"]).verify(e["sig"], signed_bytes(e))
    except InvalidSignature: return "bad_signature"
    except (KeyError, ValueError, TypeError): return "malformed"
    c = cls(e["type"])
    if e["max_hops"] > cfg["ttl.hops"][c]: return "max_hops_above_class"
    if not 0 <= e["hops_left"] <= e["max_hops"]: return "hops_out_of_bounds"            # [RT-1] can't be raised past signed max
    if now >= e["expires"]: return "expired"
    if e["created"] > now + cfg["clockSkewMin"] * 60: return "future"
    if e["expires"] - e["created"] > cfg["ttl.timeH"][c] * 3600: return "expiry_above_class"
    if e["tier"] not in TIERS: return "tier"
    return None

# ---------- seen cache (dedup + replay) ----------
class Seen:
    """Bounded LRU of ids. [RT-4] When full, the oldest id is evicted and its created time raises a replay floor, so an
    evicted id can't be replayed (anything created at/before the floor is dropped; SOS exempt so a real late SOS survives)."""
    def __init__(self, cfg=CONFIG): self.cfg = cfg; self.ids = OrderedDict(); self.floor = -1; self.hops = {}
    def check_add(self, e):
        i = e["id"]
        if i in self.ids: return "duplicate"
        if self.cfg["seen.evictFloor"] and e["created"] <= self.floor and e["type"] != SOS: return "replay_floor"
        self.ids[i] = e["created"]
        while len(self.ids) > self.cfg["seen.max"]:
            _, c = self.ids.popitem(last=False); self.floor = max(self.floor, c)
        return None
    def dump(self): return json.dumps({"ids": [[k.hex(), v] for k, v in self.ids.items()], "floor": self.floor})
    @classmethod
    def load(cls_, s, cfg=CONFIG):
        o = cls_(cfg); d = json.loads(s); o.floor = d["floor"]
        for k, v in d["ids"]: o.ids[bytes.fromhex(k)] = v
        return o

# ---------- rate limits ----------
class Rate:
    def __init__(self, cfg=CONFIG): self.cfg = cfg; self.h = {}
    def allow(self, e, now, known=True, link=None, grid_down=False):
        c = cls(e["type"])
        if c == "sos":
            key, win, lim = ("sos", e["sender_pub"]), 600, self.cfg["rate.sosPer10Min"]
            if not known and link is not None and not self._ok(("usos", link), now, 600, self.cfg["rate.unknownSosPerLinkPer10Min"] * (self.cfg["rate.unknownSosGridDownMult"] if grid_down else 1)): return False
        elif c in self.cfg["rate.perHour"]: key, win, lim = (c, e["sender_pub"]), 3600, self.cfg["rate.perHour"][c]
        else: return True
        return self._ok(key, now, win, lim)
    def _ok(self, key, now, win, lim):
        q = self.h.setdefault(key, deque())
        while q and now - q[0] >= win: q.popleft()
        if len(q) >= lim: return False
        q.append(now); return True

# ---------- transports ----------
class Adapter:
    """MESH-PLAN §8 / Perseus §2b interface, identical for every radio. No routing or priority logic here.
    isAvailable(), peersVisible(), cost, maxPayload, send(frame, peer), onReceive(frame) -> protocol core.
    [CONFLICT-1] The docs say send(envelope, peer); here the protocol layer chunks envelopes, so adapters carry frames."""
    name = "?"; maxPayload = 0; cost = 0; range_ft = 0
    def __init__(self, node): self.node = node; self.up = True; self.links = set(); self.sent = 0
    def isAvailable(self): return self.up
    def peersVisible(self): return [p for p in self.links if self.up and p.adapters[self.name].up]
    def send(self, frame, peer):
        if not (self.up and peer in self.peersVisible()): return False
        assert len(frame) <= self.maxPayload, "frame above maxPayload"
        self.sent += 1; self.node.net.deliver(peer, self.name, frame); return True
    def onReceive(self, frame, now): self.node.on_frame(self.name, frame, now)
class FakeBLE(Adapter): name, maxPayload, cost, range_ft = "BLE", 512, 1, 300
class FakeWiFi(Adapter): name, maxPayload, cost, range_ft = "WIFI", 4096, 3, 600
class FakeCell(Adapter): name, maxPayload, cost, range_ft = "CELL", 16384, 5, 10 ** 7
CHAIN = ("BLE", "WIFI", "CELL")

# ---------- framing ----------
def frames(e, mtu, offset=0, cfg=CONFIG):
    """Byte-range chunks so a message can switch radios mid-way (each radio uses its own MTU)."""
    blob = encode(e); n = len(blob); step = mtu - cfg["chunkHeaderBytes"]; out = []
    for off in range(offset, n, step):
        hdr = e["id"][:8] + struct.pack(">II", off, n)
        out.append((off, hdr + blob[off:off + step]))
    return out

def parse_frame(f, cfg=CONFIG):
    o, n = struct.unpack(">II", f[8:16]); return f[:8], o, n, f[16:]

# ---------- node / protocol core ----------
class Node:
    def __init__(self, name, net, cfg=CONFIG, mode="normal", known=()):
        self.name, self.net, self.cfg, self.mode = name, net, cfg, mode
        self.key = Key(); self.known = set(known)
        self.adapters = {t.name: t(self) for t in (FakeBLE, FakeWiFi, FakeCell)}
        self.grid_down = False; self.uplinked = []; self.store_max = cfg["store.max"]; self.warn = set()
        self.seen, self.rate = Seen(cfg), Rate(cfg)
        self.partial = {}            # msg -> {"n", "got": {off: bytes}, "t0"}
        self.delivered = []; self.dropped = []; self.queue = []; self.relayed = deque()
    # radio selection: no user choice. Cheapest adapter (lowest cost) with a visible peer whose message limit fits.
    def fits(self, n, size):
        return size <= (self.cfg["payload.bleMaxMessageBytes"] if n == "BLE" else 10 ** 9)
    def candidates(self, size):
        order = self.cfg["sel.tieOrder"]
        c = [n for n in order if self.adapters[n].isAvailable() and self.adapters[n].peersVisible() and self.fits(n, size)]
        return sorted(c, key=lambda n: (self.adapters[n].cost, order.index(n)))
    def pick(self, e, size):
        c = self.candidates(size)
        if e["prio"] <= 1: return [n for n in self.cfg["sel.tieOrder"] if self.adapters[n].peersVisible()]   # life-threat: every radio
        return c[:1]
    def send(self, e, fail_after=None):
        """fail_after = (radio, k): radio goes down after k frames (handoff test)."""
        size = len(encode(e)); radios = self.pick(e, size); done = False
        if not radios: self._enqueue(e); return False
        for r in radios:
            off = 0; sent = 0
            while True:
                t = self.adapters[r]
                fr = frames(e, t.maxPayload, off, self.cfg)
                if not fr: done = True; break
                ok = True
                for o, f in fr:
                    if fail_after and fail_after[0] == r and sent >= fail_after[1]: t.up = False
                    if not all(t.send(f, p) for p in t.peersVisible()) or not t.peersVisible(): ok = False; off = o; break
                    sent += 1
                if ok: done = True; break
                nxt = [n for n in self.candidates(0) if n != r]
                if not nxt: self._enqueue(e); break
                r = nxt[0]                                                                        # handoff, same offsets
            if e["prio"] > 1: break
        return done
    def on_frame(self, radio, f, now):
        m, o, n, data = parse_frame(f, self.cfg)
        p = self.partial.setdefault(m, {"n": n, "buf": bytearray(n), "cov": bytearray(n), "t0": now})
        if p["n"] != n: self.dropped.append((m, "length_mismatch")); del self.partial[m]; return
        p["buf"][o:o + len(data)] = data; p["cov"][o:o + len(data)] = b"\x01" * len(data[: max(0, n - o)])
        if all(p["cov"]):                                   # every byte covered, from any mix of radios
            blob = bytes(p["buf"]); del self.partial[m]
            try: e = decode(blob)
            except Exception: self.dropped.append((m, "malformed")); return
            self.on_envelope(e, now, radio)
    def expire_partials(self, now):
        for m in [m for m, p in self.partial.items() if now - p["t0"] > self.cfg["reassemblyTimeoutSec"]]:
            del self.partial[m]; self.dropped.append((m, "reassembly_timeout"))
    def on_envelope(self, e, now, link=None):
        why = verify(e, now, self.cfg) or self.seen.check_add(e)
        if why: self.dropped.append((e.get("id"), why)); return
        if not self.rate.allow(e, now, e["sender_pub"] in self.known, link, self.grid_down):
            self.dropped.append((e["id"], "rate")); return
        if e["type"] != SOS:
            b = (e["sender_pub"], e["type"], e["cell"], e["created"] // (self.cfg["collapse.bucketMin"] * 60))
            self.buckets = getattr(self, "buckets", {}); self.buckets[b] = self.buckets.get(b, 0) + 1
            if self.buckets[b] > self.cfg["collapse.keep"]: self.dropped.append((e["id"], "collapsed")); return
        self.delivered.append(e)
        if e["hops_left"] > 0 and self._budget(e, now):
            f = dict(e); f["hops_left"] = e["hops_left"] - 1
            self._enqueue(f)
    def _enqueue(self, e):
        heapq.heappush(self.queue, (e["prio"], e["expires"], self.net.seq(), e))
        sos = sum(1 for it in self.queue if it[3]["type"] == SOS)
        if sos > self.cfg["store.sosMaxFrac"] * self.store_max: self.warn.add("sos_store_share_exceeded")   # warn, never evict SOS
        while len(self.queue) > self.store_max:                                   # evict lowest prio, oldest; SOS kept
            victims = [it for it in self.queue if it[3]["type"] != SOS]
            if not victims: break
            v = max(victims, key=lambda it: (it[0], -it[3]["created"])); self.queue.remove(v); heapq.heapify(self.queue)
            self.dropped.append((v[3]["id"], "store_evicted"))
    # parallel uplink: runs alongside whatever peer radio is in use
    def uplink(self, cell_reachable):
        if not cell_reachable: return 0
        n = 0
        for it in list(self.queue): self.uplinked.append(it[3]); n += 1
        self.uplinked += [e for e in self.delivered if e not in self.uplinked]
        return n
    def _budget(self, e, now):
        if e["prio"] <= 1: return True
        while self.relayed and now - self.relayed[0] >= 60: self.relayed.popleft()
        if len(self.relayed) >= self.cfg["budget.relaysPerMin"][self.mode]: return False
        self.relayed.append(now); return True
    def flush(self, limit=None):
        out = 0
        pending, self.queue = self.queue, []
        while pending and (limit is None or out < limit):
            e = heapq.heappop(pending)[3]; self.send(e); out += 1
        for it in pending: heapq.heappush(self.queue, it)

class Net:
    def __init__(self): self.now = 1_800_000_000; self._s = 0; self.inbox = []
    def seq(self): self._s += 1; return self._s
    def link(self, a, b, radios=CHAIN):
        for r in radios: a.adapters[r].links.add(b); b.adapters[r].links.add(a)
    def deliver(self, peer, radio, frame): self.inbox.append((peer, radio, frame))
    def run(self, nodes, rounds=20):
        for _ in range(rounds):
            box, self.inbox = self.inbox, []
            for p, r, f in box: p.adapters[r].onReceive(f, self.now)
            for n in nodes: n.flush()
            if not self.inbox and all(not n.queue for n in nodes): break

# ---------- delivery estimate ----------
def delivery_estimate(hops, radio="BLE", paths=1, cfg=CONFIG, prio=3):
    """P(delivery) over `paths` independent h-hop paths; latency = hops x per-hop latency."""
    p = cfg["hopSuccess"] * (1.0 if prio <= 1 else cfg["gossip.p"])
    one = p ** hops; return 1 - (1 - one) ** paths, hops * cfg["hopLatencySec"][radio]

# ---------- alert-rule parity: mesh items enter the SAME tree as internet items ----------
def tree_source(e):
    """Only official relays (native verification already passed upstream) count as official; everything else is crowd.
    Tier is advisory trust input, never a bypass. [RT-7] A mesh-relayed ALERT_OFFICIAL_RELAY must carry the original
    feed signature in its payload and be re-verified by the feed verifier; our envelope signature alone never makes it official."""
    return {"official": e["type"] == ALERT_OFFICIAL_RELAY and e.get("feed_verified", False), "tier": e["tier"]}


# ---------- fast fallback chain with non-blocking rechecks (Perseus §3, 5f7d7a5) ----------
def chain_time(found, cfg=CONFIG):
    """found: {"BLE": bool, "WIFI": bool, "CELL": bool}. Returns (radio or "WIFI_STORE_FORWARD", seconds to decide).
    One window per step; retries never block the chain."""
    t = 0
    for r in ("BLE", "WIFI", "CELL"):
        t += cfg["sel.windowSec"][r]
        if found.get(r): return r, t
    return "WIFI_STORE_FORWARD", t

def rechecks_due(last, now, battery_pct=100, charging=True, cfg=CONFIG):
    """Background recheck loop: which radios are due a recheck (backed off on low battery, not charging)."""
    k = cfg["energy.lowBackoff"] if battery_pct < cfg["energy.lowPct"] and not charging else 1
    return [r for r, iv in cfg["sel.recheckSec"].items() if now - last.get(r, -10 ** 9) >= iv * k]
