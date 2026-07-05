# Android Vitals Compliance Checklist

## 1. ANR Rate (Target < 0.47%)
- **Detection:**
  - Use StrictMode in `onCreate()` for Debug builds to capture disk/network on main thread.
  - Review Firebase Crashlytics ANR reports (specifically traces with 'main' state=BLOCKED or WAITING).
  - Use Android Studio Profiler (CPU) to record method traces when frames drop.
- **Fixes applied:**
  - Moved image bitmap processing (watermarks, resizing) to `Dispatchers.Default`.
  - Used `App Startup` to offload libraries like AdMob and Remote Config to `Dispatchers.IO`.
  - Room/Firestore operations are strictly using Coroutines (`suspend`) on background threads.

## 2. Crash Rate (Target < 1.09%)
- **Prevention Checklist:**
  - Catch standard exceptions and map them to `Result.failure` rather than app crashes.
  - Safely unwrap nullable references from intents/deep links.
  - Wrap third-party SDK calls in try-catch.
  - Do not use `!!` (double bang) for null assertion; use `?:` fallback or `let`.
  - Use `CrashlyticsCollectionEnabled(!BuildConfig.DEBUG)` so dev crashes don't pollute vitals.
  - Listen to `Lifecycle.Event` properly before attempting UI navigation from background async callbacks.

## 3. Excessive Wakeups (AlarmManager)
- **Audit:**
  - App uses `WorkManager` (which delegates to `JobScheduler`) instead of `AlarmManager` for scheduled tasks (e.g., Cache Cleanup, Business Metrics).
  - No `setRepeating` alarms are present.

## 4. Excessive Background WiFi Scans
- **Audit:**
  - No location tracking or background Wi-Fi scanning APIs are used in this app.

## 5. Stuck Partial Wake Locks
- **Audit:**
  - We do not acquire partial wake locks manually (e.g., `PowerManager.newWakeLock()`).
  - Rely exclusively on `WorkManager` to finish background execution natively.

## 6. Rendering Performance (Target < 16ms/frame)
- **Checklist:**
  - Added `key()` blocks to `LazyVerticalGrid` and `LazyColumn`.
  - Used `@Stable`/`@Immutable` on UI state classes.
  - Extracted stable callbacks using `remember` or `rememberUpdatedState`.
  - Resized memory-heavy bitmaps before binding to the UI (`coil...size(300)`).
