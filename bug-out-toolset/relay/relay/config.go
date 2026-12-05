// Package relay is the BugOutToolKit / 911Backup MiniME rendezvous + fallback blob relay.
// Spec: MESH-RELAY-HARDENING-2026-11-03.md sections 0-10.4. Stdlib crypto only (Ed25519, X25519, TLS 1.3, AES-GCM, HKDF).
// The relay never sees plaintext: it forwards sealed, signed blobs addressed by mailbox = sha256(ed25519 pub)[0:16].
package relay

import (
	"encoding/json"
	"errors"
	"fmt"
	"net"
	"os"
	"time"
)

type Duration struct{ time.Duration }

func (d *Duration) UnmarshalJSON(b []byte) error {
	var s string
	if err := json.Unmarshal(b, &s); err != nil {
		return err
	}
	v, err := time.ParseDuration(s)
	d.Duration = v
	return err
}
func (d Duration) MarshalJSON() ([]byte, error) { return json.Marshal(d.String()) }

type Config struct {
	Bind          string `json:"bind"`           // explicit WireGuard interface IP (e.g. 10.67.0.1). Never a wildcard.
	BindInterface string `json:"bind_interface"` // optional: interface name; bind must be one of its addresses
	Port          int    `json:"port"`
	DataDir       string `json:"data_dir"`
	AllowLoopback bool   `json:"allow_loopback"` // tests / local dry run only
	// Section 10.5: assume CGNAT (no IPv4 forward). Start only if this host has a global IPv6 (self-detected, no third party).
	RequireGlobalIPv6 bool `json:"require_global_ipv6"`

	MaxFrame         int      `json:"max_frame"`
	BlobTTL          Duration `json:"blob_ttl"`
	SigTTL           Duration `json:"sig_ttl"`
	MailboxMaxCount  int      `json:"mailbox_max_count"`
	MailboxMaxBytes  int      `json:"mailbox_max_bytes"`
	MsgPerSec        float64  `json:"msg_per_sec"`
	MsgBurst         float64  `json:"msg_burst"`
	BytesPerSec      float64  `json:"bytes_per_sec"`
	BytesBurst       float64  `json:"bytes_burst"`
	GlobalMsgPerSec  float64  `json:"global_msg_per_sec"`
	SessionMaxBytes  int64    `json:"session_max_bytes"`
	SessionMaxDur    Duration `json:"session_max_dur"`
	IdleTimeout      Duration `json:"idle_timeout"`
	HandshakeTimeout Duration `json:"handshake_timeout"`
	MaxConns         int      `json:"max_conns"`
	MaxConnsPerIP    int      `json:"max_conns_per_ip"`
	ConnPerMinPerIP  int      `json:"conn_per_min_per_ip"`
	BanBase          Duration `json:"ban_base"`
	BanMax           Duration `json:"ban_max"`
	FailsBeforeBan   int      `json:"fails_before_ban"`
	BlocklistTTL     Duration `json:"blocklist_ttl"`
	FloodAlertHits   int      `json:"flood_alert_hits"`
	MemLimitMB       int      `json:"mem_limit_mb"`
	MaxProcs         int      `json:"max_procs"`
	LogKeepDays      int      `json:"log_keep_days"`

	FirewallCheckCmd  []string `json:"firewall_check_cmd"`  // read-only command whose stdout is hashed (e.g. Get-NetFirewallRule export)
	FirewallExpectSHA string   `json:"firewall_expect_sha"` // sha256 hex of that stdout; mismatch = refuse to start
	WgEndpointsFile   string   `json:"wg_endpoints_file"`   // output of `wg show <iface> endpoints`, refreshed by the operator/script
}

func Defaults() Config {
	return Config{Port: 51821, RequireGlobalIPv6: true, DataDir: "data", MaxFrame: 96 * 1024,
		BlobTTL: Duration{72 * time.Hour}, SigTTL: Duration{60 * time.Second},
		MailboxMaxCount: 500, MailboxMaxBytes: 8 << 20,
		MsgPerSec: 5, MsgBurst: 30, BytesPerSec: 64 << 10, BytesBurst: 1 << 20, GlobalMsgPerSec: 200,
		SessionMaxBytes: 64 << 20, SessionMaxDur: Duration{6 * time.Hour},
		IdleTimeout: Duration{5 * time.Minute}, HandshakeTimeout: Duration{5 * time.Second},
		MaxConns: 64, MaxConnsPerIP: 4, ConnPerMinPerIP: 20,
		BanBase: Duration{2 * time.Minute}, BanMax: Duration{24 * time.Hour}, FailsBeforeBan: 3,
		BlocklistTTL: Duration{30 * 24 * time.Hour}, FloodAlertHits: 50,
		MemLimitMB: 128, MaxProcs: 1, LogKeepDays: 7}
}

func LoadConfig(path string) (Config, []byte, error) {
	c := Defaults()
	raw, err := os.ReadFile(path)
	if err != nil {
		return c, nil, err
	}
	dec := json.NewDecoder(bytesReader(raw))
	dec.DisallowUnknownFields()
	if err := dec.Decode(&c); err != nil {
		return c, nil, fmt.Errorf("config: %w", err)
	}
	return c, raw, c.Validate()
}

var ErrWildcard = errors.New("bind must be an explicit interface IP (the WireGuard one), never a wildcard")

func (c Config) Validate() error {
	ip := net.ParseIP(c.Bind)
	if ip == nil || ip.IsUnspecified() {
		return ErrWildcard
	}
	if ip.IsLoopback() && !c.AllowLoopback {
		return errors.New("loopback bind needs allow_loopback (tests only)")
	}
	if c.Port <= 0 || c.Port > 65535 || c.MaxFrame < 1024 || c.MaxFrame > 1<<20 {
		return errors.New("port/max_frame out of range")
	}
	if c.SigTTL.Duration <= 0 || c.SigTTL.Duration > 5*time.Minute || c.BlobTTL.Duration <= 0 || c.BlobTTL.Duration > 72*time.Hour {
		return errors.New("ttl out of range (sig <= 5m, blob <= 72h)")
	}
	if c.BlocklistTTL.Duration > 30*24*time.Hour {
		return errors.New("blocklist_ttl must be <= 30 days (Legal 10.4)")
	}
	if c.BindInterface != "" {
		ifc, err := net.InterfaceByName(c.BindInterface)
		if err != nil {
			return fmt.Errorf("bind_interface: %w", err)
		}
		addrs, _ := ifc.Addrs()
		for _, a := range addrs {
			if n, ok := a.(*net.IPNet); ok && n.IP.Equal(ip) {
				return nil
			}
		}
		return errors.New("bind IP is not on bind_interface")
	}
	return nil
}
