# Phase 1 Verification Checklist & Fixes

## 1. Firebase Console Setup Checklist

Please follow these steps in your Firebase Console (console.firebase.google.com):

*   [ ] **Enable Email/Password Auth:**
    *   Go to **Authentication** > **Sign-in method**.
    *   Click **Add new provider** > **Email/Password**.
    *   Enable the toggle and click **Save**.
*   [ ] **Enable Google Auth & Add SHA-1 Fingerprint:**
    *   Go to **Authentication** > **Sign-in method**.
    *   Click **Add new provider** > **Google**.
    *   Enable it, select a project support email, and click **Save**.
    *   **Terminal command to get SHA-1 (run in app root):**
        ```bash
        ./gradlew signingReport
        ```
        *(Look for the SHA-1 under the `debug` variant).*
    *   Go to **Project Settings** (gear icon) > **Your apps** > **Android**.
    *   Click **Add fingerprint** and paste your SHA-1 key. Download the updated `google-services.json` and replace the one in your `android-app/app/` folder.
*   [ ] **Create Firestore Database:**
    *   Go to **Firestore Database** > **Create database**.
    *   Select **Production mode** (or Test mode if starting out, but ensure your security rules restrict access to authenticated users only).
    *   Choose a region close to your users (e.g., `us-central1`).
*   [ ] **Set up Firestore Indexes:**
    *   For the `enhancements` collection, if you query by `userId` and order by `createdAt` descending, you will need a composite index.
    *   Go to **Firestore Database** > **Indexes** > **Composite**.
    *   Collection ID: `enhancements`
    *   Fields: `userId` (Ascending), `createdAt` (Descending).

---

## 2. Common Errors and Fixes

*   **`PlatformException: sign_in_failed`**
    *   **Cause:** The SHA-1 fingerprint for your debug or release keystore is missing in the Firebase Console, or the web client ID in your app does not match the one in `google-services.json`.
    *   **Fix:** Run `./gradlew signingReport`, copy the SHA-1, add it to your Firebase Project Settings, redownload `google-services.json`, and rebuild the app.
*   **`PERMISSION_DENIED` Firestore error**
    *   **Cause:** Firestore security rules are blocking the read/write request, often because the user is not authenticated or the rule incorrectly references `request.auth.uid`.
    *   **Fix:** Ensure your rules allow authenticated access to the user's own data. Example:
        ```javascript
        match /users/{userId} {
            allow read, write: if request.auth != null && request.auth.uid == userId;
        }
        ```
*   **`FirebaseNetworkException`**
    *   **Cause:** The device has no internet connection during an authentication attempt, or the app lacks the `INTERNET` permission.
    *   **Fix:** Ensure `<uses-permission android:name="android.permission.INTERNET" />` is in your `AndroidManifest.xml` (already added). Handle network errors gracefully in your ViewModel.
*   **Google Sign-In not showing account picker**
    *   **Cause:** Previous sign-in state is cached and automatically selects the last used account, or the Credential Manager setup has an incorrect Web Client ID.
    *   **Fix:** If using standard GoogleSignIn, call `googleSignInClient.signOut()` before starting the intent to force the picker. If using Credential Manager, ensure `setAutoSelectEnabled(false)` is set on the `GetGoogleIdOption`.

---

## 3. Performance Checklist & Fixes Applied

*   [x] **Verify Firestore offline persistence is enabled**
    *   **Implementation:** In `FirebaseModule.kt`, we explicitly set `persistentCacheSettings` when providing the `FirebaseFirestore` singleton.
*   [x] **Verify auth state is cached**
    *   **Implementation:** Using `FirebaseAuth.getInstance().currentUser` allows the app to check the session synchronously on launch, bypassing the login screen immediately without a network call.
*   [x] **Verify Splash Screen shows no white flash on dark mode**
    *   **Implementation:** Created `/android-app/app/src/main/res/values-night/themes.xml` (Dark Mode specific theme) to set `windowSplashScreenBackground` to `#121212`, preventing the blinding white flash when starting the app in dark mode.
