# Permanent Super Admin Bootstrap & Cloud Functions Setup Guide

- **Firebase Project ID**: `gen-lang-client-0310291350`
- **Firestore Database ID**: `ai-studio-android-labelpro-f47e6646-0df8-4bf4-ad64-4b35c9018c70`
- **Cloud Functions Region**: `asia-southeast1`

- **Intended First Super Admin Email**: `ag.developer.co@gmail.com`

---

## 1. Firebase Console Setup
1. Open the [Firebase Console](https://console.firebase.google.com/) and select project **`gen-lang-client-0310291350`**.
2. Upgrade the project to the **Blaze (Pay-as-you-go)** plan (required to deploy Cloud Functions v2).
3. Under **Build -> Authentication -> Sign-in method**, confirm **Google** is enabled (already provisioned for this Android app). *(Optional: enable Email/Password only if you also add an email/password sign-in flow.)*
4. Under **Build -> Firestore Database**, confirm database **`ai-studio-android-labelpro-f47e6646-0df8-4bf4-ad64-4b35c9018c70`** is active.
5. Sign in to LabelPro Business normally using **`ag.developer.co@gmail.com`** via Google Sign-In so your verified Firebase Authentication account exists.

## 2. Configure Firebase Admin SDK Securely
Never commit a service account key JSON file into the repository or bundle it in the Android app.
From a trusted local machine or CI/CD environment:

```bash
# Option A (recommended): Google Cloud Application Default Credentials
gcloud auth application-default login
gcloud config set project gen-lang-client-0310291350

# Option B: Dedicated service account key stored outside the repo
# (IAM roles: Firebase Authentication Admin + Cloud Datastore User)
export GOOGLE_APPLICATION_CREDENTIALS="/secure/path/outside/repo/service-account.json"
```

## 3. Install, Test & Deploy Cloud Functions + Rules
```bash
npm install -g firebase-tools
firebase login
firebase use gen-lang-client-0310291350

cd functions
npm install
npm run build
npm test
cd ..

firebase deploy --only functions,firestore:rules
```

Deployed HTTPS callable functions (`asia-southeast1`):
- `verifySuperAdminStatus`
- `listSuperAdminOverview`
- `inviteSuperAdmin`
- `grantSuperAdminAccess`
- `revokeSuperAdminAccess`
- `cancelSuperAdminInvite`

## 4. Run the One-Time First Super Admin Bootstrap Script
First dry-run to confirm your account exists and has `emailVerified: true`:

```bash
cd functions
npm run bootstrap:super-admin -- --email=ag.developer.co@gmail.com --dry-run
```

Then run for real:

```bash
npm run bootstrap:super-admin -- --email=ag.developer.co@gmail.com
```

This script:
1. Looks up your Firebase Auth UID by verified email.
2. Assigns custom claim `superAdmin: true` (preserving other claims).
3. Creates `platformAdmins/{uid}` with `uid`, `email`, `role: "super_admin"`, `status: "active"`, `isBootstrapOwner: true`, `createdAt`, and `createdBy: "bootstrap_script"`.
4. Locks `platformConfig/superAdminBootstrap` so the bootstrap cannot be re-run accidentally.
5. Creates an in-app notification and immutable `SUPER_ADMIN_BOOTSTRAPPED` audit log entry.

## 5. Verify Your Super Admin Access
1. Open the LabelPro Business app -> **Settings -> Account Security**.
2. Tap **Refresh Authorization Claims** (or sign out and back in).
3. Confirm the badge switches to **SUPER ADMIN**, showing `Claim: true`, `Email Verified`, and `Record: active`.
4. Open **Super Admin Console -> Super Admin Management** and tap **Sync Backend** to confirm Cloud Functions connectivity.

## 6. Add Additional Super Admins
1. Ask the target user to sign in normally so their verified Firebase Auth account exists.
2. Open **Super Admin Console -> Super Admin Management**.
3. Tap **Invite by Email** to verify account existence and email verification status.
4. Tap **Grant Access** (enter their verified email and confirm). The `grantSuperAdminAccess` Cloud Function sets `superAdmin: true`, creates/updates `platformAdmins/{uid}`, notifies them, and logs `ADMIN_GRANTED`.
5. The new admin taps **Refresh Authorization Claims** (or re-signs in) to activate access.

## 7. Revoke Super Admin Access
1. Open **Super Admin Console -> Super Admin Management**.
2. Locate the administrator (self-revocation and primary bootstrap owner revocation are blocked for safety).
3. Tap **Revoke Access & Tokens** and confirm. The `revokeSuperAdminAccess` Cloud Function removes `superAdmin`, sets `status: "revoked"`, calls `revokeRefreshTokens(uid)` to invalidate active sessions immediately, notifies the user, and logs `ADMIN_REVOKED`.
