# Phase 5: Testing & Verification Plan

## 1. FCM Testing

### Sending from Firebase Console
1. Go to Firebase Console -> Engage -> Messaging
2. Click "New campaign" -> "Notifications"
3. Enter Title and Text.
4. Click "Send test message".
5. Enter the FCM registration token of your test device (logged in Logcat on app start).
6. Click "Test".

### Sending via cURL
To send a data payload deep link test:
```bash
# Get OAuth2 token via Google Auth Library or `gcloud auth print-access-token`
ACCESS_TOKEN="ya29.c.b0..."

curl -X POST -H "Authorization: Bearer $ACCESS_TOKEN" \
   -H "Content-Type: application/json" \
   -d '{
     "message": {
       "token": "YOUR_DEVICE_FCM_TOKEN",
       "notification": {
         "title": "Enhancement Complete!",
         "body": "Tap to view your image."
       },
       "data": {
         "route": "result_screen/job123"
       }
     }
   }' \
   "https://fcm.googleapis.com/v1/projects/clarityboost/messages:send"
```

### Testing App States
* **Foreground:** Notification sent to `FirebaseMessagingService`. Check if your local `NotificationBuilder` displays it (or suppresses it if desired).
* **Background:** Handled by Google Play Services system tray. Tap intent opens `MainActivity`.
* **Killed/Force Stopped:** Same as background on pure Android, but OEM killed states (Xiaomi/Oppo) might swallow the FCM. See Battery Optimization below.

### Testing Deep Links
Include `"route": "history_screen"` in the `data` payload of the cURL command. Click the notification, verify if the app routes to the History screen correctly via `DeepLinkHandler`.

---

## 2. Unit Tests

Unit tests have been created in `app/src/test/java/com/clarityboost/app/`:
* `NotificationPreferencesRepositoryTest.kt`: Edge cases for quiet hours (midnight crossover) and preference saving.
* `DeepLinkHandlerTest.kt`: Parsing of standard routes and fallback for malformed URLs.
* `DailyStreakManagerTest.kt`: Asserts streak increments on consecutive days, resets when missed, and rewards given on milestones.
* `FcmTokenManagerTest.kt`: Verifies arrayUnion behaves correctly on token refresh and delete logic on logout.

---

## 3. Cloud Function Tests

If you are writing tests for your Firebase Cloud Functions (`firebase-tools` framework):
* **sendEnhancementCompleteNotification**: Monitor Firestore `enhanced_images` path `onCreate` or `onUpdate` to trigger payload to `users/{uid}`.
* **sendPromoNotification**: Validate that the function correctly filters out `users` collection elements that do not have `notifPromos` flag enabled.
* **cleanupInvalidFcmTokens**: Check if `UNREGISTERED` error from `admin.messaging().sendToDevice()` is caught and the associated string is pulled from arrays in Firestore.

---

## 4. Notification Permission Testing (Android 13+)

1. Verify `Manifest.permission.POST_NOTIFICATIONS` is requested at runtime.
2. Deny the permission. App should function normally without crashes.
3. Check `shouldShowRequestPermissionRationale`.
4. Tests have handled gracefully catching permissions.

---

## 5. Engagement Feature Testing

* **In-App Review**: Deploy via internal app sharing in Play Console to test the Review flow explicitly.
* **In-App Update**: Set `minimumAppVersion` in Firestore higher than `BuildConfig.VERSION_CODE` and assert forced update screen blocks UI.
* **WhatsNewDialog**: Set DataStore `last_seen_version_code` to -1. Dialog should prompt immediately.
* **Streak Counter**: Test timezone spoofing using emulator ADB `adb shell date 081912302026.00`. Assert the Calendar logic correctly parses "yesterday" using `Calendar.DAY_OF_YEAR`.

---

## 6. Common Phase 5 Errors and Fixes

* **FCM missing when killed on Xiaomi/OPPO:** 
  **Fix**: Show the `BatteryWhitelistDialog` to ask user to ignore battery optimization.
* **POST_NOTIFICATIONS crash Android 12:** 
  **Fix**: Added SDK_INT check `if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)` before requesting permission.
* **Deep link not working on cold start:** 
  **Fix**: Re-checked `intent.data` mapping inside MainActivity `onCreate` block after standard composition.
* **onNewToken not called:** 
  **Fix**: Delete InstanceID explicitly if `FirebaseAuth` clears state entirely.
* **Exact alarms denied on Android 12+ (AlarmManager):** 
  **Fix**: Switched to `WorkManager` instead of repeating AlarmManager to avoid `SCHEDULE_EXACT_ALARM` requirements for simple periodic reminders.
* **In-App Review APIs silently not showing:**
  **Explanation**: The Play Store rate-limits reviews severely (often no more than once a month, regardless of your tracking). Use internal testing tracks to debug.

---

## 7. India-specific Notification Considerations

Manufacturers aggressively kill background services to save battery power.
* Implemented `BatteryWhitelistDialog.kt` to trigger dynamically based on `Build.MANUFACTURER`.
* Users are automatically prompted `Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` for these specific platforms, improving daily active user retention greatly.

### BatteryWhitelistDialog.kt
```kotlin
package com.clarityboost.app.presentation.dialogs

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.clarityboost.app.data.local.DataStoreManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun BatteryWhitelistDialog(
    context: Context,
    dataStoreManager: DataStoreManager,
    firestore: com.google.firebase.firestore.FirebaseFirestore,
    auth: com.google.firebase.auth.FirebaseAuth,
    onDismiss: () -> Unit
) {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    var showDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val dataStore = dataStoreManager.dataStore
    val HAS_SHOWN_BATTERY_PROMPT = booleanPreferencesKey("has_shown_battery_prompt")

    val manufacturer = Build.MANUFACTURER.lowercase()
    val needsOptimization = manufacturer in listOf("xiaomi", "oppo", "vivo", "realme", "huawei", "letv")

    LaunchedEffect(Unit) {
        val prefs = dataStore.data.first()
        val hasShown = prefs[HAS_SHOWN_BATTERY_PROMPT] ?: false

        if (!hasShown && needsOptimization && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                try {
                    val uid = auth.currentUser?.uid
                    if (uid != null) {
                        val docInfo = kotlinx.coroutines.tasks.await(firestore.collection("users").document(uid).get())
                        val totalEnhancements = docInfo.getLong("totalEnhancements") ?: 0L
                        if (totalEnhancements >= 1) {
                            showDialog = true
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = {
                scope.launch {
                    dataStore.edit { it[HAS_SHOWN_BATTERY_PROMPT] = true }
                    showDialog = false
                    onDismiss()
                }
            },
            title = {
                Text(
                    text = "Don't Miss Enhancements!",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    "Your device ($manufacturer) heavily restricts background apps. To receive timely notifications when your enhancements are complete, please allow ClarityBoost to run in the background."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            dataStore.edit { it[HAS_SHOWN_BATTERY_PROMPT] = true }
                            showDialog = false
                            
                            val intent = Intent().apply {
                                action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                            onDismiss()
                        }
                    }
                ) {
                    Text("Allow Background Use")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            dataStore.edit { it[HAS_SHOWN_BATTERY_PROMPT] = true }
                            showDialog = false
                            onDismiss()
                        }
                    }
                ) {
                    Text("Maybe Later")
                }
            }
        )
    }
}
```
