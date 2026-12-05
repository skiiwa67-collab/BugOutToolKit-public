package relay

import (
	"bufio"
	"bytes"
	"crypto/ecdh"
	"crypto/ed25519"
	"crypto/rand"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"os"
	"strings"
	"sync"
)

func bytesReader(b []byte) *bytes.Reader { return bytes.NewReader(b) }

// Mailbox is sha256(ed25519 pub)[0:16], hex. Same rule as the app's `to = H(recipientPub)[0..16]`.
func Mailbox(pub []byte) string { h := sha256.Sum256(pub); return hex.EncodeToString(h[:16]) }

type Device struct {
	Pub    ed25519.PublicKey
	X25519 []byte // for sealed ALERT_SECURITY (admin devices); may be nil
	WgPub  string // WireGuard peer key (base64) for reflexive endpoint lookup; "-" if none
	Admin  bool
	Label  string
}

// Allowlist: allowlist.txt lines `<ed25519 hex> <x25519 hex|-> <wg pub b64|-> <flags: admin|-> <label>`; revoked.txt: one ed25519 hex per line.
type Allowlist struct {
	mu      sync.RWMutex
	dir     string
	devs    map[string]*Device // key: ed25519 hex
	revoked map[string]bool
}

func LoadAllowlist(dir string) (*Allowlist, error) {
	a := &Allowlist{dir: dir}
	return a, a.Reload()
}

func (a *Allowlist) Reload() error {
	devs := map[string]*Device{}
	f, err := os.Open(a.dir + "/allowlist.txt")
	if err != nil {
		return err
	}
	defer f.Close()
	sc := bufio.NewScanner(f)
	for sc.Scan() {
		ln := strings.TrimSpace(sc.Text())
		if ln == "" || strings.HasPrefix(ln, "#") {
			continue
		}
		p := strings.Fields(ln)
		if len(p) < 4 {
			return errors.New("allowlist: bad line")
		}
		pk, err := hex.DecodeString(p[0])
		if err != nil || len(pk) != ed25519.PublicKeySize {
			return errors.New("allowlist: bad ed25519 key")
		}
		d := &Device{Pub: pk, WgPub: p[2], Admin: p[3] == "admin", Label: strings.Join(p[4:], " ")}
		if p[1] != "-" {
			x, err := hex.DecodeString(p[1])
			if err != nil || len(x) != 32 {
				return errors.New("allowlist: bad x25519 key")
			}
			d.X25519 = x
		}
		devs[p[0]] = d
	}
	rev := map[string]bool{}
	if b, err := os.ReadFile(a.dir + "/revoked.txt"); err == nil {
		for _, l := range strings.Fields(string(b)) {
			rev[strings.ToLower(l)] = true
		}
	}
	a.mu.Lock()
	a.devs, a.revoked = devs, rev
	a.mu.Unlock()
	return sc.Err()
}

func (a *Allowlist) Get(pubHex string) *Device {
	a.mu.RLock()
	defer a.mu.RUnlock()
	if a.revoked[pubHex] {
		return nil
	}
	return a.devs[pubHex]
}

func (a *Allowlist) Admins() []*Device {
	a.mu.RLock()
	defer a.mu.RUnlock()
	var out []*Device
	for k, d := range a.devs {
		if d.Admin && !a.revoked[k] {
			out = append(out, d)
		}
	}
	return out
}

// Revoke is kill switch 1 (per device). Appends to revoked.txt so it survives restarts.
func (a *Allowlist) Revoke(pubHex string) error {
	a.mu.Lock()
	if a.revoked[pubHex] {
		a.mu.Unlock()
		return nil
	}
	a.revoked[pubHex] = true
	a.mu.Unlock()
	f, err := os.OpenFile(a.dir+"/revoked.txt", os.O_APPEND|os.O_CREATE|os.O_WRONLY, 0o600)
	if err != nil {
		return err
	}
	defer f.Close()
	_, err = f.WriteString(pubHex + "\n")
	return err
}

// Relay identity: Ed25519 signing key (alerts, relay-off flag) in data dir, never in git.
func LoadOrCreateRelayKey(dir string) (ed25519.PrivateKey, error) {
	p := dir + "/relay_ed25519.key"
	if b, err := os.ReadFile(p); err == nil {
		if len(b) != ed25519.SeedSize {
			return nil, errors.New("relay key: bad size")
		}
		return ed25519.NewKeyFromSeed(b), nil
	}
	_, k, err := ed25519.GenerateKey(rand.Reader)
	if err != nil {
		return nil, err
	}
	return k, os.WriteFile(p, k.Seed(), 0o600)
}

var _ = ecdh.X25519
