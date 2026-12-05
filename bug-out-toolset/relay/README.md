# btk-relay (MiniME mesh relay) — vc128, NOT SHIPPED

Stdlib-only Go relay: sealed 60 s signaling, ciphertext-only 72 h blob mailbox, Ed25519 allowlist,
silent drop, escalating bans, 30-day trip-only blocklist, hash-pinned binary/config, counts-only logs.
Binds only to the WireGuard IP. No decoys, no STUN/TURN, no hack-back. Spec: MESH-RELAY-HARDENING-2026-11-03 §0–10.5.

## Build (box)
    GOOS=windows GOARCH=amd64 go build -o btk-relay.exe ./cmd/btk-relay
    go test ./...

## Manual start on MiniME (only after §0 gates clear; nothing is installed as a service)
1. Copy btk-relay.exe, relay.example.json (rename relay.json), scripts\*.ps1 to C:\Users\skiiw\btk-relay\
2. `.\btk-relay.exe ipv6` — must print a global IPv6. If it prints no_global_ipv6, stop: app shows "Remote relay unavailable".
3. `.\btk-relay.exe init -config relay.json` (creates relay keys + TLS cert in data\, prints SPKI pin for the app)
4. Add one line per paired phone to data\allowlist.txt: `<ed25519hex> <x25519hex|-> <wgpub|-> <admin|-> <label>`
5. `.\btk-relay.exe pin -config relay.json` (records binary/config hashes; re-run after any deliberate change)
6. `powershell -File scripts\start-relay.ps1` (foreground; Ctrl+C stops)

Kill switches: (1) `btk-relay revoke <key>` / revoked.txt, (2) `scripts\kill-switch.ps1` (undo: `-Undo`),
(3) signed app-wide off flag `btk-relay flag -off`.

## Router (CGNAT assumed)
- No IPv4 port forward. UPnP off.
- Add ONE IPv6 firewall pinhole: inbound UDP to MiniME's global IPv6, port = WireGuard ListenPort (e.g. 51820/udp).
- Nothing for TCP 51821: the relay listens only on WG IP 10.67.0.1 inside the tunnel.

## Off-site second relay — design only
Slot RELAY_SECONDARY in ConnectionTiers. Would be a Chris-owned box running this same binary with its own key/pin.
Not built, not rented, no sign-ups.
