# Phase 2 Testing & Verification Checklist

## 1. Unit Tests
All required test files are located in:
- `android-app/app/src/test/java/com/clarityboost/app/data/repository/ProcessingHistoryRepositoryTest.kt`
- `android-app/app/src/test/java/com/clarityboost/app/domain/usecase/CreateEnhancementJobUseCaseTest.kt`
- `android-app/app/src/test/java/com/clarityboost/app/domain/usecase/ApplyReferralCodeUseCaseTest.kt`
- `android-app/app/src/test/java/com/clarityboost/app/presentation/viewmodel/HistoryViewModelTest.kt`

## 2. Firestore Emulator Setup
**firebase.json Configuration:**
See `firebase.json` in the root directory.

**Terminal Commands to run locally:**
```bash
firebase emulators:start --only firestore
```

**Connect Android App to Emulator:**
In your `FirebaseModule.kt` configure `FirebaseFirestore` to connect to your local machine IP (typically `10.0.2.2` for Android Emulator):
```kotlin
val firestore = FirebaseFirestore.getInstance()
// 10.0.2.2 is the special IP alias to the host loopback interface in Android Emulator
firestore.useEmulator("10.0.2.2", 8080)
```

## 3. Firestore Indexes
See `firestore.indexes.json` for the exact definitions of the composite indexes required for filtering the history list.
To deploy these indexes from the CLI:
```bash
firebase deploy --only firestore:indexes
```

## 4. Firestore Security Rules
See `firestore.rules` for the complete final rules covering `users`, `processing_history`, `processing_queue`, `app_config`, and `referrals`.

## 5. Common Phase 2 Errors and Fixes

**FAILED_PRECONDITION: The query requires an index — fix**
- **Cause**: Filtering on multiple fields (e.g., `userId` + `isFavorited`) without a composite index.
- **Fix**: The error log generates a direct link to the Firebase Console to build the exact index. Click the link to create the index, or use `firebase deploy --only firestore:indexes` with the provided `firestore.indexes.json`.

**Firestore snapshot listener memory leak — fix**
- **Cause**: Leaving `addSnapshotListener` active when the ViewModel/Activity is destroyed.
- **Fix**: `addSnapshotListener` returns a `ListenerRegistration`. You must call `.remove()` when cleaning up. If using Kotlin Coroutines `callbackFlow`, use `awaitClose { listener.remove() }` to guarantee cleanup when the flow collection stops.

**DataStore IOException on first launch — fix**
- **Cause**: Trying to read Proto DataStore when the file doesn't exist or migration fails, leading to corruption or empty reads causing UI crashes.
- **Fix**: Catch `IOException` and return the default instance in the `Serializer`.
```kotlin
override suspend fun readFrom(input: InputStream): AppConfigProto {
    return try {
        AppConfigProto.parseFrom(input)
    } catch (e: InvalidProtocolBufferException) {
        throw CorruptionException("Cannot read proto.", e)
    } catch (e: IOException) {
        AppConfigProto.getDefaultInstance()
    }
}
```

**Coil image not loading from Firebase Storage URL — fix**
- **Cause**: Firebase Storage requires an authentication token and proper URL structure. The standard URL might just be `gs://...` which Coil cannot natively load without a custom fetcher.
- **Fix**: Retrieve the HTTP download URL via `FirebaseStorage.getInstance().getReferenceFromUrl(...).downloadUrl.await()` before passing it to Coil, OR use FirebaseUI Storage for Coil which natively handles `StorageReference`.
```kotlin
val url = storageRef.downloadUrl.await().toString()
AsyncImage(model = url, ...)
```
