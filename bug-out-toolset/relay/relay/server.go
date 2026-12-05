package relay

import (
	"bufio"
	"context"
	"crypto/ed25519"
	"crypto/rand"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"crypto/x509/pkix"
	"encoding/binary"
	"encoding/hex"
	"encoding/json"
	"encoding/pem"
	"errors"
	"io"
	"math/big"
	"net"
	"os"
	"strings"
	"sync"
	"time"
)

const AuthContext = "btk-relay-auth-v1"

// Frame: u32 big-endian length + JSON object. Length > max => silent close.
func ReadFrame(r io.Reader, max int) ([]byte, error) {
	var h [4]byte
	if _, err := io.ReadFull(r, h[:]); err != nil {
		return nil, err
	}
	n := binary.BigEndian.Uint32(h[:])
	if n == 0 || int64(n) > int64(max) {
		return nil, ErrTooBig
	}
	b := make([]byte, n)
	_, err := io.ReadFull(r, b)
	return b, err
}

func WriteFrame(w io.Writer, v any) error {
	b, err := json.Marshal(v)
	if err != nil {
		return err
	}
	var h [4]byte
	binary.BigEndian.PutUint32(h[:], uint32(len(b)))
	_, err = w.Write(append(h[:], b...))
	return err
}

type Req struct {
	Op   string `json:"op"`
	Pub  string `json:"pub,omitempty"`
	Sig  []byte `json:"sig,omitempty"`
	To   string `json:"to,omitempty"`
	Enc  int    `json:"enc,omitempty"`
	Data []byte `json:"data,omitempty"`
	ID   string `json:"id,omitempty"`
	Max  int    `json:"max,omitempty"`
}

type Resp struct {
	OK       bool   `json:"ok"`
	Err      string `json:"err,omitempty"`
	Nonce    []byte `json:"nonce,omitempty"`
	ID       string `json:"id,omitempty"`
	Blobs    []Blob `json:"blobs,omitempty"`
	Endpoint string `json:"endpoint,omitempty"`
	Flag     []byte `json:"flag,omitempty"`
}

type Server struct {
	Cfg      Config
	Allow    *Allowlist
	Store    *Store
	Def      *Defense
	Alert    *Alerter
	Log      *Log
	C        Counters
	RelayKey ed25519.PrivateKey
	TLS      *tls.Config
	Pin      []byte // sha256(SPKI) of the relay cert
	Now      func() time.Time

	mu        sync.Mutex
	conns     int
	perIP     map[string]int
	global    *Bucket
	ln        net.Listener
	wg        sync.WaitGroup
	floodHits int
}

func NewServer(cfg Config, allow *Allowlist, tlsCfg *tls.Config, key ed25519.PrivateKey, now func() time.Time) *Server {
	if now == nil {
		now = time.Now
	}
	s := &Server{Cfg: cfg, Allow: allow, TLS: tlsCfg, RelayKey: key, Now: now, perIP: map[string]int{}}
	s.Store = NewStore(cfg, now)
	s.Def = NewDefense(cfg, now)
	s.Log = NewLog(cfg.DataDir+"/logs", cfg.LogKeepDays, now)
	s.Alert = NewAlerter(cfg.DataDir, key, allow, s.Store, now)
	s.Def.OnTrip = func(reason string) {
		s.C.Banned.Add(0)
		if reason == "flood" {
			s.mu.Lock()
			s.floodHits++
			hit := s.floodHits%cfg.FloodAlertHits == 0
			s.mu.Unlock()
			if hit {
				s.Alert.Raise("flood")
			}
			return
		}
		s.Alert.Raise(reason)
	}
	s.global = NewBucket(cfg.GlobalMsgPerSec, cfg.GlobalMsgPerSec*2, now())
	return s
}

func hostOnly(a net.Addr) string {
	h, _, err := net.SplitHostPort(a.String())
	if err != nil {
		return a.String()
	}
	return h
}

// Listen binds ONLY to cfg.Bind (validated non-wildcard).
func (s *Server) Listen() (net.Addr, error) {
	if err := s.Cfg.Validate(); err != nil {
		return nil, err
	}
	ln, err := net.Listen("tcp", net.JoinHostPort(s.Cfg.Bind, itoa(s.Cfg.Port)))
	if err != nil {
		return nil, err
	}
	s.ln = tls.NewListener(ln, s.TLS)
	return ln.Addr(), nil
}

func itoa(i int) string { return big.NewInt(int64(i)).String() }

func (s *Server) Serve(ctx context.Context) error {
	go s.housekeeping(ctx)
	go func() { <-ctx.Done(); s.ln.Close() }()
	for {
		c, err := s.ln.Accept()
		if err != nil {
			if ctx.Err() != nil {
				s.wg.Wait()
				s.Store.Persist()
				s.Def.Save()
				return nil
			}
			continue
		}
		ip := hostOnly(c.RemoteAddr())
		if s.Def.Banned(ip) {
			s.C.Banned.Add(1)
			c.Close() // silent
			continue
		}
		if !s.Def.ConnAllowed(ip) {
			s.C.RateHits.Add(1)
			c.Close()
			continue
		}
		s.mu.Lock()
		if s.conns >= s.Cfg.MaxConns || s.perIP[ip] >= s.Cfg.MaxConnsPerIP {
			s.mu.Unlock()
			s.C.RateHits.Add(1)
			c.Close()
			continue
		}
		s.conns++
		s.perIP[ip]++
		s.mu.Unlock()
		s.C.Conns.Add(1)
		s.wg.Add(1)
		go func() {
			defer s.wg.Done()
			s.handle(ctx, c, ip)
			c.Close()
			s.mu.Lock()
			s.conns--
			if s.perIP[ip]--; s.perIP[ip] <= 0 {
				delete(s.perIP, ip)
			}
			s.mu.Unlock()
		}()
	}
}

func (s *Server) housekeeping(ctx context.Context) {
	t := time.NewTicker(5 * time.Second)
	defer t.Stop()
	statEvery := 0
	for {
		select {
		case <-ctx.Done():
			return
		case <-t.C:
			s.Store.Purge()
			s.Def.Expire()
			if err := s.Store.Persist(); err != nil {
				s.C.Errors.Add(1)
				s.Log.Write("error", "persist_failed")
			}
			s.Def.Save()
			if statEvery++; statEvery%120 == 0 { // every 10 min
				sg, bl := s.Store.Counts()
				s.Log.Write("stats", s.C.Line()+" sig_live="+itoa(sg)+" blobs_live="+itoa(bl)+" blocklist="+itoa(s.Def.BlockCount()))
			}
		}
	}
}

// AuthMessage = context || nonce(32, fresh per connection) || sha256(relay SPKI). Signatures are single-use and relay-specific.
func AuthMessage(nonce, binding []byte) []byte {
	return append(append([]byte(AuthContext), nonce...), binding...)
}

func (s *Server) handle(ctx context.Context, raw net.Conn, ip string) {
	c := raw.(*tls.Conn)
	start := s.Now()
	c.SetDeadline(start.Add(s.Cfg.HandshakeTimeout.Duration))
	if err := c.HandshakeContext(ctx); err != nil {
		s.Def.Fail(ip)
		s.C.AuthFail.Add(1)
		return
	}
	binding := s.Pin // bind the signature to this relay's pinned SPKI (Android has no portable TLS exporter API)
	br := bufio.NewReaderSize(c, 4096)
	// 1. HELLO {pub}. Unknown/revoked => silent close. Server sends nothing before a valid allowlisted HELLO.
	b, err := ReadFrame(br, 512)
	if err != nil {
		s.Def.Fail(ip)
		s.C.AuthFail.Add(1)
		return
	}
	var hello Req
	if json.Unmarshal(b, &hello) != nil || hello.Op != "hello" {
		s.Def.Fail(ip)
		s.C.AuthFail.Add(1)
		return
	}
	pubHex := strings.ToLower(hello.Pub)
	dev := s.Allow.Get(pubHex)
	if dev == nil {
		s.Def.Fail(ip)
		s.C.AuthFail.Add(1)
		return
	}
	nonce := make([]byte, 32)
	rand.Read(nonce)
	if WriteFrame(c, Resp{OK: true, Nonce: nonce}) != nil {
		return
	}
	b, err = ReadFrame(br, 512)
	var auth Req
	if err != nil || json.Unmarshal(b, &auth) != nil || auth.Op != "auth" || !ed25519.Verify(dev.Pub, AuthMessage(nonce, binding), auth.Sig) {
		// Valid allowlisted key but bad proof inside the tunnel => stolen/forged device: auto-revoke + alert + trip IP.
		s.C.TunnelAuthFail.Add(1)
		s.C.Revoked.Add(1)
		s.Allow.Revoke(pubHex)
		s.Log.Write("security", "tunnel_auth_fail key_revoked")
		s.Alert.Raise("key_revoked")
		s.Def.Trip(ip, "tunnel_auth_fail")
		return
	}
	s.C.AuthOK.Add(1)
	if WriteFrame(c, Resp{OK: true}) != nil {
		return
	}
	mb := Mailbox(dev.Pub)
	msgB := NewBucket(s.Cfg.MsgPerSec, s.Cfg.MsgBurst, s.Now())
	byteB := NewBucket(s.Cfg.BytesPerSec, s.Cfg.BytesBurst, s.Now())
	var sessBytes int64
	for {
		now := s.Now()
		if now.Sub(start) > s.Cfg.SessionMaxDur.Duration || s.Allow.Get(pubHex) == nil {
			return
		}
		c.SetDeadline(now.Add(s.Cfg.IdleTimeout.Duration))
		b, err := ReadFrame(br, s.Cfg.MaxFrame*2) // base64 overhead
		if err != nil {
			if errors.Is(err, ErrTooBig) {
				s.C.Refused.Add(1)
			}
			return
		}
		sessBytes += int64(len(b))
		s.mu.Lock()
		gOK := s.global.Take(1, now)
		s.mu.Unlock()
		if !gOK || !msgB.Take(1, now) || !byteB.Take(float64(len(b)), now) || sessBytes > s.Cfg.SessionMaxBytes {
			s.C.RateHits.Add(1)
			WriteFrame(c, Resp{Err: "rate"})
			if sessBytes > s.Cfg.SessionMaxBytes {
				return
			}
			continue
		}
		var r Req
		if json.Unmarshal(b, &r) != nil {
			s.C.Refused.Add(1)
			return // malformed => silent close
		}
		resp := s.dispatch(r, mb, dev)
		if resp == nil {
			s.C.Refused.Add(1)
			return
		}
		if WriteFrame(c, resp) != nil {
			return
		}
	}
}

func validMailbox(m string) bool {
	if len(m) != 32 {
		return false
	}
	_, err := hex.DecodeString(m)
	return err == nil
}

func (s *Server) dispatch(r Req, mb string, dev *Device) *Resp {
	switch r.Op {
	case "sig_put", "blob_put":
		if !validMailbox(r.To) {
			return &Resp{Err: "bad_to"}
		}
		var id string
		var err error
		if r.Op == "sig_put" {
			id, err = s.Store.PutSignal(r.To, r.Enc, r.Data)
			if err == nil {
				s.C.SigPut.Add(1)
			}
		} else {
			id, err = s.Store.PutBlob(r.To, r.Enc, r.Data)
			if err == nil {
				s.C.BlobPut.Add(1)
			}
		}
		if err != nil {
			s.C.Refused.Add(1)
			return &Resp{Err: err.Error()}
		}
		return &Resp{OK: true, ID: id}
	case "sig_take":
		l := s.Store.TakeSignals(mb)
		s.C.SigTaken.Add(int64(len(l)))
		return &Resp{OK: true, Blobs: l}
	case "blob_fetch":
		m := r.Max
		if m <= 0 || m > 50 {
			m = 50
		}
		return &Resp{OK: true, Blobs: s.Store.Fetch(mb, m)}
	case "blob_ack":
		if s.Store.Ack(mb, r.ID) {
			s.C.BlobAck.Add(1)
		}
		return &Resp{OK: true}
	case "whoami":
		// Reflexive endpoint from the WireGuard peer endpoint table (no STUN). Returned only to the device itself.
		return &Resp{OK: true, Endpoint: s.wgEndpoint(dev.WgPub)}
	case "flag":
		b, _ := os.ReadFile(s.Cfg.DataDir + "/relay_off.flag")
		return &Resp{OK: true, Flag: b}
	case "revoke":
		if !dev.Admin {
			return nil
		}
		ph := strings.ToLower(r.Pub)
		if len(ph) != 64 {
			return &Resp{Err: "bad_pub"}
		}
		s.Allow.Revoke(ph)
		s.C.Revoked.Add(1)
		s.Alert.Raise("key_revoked")
		return &Resp{OK: true}
	case "ping":
		return &Resp{OK: true}
	}
	return nil
}

func (s *Server) wgEndpoint(wgPub string) string {
	if s.Cfg.WgEndpointsFile == "" || wgPub == "" || wgPub == "-" {
		return ""
	}
	b, err := os.ReadFile(s.Cfg.WgEndpointsFile)
	if err != nil {
		return ""
	}
	for _, ln := range strings.Split(string(b), "\n") {
		f := strings.Fields(ln)
		if len(f) == 2 && f[0] == wgPub && f[1] != "(none)" {
			return f[1]
		}
	}
	return ""
}

// RelayOffFlag builds the signed app-wide kill switch (level 3): JSON {off, ts} then sig over it.
type OffFlag struct {
	Off bool   `json:"off"`
	TS  int64  `json:"ts"`
	Sig []byte `json:"sig"`
}

func FlagSigMsg(off bool, ts int64) []byte {
	b := []byte("btk-relay-off-v1")
	if off {
		b = append(b, 1)
	} else {
		b = append(b, 0)
	}
	return binary.BigEndian.AppendUint64(b, uint64(ts))
}

func MakeOffFlag(key ed25519.PrivateKey, off bool, ts int64) []byte {
	b, _ := json.Marshal(OffFlag{off, ts, ed25519.Sign(key, FlagSigMsg(off, ts))})
	return b
}

// TLS: self-signed Ed25519 cert in data dir (never git). Pin = sha256(SPKI) hex, printed by `btk-relay init`.
func LoadOrCreateTLS(dir string) (*tls.Config, string, error) {
	cp, kp := dir+"/relay_cert.pem", dir+"/relay_tls.key"
	if _, err := os.Stat(cp); err != nil {
		_, k, _ := ed25519.GenerateKey(rand.Reader)
		tmpl := &x509.Certificate{SerialNumber: big.NewInt(time.Now().UnixNano()), Subject: pkix.Name{CommonName: "btk-relay"},
			NotBefore: time.Now().Add(-time.Hour), NotAfter: time.Now().AddDate(2, 0, 0), KeyUsage: x509.KeyUsageDigitalSignature,
			ExtKeyUsage: []x509.ExtKeyUsage{x509.ExtKeyUsageServerAuth}}
		der, err := x509.CreateCertificate(rand.Reader, tmpl, tmpl, k.Public(), k)
		if err != nil {
			return nil, "", err
		}
		pk, _ := x509.MarshalPKCS8PrivateKey(k)
		os.WriteFile(cp, pem.EncodeToMemory(&pem.Block{Type: "CERTIFICATE", Bytes: der}), 0o600)
		os.WriteFile(kp, pem.EncodeToMemory(&pem.Block{Type: "PRIVATE KEY", Bytes: pk}), 0o600)
	}
	cert, err := tls.LoadX509KeyPair(cp, kp)
	if err != nil {
		return nil, "", err
	}
	leaf, _ := x509.ParseCertificate(cert.Certificate[0])
	pin := sha256.Sum256(leaf.RawSubjectPublicKeyInfo)
	return &tls.Config{Certificates: []tls.Certificate{cert}, MinVersion: tls.VersionTLS13, MaxVersion: tls.VersionTLS13,
		SessionTicketsDisabled: true}, hex.EncodeToString(pin[:]), nil
}
