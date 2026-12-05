package relay

import (
	"encoding/json"
	"errors"
	"os"
	"sync"
	"time"
)

// Bucket is a token bucket (per device msgs / bytes, global msgs).
type Bucket struct {
	rate, burst, tokens float64
	last                time.Time
}

func NewBucket(rate, burst float64, now time.Time) *Bucket {
	return &Bucket{rate: rate, burst: burst, tokens: burst, last: now}
}

func (b *Bucket) Take(n float64, now time.Time) bool {
	b.tokens += now.Sub(b.last).Seconds() * b.rate
	if b.tokens > b.burst {
		b.tokens = b.burst
	}
	b.last = now
	if b.tokens < n {
		return false
	}
	b.tokens -= n
	return true
}

// BlockEntry: only IPs that tripped a rule (Legal 10.4). Never normal users' IPs.
type BlockEntry struct {
	IP      string `json:"ip"`
	Reason  string `json:"reason"` // auth_fail | flood | ban_threshold | tunnel_auth_fail
	Strikes int    `json:"strikes"`
	BanTill int64  `json:"ban_till"` // unix ms; escalating temporary ban
	Expires int64  `json:"expires"`  // unix ms; entry auto-expires (<= 30 days after last trip)
}

// Defense tracks pre-ban failures in memory (short window, not persisted) and the persisted blocklist.
type Defense struct {
	mu       sync.Mutex
	cfg      Config
	now      func() time.Time
	pending  map[string][]int64 // ip -> recent failure times (ms), 10-minute window, memory only
	connRate map[string][]int64 // ip -> recent connection times (ms), 1-minute window, memory only
	block    map[string]*BlockEntry
	path     string
	OnTrip   func(reason string) // alert hook (never receives the IP)
}

func NewDefense(cfg Config, now func() time.Time) *Defense {
	return &Defense{cfg: cfg, now: now, pending: map[string][]int64{}, connRate: map[string][]int64{}, block: map[string]*BlockEntry{}, path: cfg.DataDir + "/blocklist.json"}
}

func window(l []int64, since int64) []int64 {
	k := l[:0]
	for _, t := range l {
		if t >= since {
			k = append(k, t)
		}
	}
	return k
}

// Banned reports whether the source is under an active temporary ban. Unknown IPs are never recorded here.
func (d *Defense) Banned(ip string) bool {
	d.mu.Lock()
	defer d.mu.Unlock()
	d.expireLocked()
	e := d.block[ip]
	return e != nil && e.BanTill > d.now().UnixMilli()
}

// ConnAllowed applies the per-IP connection-rate rule; exceeding it is a "flood" trip.
func (d *Defense) ConnAllowed(ip string) bool {
	d.mu.Lock()
	now := d.now().UnixMilli()
	l := append(window(d.connRate[ip], now-60_000), now)
	d.connRate[ip] = l
	over := len(l) > d.cfg.ConnPerMinPerIP
	d.mu.Unlock()
	if over {
		d.Trip(ip, "flood")
		return false
	}
	return true
}

// Fail records an auth failure; after FailsBeforeBan inside 10 minutes the IP is tripped (ban + blocklist).
func (d *Defense) Fail(ip string) {
	d.mu.Lock()
	now := d.now().UnixMilli()
	l := append(window(d.pending[ip], now-600_000), now)
	d.pending[ip] = l
	trip := len(l) >= d.cfg.FailsBeforeBan
	if trip {
		delete(d.pending, ip)
	}
	d.mu.Unlock()
	if trip {
		d.Trip(ip, "ban_threshold")
	}
}

// Trip adds/escalates a blocklist entry: ban = base * 2^(strikes-1), capped at BanMax; entry expires BlocklistTTL after the trip.
func (d *Defense) Trip(ip, reason string) time.Duration {
	d.mu.Lock()
	now := d.now()
	e := d.block[ip]
	if e == nil {
		e = &BlockEntry{IP: ip}
		d.block[ip] = e
	}
	e.Reason = reason
	e.Strikes++
	ban := d.cfg.BanBase.Duration
	for i := 1; i < e.Strikes && ban < d.cfg.BanMax.Duration; i++ {
		ban *= 2
	}
	if ban > d.cfg.BanMax.Duration {
		ban = d.cfg.BanMax.Duration
	}
	e.BanTill = now.Add(ban).UnixMilli()
	e.Expires = now.Add(d.cfg.BlocklistTTL.Duration).UnixMilli()
	hook := d.OnTrip
	d.mu.Unlock()
	if hook != nil {
		hook(reason)
	}
	return ban
}

func (d *Defense) expireLocked() {
	now := d.now().UnixMilli()
	for k, e := range d.block {
		if e.Expires <= now {
			delete(d.block, k)
		}
	}
	for k, l := range d.connRate {
		if l = window(l, now-60_000); len(l) == 0 {
			delete(d.connRate, k)
		} else {
			d.connRate[k] = l
		}
	}
	for k, l := range d.pending {
		if l = window(l, now-600_000); len(l) == 0 {
			delete(d.pending, k)
		} else {
			d.pending[k] = l
		}
	}
}

func (d *Defense) Expire() { d.mu.Lock(); d.expireLocked(); d.mu.Unlock() }

func (d *Defense) BlockCount() int { d.mu.Lock(); defer d.mu.Unlock(); return len(d.block) }

func (d *Defense) Save() error {
	d.mu.Lock()
	d.expireLocked()
	b, err := json.Marshal(d.block)
	d.mu.Unlock()
	if err != nil {
		return err
	}
	if err := os.WriteFile(d.path+".tmp", b, 0o600); err != nil {
		return err
	}
	return os.Rename(d.path+".tmp", d.path)
}

func (d *Defense) Load() error {
	b, err := os.ReadFile(d.path)
	if errors.Is(err, os.ErrNotExist) {
		return nil
	}
	if err != nil {
		return err
	}
	m := map[string]*BlockEntry{}
	if err := json.Unmarshal(b, &m); err != nil {
		return err
	}
	d.mu.Lock()
	d.block = m
	d.expireLocked()
	d.mu.Unlock()
	return nil
}
