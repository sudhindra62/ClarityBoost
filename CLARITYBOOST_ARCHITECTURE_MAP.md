# CLARITYBOOST — ARCHITECTURE & DEPENDENCY MAP
**Current Architecture vs. Target Local-First Production Evolution**

**Product:** ClarityBoost AI Image Enhancer  
**Platform:** Android (API 26–35, Target 35, Jetpack Compose, ONNX Runtime, OpenCV, ML Kit, WorkManager, Hilt)  
**Project Root:** `C:\ClarityBoost_AIStudio`  
**Audit Baseline Date:** October 18, 2026  

---

## 1. END-TO-END SCREEN NAVIGATION & DATA FLOW

The application utilizes Jetpack Navigation Compose with a single activity (`MainActivity.kt`) and a centralized navigation host (`NavGraph.kt`).

```mermaid
flowchart TD
    Splash["splash_screen (SplashScreen)"] -->|Onboarding Incomplete| Onboarding["onboarding_screen (OnboardingScreen)"]
    Splash -->|Onboarding Complete| Home["home_screen (HomeScreen)"]
    Onboarding -->|Finish| Auth["auth_screen (AuthScreen)"]
    Auth -->|Login/Register/Guest| Home

    subgraph Core_Enhance_Flow["Core Enhancement Journey"]
        Home -->|Enhance CTA (Current Route 1)| EnhanceBasic["enhance_screen (EnhanceScreen)"]
        Home -->|Enhance Another (Route 2)| EnhanceAdvanced["enhance_selection (EnhancementSelectionScreen)"]
        EnhanceBasic & EnhanceAdvanced -->|Submit Job| Progress["processing/{jobId} (ProcessingProgressScreen)"]
        Progress -->|WorkManager Success| Result["result/{jobId} (ResultScreen)"]
        Progress -->|WorkManager Failure| ProgressFail["Failed State (Retry / Contact Support)"]
        Result -->|Save| MediaStore["Public Gallery (Pictures/ClarityBoost)"]
        Result -->|Share| ShareIntent["WhatsApp / Instagram / System Chooser"]
        Result -->|Enhance Another| EnhanceAdvanced
    end

    subgraph Auxiliary_Screens["Auxiliary Journeys"]
        Home -->|Bottom Bar| History["history_screen (HistoryScreen)"]
        Home -->|Bottom Bar| Profile["profile_screen (UserProfileScreen)"]
        Home -->|TopBar Settings| Settings["settings_screen (SettingsScreen)"]
        Settings --> NotificationSettings["notification_settings_screen"]
        Settings --> StorageSettings["storage_settings_screen"]
        Settings --> PrivacySettings["privacy_settings_screen"]
        Settings --> DeleteAccount["delete_account_screen"]
        Settings --> LegalWebView["in_app_web_view_screen (Privacy Policy / Terms)"]
        Settings --> AnalyticsDebug["analytics_debug_screen"]
        Profile --> Subscription["subscription_screen"]
        Profile --> CreditPack["credit_pack_screen"]
        Profile --> GiftCredits["gift_credits_screen"]
    end
```

---

## 2. ENHANCEMENT PROCESSING & PERSISTENCE FLOW

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant UI as Compose UI (EnhanceScreen / SelectionScreen)
    participant VM as ViewModel (EnhanceViewModel / SelectionViewModel)
    participant Gate as EnhancementGatekeeper / CreditManager
    participant WM as WorkManager (SystemForegroundService)
    participant Worker as ImageEnhancementWorker
    participant AI as LocalImageEnhancer & ONNX Runtime
    participant Store as MediaStoreSaver & Public Gallery
    participant Hist as ProcessingHistoryRepository

    User->>UI: Select Image & Tap Enhance
    UI->>VM: startProductionEnhancement()
    VM->>Gate: Deduct Credit / Check Entitlement
    Gate-->>VM: Credit Confirmed
    VM->>WM: Enqueue OneTimeWorkRequest(ImageEnhancementWorker)
    VM->>UI: Navigate to processing/{jobId}
    WM->>Worker: doWork() on Dispatchers.IO
    Worker->>Worker: setForeground(Notification)
    Worker->>AI: enhance(inputUri, UPSCALE_4X, jobId)
    AI->>AI: Load & EXIF correct bitmap
    AI->>AI: OrtFaceRestorer (GFPGAN v1.4, 5-point landmark warp)
    AI->>AI: OrtUpscaler (Real-ESRGAN x4, 256x256 padded tiling)
    AI-->>Worker: Result Bitmap / Cache File
    Worker->>Store: saveImageToGallery(outputFile, "enhanced_jobId.jpg")
    Store-->>Worker: Public MediaStore Uri
    Worker->>Hist: updateJobStatus(jobId, "completed", galleryUri)
    Note over Worker,Hist: Current Gap: Hist writes only to Firestore; Room DB needed!
    Worker-->>WM: Result.success()
    UI->>User: Auto-navigate to result/{jobId}
    User->>UI: View Before/After Comparison & Share
```

---

## 3. REMOTE SERVICE BOUNDARIES & CLOUD INTEGRATION

The following table explicitly details all external dependencies, network usage, and offline behavior:

| Service / Integration | Protocol / SDK | Purpose in ClarityBoost | Online Requirement | Offline Degradation Behavior |
|---|---|---|:---:|---|
| **Core AI Inference** | Local ONNX Runtime / OpenCV | Facial reconstruction & 4x super-resolution | **NO (100% Local)** | Functions with full fidelity in airplane mode. Zero image data is transmitted. |
| **Google Play Billing** | `BillingClient 7.1.1` | Subscriptions and consumable credit packs | **YES** (for checkout) | Cached purchases queried; UI shows offline pricing when disconnected. |
| **Google Mobile Ads (AdMob)** | Google Mobile Ads SDK | Rewarded ads, banners, and interstitials | **YES** (for ad fill) | Gracefully returns no-fill; offline banner displayed; core processing uninterrupted. |
| **Firebase Auth** | `com.google.firebase:firebase-auth` | Optional email & Google Sign-In | **YES** (for login/signup) | Guest mode functions seamlessly offline without network connection. |
| **Firebase Firestore** | `com.google.firebase:firebase-firestore` | Remote user profile & cloud history sync | **YES** (for sync) | Current flaw: Fails offline because local Room database is missing. |
| **Firebase Analytics & Crashlytics** | Firebase SDK | Privacy-compliant app diagnostics | **YES** (for reporting) | Batches events locally; dispatches when network returns. Zero image data sent. |
| **Legal Documentation** | Local WebViews | Privacy Policy & Terms of Service | **NO (100% Local)** | Loads packaged HTML assets from `app/src/main/assets/legal/` offline. |

---

## 4. CURRENT ARCHITECTURE VS. PROPOSED TARGET ARCHITECTURE

### 4.1 Current Architecture Limitations
1. **Missing Offline Persistence Layer:** The app currently relies on `FirebaseFirestore` as its sole history store. If the user is offline or operating as a guest, history queries return empty or time out.
2. **Dual Enhancement Screens:** `EnhanceScreen.kt` (basic 4x) and `EnhancementSelectionScreen.kt` (full options, video, quality tiers) exist in parallel with disjoint navigation routes.
3. **Mocked Monetization Branches:** `GiftCreditsScreen.kt` contains synthetic success mocks (`delay(500); true`) rather than real Google Play Billing confirmation.
4. **Auth Dummy Bypass:** `AuthViewModel.kt` silently bypasses Firebase API key errors, masking configuration problems.

### 4.2 Proposed Target Architecture Evolution (Smallest Safe Changes)

```mermaid
flowchart TD
    subgraph UI_Target["Presentation Layer (Jetpack Compose + Material 3)"]
        Nav["Unified NavHost"]
        UnifiedEnhance["Unified EnhanceScreen (Options + Picker + Gatekeeper)"]
        UnifiedProgress["ProcessingProgressScreen (WorkManager Flow)"]
        UnifiedResult["ResultScreen (Before/After Slider + MediaStore Save)"]
        UnifiedHistory["HistoryScreen (Offline-First via Room Flow)"]
    end

    subgraph Local_Data_Target["Local-First Data Layer (100% Offline-Capable)"]
        RoomDB["AppDatabase (Room 2.6.x)"]
        JobEntity["EnhancementJobEntity (Local History & Status)"]
        PreferencesDS["PreferencesDataStore (User Settings & Streaks)"]
        WorkStateDS["WorkStateDataStore (Active WorkManager UUIDs)"]
    end

    subgraph Engine_Target["On-Device AI Engine (Frozen Models - Unaltered)"]
        ONNX_Face["OrtFaceRestorer (GFPGAN v1.4 Deterministic)"]
        ONNX_Upscale["OrtUpscaler (Real-ESRGAN x4 Padded Tiling)"]
        OpenCV_Ops["OpenCV 4.9.0 (Landmark Alignment & Color Science)"]
    end

    subgraph Cloud_Optional["Optional Cloud Services (Degrades Safely)"]
        PlayBillingClient["Google Play Billing (Verified Purchases)"]
        AdMobSDK["AdMob (Rewarded Ads for Free Tier)"]
        FirestoreSync["Firestore Sync (Optional Cloud Backup if Authenticated)"]
    end

    Nav --> UnifiedEnhance --> UnifiedProgress --> UnifiedResult
    UnifiedResult --> UnifiedHistory
    UnifiedEnhance & UnifiedProgress --> RoomDB & PreferencesDS
    UnifiedProgress --> Engine_Target
    RoomDB <-->|Sync if Online & Auth| FirestoreSync
    UnifiedEnhance <--> PlayBillingClient & AdMobSDK
```

---

## 5. ZERO-CUSTOM-SERVER ARCHITECTURAL TRADE-OFF ANALYSIS

In accordance with Section 8 of the Master Audit directives, ClarityBoost evaluates a zero-custom-server architecture:

### 1. Capabilities That Are Completely Local & Free of Server Costs
- **Image Enhancement:** GFPGAN face restoration and Real-ESRGAN x4 run entirely on the user's mobile device via ONNX Runtime. Operating cost: **$0.00**.
- **Media Storage & Management:** Enhanced photos are stored directly in the device's public MediaStore (`Pictures/ClarityBoost`). Operating cost: **$0.00**.
- **History & Queue Tracking:** Handled locally via Room SQLite database. Operating cost: **$0.00**.
- **User Preferences & Diagnostics:** Managed via Android Jetpack DataStore and local logs. Operating cost: **$0.00**.
- **Legal Policies & Terms:** Shipped as pre-packaged offline HTML assets. Operating cost: **$0.00**.

### 2. Optional Features Requiring an External Provider
- **Ad Monetization:** Google AdMob SDK serves rewarded ads, native cards, and banners. Free to integrate; generates ad revenue.
- **In-App Purchases & Subscriptions:** Google Play Billing handles transactions. Google charges a standard 15% service fee on digital goods; no custom server needed.
- **Push Notifications (Optional):** Firebase Cloud Messaging (FCM) is free of charge up to unlimited volume for standard Android push alerts.
- **Analytics & Crash Reports:** Firebase Analytics and Crashlytics operate on the free Google Spark tier.

### 3. Security-Sensitive Features That Cannot Be Fully Trusted to Client-Only Code
- **Subscription & In-App Purchase Verification:**
  - *Risk:* A malicious user running a patched APK could theoretically bypass client-side billing validation.
  - *Zero-Custom-Server Solution:* Google Play Developer API offers serverless purchase verification via Firebase Cloud Functions (Spark tier or low-cost pay-as-you-go). For 100% serverless client-only operation, Google Play Billing Client 7.x performs cryptographic signature verification of the purchase token locally against Google's public key.
- **Credit Balancing & Abuse Prevention:**
  - *Risk:* Rooted devices could modify local DataStore / Room balances.
  - *Zero-Custom-Server Solution:* Encrypted SharedPreferences / DataStore with Android Keystore encryption protects local credit counts against casual tampering without requiring an expensive persistent database server.

### 4. Ongoing Provider, Store, Domain, or Service Costs
- **Google Play Developer Account:** One-time registration fee of **$25.00 USD**. No recurring server costs.
- **Custom Domain (Optional for App Links):** ~$10–$15 USD/year (e.g. `clarityboost.app`). Custom URI schemes (`clarityboost://`) are **100% free** and require no domain.
- **Firebase Infrastructure:** **$0.00 / month** on the Firebase Spark (free) plan for Auth, Crashlytics, and low-volume Firestore synchronization.
