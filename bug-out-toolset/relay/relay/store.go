package relay

import (
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"errors"
	"os"
	"sync"
	"time"
)

var (
	ErrFull      = errors.New("mailbox full")
	ErrTooBig    = errors.New("too big")
	ErrPlaintext = errors.New("enc=0 refused")
)

type Blob struct {
	ID      string `json:"id"`
	To      string `json:"to"`
	Enc     int    `json:"enc"`
	Data    []byte `json:"data"` // sealed ciphertext only
	Expires int64  `json:"exp"`  // unix ms
}

// Store holds two ephemeral stores: signaling (60 s, deleted on fetch) and fallback blobs (72 h, deleted on ack).
// No sender is recorded anywhere (no who-talks-to-whom table).
type Store struct {
	mu    sync.Mutex
	cfg   Config
	now   func() time.Time
	sig   map[string][]Blob
	blobs map[string][]Blob
	dirty bool
	path  string
}

func NewStore(cfg Config, now func() time.Time) *Store {
	return &Store{cfg: cfg, now: now, sig: map[string][]Blob{}, blobs: map[string][]Blob{}, path: cfg.DataDir + "/blobs.json"}
}

func newID() string { b := make([]byte, 12); rand.Read(b); return hex.EncodeToString(b) }

func size(l []Blob) int {
	n := 0
	for _, b := range l {
		n += len(b.Data)
	}
	return n
}

func (s *Store) put(m map[string][]Blob, to string, enc int, data []byte, ttl time.Duration) (string, error) {
	if enc != 1 {
		return "", ErrPlaintext
	}
	if len(data) == 0 || len(data) > s.cfg.MaxFrame {
		return "", ErrTooBig
	}
	s.purgeLocked()
	l := m[to]
	if len(l) >= s.cfg.MailboxMaxCount || size(l)+len(data) > s.cfg.MailboxMaxBytes {
		return "", ErrFull
	}
	b := Blob{ID: newID(), To: to, Enc: 1, Data: append([]byte(nil), data...), Expires: s.now().Add(ttl).UnixMilli()}
	m[to] = append(l, b)
	return b.ID, nil
}

func (s *Store) PutSignal(to string, enc int, data []byte) (string, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.put(s.sig, to, enc, data, s.cfg.SigTTL.Duration)
}

// TakeSignals returns and deletes (delete-on-use) every live signaling blob for mailbox.
func (s *Store) TakeSignals(mb string) []Blob {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.purgeLocked()
	l := s.sig[mb]
	delete(s.sig, mb)
	return l
}

func (s *Store) PutBlob(to string, enc int, data []byte) (string, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	id, err := s.put(s.blobs, to, enc, data, s.cfg.BlobTTL.Duration)
	if err == nil {
		s.dirty = true
	}
	return id, err
}

func (s *Store) Fetch(mb string, max int) []Blob {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.purgeLocked()
	l := s.blobs[mb]
	if len(l) > max {
		l = l[:max]
	}
	return append([]Blob(nil), l...)
}

// Ack deletes a blob; only the owning mailbox can ack.
func (s *Store) Ack(mb, id string) bool {
	s.mu.Lock()
	defer s.mu.Unlock()
	l := s.blobs[mb]
	for i, b := range l {
		if b.ID == id {
			s.blobs[mb] = append(l[:i:i], l[i+1:]...)
			if len(s.blobs[mb]) == 0 {
				delete(s.blobs, mb)
			}
			s.dirty = true
			return true
		}
	}
	return false
}

func (s *Store) purgeLocked() {
	now := s.now().UnixMilli()
	for _, m := range []map[string][]Blob{s.sig, s.blobs} {
		for k, l := range m {
			keep := l[:0]
			for _, b := range l {
				if b.Expires > now {
					keep = append(keep, b)
				} else {
					s.dirty = true
				}
			}
			if len(keep) == 0 {
				delete(m, k)
			} else {
				m[k] = keep
			}
		}
	}
}

func (s *Store) Purge() { s.mu.Lock(); s.purgeLocked(); s.mu.Unlock() }

func (s *Store) Counts() (sig, blobs int) {
	s.mu.Lock()
	defer s.mu.Unlock()
	for _, l := range s.sig {
		sig += len(l)
	}
	for _, l := range s.blobs {
		blobs += len(l)
	}
	return
}

// Persist writes fallback blobs (ciphertext only) so the 72 h TTL survives restarts. Signaling is never persisted.
func (s *Store) Persist() error {
	s.mu.Lock()
	if !s.dirty {
		s.mu.Unlock()
		return nil
	}
	s.purgeLocked()
	b, err := json.Marshal(s.blobs)
	s.dirty = false
	s.mu.Unlock()
	if err != nil {
		return err
	}
	tmp := s.path + ".tmp"
	if err := os.WriteFile(tmp, b, 0o600); err != nil {
		return err
	}
	return os.Rename(tmp, s.path)
}

func (s *Store) Load() error {
	b, err := os.ReadFile(s.path)
	if errors.Is(err, os.ErrNotExist) {
		return nil
	}
	if err != nil {
		return err
	}
	m := map[string][]Blob{}
	if err := json.Unmarshal(b, &m); err != nil {
		return err
	}
	s.mu.Lock()
	for k, l := range m {
		for _, x := range l {
			if x.Enc == 1 {
				s.blobs[k] = append(s.blobs[k], x)
			}
		}
	}
	s.purgeLocked()
	s.mu.Unlock()
	return nil
}
