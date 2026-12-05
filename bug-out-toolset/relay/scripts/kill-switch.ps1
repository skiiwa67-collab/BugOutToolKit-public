# Kill switch level 2 (relay): stop + disable the relay, disable its firewall rules, bring the WireGuard tunnel down.
#   .\kill-switch.ps1          -> kill
#   .\kill-switch.ps1 -Undo    -> reverse (re-enable rules/tunnel, remove KILL file). Does NOT start the relay.
# Rules are disabled, never deleted. Needs an elevated prompt for the firewall/tunnel steps (Chris's Allow card).
param([switch]$Undo, [string]$Dir = "C:\Users\skiiw\btk-relay", [string]$Tunnel = "btk")
$exe = Join-Path $Dir "btk-relay.exe"; $cfg = Join-Path $Dir "relay.json"
$rules = @("BTK-Relay-WireGuard-UDP", "BTK-Relay-TCP-WG-only")
$svc = "WireGuardTunnel`$$Tunnel"
if (-not $Undo) {
  if (Test-Path $exe) { & $exe kill -config $cfg }                         # KILL file: running relay exits within 5 s, start refuses
  Get-Process btk-relay -ErrorAction SilentlyContinue | Stop-Process -Force
  if (Get-Service BugOutRelay -ErrorAction SilentlyContinue) { Stop-Service BugOutRelay -Force; Set-Service BugOutRelay -StartupType Disabled }
  foreach ($r in $rules) { Get-NetFirewallRule -DisplayName $r -ErrorAction SilentlyContinue | Disable-NetFirewallRule }
  if (Get-Service $svc -ErrorAction SilentlyContinue) { Stop-Service $svc -Force }
  Write-Host "btk-relay KILLED: process stopped, rules disabled, tunnel down."
} else {
  if (Test-Path $exe) { & $exe kill -config $cfg -undo }
  foreach ($r in $rules) { Get-NetFirewallRule -DisplayName $r -ErrorAction SilentlyContinue | Enable-NetFirewallRule }
  if (Get-Service $svc -ErrorAction SilentlyContinue) { Start-Service $svc }
  Write-Host "Undo done: rules enabled, tunnel up, KILL file removed. Start the relay manually with start-relay.ps1."
}
