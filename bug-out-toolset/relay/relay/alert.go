package relay

import (
	"crypto/aes"
	"crypto/cipher"
	"crypto/ecdh"
	"crypto/ed25519"
	"crypto/hkdf"
	"crypto/rand"
	"crypto/sha256"
	"encoding/binary"
	"encoding/json"
	"os"
	"sync"
	"time"
)

// MsgTypeAlertSecurity matches mesh MsgType.ALERT_SECURITY in the app.
const MsgTypeAlertSecurity = 8

// SealX25519 is the sealed-box format shared with the app (RelaySeal.kt):
// out = ephPub(32) || nonce(12) || AES-256-GCM(key = HKDF-SHA256(X25519(eph, recip), salt = ephPub||recipPub, info = "btk-seal-v1")).
func SealX25519(recipPub, plain, aad []byte) ([]byte, error) {
	rp, err := ecdh.X25519().NewPublicKey(recipPub)
	if err != nil {
		return nil, err
	}
	eph, err := ecdh.X25519().GenerateKey(rand.Reader)
	if err != nil {
		return nil, err
	}
	ss, err := eph.ECDH(rp)
	if err != nil {
		return nil, err
	}
	salt := append(append([]byte{}, eph.PublicKey().Bytes()...), recipPub...)
	key, err := hkdf.Key(sha256.New, ss, salt, "btk-seal-v1", 32)
	if err != nil {
		return nil, err
	}
	blk, _ := aes.NewCipher(key)
	g, _ := cipher.NewGCM(blk)
	n := make([]byte, 12)
	rand.Read(n)
	out := append(append(append([]byte{}, eph.PublicKey().Bytes()...), n...), g.Seal(nil, n, plain, aad)...)
	return out, nil
}

func OpenX25519(priv *ecdh.PrivateKey, sealed, aad []byte) ([]byte, error) {
	if len(sealed) < 32+12+16 {
		return nil, errShort
	}
	ep, err := ecdh.X25519().NewPublicKey(sealed[:32])
	if err != nil {
		return nil, err
	}
	ss, err := priv.ECDH(ep)
	if err != nil {
		return nil, err
	}
	salt := append(append([]byte{}, sealed[:32]...), priv.PublicKey().Bytes()...)
	key, _ := hkdf.Key(sha256.New, ss, salt, "btk-seal-v1", 32)
	blk, _ := aes.NewCipher(key)
	g, _ := cipher.NewGCM(blk)
	return g.Open(nil, sealed[32:44], sealed[44:], aad)
}

type errS string

func (e errS) Error() string { return string(e) }

const errShort = errS("short")

// Alert body (inside the seal): {type:8, code, count, ts}. Never IPs, keys, payloads or coordinates.
type AlertBody struct {
	Type  int    `json:"type"`
	Code  string `json:"code"` // tunnel_auth_fail | key_revoked | firewall_drift | binary_hash_mismatch | config_hash_mismatch | flood | ban_threshold
	Count int    `json:"count"`
	TS    int64  `json:"ts"`
}

// Alerter writes the local alert file (Sentinel reads it) and queues sealed, relay-signed ALERT_SECURITY blobs
// to every admin device's mailbox. Signed envelope: sig(64) || sealed; sig = Ed25519(relayKey, "btk-alert-v1"||mailbox||sealed).
type Alerter struct {
	mu    sync.Mutex
	dir   string
	key   ed25519.PrivateKey
	allow *Allowlist
	store *Store
	now   func() time.Time
	count map[string]int
}

func NewAlerter(dir string, key ed25519.PrivateKey, a *Allowlist, s *Store, now func() time.Time) *Alerter {
	return &Alerter{dir: dir, key: key, allow: a, store: s, now: now, count: map[string]int{}}
}

func AlertSigMsg(mb string, sealed []byte) []byte {
	return append([]byte("btk-alert-v1"+mb), sealed...)
}

func (al *Alerter) Raise(code string) {
	if al == nil {
		return
	}
	al.mu.Lock()
	al.count[code]++
	n := al.count[code]
	al.mu.Unlock()
	ts := al.now().UnixMilli()
	if f, err := os.OpenFile(al.dir+"/alerts.log", os.O_APPEND|os.O_CREATE|os.O_WRONLY, 0o600); err == nil {
		b, _ := json.Marshal(AlertBody{MsgTypeAlertSecurity, code, n, ts})
		f.Write(append(b, '\n'))
		f.Close()
	}
	if al.allow == nil || al.store == nil {
		return
	}
	body, _ := json.Marshal(AlertBody{MsgTypeAlertSecurity, code, n, ts})
	for _, d := range al.allow.Admins() {
		if d.X25519 == nil {
			continue
		}
		mb := Mailbox(d.Pub)
		var aad [1]byte
		aad[0] = MsgTypeAlertSecurity
		sealed, err := SealX25519(d.X25519, body, aad[:])
		if err != nil {
			continue
		}
		sig := ed25519.Sign(al.key, AlertSigMsg(mb, sealed))
		al.store.PutBlob(mb, 1, append(sig, sealed...))
	}
}

var _ = binary.BigEndian
