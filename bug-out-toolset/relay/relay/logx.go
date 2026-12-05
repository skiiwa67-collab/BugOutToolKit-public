package relay

import (
	"fmt"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

// Counters: the only things the relay logs besides error codes. No payloads, keys, coordinates, IPs or pairings.
type Counters struct {
	Conns, AuthOK, AuthFail, TunnelAuthFail, Revoked, Banned, RateHits, SigPut, SigTaken, BlobPut, BlobAck, Refused, Errors atomic.Int64
}

func (c *Counters) Line() string {
	return fmt.Sprintf("conns=%d auth_ok=%d auth_fail=%d tunnel_auth_fail=%d revoked=%d banned_drops=%d rate_hits=%d sig_put=%d sig_taken=%d blob_put=%d blob_ack=%d refused=%d errors=%d",
		c.Conns.Load(), c.AuthOK.Load(), c.AuthFail.Load(), c.TunnelAuthFail.Load(), c.Revoked.Load(), c.Banned.Load(), c.RateHits.Load(),
		c.SigPut.Load(), c.SigTaken.Load(), c.BlobPut.Load(), c.BlobAck.Load(), c.Refused.Load(), c.Errors.Load())
}

// Log writes daily-rotated files relay-YYYY-MM-DD.log in dir, keeping keepDays. Callers pass fixed codes only.
type Log struct {
	mu       sync.Mutex
	dir      string
	keepDays int
	now      func() time.Time
}

func NewLog(dir string, keep int, now func() time.Time) *Log {
	os.MkdirAll(dir, 0o700)
	return &Log{dir: dir, keepDays: keep, now: now}
}

func (l *Log) Write(kind, msg string) {
	l.mu.Lock()
	defer l.mu.Unlock()
	t := l.now().UTC()
	f, err := os.OpenFile(filepath.Join(l.dir, "relay-"+t.Format("2006-01-02")+".log"), os.O_APPEND|os.O_CREATE|os.O_WRONLY, 0o600)
	if err != nil {
		return
	}
	fmt.Fprintf(f, "%s %s %s\n", t.Format(time.RFC3339), kind, msg)
	f.Close()
	l.rotateLocked()
}

func (l *Log) rotateLocked() {
	m, _ := filepath.Glob(filepath.Join(l.dir, "relay-*.log"))
	sort.Strings(m)
	cut := "relay-" + l.now().UTC().AddDate(0, 0, -l.keepDays).Format("2006-01-02") + ".log"
	for _, p := range m {
		if strings.Compare(filepath.Base(p), cut) <= 0 {
			os.Remove(p)
		}
	}
}
