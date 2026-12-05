# Proposal: verifying trust levels 4-5 so `PhotoShare.trustLevelVerified` can be true

Status: design draft, no app code. 2026-10-14. Based on a read-only look at `cellular-disaster-logistics` (current branch, unchanged).

## 1. Where things stand (from the repo)
- `PhotoShare.trustLevel` (0-5) is set by `syncTrustLevel(AuthLevel?)`. `trustLevelVerified` is always `false` because "no reliable verifier yet". Only tests set it, via `setTrustLevelVerifiedForTests`. `unblurredShareAvailable = trustLevelVerified && trustLevel in 4..5`. The Settings screen shows "Unblurred share locked: your level is not verified".
- `AuthLevel` (Authority.kt): FAMILY 1, LOCAL 2 (city/county fire, EMS, police), STATE 3, FEMA 4, NATIONAL_GUARD 5. `Verification` is TIER1, PROVISIONAL or NONE. `AlertLogicTree` gives an unknown or NONE reporter trust 0, and `verifiedTier` needs TIER1.
- Keystore use: `VaultAndroid` (an AES KEK, StrongBox with TEE fallback, a security-level check that warns and never blocks) and `TrafficKey` (a Keystore-wrapped API key). There's no asymmetric device identity key and no credential verifier yet.
- SECURITY-NOTES.md already settles the direction: **"Codes enroll; keys prove."** Short-lived signed credentials chain to pinned per-agency roots. The vehicle acts as co-signer and issuer. A missing or expired credential means "claimed" at A0. Clocks use HLC with ±24h quarantine plus GPS time. Revocation lists flood the mesh. Roots only change through a signed update.

This proposal turns that direction into a verifier that sets one flag. It doesn't change the alert logic in docs/ALERT-LOGIC-TREE.md. Once it exists, the same verified result could also feed `Verification.TIER1`, but that's a separate decision.

## 2. Requirements
- Works fully offline and grid-down: no server call at the moment of verification.
- Fails safe: anything missing, expired, unparseable or revoked, any wrong clock, or any error means `trustLevelVerified = false`, so unblurred sharing is locked. Blurring and holding keep working as they do now.
- Never uses faces (per Chris, 9:23). Proof comes from a personal code plus a device and/or vehicle.
- Even when verified, the existing default (blur ON, confirm on every unblurred share) stays as it is.

## 3. Options

### Option A: signed level credential, checked offline against pinned keys
On enrollment, the phone makes a non-exportable **Ed25519 key** (or P-256 where Keystore lacks Ed25519) in Keystore and shows its public key once. An agency/admin key signs a credential `{subjectKid, level, agency, role, issued, exp, credId}`. The app pins agency root public keys in the signed build. To verify, it checks the signature and the chain to the pinned root, checks that the level is allowed for that root, checks that the subject key is this phone's Keystore key (with a challenge signed on the spot), and checks `exp` against trusted time and the local revocation list.
- **Revocation:** a signed list with a sequence number, synced over the mesh and internet when available. **Offline grace:** the credential stays valid until `exp`. If the revocation list is older than N hours (tunable, e.g. 24h), the credential goes locked. Proposed defaults: credential 7 days, list max age 24h.
- **Threats:** *Forged level*: impossible without an agency private key, and a root can only issue its own level. *Stolen phone*: the key is bound to the device, so you'd need the phone and the unlock. Add a PIN or screen lock on each use (auth-required key). Revocation plus expiry cap the exposure. *Replay*: copying the credential to another phone fails because the subject key has to sign a fresh challenge, and the private key can't be exported.
- **Fail safe:** no credential, bad signature, unknown root, expired, revoked, stale list, or clock not trusted means locked.
- **Ambiguous for Chris:** who holds the issuing keys (FEMA? Guard units? Chris as admin for pilots?), and how enrollment happens (in person, from a QR?).
- **Work:** medium. A verifier and parser (pure JVM, unit-testable like VaultCore), Keystore key generation, a pinned-roots file, revocation list sync over the existing mesh, an issuer CLI for admins, and drills. About 1-2 weeks.

### Option B: vehicle-module pairing (BLE challenge-response) as proof of presence
Each vehicle has a module with its own key, enrolled by the agency. The phone sends a nonce over BLE (or the vehicle hotspot already described in SECURITY-NOTES). The module signs `{nonce, vehicleKid, phoneKid, time}`. Optionally the module issues a short credential (≤1h, then ≤12h on foot), as in SECURITY-NOTES §3.
- **Threats:** *Forged level*: needs a vehicle key enrolled by an agency. *Stolen phone*: useless once it's away from the vehicle and the grace period runs out. *Replay*: a fresh nonce defeats a recorded response. A live relay (passing radio signals between the phone and a distant vehicle) is a known weakness of proximity checks. The mitigation is a short response timeout plus requiring the phone key too.
- **Fail safe:** no vehicle in range, timeout, or a bad signature means locked once the grace period ends.
- **Ambiguous for Chris:** what hardware goes in the vehicle and who pays for it, what happens with responders on foot or on the move, and whether a vehicle that's been stolen or compromised gets revoked.
- **Work:** large. It needs hardware selection, module firmware, BLE pairing UX and field testing, and depends on Option A's credential format anyway. Months, not weeks.

### Option C: personal PIN plus a Keystore-bound key with StrongBox attestation
The user sets a PIN. A Keystore key requires user authentication and is StrongBox-backed when available. Key attestation proves it lives in secure hardware.
- **Threats:** *Stolen phone*: good, since you need the PIN, with lockout after failed tries. *Forged level*: **not addressed on its own.** It proves "the same person on the same phone", not "this person is FEMA or Guard". Someone still has to vouch for the level. *Replay*: fine locally.
- **Fail safe:** wrong PIN, key invalidated, or attestation unavailable means locked. (Today VaultAndroid only *warns* when there's no hardware. For this flag it would have to lock, or fall back to TEE, which is Chris's call.)
- **Ambiguous for Chris:** whether a TEE-only phone (no StrongBox, common on budget phones) is acceptable, and the PIN reset path.
- **Work:** small, about 3-5 days. It reuses the VaultAndroid patterns. But on its own it can't justify `trustLevelVerified`.

## 4. Recommendation
**Option A, with Option C's PIN-gated Keystore key as the device binding, and Option B kept for later.**
- A is the only option that proves the *level* offline, and it matches SECURITY-NOTES ("codes enroll; keys prove", short signed credentials, pinned roots, mesh revocation).
- Adding C's pieces (an auth-required Keystore key, StrongBox where available, attestation recorded) covers the stolen phone without faces.
- B fits Chris's "devices in their vehicles" vision. Add the vehicle as a co-signer later: the vehicle-signed short credential becomes a stronger issuer under the same verifier, with no rework.
- Rule: `trustLevelVerified = verifyCredential(...) == OK && level in 4..5 && pinUnlockedThisSession`. Everything else means false.

Drills to add with the build: valid credential; expired; wrong root for the level; revoked; stale revocation list; clock jumped forward; credential copied to another phone; PIN wrong or lockout; Keystore key invalidated; no StrongBox (per policy); corrupt file; verifier exception. Every failure case expects locked.

## 5. Open questions for Chris
1. **Who issues level 4-5 credentials?** FEMA and Guard themselves, a FEMA/Guard admin Chris appoints, or Chris as admin for a pilot? Who holds the root keys, and where (offline HSM, a laptop)?
2. **Level mapping:** the repo has 4 = FEMA and 5 = National Guard, while firefighters are LOCAL (2). Should vehicle-based fire and police responders ever reach 4-5, or does the unblurred option stay FEMA/Guard only?
3. **Timing:** how long should a credential last (proposed 7 days), and how old can the revocation list get offline before locking (proposed 24h)? Should a declared grid-down event extend that?
4. **Budget phones:** does a TEE-only key (no StrongBox) count as verified, or only StrongBox?
5. **Enrollment:** in person, or remote by QR/code?
6. **Vehicle modules (Option B):** is there in-vehicle hardware planned, and on what timeline?
7. Should a verified level also mark that user's reports TIER1 in the alert tree, or stay limited to PhotoShare for now?
