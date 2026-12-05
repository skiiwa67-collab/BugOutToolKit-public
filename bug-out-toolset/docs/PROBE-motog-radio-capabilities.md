# PROBE: Moto G radio capabilities (spec only, 2026-10-14, Perseus)

A debug screen or module that reports what the phone's radios can actually do. Read-only: it never pairs, connects or sends. A skeleton lives in `bug-out-toolset/mesh-probe/`, outside `android/settings.gradle.kts`, so the app build is unaffected. Ada wires it in only if Chris wants it.

## Checks
| Key | API | Permission (by API level) |
|---|---|---|
| ble.supported | PackageManager FEATURE_BLUETOOTH_LE | none |
| ble.advertise | BluetoothAdapter.isMultipleAdvertisementSupported, bluetoothLeAdvertiser != null, isLe2MPhySupported, isLeExtendedAdvertisingSupported, leMaximumAdvertisingDataLength | 31+: BLUETOOTH_ADVERTISE; ≤30: BLUETOOTH |
| ble.scan | bluetoothLeScanner != null, isOffloadedFilteringSupported | 31+: BLUETOOTH_SCAN (neverForLocation); ≤30: ACCESS_FINE_LOCATION |
| bt.enabled | BluetoothAdapter.isEnabled | 31+: BLUETOOTH_CONNECT |
| wifiAware | FEATURE_WIFI_AWARE, WifiAwareManager.isAvailable, characteristics (31+) | 33+: NEARBY_WIFI_DEVICES; else ACCESS_FINE_LOCATION |
| wifiDirect | FEATURE_WIFI_DIRECT, WifiP2pManager non-null | 33+: NEARBY_WIFI_DEVICES; else ACCESS_FINE_LOCATION |
| nearby | GoogleApiAvailability.isGooglePlayServicesAvailable, Play Services version | runtime perms as above |
| nfc | NfcAdapter.getDefaultAdapter, isEnabled, FEATURE_NFC_HOST_CARD_EMULATION | NFC (normal) |
| battery | PowerManager.isIgnoringBatteryOptimizations, isPowerSaveMode, UsageStatsManager.appStandbyBucket (28+) | none |
| background | ActivityManager.isBackgroundRestricted; FGS type connectedDevice (34+) | FOREGROUND_SERVICE, FOREGROUND_SERVICE_CONNECTED_DEVICE, POST_NOTIFICATIONS (33+) |
| connectivity | ConnectivityManager.activeNetwork + NetworkCapabilities: TRANSPORT_CELLULAR/WIFI, NET_CAPABILITY_INTERNET + VALIDATED; Settings.Global AIRPLANE_MODE_ON | ACCESS_NETWORK_STATE (normal) |
| wifi.enabled | WifiManager.isWifiEnabled | ACCESS_WIFI_STATE (normal) |
| location.servicesOn | LocationManager.isLocationEnabled (28+) | none |
| ble.scanCount | 10 s passive scan (SCAN_MODE_LOW_POWER, read-only, no connect), count of distinct results; `probe.bleScanSec`=10 | as ble.scan |
| device | Build.MANUFACTURER, MODEL, SDK_INT, SECURITY_PATCH | none |

Each check reports `granted`/`denied`/`not_requested` for its permissions. A missing permission gives `"unknown_needs_permission"`, never a crash.

**Note:** on SDK 32 and below (Android 12L and earlier), Wi-Fi Direct discovery and BLE scans silently return nothing while location services are off. The probe flags this as `notes:["location_off_scans_blind"]`.

## JSON report
```json
{"probeVersion":1,"ts":"ISO-8601","device":{"model":"","sdk":0,"patch":""},
 "ble":{"supported":true,"advertise":true,"extendedAdv":false,"maxAdvBytes":31,"scan":true,"perms":{}},
 "wifiAware":{"feature":true,"available":false,"perms":{}},
 "wifiDirect":{"feature":true,"perms":{}},
 "nearby":{"playServices":"SUCCESS","version":0},
 "nfc":{"present":true,"enabled":false},
 "battery":{"ignoringOptimizations":false,"powerSave":false,"standbyBucket":10},
 "background":{"restricted":false},
 "connectivity":{"active":"cell|wifi|none","internet":true,"validated":true,"airplane":false},
 "wifi":{"enabled":true},"location":{"servicesOn":true},"bleScan":{"seconds":10,"count":0},
 "notes":[]}
```
The report is saved to app-private storage, shareable by the user only. It contains no identifiers beyond the model and SDK.
