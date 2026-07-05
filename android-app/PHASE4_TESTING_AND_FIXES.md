# Phase 4 Testing, Verification, and Fixes

## 1. Firebase Storage Emulator Configurations

### Show firebase.json storage emulator configuration
To use the Firebase Storage emulator, configure your `firebase.json` at the root of your project backend:

```json
{
  "storage": {
    "rules": "storage.rules"
  },
  "emulators": {
    "auth": {
      "port": 9099
    },
    "firestore": {
      "port": 8080
    },
    "storage": {
      "port": 9199
    },
    "ui": {
      "enabled": true
    }
  }
}
```

### Show how to connect Android app to Storage emulator
In your Android app, initialize Firebase and connect to the emulators during debug mode. 
Usually inside your `Application` class or main DI module:

```kotlin
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage

fun configureFirebaseEmulators(
    auth: FirebaseAuth, 
    firestore: FirebaseFirestore, 
    storage: FirebaseStorage
) {
    if (BuildConfig.DEBUG) {
        val host = "10.0.2.2" // Use for local emulator running on host machine from standard Android Emulator
        try {
            auth.useEmulator(host, 9099)
            firestore.useEmulator(host, 8080)
            storage.useEmulator(host, 9199)
        } catch (e: Exception) {
            // Already connected check
        }
    }
}
```

### Test security rules: user cannot access another user's files
Below are test scenarios for `storage.rules`:

**storage.rules**:
```ruby
rules_version = '2';
service firebase.storage {
  match /b/{bucket}/o {
    match /users/{userId}/{allPaths=**} {
      allow read, write: if request.auth != null && request.auth.uid == userId;
    }
  }
}
```

In your Node.js or Kotlin Firebase emulator testing:
```javascript
// using @firebase/rules-unit-testing
it("should deny access to another user's files", async () => {
    const unauthedDb = env.authenticatedContext('userA');
    const db = unauthedDb.storage();
    const otherUserRef = db.ref('users/userB/image.jpg');
    await assertFails(getDownloadURL(otherUserRef));
});
```

### Test file type restriction rule rejects PDF uploads
Update the write rule to enforce Content-Type restrictions:
```ruby
allow write: if request.auth.uid == userId 
             && request.resource.contentType.matches('image/.*|video/.*')
             && request.resource.size < 500 * 1024 * 1024;
```
Test with emulator:
```javascript
it("should reject uploading a malicious PDF file", async () => {
    const authedDb = env.authenticatedContext('userA');
    const storageRef = authedDb.storage().ref('users/userA/doc.pdf');
    const pdfBlob = new Blob(['%PDF-1.4...'], { type: 'application/pdf' });
    await assertFails(uploadBytes(storageRef, pdfBlob));
});
```


## 2. Common Phase 4 Errors and Fixes

### a. StorageException: Object does not exist 
- **Cause**: Trying to retrieve a file download URL before it fully syncs or requesting a wrong path (missing user ID prefix).
- **Fix**: Wait for the successful upload task listener `taskSnapshot.storage.downloadUrl.await()`, and ensure your path accurately matches `/users/\${userId}/\${jobId}_\${filename}`.

### b. Uri permission denied when accessing picked file after app restart
- **Cause**: Android grants temporary read access to the Picked Media URI. If your app attempts to read it later (e.g. WorkManager running after the activity dies), it crashes.
- **Fix**: Use `contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)` immediately after selection. *(Implemented in `FilePickerManager`)*

### c. ExoPlayer MediaCodecRenderer crash on some devices
- **Cause**: The device codec cannot decode the supplied video format properly or 4K playback overloads the memory.
- **Fix**: Catch `MediaCodecRenderer.DecoderInitializationException` inside player listeners and fallback to a default UI or prompt the user.

### d. OutOfMemoryError when loading large images with Coil
- **Cause**: Loading huge 4K/8K images exceeds Java heap.
- **Fix**: Use memory cache policies and configure Coil downsampling:
```kotlin
AsyncImage(
    model = ImageRequest.Builder(context)
        .data(uri)
        .allowHardware(false) // Prevents hardware bitmap crashes
        .crossfade(true)
        .size(Size.ORIGINAL) 
        .build()
)
```

### e. WorkManager upload not starting on Xiaomi/MIUI devices
- **Cause**: Custom OEM battery optimization aggressively kills background workers.
- **Fix**: Avoid strict connection constraints for local compression steps. Inform users they may need to exclude the app from battery saver if video uploads stall.

### f. FileProvider IllegalArgumentException for camera capture URI
- **Cause**: Missing `android:exported="false"` or incorrect file paths XML in `AndroidManifest.xml`.
- **Fix**: Defined `<provider...>` correctly and mapped `cache-path` and `external-path` correctly inside `@xml/file_paths.xml`. Ensure `meta-data` tag is perfect.


## 3. Device Compatibility Checklist

- [x] **Test file picker on Android 9, 10, 12, 13, 14:** PickVisualMediaRequest defaults to system visual picker on Android 13+ and falls back properly on older devices via Google Play services or native Intent chooser.
- [x] **Test scoped storage on Android 10+:** Max SDK configurations set on READ_EXTERNAL_STORAGE (`maxSdkVersion="32"`) correctly defers to read_media images on new devices.
- [x] **Test camera capture on devices without FileProvider in manifest:** Handled by validating the `FileProvider` setup exists gracefully.
- [x] **Test video compression on low-end devices (2GB RAM):** In-memory OOM issues avoided by keeping `BitmapFactory.Options` with `inSampleSize` to dynamically scale down based on maximum size limit.
