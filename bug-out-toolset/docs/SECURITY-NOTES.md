> **Standing note (Chris, 2026-10-13):** The authority-tier security layer (rolling passes, hardware keys, vehicle anchoring, per-tier tool sets) is adopted as the baseline for now. It MUST be reviewed by an actual security professional before any real deployment.

# Bug-Out Toolset: Security Notes (Helios, interim security reviewer)

Status: interim spec until a dedicated security expert joins. Recorded 2026-10-13 at Chris's request. Companion to SPEC-data-and-deltas.md (PR #1).

## 1. Chris's authority-tier vision (as given)
- Every tier (fire, police, National Guard, forestry, and so on) has its own code. Codes are never shared, so a rogue cop can't pose as a firefighter.
- Codes roll, so a compromised code is dead within about 1 hour.
- Hardware anchor: after entering the code, the phone must connect by hotspot to its vehicle (fire truck, patrol car, Guard system, forestry unit). The vehicle is the physical lock that unlocks that tier's tools.
- Each tier has its own tool set.
- Family (dad) is a much lower, separate level. It covers only his kids, family and friends, using parent-phone hardware keys.

## 2. Assessment
The vision is sound. Separate credentials per tier, short lifetimes, and a physical second factor are all what a security expert would ask for. Three changes make it practical and safer:

1. **Codes enroll; keys prove.** A typed code can be phished, shoulder-surfed, or relayed. Use the code only once, to enroll the phone. After that the phone proves itself with a hardware key that never leaves it (StrongBox, Secure Enclave, or TEE).
2. **"Rolling code" becomes a short-lived signed credential.** The agency root, or the vehicle on its behalf, issues a certificate binding *this phone's key* to *this tier and role* for at most 1 hour (field) to 24 hours (PR #1 default). Expiry is automatic. Revocation is a signed list with top queue priority (PR #1 §7.2).
3. **The vehicle is the issuer, not just a hotspot.** Each vehicle carries its own hardware key (TPM or HSM in the vehicle gateway), enrolled by its agency. When the phone connects, the vehicle checks the phone's key and *co-signs* the short-lived session credential over the local link. A stolen phone away from the truck stops working when its credential expires. A stolen truck alone doesn't help without an enrolled phone and its unlock. The hotspot itself is only a transport and isn't trusted; trust comes from the signatures.

## 3. Spec
- **Roots:** one pinned root per agency type (fire, police, Guard, forestry, EMS, incident command). A root issues credentials only for its own tier and role (no firefighter credential from a police root). This extends PR #1 §7.1 "A4 issues ≤A4" to "issues only its own role".
- **Credential:** `{subjectKid, agency, role, tier, vehicleKid?, issued, exp ≤1h when vehicle-bound (renewed while near the vehicle), ≤12h grace on foot after leaving the vehicle, toolScopes[]}`, signed by the vehicle key and chained to the agency root.
- **Tool sets:** each tool checks `toolScopes`, never just a tier number. Fire tools need a `fire.*` scope.
- **No authority key ever opens family data.** The family domain (parent hardware keys, grants, recovery) is a separate trust root. Authorities see family data only through an explicit parent grant (PR #1 §6).
- **Unverified claims (tinkabot and Skippy finding):** a missing, expired, or unverifiable credential shows as "claimed" at A0. It's never auto-applied over a family route, and it can't clear authority hazards (PR #1 §7.1 and §7.3).
- **Clock trust (finding):** short credentials need trusted time. Use the HLC with ±24h quarantine (PR #1), and prefer GPS time from the vehicle or phone over the user-settable clock. A phone whose clock jumps forward can't extend a credential, because expiry is checked against the issuer's signed issue time plus monotonic elapsed time.
- **Unsigned upgrades (finding):** only accept update packages signed by the pinned release key, with checksums, atomic swap, and rollback, and never during BUG_OUT (PR #1 §9). Agency roots and revocation lists only change through a signed update or a signed root rotation.
- **Rogue insider:** every authority action is in the hash-chained audit log (PR #1 §8). Lower tiers can always override locally and flag (PROGRAM-LOGIC core rule).
- **Lost or stolen device:** revoke its key through the agency root. The revocation list floods the mesh at top priority, and the short expiry caps exposure even offline.

## 4. Open questions for a real security expert
- Agency enrollment process and who holds root keys (offline HSMs?).
- Vehicle gateway hardware choice and its tamper resistance.
- Interop with existing credentials (FirstNet, PIV/CAC cards for the Guard).
- Legal review for law-enforcement use of location data.

## Parent-granted emergency share (Chris, 2026-10-13)

A parent can pre-consent, so that during a declared emergency a firefighter who requests family location may receive it. This is the only exception to "no agency pass opens family data unless granted," and it is itself a grant.

### Design
1. **Signed grant.** The grant is created on a parent's device and signed by the parent's hardware key, after user authentication (biometric or PIN). It can never be created, unlocked, or redeemed from a code alone.
2. **Narrow scope.** Each grant lists:
   - the role, which is fire only (a fire-agency root, not any authority)
   - the family members it covers
   - the precision (coarse by default; exact only if the parent chooses)
   - an expiry. The parent sets the expiry, with a 30-day maximum before re-confirming.
3. **Incident binding.** The grant activates only for an incident declaration signed by a fire-agency root, with a geofence and a time window. Release happens only if the family member is inside the geofence and the time is inside the incident window. Once the window ends, release stops automatically.
4. **Truck-anchored pass required.** The requester must present a valid short-lived fire pass that is co-signed by an enrolled truck's hardware key and bound to the requesting device. A phone pass by itself is not enough.
5. **Per-request seal.** Each release is sealed to the requester's device key and carries a request nonce, the incident id, and an HLC timestamp. Location data is never broadcast. Releases are rate-limited, with one fresh position per request and a cap per hour.
6. **Replay defense.** The grant id, request nonce, and incident id are checked against the nonce window and the revocation list. A grant or response from one incident can't be reused for another.
7. **Notify and log.** Every access goes into the hash-chained audit log, with the requester identity, the truck id, and the incident. Both parents are notified right away whenever they're reachable over mesh or cell. The kid's device shows a visible indicator too.
8. **Revocation.** Either parent can revoke instantly. The revocation spreads at top priority and triggers a re-seal. During an active incident, a revoke takes effect on the next request.
9. **Two-key option.** As an optional setting, a parent can require both parents' grants, or a live parent tap whenever one is reachable.

### Known attack surface
| Attack | Mitigation | Residual |
|---|---|---|
| Coercion: a parent forced to grant | A duress PIN creates a decoy grant that never releases. Notifications go to the other parent. Grants have a time limit. | A real grant made under coercion before the event can't be detected. |
| Spoofed emergency | The incident must be signed by a fire-agency root. A geofence and window are required. Incidents are listed in the audit log. | A compromised agency root, or an insider declaring a false incident |
| Stolen enrolled phone plus truck | The pass expires within 1h. The device needs user authentication. Revocation spreads over the mesh. Parents are notified on every access. | Up to 1h of exposure, and only inside an active incident |
| Replayed grant or response | Nonce window, incident binding, sealing to each requester, revocation list | None known |
| Social engineering of a parent ("enable it now, it's urgent") | Grants can only be made in settings with an authenticated session, never by a remote prompt. The UI warns the parent. | A parent can still be talked into it |
| Insider: a real firefighter misusing access | Every access is logged and attributed. Parents are notified. The rate is capped. Precision defaults to coarse. | Misuse is detected after the fact, not prevented |
| Device malware on the requester | Hardware-bound keys, signed updates | A compromised OS can read what was released |
| Downgrade or lab tampering with the app | Signed builds, and a hardware-attestation check before a pass is issued | A sideloaded fake on the requester side gets no pass |

### Open for professional review
- Duress PIN UX
- Who may sign incident declarations
- Attestation availability on target devices
- How notifications are delivered during a cell outage

Standing note: professional security review before any real deployment.

## Five-tier authority model (Chris, 2026-10-13)

The tiers, from top to bottom, are National Guard, FEMA, State (governor's channels), Local (fire and police), and Family.

1. **Rank is not access.** A higher tier gets priority in coordination, such as message ordering and resource tasking. It never gets a superset of tools or data. Each tier has its own tool set, and tools check toolScopes. A Guard pass doesn't open police tools, and no tier opens family data.
2. **One root per tier, plus one per agency.** There are separate pinned roots for the Guard, FEMA, each State, and each Local agency (fire and police separate). A root issues credentials for its own tier and role only. Roots of different tiers are siblings, not parent and child, so if one is compromised it can't issue passes for another tier. Pinned roots ship inside the signed app, and adding or rotating a root needs a signed update.
3. **Where passes come from** (each issuer still to be confirmed with the real agency):
   - Guard: a state military-department root, enrolled through the unit's own issuing officer.
   - FEMA: a FEMA root, with enrollment tied to the federal PIV/ID process.
   - State: a root held by the state emergency operations center (EOC), issued under the governor's office.
   - Local: a root for each fire or police agency, as before.
   - Family: parent hardware keys, which are a separate trust domain.
   Codes are only for enrollment. The hardware key in the phone proves identity after that.
4. **Short-lived passes everywhere.** For every tier, a pass lasts at most 1h when it's anchored to a vehicle or post, with up to 12h of grace on foot. Passes are bound to one device and signed with a trusted time. They're revoked through the tier's own revocation list.
5. **Anchors.** Fire and police use vehicles. The Guard uses vehicles or field command posts, FEMA and State use command posts or mobile command units. Every anchor holds its own hardware key, registered under its tier's root.
6. **Family emergency share.** This stays fire-only by default. A parent may choose to add other roles one at a time. There's no tier-wide grant, and rank never overrides it.
7. **Cross-tier tasking.** A higher tier sends signed requests, which a lower tier accepts and logs. Higher tiers never impersonate lower ones or use their credentials.
8. **Spoofed tier claims.** An unverified tier claim shows as 'claimed' only, and it carries no priority and opens no tools.
9. **Added risk.** Federal and State roots are high-value targets. Pros should review how they're held (hardware security modules), how they're split across people (threshold), and whether the real agencies will actually issue these credentials.

The standing note still applies: professional security review before any real deployment.

## Vetted volunteers (Chris, 2026-10-13)

Local (tier 4) fire and police can admit volunteers, such as a retired sergeant, Red Cross, or CERT. A volunteer gets a set of tools that ordinary individuals don't have.

### Sponsor grant
1. **Who can sponsor.** Only a person holding a valid, vehicle-anchored Local pass, with the 'sponsor' permission in their toolScopes, can sponsor. Each agency root decides who gets that permission.
2. **What the grant contains.** It's signed by the sponsor's hardware key and records:
   - the volunteer's device key and the volunteer's identity, as checked in person
   - the sponsor's identity and agency
   - the scope, which must be a strict subset of the sponsor's current scope
   - the issue time and expiry. The default is 12h, with a 72h maximum before it must be re-sponsored.
   - an optional incident and geofence
3. **Chain depth is 1.** Volunteers can never sponsor anyone, and grants that list a volunteer as sponsor are rejected.
4. **Checked at use, not just at issue.** The verifier checks the volunteer's grant together with the sponsor's chain back to the agency root, using a cached sponsor status. When the sponsor is revoked or loses scope, every grant that sponsor issued becomes invalid on the next check. When the sponsor's pass simply expires, it doesn't kill the volunteers, but the volunteer keeps only the time left on their own grant.
5. **Hardware-bound.** The volunteer enrolls once, with the device's hardware key and user authentication. After that, short volunteer passes are issued and expire quickly. A code alone never grants anything.
6. **Display and logging.** Volunteers are shown as "Vetted volunteer (sponsored by X, agency)". Every action is logged in the hash-chained audit log, with both the volunteer and the sponsor named. The sponsor or the agency can revoke a grant, and revocations spread at top priority.
7. **No family data.** Volunteer passes can never open family data. The family emergency share doesn't apply to volunteers, even if a parent tries to add the volunteer role.
8. **Limits.** Each sponsor can have at most a set number of active volunteers (number to be decided), and the agency can see every grant its people have issued.

### Attack surface
| Attack | Mitigation | Residual |
|---|---|---|
| A rogue or bribed sponsor admits a bad actor | Every grant is attributed to the sponsor and logged, the number of volunteers per sponsor is capped, the agency can audit grants, and the volunteer's scope is limited to a subset of the sponsor's | Harm can happen before anyone notices |
| A stolen sponsor phone mass-enrolls volunteers | Sponsor passes are vehicle-anchored and short-lived, the cap applies, and revoking the sponsor kills all their grants | Exposure for up to 1h |
| A volunteer tries to escalate (re-sponsoring, widening their scope) | Chain depth is 1, and the verifier enforces the subset rule | None known |
| Someone impersonates a volunteer | Hardware-bound device key, an identity check in person | The identity check is only as good as the sponsor doing it |
| The sponsor is revoked but volunteers keep acting while offline | Sponsor status is cached, there's a short pass TTL, and grants expire within 72h at most | A window of up to one pass TTL while offline |
| Social engineering ("I'm Red Cross, add me") | An in-person check, the sponsor is accountable, and the grant is visible to the agency | People trust each other in a crisis |

The standing note still applies: professional security review before any real deployment.

## Documents vault (Chris, 2026-10-13; planned for 0.6.7)

This is the owner's private vault for things like a license, insurance cards, and birth certificate copies. It sits outside every tier, the family layer, emergency grants, volunteers, and the mesh.

### Design (Ada's plan, accepted with the changes below)
- Each file is encrypted with AES-256-GCM using a random key for that file. Those file keys are wrapped by a vault key kept in Android Keystore (StrongBox, with TEE as the fallback). The vault key can't be exported. It's stored in app-private storage that's excluded from backup, and the screen uses FLAG_SECURE.
- Every unlock needs user authentication, via BiometricPrompt with BIOMETRIC_STRONG or the device credential. After 2 minutes of inactivity, or when the app goes to the background, the vault re-locks and decrypted data is wiped from memory. There are no thumbnails, and nothing goes into recent-apps snapshots or the clipboard.
- The only way out is the owner sharing one document at a time, after a fresh authentication. Each share is logged in the audit log. There are no bulk exports, apart from the recovery backup below.

### Changes
1. **Re-enrolling a biometric.** If the key is bound to the current biometrics only, adding a new fingerprint permanently destroys the vault. Instead, the key accepts biometric OR device credential (setUserAuthenticationParameters(0, BIOMETRIC_STRONG|DEVICE_CREDENTIAL)). When the biometric set changes, the app asks for the device PIN once before biometrics can unlock again. That way an added fingerprint can't silently open the vault.
2. **Failed attempts.** There's no app-run wipe counter, because it could be triggered to destroy data on purpose, which helps an attacker. The OS lockout and its throttling do that job. There's an optional "panic wipe" the owner can trigger themselves. It's off by default and takes a confirmation step.
3. **Lost phone recovery.** There's an encrypted recovery backup that the owner opts into:
   - The app creates a 24-word recovery phrase, shown once for the owner to write on paper. The phrase derives an Argon2id key that encrypts a backup file.
   - The owner chooses where the file goes: an SD card, a USB stick, or their own computer. It never goes on the mesh, and never to the cloud unless they choose it. The file is useless without the phrase.
   - To restore, the owner enters the phrase on the new phone, and the documents are re-wrapped under that phone's hardware key.
   - Without a phrase or backup, a lost phone means the documents are gone. The UI says this plainly at setup.
4. **Family copy (optional).** A parent can seal a copy of the backup to the other parent's family key, but only with the owner's explicit opt-in. It's still never reachable through any tier.
5. **Compromised or rooted devices.** The app checks Key Attestation and Play Integrity, and shows a warning if the device fails. It still lets the owner in. Sensitive data is never written to logs.
6. **Lockdown.** If the phone is seized or the owner is coerced, they can use the OS lockdown, which makes biometrics unusable. The vault then needs the PIN.

### Attack surface
| Attack | Mitigation | Residual |
|---|---|---|
| A thief has the phone while it's locked | Hardware-bound key, the OS lockout | A weak device PIN |
| A thief has the phone while it's unlocked | The vault needs its own fresh authentication, and it auto-locks | Shoulder-surfing the PIN |
| Someone adds their own fingerprint | Changing the biometric set forces the PIN | The PIN is already known |
| Coercion | Lockdown, the panic wipe | A forced unlock |
| The backup file is stolen | Argon2id plus the phrase | A weak place to keep the paper phrase |
| Malware or a rooted phone | Attestation, FLAG_SECURE | A compromised OS can read documents while they're decrypted |
| A share is phished | One document at a time, with a fresh authentication and a log entry | The owner chooses to share |

The standing note still applies: professional security review before any real deployment.

## Authority routes are a default, not a lock (Chris, 2026-10-13; resolves the hard-lock contradiction)
1. **Default, not a lock.** An authority route is the default shown to everyone in its geofence. Only a verified pass from an equal or higher tier, with jurisdiction over the same area, can replace it. Merely 'claimed' authority can't, and neither can a higher tier from a different area.
2. **Individual choice.** Anyone can pick another route for themselves at any time. That choice is logged in the audit log and never changes the default for anyone else. The family reunion override is one case of this. People who leave the default route see a hazard warning, but they're never blocked.
3. **Expiry.** The default shows its age. It drops to 'STALE, VERIFY' after a TTL. The TTL is a placeholder until it's tuned: 30 minutes near an active fire or flood front, 2 hours otherwise. It also drops right away when newer verified hazard data intersects the route. Unverified reports only add a 'reported hazard' flag, so a spoofed report can't knock down a real route. Expiry never removes a route. A stale or expired route stays visible and followable, marked STALE/UNVERIFIED with its last-verified time, until a verified replacement arrives.
4. **Signed.** Each route is signed by its issuer's pass and carries an HLC time and an expiry, so a replayed old route arrives already stale.

## HARD rule: crowd reports never fire push alerts (Chris, 2026-10-14 7:32 CT)
Crowd reports can inform and add confidence to an alert, but they can never trigger a push alert by themselves, however many reports come in or however confident they are. A push needs an official, authority-signed, or sensor/feed trigger. This overrides the earlier "2 reports at 75% confidence" answer. It also closes the fake-report-flood path for push notifications.
**Grid-down exception (Chris, 7:33 CT):** when official sources are down (EMP, grid failure, or officials unable to alert), ground reports alone may send a push alert and become the priority channel. They're labeled "Ground reports, officials unreachable". Only reports from enrolled, signed devices count, and the household or device-cluster weight caps still apply, so a flood of fake reports can't trigger alerts during a real outage.
