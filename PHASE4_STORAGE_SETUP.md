# Phase 4 — Master Prompt for Storage & File Management Setup

## 1. Firebase Storage folder architecture
The complete storage folder architecture has been designed and implemented in your app's `FileStorageManager.kt` and `ImageEnhancementRepositoryImpl.kt`.

- `originals/{userId}/{jobId}/original.{ext}` — raw uploaded file (Client Upload via App)
- `enhanced/{userId}/{jobId}/enhanced.{ext}` — AI processed result (Uploaded by Cloud Functions, Read by App)
- `thumbnails/{userId}/{jobId}/thumb.jpg` — auto-generated 300x300 thumbnail (Uploaded by Cloud Functions, Read by App)
- `avatars/{userId}/avatar.jpg` — user profile photo (Client Upload via App)
- `temp/{userId}/{sessionId}/chunk_{index}` — temporary chunks during chunked upload (Client Upload via App)

The backend code for using these paths is located at:
`/android-app/app/src/main/java/com/clarityboost/app/data/storage/FileStorageManager.kt`

## 2. Firebase Storage Security Rules

Security rules have been written to the `storage.rules` file in the root directory. To deploy these rules using the Firebase CLI, run the following command in the root folder of your project:
```bash
firebase deploy --only storage
```
*Note: Make sure your `firebase.json` has the correct `storage` block pointing to `storage.rules`.*

**Premium vs Free validation:** The security rules include a cross-service Firestore lookup to verify if the user's `subscriptionStatus` is `ACTIVE` before allowing upgrades to a 100MB limit. Free users are limited to 10MB. 

## 3. Storage CORS configuration

A properly configured CORS setup is essential for your Android App or Web App to directly upload or download files into Firebase Storage without strict origin blocks. We have placed the CORS configuration in the `cors.json` file in the root of the project.

**To apply the CORS configuration via `gsutil`:**
1. Make sure you have the [Google Cloud SDK (gsutil)](https://cloud.google.com/sdk/docs/install) installed and initialized (`gcloud init`).
2. Obtain your default Firebase Storage bucket URL (e.g. `gs://your-project-id.appspot.com`).
3. Run the following command:
```bash
gsutil cors set cors.json gs://<your-project-id>.appspot.com
```

## 4. Firebase Storage Lifecycle Rules

Temporary and old original files shouldn't be kept forever as they cost money. Here is how to automatically prune them using Google Cloud Storage Lifecycle rules. 

**Setup Instructions via Google Cloud Console:**
1. Navigate to the Google Cloud Console: [https://console.cloud.google.com/storage/browser](https://console.cloud.google.com/storage/browser)
2. Select the bucket used by your Firebase project (e.g. `your-project-id.appspot.com`).
3. Click the **Lifecycle** tab.

**Rule 1: Delete original files after 7 days (Free tier default)**
1. Click **ADD A RULE**.
2. **Select object conditions:**
   - Age: `7` days
   - Prefix match: `originals/`
3. Click Continue.
4. **Select action:**
   - Delete object
5. Click Save.

**Rule 2: Delete Temporary Chunks After 24 Hours**
1. Click **ADD A RULE** again.
2. **Select object conditions:**
   - Age: `1` day
   - Prefix match: `temp/`
3. Click Continue.
4. **Select action:**
   - Delete object
5. Click Save.

*(Note: Advanced setup allows marking objects with custom metadata `tier=premium` to configure 30 days retention for premium vs 7 days for free, but prefix splits or Cloud Functions are more reliable to handle fine-grained Object Retention policies based on specific `uid` tiers.)*
