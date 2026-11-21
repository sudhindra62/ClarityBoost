# CI/CD Setup & Secrets Guide

To ensure the GitHub Actions workflows run successfully, you need to configure the following secrets in your GitHub repository (`Settings > Secrets and variables > Actions > New repository secret`):

## 1. Keystore Secrets
The pipelines decode your keystore file dynamically to sign the AAB.

- `KEYSTORE_FILE`: Base64 encoded `.jks` file.
  - To generate this, run the following command on your terminal:
    ```bash
    openssl base64 -in your-release-key.jks -out keystore.txt -A
    ```
  - Copy the entire contents of `keystore.txt` and paste it as the `KEYSTORE_FILE` secret.
- `KEYSTORE_PASSWORD`: The password used to create the keystore.
- `KEY_ALIAS`: The alias name given to the key.
- `KEY_PASSWORD`: The password for the specific key alias.

## 2. Google Play Developer account
To allow Fastlane to upload your app directly to the Play Store, you need a Service Account JSON.

- `PLAY_STORE_JSON_KEY`: The raw contents of your Service Account JSON file.
  - **How to create:**
    1. Go to Google Play Console > Setup > API access.
    2. Click 'Create new service account'.
    3. In Google Cloud Platform, follow the link to IAM & Admin > Service Accounts.
    4. Create a Service Account, grant it the "Service Account User" role, or appropriate Play Console permissions within Play Console (Release Manager).
    5. Generate a new JSON key under 'Keys' tab.
    6. Paste the entire JSON content into this secret.

## 3. Firebase / Crashlytics
For uploading mapping files (deobfuscation) to Crashlytics.

- `FIREBASE_APP_ID`: Your Android App ID from Firebase (e.g., `1:1234567890:android:abcde12345`). Find this in Firebase Console > Project Settings.

## 4. Slack Notifications
- `SLACK_WEBHOOK_URL`: A webhook URL from Slack to notify your team when a build is deployed.
  - Create this by adding an "Incoming WebHooks" integration in your Slack workspace.

## Version Management Note
We have updated `build.gradle.kts` to auto-increment `versionCode` using the `GITHUB_RUN_NUMBER` provided by GitHub Actions:
```kotlin
versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
```
This ensures every build mapped to CI has a unique code!
