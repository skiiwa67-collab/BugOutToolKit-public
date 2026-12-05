package relay

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"os"
	"os/exec"
)

type Pins struct {
	BinarySHA string `json:"binary_sha256"`
	ConfigSHA string `json:"config_sha256"`
}

func SHAFile(p string) (string, error) {
	b, err := os.ReadFile(p)
	if err != nil {
		return "", err
	}
	h := sha256.Sum256(b)
	return hex.EncodeToString(h[:]), nil
}

func SHABytes(b []byte) string { h := sha256.Sum256(b); return hex.EncodeToString(h[:]) }

// WritePins records the current binary + config hashes (operator step `btk-relay pin`, after Sentinel review).
func WritePins(path, binPath string, cfgRaw []byte) error {
	bs, err := SHAFile(binPath)
	if err != nil {
		return err
	}
	b, _ := json.MarshalIndent(Pins{bs, SHABytes(cfgRaw)}, "", "  ")
	return os.WriteFile(path, b, 0o600)
}

var (
	ErrBinaryDrift   = errors.New("binary_hash_mismatch")
	ErrConfigDrift   = errors.New("config_hash_mismatch")
	ErrFirewallDrift = errors.New("firewall_drift")
	ErrNoPins        = errors.New("no_pins: run `btk-relay pin` first")
)

// CheckIntegrity refuses start if the binary or config changed since pinning, or firewall rules drifted.
func CheckIntegrity(pinsPath, binPath string, cfgRaw []byte, cfg Config) error {
	b, err := os.ReadFile(pinsPath)
	if err != nil {
		return ErrNoPins
	}
	var p Pins
	if err := json.Unmarshal(b, &p); err != nil {
		return ErrNoPins
	}
	bs, err := SHAFile(binPath)
	if err != nil || bs != p.BinarySHA {
		return ErrBinaryDrift
	}
	if SHABytes(cfgRaw) != p.ConfigSHA {
		return ErrConfigDrift
	}
	if len(cfg.FirewallCheckCmd) > 0 {
		out, err := exec.Command(cfg.FirewallCheckCmd[0], cfg.FirewallCheckCmd[1:]...).Output() // read-only query
		if err != nil || SHABytes(out) != cfg.FirewallExpectSHA {
			return ErrFirewallDrift
		}
	}
	return nil
}
