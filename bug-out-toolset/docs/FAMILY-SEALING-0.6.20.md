# Family location sealing: status at 0.6.20

**Done**
- `FamilySync.familyPub` is an EC P-256 public key. When it is set, `locationDelta` seals the EtaPayload with
  `VaultCore.sealTo` and sends `sealed1:<base64>`. `openLocation(priv, payload)` opens it.
- Test `V0620Test.locationSealedWhenFamilyKeySet` covers this path.

**Still missing, so `V0614Test.noPlaintextLatLngInDeltaPayload` stays @Ignore (not weakened)**
1. **Family key provisioning.** Nothing creates or shares a family key pair yet. `VaultUi` only uses a sample public key.
   - The key must be shared across family phones, so it cannot be a non-exportable Android Keystore key.
   - Proposal: an organizer phone generates the family EC key pair.
   - The private key is wrapped by a Keystore AES-GCM KEK (the same pattern as the vault KEK in `VaultAndroid`).
   - The organizer hands it to members over an authenticated in-person channel (QR plus safety-number check).
   - Members store it wrapped the same way.
2. **Receive path.** The receiving side must call `openLocation` before `EtaPayload.decode`, and must reject plaintext once a family key exists.
3. **Rotation and revocation** when a member leaves (new key, re-share).
4. **Decision for Chris/Perseus:** whether there is one shared family key, or each member's public key is sealed per recipient. Per recipient means more payload, but no shared secret.

Once (1) and (2) land, set `familyPub` at startup from the stored key and re-enable the test.
