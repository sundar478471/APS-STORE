# Security Incident Response Plan — APS Stock

## 1. Purpose
This document establishes standard operating procedures (SOPs) for detecting, containing, investigating, and remediating security incidents affecting **APS Stock** (Android application, Firebase backend, Cloudflare Worker, and Cloudflare D1 database).

---

## 2. Incident Severity Levels

| Severity | Description | Examples | Response SLA |
|----------|-------------|----------|--------------|
| **CRITICAL (P1)** | Active data breach, unauthorized administrative access, service account private key leakage, database exposure. | Leaked `FIREBASE_PRIVATE_KEY` in git history, unauthorized admin role escalation. | Immediate (< 1 hour) |
| **HIGH (P2)** | Compromised user account, repeated failed authentication/brute force attacks, synchronization corruption. | Compromised staff account with inventory tampering. | < 4 hours |
| **MEDIUM (P3)** | Rate limit triggering, anomalous request volume, non-sensitive configuration error. | Brevo API key rate limit exhaustion or minor sync anomaly. | < 24 hours |
| **LOW (P4)** | Minor warning, non-critical log anomaly. | Invalid login attempts below threshold. | < 72 hours |

---

## 3. Incident Response Lifecycle Phases

Every security incident must follow the **7-step containment and resolution lifecycle**:
1. **Contain**
2. **Revoke**
3. **Rotate**
4. **Investigate**
5. **Restore**
6. **Verify**
7. **Document**

---

## 4. Scenario-Specific Playbooks

### 4.1 Leaked Server Secret / API Key (`FIREBASE_PRIVATE_KEY`, `BREVO_API_KEY`)
- **Contain**: Immediately disable the leaked credential at the provider dashboard (Firebase IAM / Brevo API settings).
- **Revoke**: Revoke old token/key.
- **Rotate**: Generate new credential and update Cloudflare Worker secret (`wrangler secret put`).
- **Investigate**: Check Cloudflare Worker logs and Firebase audit logs to determine if unauthorized requests were made using the leaked key.
- **Restore**: Verify normal API operation via health check endpoint.
- **Verify**: Run automated tests and manual sync check.
- **Document**: Record incident timeline, root cause, and remediation steps in the incident log.

### 4.2 Compromised User / Administrator Account
- **Contain**: Disable the user account in Firebase Auth and Cloudflare D1 (`is_active = 0`).
- **Revoke**: Invalidate user sessions and force sign-out across all devices (`FirebaseAuth.getInstance().signOut()`).
- **Rotate**: Force password reset via secure recovery flow.
- **Investigate**: Review inventory transaction history and audit logs (`transactions`, `audit_logs`) associated with the user UID for unauthorized adjustments or bulk deletions.
- **Restore**: Roll back unauthorized inventory adjustments using recorded transaction reversals or backups.
- **Verify**: Confirm correct stock balance and reconciliation report status (`/api/v1/reconcile`).
- **Document**: Document compromised account ID and corrective actions.

### 4.3 Database Exposure / Firestore Rule Misconfiguration
- **Contain**: Immediately lock down Firestore security rules and Cloudflare Worker endpoints.
- **Investigate**: Determine scope of exposed data (Read vs Write access).
- **Restore**: Enforce strict security rules requiring authenticated user claims and role-based validation.
- **Verify**: Test Firestore security rules using Firebase emulator / security unit tests.
- **Document**: Document rule fix and verification results.

### 4.4 Synchronization Corruption / Outbox Conflict
- **Contain**: Pause automatic sync queue processing if systemic corruption is detected.
- **Investigate**: Compare Cloudflare D1 database state with Firestore and local outbox states using the reconciliation endpoint (`/api/v1/reconcile`).
- **Restore**: Apply idempotent reconciliation patches or re-sync authoritative records.
- **Verify**: Ensure reconciliation report returns 0 discrepancies across all tables (`items`, `categories`, `brands`, `units`, `transactions`).
- **Document**: Record synchronization anomaly details and resolution.
