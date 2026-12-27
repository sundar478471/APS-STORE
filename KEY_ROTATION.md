# Key Rotation & Cryptographic Lifecycle Policy — APS Stock

## 1. Overview
This document defines the cryptographic key management, storage, rotation schedule, and emergency revocation procedures for **APS Stock**. Security defense-in-depth relies on strict key isolation, hardware-backed key storage, and adherence to zero-hardcoded-secret principles.

---

## 2. Cryptographic Inventory & Key Classification

| Key / Secret Identifier | Storage Location | Access Control | Rotation Frequency | Purpose |
|-------------------------|------------------|----------------|--------------------|---------|
| **Android Keystore Biometric Keys** (`aps_stock_bio_key_<uid>`) | Android Keystore (Hardware-backed TEE/SE) | Application process tied to User UID & Biometric Prompt (`setUserAuthenticationRequired(true)`) | On user logout / biometric disable / account re-enrollment | Encrypts/decrypts user credentials locally for biometric re-auth |
| **EncryptedSharedPreferences Master Key** | Android Keystore (`MasterKey.KeyScheme.AES256_GCM`) | App private sandbox storage | On app data clear / uninstall / explicit reset | Encrypts local session and preference data |
| **Firebase Auth ID Tokens / Refresh Tokens** | Secure local storage (`EncryptedSharedPreferences`) / Firebase SDK internal memory | User session scope | Automatic expiration (Firebase token lifecycle ~1 hour) + explicit logout | Authenticates API requests and Firestore access |
| **Cloudflare Worker Secrets** (`FIREBASE_CLIENT_EMAIL`, `FIREBASE_PRIVATE_KEY`, `BREVO_API_KEY`) | Cloudflare Secrets Store (Encrypted at rest in Cloudflare edge environment) | Cloudflare Worker runtime execution context only | Annually or immediately upon suspected compromise | Server-side Firebase Admin SDK authentication and transactional email delivery |
| **App Signing Keystore** (`*.jks` / `*.keystore`) | Offline secure vault / CI/CD secure environment (GitHub Actions Secrets) | Release Build Pipeline only | Every 3–5 years (or per Google Play signing requirements) | Signs Android APK / AAB release artifacts |

---

## 3. Rotation Procedures

### 3.1 Android Keystore Biometric Keys
- **Trigger**: User log out, disabling biometric login, device biometric enrollment change (`setInvalidatedByBiometricEnrollment(true)`), or password change.
- **Process**: 
  1. `BiometricCipherHelper.deleteKey(uid)` deletes the key entry from `AndroidKeyStore`.
  2. Upon next login with biometrics enabled, a fresh AES-256 key is generated with a new random initialization vector (IV).
- **Old Keys**: Automatically destroyed by Android Keystore when deleted or invalidated.

### 3.2 EncryptedSharedPreferences Master Key
- **Trigger**: App re-installation, explicit security reset, or OS master key rotation.
- **Process**: Managed automatically by `androidx.security.crypto`. If keystore invalidation occurs, fallback or session invalidation triggers a fresh login prompt.

### 3.3 Cloudflare Worker Secrets (`FIREBASE_PRIVATE_KEY`, `BREVO_API_KEY`)
- **Trigger**: Scheduled annual rotation, personnel changes, or suspected secret exposure.
- **Process**:
  1. Generate new service account key in Firebase Console (or new API key in Brevo Dashboard).
  2. Update Cloudflare Worker secrets via wrangler CLI:
     ```bash
     wrangler secret put FIREBASE_PRIVATE_KEY
     wrangler secret put BREVO_API_KEY
     ```
  3. Verify worker health endpoint (`/api/v1/health`) and sync/forgot-password functionality.
  4. Revoke the old service account key in Firebase Console / Brevo Dashboard immediately.

### 3.4 App Signing Keystore
- **Trigger**: Key expiration, loss of signing key, or organizational migration.
- **Process**: Follow Google Play App Signing key upgrade protocol if using Play App Signing, or generate a new secure upload key and update CI/CD secrets.

---

## 4. Emergency Revocation Protocol
In the event of a suspected or confirmed key compromise:
1. **Immediate Revocation**: Revoke the compromised secret at the provider source (Firebase Console for Service Account / Brevo Dashboard for API key).
2. **Edge Update**: Update Cloudflare Worker secrets immediately.
3. **Client Session Invalidation**: Force-expire active user sessions by revoking Firebase Auth refresh tokens or updating server-side token validation constraints.
4. **Audit & Log Review**: Inspect Cloudflare Worker logs and Firebase Authentication logs for unauthorized activity.
