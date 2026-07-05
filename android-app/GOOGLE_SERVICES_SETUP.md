# Firebase google-services.json Setup

To connect the Android application to Firebase (Auth, Firestore, Storage, Crashlytics, Analytics, FCM), please follow these step-by-step instructions.

### Step 1: Access the Firebase Console
1. Go to the [Firebase Console](https://console.firebase.google.com/).
2. Log in with your Google account.
3. Click on **Add project** (or select a pre-existing project if you already made one for your Web version).

### Step 2: Register your Android App in Firebase
1. On the Project Overview page, click the **Android icon** (or "Add app" > Android).
2. Enter the **Android package name** exactly as it appears in the `build.gradle.kts`:
   - `com.clarityboost.app`
3. Enter an App nickname (Optional): e.g. *ClarityBoost Pro*
4. **Debug signing certificate SHA-1** (Crucial if you intend to use Google Sign-In or Dynamic Links):
   - You can get this by running `./gradlew signingReport` in your Android Studio terminal.
5. Click **Register app**.

### Step 3: Download & Place the Config File
1. Click the **Download google-services.json** button.
2. Locate the downloaded file on your computer.
3. Move `google-services.json` directly into your Android project's `app` module directory:
   - Location: `android-app/app/google-services.json`
4. Click **Next** until you reach **Continue to console**.

### Step 4: Ensure Gradle Syncs
1. Open this `android-app` directory in **Android Studio**.
2. Go to `File > Sync Project with Gradle Files` (or click the elephant icon in the top right).
3. Ensure no errors occur. The `google-services` plugin declared in `build.gradle.kts` will process the file automatically.

### Step 5: Initialize Firebase Services (Already Coded)
Your application class `ClarityBoostApp` and Hilt modules are already wired to accept Firebase, and dependencies are securely provided in the `app/build.gradle.kts` file.
