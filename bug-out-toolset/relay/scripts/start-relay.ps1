# Manual foreground start of btk-relay on MiniME. NOT a service, NOT auto-start.
# DO NOT RUN until Sentinel's section-0 gates are cleared (Windows Update fix, Razer service check, -ReadOnly run, code review).
param([string]$Dir = "C:\Users\skiiw\btk-relay")
$ErrorActionPreference = "Stop"
$exe = Join-Path $Dir "btk-relay.exe"; $cfg = Join-Path $Dir "relay.json"
if (-not (Test-Path $cfg)) { throw "Copy relay.example.json to relay.json and set bind to MiniME's WireGuard IP" }
& $exe ipv6; if ($LASTEXITCODE -ne 0) { Write-Host "Remote relay unavailable: no global IPv6 on MiniME. Not starting."; exit 1 }
# Reflexive endpoints for whoami (no STUN): refresh WireGuard's peer endpoint table into the data dir.
$wg = "C:\Program Files\WireGuard\wg.exe"
if (Test-Path $wg) { & $wg show btk endpoints | Out-File -Encoding ascii (Join-Path $Dir "data\wg-endpoints.txt") }
& $exe run -config $cfg
