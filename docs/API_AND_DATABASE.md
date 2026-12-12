# SYQR – Cloud Backend, API & Database Architecture

## 1. Persistence Architecture

SYQR uses a **hybrid cloud + local** architecture:
- **Cloud Database & Auth:** Firebase Firestore (named database `ai-studio-android-syqr-5289ee12-6d47-4068-aad1-42b073e4c441`) + Firebase Authentication (Google Sign-In via Jetpack `CredentialManager`).
- **Offline Local Vault:** Room SQLite (`SyqrLocalDatabase`) storing `local_saved_codes` and `local_scan_history` for instant offline operation, automatically synchronized to Firestore when `NetworkMonitor` detects connectivity.
- **User Preferences:** Jetpack DataStore / Room + Firestore profile preferences (`analyticsConsent`).

---

## 2. Firestore Collections & Schema (`firebase-blueprint.json`)

| Collection Path | Owner / Access | Purpose |
|-----------------|----------------|---------|
| `/users/{userId}` | Owner read/update (`displayName`, `analyticsConsent`); Admin full | User account profile, role (`user`/`admin`), plan (`free`/`pro`/`enterprise`) |
| `/users/{userId}/saved_codes/{codeId}` | Owner only | Synced static QR & SYQR Starmoon saved library + favorites |
| `/users/{userId}/scan_history/{scanId}` | Owner only | Synced scan history, security verdict & threat level |
| `/dynamic_qrs/{qrId}` | Owner full; Collaborators in `sharedWithEmails` (verified email) read; Scanner atomic `scanCount + 1`; Admin full | Dynamic QR master document (editable destination, active flag, expiry, password hash, campaign, signature) |
| `/dynamic_qrs/{qrId}/analytics/{eventId}` | Owner/Admin read; Authenticated scanner create (immutable) | Scan analytics events (`deviceModel`, `osVersion`, `regionLabel`, `consentGranted`, `scannedAt`) |
| `/dynamic_resolutions/{shortCode}` | Any signed-in user `get` (no `list`); Owner/Admin write | Fast O(1) short-code resolver mapping `SYQR:DYN:<shortCode>` to active destination & lock state |
| `/audit_logs/{logId}` | Owner/Admin read; Authenticated user create (immutable) | Security and lifecycle audit trail |
| `/support_tickets/{ticketId}` | Owner/Admin read; Owner create (`OPEN`); Admin reply/status update | In-app helpdesk & admin resolution queue |
| `/admin_config/{configId}` | Signed-in read; Admin write | Global feature flags (`maxDynamicQrsFree`, `allowExperimentalSyqr`, `maintenanceMode`, `announcement`) |
| `/admins/{adminUid}` | Self `get` only | Optional UID-based admin membership lookup |

---

## 3. Zero-Trust Security Rules Contract (`firestore.rules`)

1. **Global Default Deny:** `match /{document=**} { allow read, write: if false; }` at top of ruleset.
2. **No Anonymous Auth:** All operations require Google Sign-In (`request.auth != null`).
3. **Strict Field Whitelists:** `hasAll(...)` and `hasOnly(...)` on every `create`, and `affectedKeys().hasOnly(...)` on every `update` to block privilege escalation (`role`, `plan`, `userId`, `createdAt` protected).
4. **Collaborator Email Verification:** `sharedWithEmails` reads enforce `request.auth.token.email_verified == true`.
5. **RBAC Admin:** Verified primary admin (`ysnewsmartcollection@gmail.com` with `email_verified == true`) or `/admins/{uid}`.

---

## 4. Dynamic QR Resolution Protocol

1. Creator registers a Dynamic QR in `/dynamic_qrs/{qrId}` and `/dynamic_resolutions/{shortCode}` inside an atomic Firestore `WriteBatch`.
2. Generated QR/SYQR matrix encodes the short identifier `SYQR:DYN:<shortCode>`.
3. When any authenticated user scans the code:
   - App fetches `/dynamic_resolutions/{shortCode}` online.
   - Enforces `active == true`, `expiresAtEpochMs`, and client-side rate-limited (`AttemptRateLimiter`) password verification if `passwordProtected == true`.
   - Increments `scanCount` atomically (`scanCount == existing.scanCount + 1`) and logs consented telemetry (`deviceModel`, `osVersion`, `regionLabel` redacted if consent is off).
4. Static codes work 100% offline with zero server dependencies; Dynamic codes explicitly notify the user when offline.
