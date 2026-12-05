package relay

import (
	"bufio"
	"crypto/ed25519"
	"crypto/sha256"
	"crypto/tls"
	"crypto/x509"
	"encoding/hex"
	"encoding/json"
	"errors"
	"net"
	"time"
)

// Client is the reference client (tests + `btk-relay probe`); the app's RelayClient.kt mirrors it.
type Client struct {
	c  *tls.Conn
	br *bufio.Reader
}

func PinnedTLS(pinHex string) *tls.Config {
	return &tls.Config{MinVersion: tls.VersionTLS13, MaxVersion: tls.VersionTLS13, InsecureSkipVerify: true, // replaced by SPKI pin below
		VerifyPeerCertificate: func(raw [][]byte, _ [][]*x509.Certificate) error {
			if len(raw) == 0 {
				return errors.New("no cert")
			}
			c, err := x509.ParseCertificate(raw[0])
			if err != nil {
				return err
			}
			h := sha256.Sum256(c.RawSubjectPublicKeyInfo)
			if hex.EncodeToString(h[:]) != pinHex {
				return errors.New("pin mismatch")
			}
			return nil
		}}
}

func Dial(addr, pin string, key ed25519.PrivateKey, timeout time.Duration) (*Client, error) {
	d := &net.Dialer{Timeout: timeout}
	c, err := tls.DialWithDialer(d, "tcp", addr, PinnedTLS(pin))
	if err != nil {
		return nil, err
	}
	c.SetDeadline(time.Now().Add(timeout))
	cl := &Client{c: c, br: bufio.NewReader(c)}
	binding, _ := hex.DecodeString(pin)
	pub := key.Public().(ed25519.PublicKey)
	if err := WriteFrame(c, Req{Op: "hello", Pub: hex.EncodeToString(pub)}); err != nil {
		c.Close()
		return nil, err
	}
	r, err := cl.read()
	if err != nil {
		c.Close()
		return nil, err
	}
	if err := WriteFrame(c, Req{Op: "auth", Sig: ed25519.Sign(key, AuthMessage(r.Nonce, binding))}); err != nil {
		c.Close()
		return nil, err
	}
	if r, err = cl.read(); err != nil || !r.OK {
		c.Close()
		return nil, errors.New("auth")
	}
	c.SetDeadline(time.Time{})
	return cl, nil
}

func (cl *Client) read() (*Resp, error) {
	b, err := ReadFrame(cl.br, 1<<21)
	if err != nil {
		return nil, err
	}
	var r Resp
	return &r, json.Unmarshal(b, &r)
}

func (cl *Client) Do(r Req) (*Resp, error) {
	cl.c.SetDeadline(time.Now().Add(5 * time.Second))
	if err := WriteFrame(cl.c, r); err != nil {
		return nil, err
	}
	return cl.read()
}

func (cl *Client) Close() error { return cl.c.Close() }

// RawConn is for tests that need to misbehave (forged auth, malformed frames).
func (cl *Client) RawConn() *tls.Conn { return cl.c }
