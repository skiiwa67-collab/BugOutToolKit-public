package relay

import (
	"bytes"
	"context"
	"crypto/ecdh"
	"crypto/ed25519"
	"crypto/rand"
	"encoding/binary"
	"encoding/hex"
	"encoding/json"
	"net"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

type clock struct{ t time.Time }

func (c *clock) now() time.Time { return c.t }

func testCfg(t *testing.T) Config {
	c := Defaults()
	c.Bind, c.Port, c.AllowLoopback, c.DataDir = "127.0.0.1", 1, true, t.TempDir()
	return c
}

func TestValidateRefusesWildcard(t *testing.T) {
	c := Defaults()
	for _, b := range []string{"", "0.0.0.0", "::", "nonsense"} {
		c.Bind = b
		if c.Validate() != ErrWildcard {
			t.Fatalf("bind %q accepted", b)
		}
	}
	c.Bind = "127.0.0.1"
	if c.Validate() == nil {
		t.Fatal("loopback without allow_loopback accepted")
	}
	c.Bind = "10.67.0.1"
	if err := c.Validate(); err != nil {
		t.Fatal(err)
	}
	c.BlocklistTTL.Duration = 31 * 24 * time.Hour
	if c.Validate() == nil {
		t.Fatal("blocklist > 30d accepted")
	}
}

func TestSignalTTLAndDeleteOnUse(t *testing.T) {
	ck := &clock{time.Unix(1000, 0)}
	s := NewStore(testCfg(t), ck.now)
	if _, err := s.PutSignal("aa", 0, []byte("x")); err != ErrPlaintext {
		t.Fatal("enc=0 accepted")
	}
	s.PutSignal("aa", 1, []byte("x"))
	if len(s.TakeSignals("aa")) != 1 || len(s.TakeSignals("aa")) != 0 {
		t.Fatal("not deleted on use")
	}
	s.PutSignal("aa", 1, []byte("y"))
	ck.t = ck.t.Add(61 * time.Second)
	if len(s.TakeSignals("aa")) != 0 {
		t.Fatal("signal outlived 60s")
	}
}

func TestBlobTTLAckCapsPersist(t *testing.T) {
	ck := &clock{time.Unix(1000, 0)}
	cfg := testCfg(t)
	cfg.MailboxMaxCount = 2
	s := NewStore(cfg, ck.now)
	id, _ := s.PutBlob("mb", 1, []byte("c1"))
	s.PutBlob("mb", 1, []byte("c2"))
	if _, err := s.PutBlob("mb", 1, []byte("c3")); err != ErrFull {
		t.Fatal("count cap")
	}
	if _, err := s.PutBlob("mb", 1, make([]byte, cfg.MaxFrame+1)); err != ErrTooBig {
		t.Fatal("size cap")
	}
	if s.Ack("other", id) {
		t.Fatal("foreign ack")
	}
	if !s.Ack("mb", id) || len(s.Fetch("mb", 10)) != 1 {
		t.Fatal("ack")
	}
	if err := s.Persist(); err != nil {
		t.Fatal(err)
	}
	raw, _ := os.ReadFile(cfg.DataDir + "/blobs.json")
	if bytes.Contains(raw, []byte(`"enc":0`)) {
		t.Fatal("plaintext persisted")
	}
	s2 := NewStore(cfg, ck.now)
	s2.Load()
	if len(s2.Fetch("mb", 10)) != 1 {
		t.Fatal("reload")
	}
	ck.t = ck.t.Add(72*time.Hour + time.Second)
	if len(s2.Fetch("mb", 10)) != 0 {
		t.Fatal("72h ttl")
	}
}

func TestEscalatingBanAndBlocklistExpiry(t *testing.T) {
	ck := &clock{time.Unix(1000, 0)}
	cfg := testCfg(t)
	d := NewDefense(cfg, ck.now)
	var trips []string
	d.OnTrip = func(r string) { trips = append(trips, r) }
	d.Fail("1.2.3.4")
	d.Fail("1.2.3.4")
	if d.Banned("1.2.3.4") || d.BlockCount() != 0 {
		t.Fatal("banned too early / normal IP stored")
	}
	d.Fail("1.2.3.4")
	if !d.Banned("1.2.3.4") || len(trips) != 1 {
		t.Fatal("not banned after threshold")
	}
	if b2 := d.Trip("1.2.3.4", "flood"); b2 != 2*cfg.BanBase.Duration {
		t.Fatalf("no escalation %v", b2)
	}
	for i := 0; i < 20; i++ {
		d.Trip("1.2.3.4", "flood")
	}
	ck.t = ck.t.Add(cfg.BanMax.Duration + time.Second)
	if d.Banned("1.2.3.4") {
		t.Fatal("ban not capped/expired")
	}
	d.Save()
	d2 := NewDefense(cfg, ck.now)
	d2.Load()
	if d2.BlockCount() != 1 {
		t.Fatal("blocklist persist")
	}
	ck.t = ck.t.Add(30*24*time.Hour + time.Second)
	d2.Expire()
	if d2.BlockCount() != 0 {
		t.Fatal("30d expiry")
	}
}

func TestBucket(t *testing.T) {
	n := time.Unix(0, 0)
	b := NewBucket(1, 2, n)
	if !b.Take(1, n) || !b.Take(1, n) || b.Take(1, n) {
		t.Fatal("burst")
	}
	if !b.Take(1, n.Add(time.Second)) {
		t.Fatal("refill")
	}
}

func TestGlobalIPv6Detect(t *testing.T) {
	mk := func(s string) net.Addr {
		_, n, _ := net.ParseCIDR(s)
		n.IP = net.ParseIP(strings.Split(s, "/")[0])
		return n
	}
	none := []net.Addr{mk("fe80::1/64"), mk("fd00::5/64"), mk("::1/128"), mk("10.0.0.2/24"), mk("2001:db8::1/64"), mk("2001:0:1::1/64"), mk("2002:abcd::1/48")}
	if len(GlobalIPv6(none)) != 0 {
		t.Fatal("non-global counted")
	}
	if len(GlobalIPv6(append(none, mk("2600:1700:abcd::10/64")))) != 1 {
		t.Fatal("global missed")
	}
}

func TestIntegrityRefusesDrift(t *testing.T) {
	dir := t.TempDir()
	bin := filepath.Join(dir, "bin")
	os.WriteFile(bin, []byte("v1"), 0o700)
	cfg := []byte(`{"bind":"10.67.0.1"}`)
	if CheckIntegrity(dir+"/pins.json", bin, cfg, Config{}) != ErrNoPins {
		t.Fatal("no pins")
	}
	WritePins(dir+"/pins.json", bin, cfg)
	if err := CheckIntegrity(dir+"/pins.json", bin, cfg, Config{}); err != nil {
		t.Fatal(err)
	}
	if CheckIntegrity(dir+"/pins.json", bin, []byte(`{"bind":"10.67.0.2"}`), Config{}) != ErrConfigDrift {
		t.Fatal("config drift")
	}
	os.WriteFile(bin, []byte("v2"), 0o700)
	if CheckIntegrity(dir+"/pins.json", bin, cfg, Config{}) != ErrBinaryDrift {
		t.Fatal("binary drift")
	}
	os.WriteFile(bin, []byte("v1"), 0o700)
	if CheckIntegrity(dir+"/pins.json", bin, cfg, Config{FirewallCheckCmd: []string{"echo", "rules"}, FirewallExpectSHA: "00"}) != ErrFirewallDrift {
		t.Fatal("firewall drift")
	}
}

func TestSealRoundTripAndOffFlag(t *testing.T) {
	k, _ := ecdh.X25519().GenerateKey(rand.Reader)
	s, _ := SealX25519(k.PublicKey().Bytes(), []byte("hi"), []byte{8})
	if p, err := OpenX25519(k, s, []byte{8}); err != nil || string(p) != "hi" {
		t.Fatal("seal")
	}
	s[50] ^= 1
	if _, err := OpenX25519(k, s, []byte{8}); err == nil {
		t.Fatal("tamper accepted")
	}
	pub, priv, _ := ed25519.GenerateKey(rand.Reader)
	var f OffFlag
	json.Unmarshal(MakeOffFlag(priv, true, 42), &f)
	if !f.Off || !ed25519.Verify(pub, FlagSigMsg(f.Off, f.TS), f.Sig) || ed25519.Verify(pub, FlagSigMsg(false, f.TS), f.Sig) {
		t.Fatal("flag sig")
	}
}

func TestReadFrameMalformed(t *testing.T) {
	cases := [][]byte{{}, {0, 0}, {0, 0, 0, 0}, {0xff, 0xff, 0xff, 0xff}, {0, 0, 0, 10, 1, 2}}
	for _, c := range cases {
		if _, err := ReadFrame(bytes.NewReader(c), 1024); err == nil {
			t.Fatalf("accepted %v", c)
		}
	}
	for i := 0; i < 2000; i++ { // random fuzz: must never panic
		b := make([]byte, 1+i%64)
		rand.Read(b)
		ReadFrame(bytes.NewReader(b), 1024)
		var r Req
		json.Unmarshal(b, &r)
	}
}

func TestLogNeverHasIPs(t *testing.T) {
	var c Counters
	c.AuthFail.Add(3)
	if strings.Contains(c.Line(), ".") {
		t.Fatal("dotted value in counters")
	}
	l := NewLog(t.TempDir(), 7, time.Now)
	l.Write("stats", c.Line())
	old := filepath.Join(l.dir, "relay-2000-01-01.log")
	os.WriteFile(old, []byte("x"), 0o600)
	l.Write("stats", "x")
	if _, err := os.Stat(old); err == nil {
		t.Fatal("old log not rotated")
	}
}

// ---- loopback integration ----

type rig struct {
	s      *Server
	addr   string
	pin    string
	cancel context.CancelFunc
	done   chan struct{}
}

func devKey() (ed25519.PublicKey, ed25519.PrivateKey) {
	p, k, _ := ed25519.GenerateKey(rand.Reader)
	return p, k
}

func startRig(t *testing.T, cfg Config, lines ...string) *rig {
	os.WriteFile(cfg.DataDir+"/allowlist.txt", []byte(strings.Join(lines, "\n")+"\n"), 0o600)
	allow, err := LoadAllowlist(cfg.DataDir)
	if err != nil {
		t.Fatal(err)
	}
	tl, pin, err := LoadOrCreateTLS(cfg.DataDir)
	if err != nil {
		t.Fatal(err)
	}
	rk, _ := LoadOrCreateRelayKey(cfg.DataDir)
	cfg.Port = freePort(t)
	s := NewServer(cfg, allow, tl, rk, nil)
	s.Pin, _ = hex.DecodeString(pin)
	a, err := s.Listen()
	if err != nil {
		t.Fatal(err)
	}
	ctx, cancel := context.WithCancel(context.Background())
	r := &rig{s: s, addr: a.String(), pin: pin, cancel: cancel, done: make(chan struct{})}
	go func() { s.Serve(ctx); close(r.done) }()
	t.Cleanup(func() { cancel(); <-r.done })
	return r
}

func freePort(t *testing.T) int {
	l, _ := net.Listen("tcp", "127.0.0.1:0")
	defer l.Close()
	return l.Addr().(*net.TCPAddr).Port
}

func line(p ed25519.PublicKey, x []byte, flags string) string {
	xs := "-"
	if x != nil {
		xs = hex.EncodeToString(x)
	}
	return hex.EncodeToString(p) + " " + xs + " - " + flags + " dev"
}

func TestLoopbackSignalingAndRelay(t *testing.T) {
	cfg := testCfg(t)
	ap, ak := devKey()
	bp, bk := devKey()
	r := startRig(t, cfg, line(ap, nil, "-"), line(bp, nil, "-"))
	a, err := Dial(r.addr, r.pin, ak, 3*time.Second)
	if err != nil {
		t.Fatal(err)
	}
	defer a.Close()
	b, err := Dial(r.addr, r.pin, bk, 3*time.Second)
	if err != nil {
		t.Fatal(err)
	}
	defer b.Close()
	// signaling: sealed offer, delete on use
	if res, _ := a.Do(Req{Op: "sig_put", To: Mailbox(bp), Enc: 1, Data: []byte("sealed-offer")}); !res.OK {
		t.Fatal("sig_put")
	}
	res, _ := b.Do(Req{Op: "sig_take"})
	if len(res.Blobs) != 1 || string(res.Blobs[0].Data) != "sealed-offer" {
		t.Fatal("sig_take")
	}
	if res, _ = b.Do(Req{Op: "sig_take"}); len(res.Blobs) != 0 {
		t.Fatal("signal not deleted on use")
	}
	// plaintext refused
	if res, _ = a.Do(Req{Op: "blob_put", To: Mailbox(bp), Enc: 0, Data: []byte("plain")}); res.OK {
		t.Fatal("enc=0 relayed")
	}
	// fallback blob, fetch, ack
	a.Do(Req{Op: "blob_put", To: Mailbox(bp), Enc: 1, Data: []byte("ct")})
	res, _ = b.Do(Req{Op: "blob_fetch"})
	if len(res.Blobs) != 1 {
		t.Fatal("fetch")
	}
	// A cannot read B's mailbox: fetch is always own mailbox
	if res2, _ := a.Do(Req{Op: "blob_fetch"}); len(res2.Blobs) != 0 {
		t.Fatal("cross-mailbox read")
	}
	b.Do(Req{Op: "blob_ack", ID: res.Blobs[0].ID})
	if res, _ = b.Do(Req{Op: "blob_fetch"}); len(res.Blobs) != 0 {
		t.Fatal("not deleted on ack")
	}
	// unknown op => silent close
	a.Do(Req{Op: "admin_shell"})
	if _, err := a.Do(Req{Op: "ping"}); err == nil {
		t.Fatal("unknown op did not close")
	}
}

func TestLoopbackUnknownKeySilentAndBanned(t *testing.T) {
	cfg := testCfg(t)
	ap, _ := devKey()
	r := startRig(t, cfg, line(ap, nil, "-"))
	_, xk := devKey()
	for i := 0; i < cfg.FailsBeforeBan; i++ {
		if _, err := Dial(r.addr, r.pin, xk, 2*time.Second); err == nil {
			t.Fatal("unknown key accepted")
		}
	}
	time.Sleep(50 * time.Millisecond)
	if !r.s.Def.Banned("127.0.0.1") {
		t.Fatal("not banned")
	}
	raw, _ := os.ReadFile(cfg.DataDir + "/alerts.log")
	if bytes.Contains(raw, []byte("127.0.0.1")) {
		t.Fatal("IP in alert file")
	}
}

func TestLoopbackForgedAuthRevokesAndAlertsAdmin(t *testing.T) {
	cfg := testCfg(t)
	cfg.FailsBeforeBan = 100
	adminPub, adminKey := devKey()
	xk, _ := ecdh.X25519().GenerateKey(rand.Reader)
	vp, vk := devKey()
	r := startRig(t, cfg, line(adminPub, xk.PublicKey().Bytes(), "admin"), line(vp, nil, "-"))
	// Victim's pub presented, wrong key signs => tunnel auth fail
	_, wrong := devKey()
	forged := ed25519.NewKeyFromSeed(wrong.Seed())
	fake := append(ed25519.PrivateKey{}, forged...)
	copy(fake[32:], vp) // claim victim pub, sign with a different seed
	if _, err := Dial(r.addr, r.pin, fake, 2*time.Second); err == nil {
		t.Fatal("forged auth accepted")
	}
	time.Sleep(50 * time.Millisecond)
	if r.s.Allow.Get(hex.EncodeToString(vp)) != nil {
		t.Fatal("key not auto-revoked")
	}
	if _, err := Dial(r.addr, r.pin, vk, 2*time.Second); err == nil {
		t.Fatal("revoked key still connects")
	}
	r.s.Def.mu.Lock()
	delete(r.s.Def.block, "127.0.0.1")
	r.s.Def.mu.Unlock()
	ad, err := Dial(r.addr, r.pin, adminKey, 2*time.Second)
	if err != nil {
		t.Fatal(err)
	}
	defer ad.Close()
	res, _ := ad.Do(Req{Op: "blob_fetch"})
	if len(res.Blobs) == 0 {
		t.Fatal("no ALERT_SECURITY for admin")
	}
	bl := res.Blobs[0].Data
	sig, sealed := bl[:64], bl[64:]
	if !ed25519.Verify(r.s.RelayKey.Public().(ed25519.PublicKey), AlertSigMsg(Mailbox(adminPub), sealed), sig) {
		t.Fatal("alert sig")
	}
	pt, err := OpenX25519(xk, sealed, []byte{MsgTypeAlertSecurity})
	var body AlertBody
	if err != nil || json.Unmarshal(pt, &body) != nil || body.Type != 8 {
		t.Fatal("alert open")
	}
	if bytes.Contains(pt, []byte("127.0.0.1")) {
		t.Fatal("IP in alert")
	}
}

func TestLoopbackRateLimitAndOversize(t *testing.T) {
	cfg := testCfg(t)
	cfg.MsgBurst, cfg.MsgPerSec = 3, 0.001
	ap, ak := devKey()
	r := startRig(t, cfg, line(ap, nil, "-"))
	a, err := Dial(r.addr, r.pin, ak, 2*time.Second)
	if err != nil {
		t.Fatal(err)
	}
	limited := false
	for i := 0; i < 6; i++ {
		res, _ := a.Do(Req{Op: "ping"})
		if res != nil && res.Err == "rate" {
			limited = true
		}
	}
	if !limited {
		t.Fatal("no rate limit")
	}
	a.Close()
	// oversize frame header => silent close
	b, _ := Dial(r.addr, r.pin, ak, 2*time.Second)
	var h [4]byte
	binary.BigEndian.PutUint32(h[:], 1<<30)
	b.RawConn().Write(h[:])
	if _, err := b.read(); err == nil {
		t.Fatal("oversize not closed")
	}
}

func TestLoopbackHandshakeTimeoutSlowloris(t *testing.T) {
	cfg := testCfg(t)
	cfg.HandshakeTimeout.Duration = 300 * time.Millisecond
	ap, _ := devKey()
	r := startRig(t, cfg, line(ap, nil, "-"))
	c, _ := net.Dial("tcp", r.addr)
	defer c.Close()
	c.SetReadDeadline(time.Now().Add(2 * time.Second))
	start := time.Now()
	buf := make([]byte, 1)
	_, err := c.Read(buf)
	if err == nil || time.Since(start) > 1500*time.Millisecond {
		t.Fatal("slowloris not closed quickly")
	}
}
