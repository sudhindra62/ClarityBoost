# Testing & Verification Plan

## 1. Ad Testing Setup
- **AdMob Test IDs:** Ensure the following test unit IDs are used during debug builds:
  - **Rewarded Ad:** `ca-app-pub-3940256099942544/5224354917`
  - **Rewarded Video Ad:** `ca-app-pub-3940256099942544/5224354917`
  - **Native Ad:** `ca-app-pub-3940256099942544/2247696110`
  - **App Open Ad:** `ca-app-pub-3940256099942544/9257395921`
  - **Banner Ad:** `ca-app-pub-3940256099942544/6300978111`
  - **Interstitial Ad:** `ca-app-pub-3940256099942544/1033173712`
- **Device Setup:** Add your physical device ID to `MobileAds.setRequestConfiguration(RequestConfiguration.Builder().setTestDeviceIds(listOf("YOUR_DEVICE_ID")).build())`.
- **End-to-End Test Plan:**
  - **Rewarded ad:** watch full → verify 2 credits added to Firestore*
  - **Rewarded ad:** skip → verify 0 credits added*
  - **Rewarded video ad:** watch full → verify 1 video credit added*
  - **Native corner ad:** verify shows on HomeScreen, hidden on EnhancementScreen*
  - **Native corner ad:** dismiss → verify hides for 5 minutes → reappears*
  - **App open ad:** background app for 4+ hours → return → verify shows*
  - **App open ad:** verify does NOT show if shown less than 4 hours ago*
  - **Interstitial prompt:** complete 3 enhancements → verify prompt appears*
  - **Banner:** verify shows on HomeScreen, hidden on ResultScreen*

## 2. Premium User Ad Verification
- **Login as premium user:** verify ZERO ads on any screen
- **Native corner ad:** completely absent
- **Banner:** absent
- **Rewarded ad buttons:** absent
- **App open ad:** never shows
- **Interstitial prompt:** absent

## 3. Credit System Testing
- Start with 0 daily credits and 0 ad credits.
- Watch rewarded ad → verify exactly 2 image credits added.
- Watch video rewarded ad → verify exactly 1 video credit added.
- Watch 5 ads back-to-back → verify all credits stack correctly.
- Verify credit deduction order: daily credits are used first, then ad credits.

## 4. Ad Sequence Controller Testing
- Verify no two full-screen ads within 90 seconds.
- Verify rewarded ads bypass cooldown (user-initiated).
- Verify app open ad respects 4-hour cooldown.
- Verify interstitial prompt respects 3-minute cooldown.

## 5. Unit Tests
All implemented via JUnit tests in `app/src/test/java/com/clarityboost/app/ads/`:
- `AdSequenceControllerTest.kt`
- `AdRewardCreditSystemTest.kt`
- `NativeAdVisibilityManagerTest.kt`
- `SmartInterstitialManagerTest.kt`

## 6. Revenue Tracking Testing
- Verify `AdRevenueEarned` Analytics event triggers for every impression via `AdRevenueTracker`.
- Verify `OnPaidEventListener` is bound and triggered for all ad types (`Native`, `Rewarded`, `AppOpen`, `Banner`).
- Verify revenue is written effectively to the `admin/revenue` collection or respective aggregations.

## 7. Common Ad Monetization Errors and Fixes
- **AdRequest failed with error code 3 (no fill):**
  - **Fix:** Occurs due to low inventory for your region initially. Use test IDs during dev, check AdMob payment integration for production, or configure mediation platforms (Meta/AppLovin).
- **Native ad view not binding correctly (blank ad):**
  - **Fix:** Ensure NativeAdView is the root view around your MediaView and elements, and correctly assign `.callToActionView`, `.iconView`, etc., binding `nativeAd` properly.
- **App open ad showing on wrong Activity:**
  - **Fix:** Track current Activity through `Application.ActivityLifecycleCallbacks` and only show if it’s `MainActivity` and user isn't actively engaging in an enhancement/payment flow.
- **Rewarded ad not loading after first show (preload issue):**
  - **Fix:** Preload the next ad in the `onAdDismissedFullScreenContent()` callback. Never leave the reference `null` without eagerly starting the next load request.
- **Banner causing layout jump on load:**
  - **Fix:** Reserve a fixed space (e.g., `height = 50.dp`) in Compose and use a Shimmer layout while AdLoadingState is `Loading`. If it fails, collapse to `0.dp`.
- **AdMob mediation adapter not found error:**
  - **Fix:** Ensure SDK versions mismatch isn't occurring and add `mavenCentral()` to your project settings. Include `<meta-data>` properly for specific mediation SDKs like AppLovin `app_key` in `AndroidManifest.xml`.
- **Meta Audience Network no fill high rate in India:**
  - **Fix:** Add a fallback cascade to another network (e.g. InMobi or direct AdMob). Use bidding via AdMob instead of waterfall. Meta Audience Network only serves on highly active users with FA (Facebook App) installed; provide alternative placements.

