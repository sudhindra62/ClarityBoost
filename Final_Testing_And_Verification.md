# Final Testing & Verification

## 1. Technical Launch Checklist
- [ ] Release AAB builds successfully with no warnings
- [ ] ProGuard rules verified — no required classes stripped (e.g., Retrofit, Gson/Moshi models, Firebase)
- [ ] Keystore backed up in 3 secure locations (password manager, encrypted cold storage, team vault)
- [ ] All Firebase projects switched from debug to production context
- [ ] Production AdMob ad unit IDs populated in release build (remove test IDs)
- [ ] Production Google Sign-In SHA-1 (Play App Signing key) added to Firebase Console
- [ ] Firebase App Check enabled for production
- [ ] Firestore security rules deployed to production
- [ ] Firebase Storage security rules deployed
- [ ] Cloud Functions deployed to production
- [ ] Remote Config published with production values
- [ ] All API keys in environment variables or `local.properties`, not hardcoded
- [ ] `IS_DEBUG_BUILD` false in release build
- [ ] Analytics DebugView disabled in release
- [ ] Crashlytics enabled in release
- [ ] StrictMode disabled in release
- [ ] LeakCanary excluded from release build (`debugImplementation` only)
- [ ] Logging (Timber DebugTree) disabled or replaced with CrashlyticsTree in release

## 2. Play Store Submission Checklist
- [ ] Privacy policy URL accessible and correct (hosted on Firebase Hosting)
- [ ] Terms of service URL accessible
- [ ] Data safety section complete and accurate (matches actual data collection)
- [ ] Content rating complete (IARC questionnaire)
- [ ] All screenshots uploaded (minimum 2, all 6 framed screenshots recommended)
- [ ] Feature graphic uploaded (1024x500px)
- [ ] App icon 512x512 uploaded
- [ ] In-app products created and active
- [ ] Subscription free trial configured (7 days)
- [ ] Real-time Developer Notifications (Pub/Sub) configured for subscriptions
- [ ] App enrolled in Play App Signing
- [ ] Release notes written for version `1.0.0` (localized if needed)

## 3. Legal Compliance Final Check
- [ ] Delete account feature working (Auth deletion + Firestore/Storage user data purging)
- [ ] Privacy policy linked from Auth screen appropriately
- [ ] GDPR consent flow configured correctly for EU users
- [ ] COPPA compliance verified (App does not target under-13 users)
- [ ] AdMob GDPR/UMP consent flow working seamlessly on first boot
- [ ] Subscription auto-renewal clearly disclosed on the subscription page before purchase

## 4. India-Specific Launch Checklist
- [ ] INR pricing set for all products (e.g., ₹299/mo, ₹1499/yr)
- [ ] UPI pending purchase handling tested using Play Billing test cards
- [ ] Hindi store listing complete and reviewed
- [ ] Battery whitelist/Auto-start prompt considered for heavily optimized devices (Xiaomi/OPPO/Vivo)
- [ ] FCM working reliably on MIUI (Xiaomi notification restrictions handled gracefully)
- [ ] App performance manually tested on Samsung Galaxy A-series (e.g., A32)
- [ ] App performance manually tested on Redmi Note series

## 5. Common Play Store Rejection Reasons & Fixes
- **Incomplete data safety section**: Fix by accurately mapping every single permission to Firebase and AdMob data collection. Don't hide analytics.
- **Missing delete account option**: Fix by placing a highly visible "Delete Account" button in the Profile/Settings screen that completely purges data.
- **Privacy policy not accessible**: Fix by hosting on a reliable static host (Firebase Hosting) and checking the link.
- **Ad implementation violating AdMob policies**: Fix by avoiding ads on splash screens, avoiding overlapping ads with buttons, and ensuring rewarded ads are clearly labeled.
- **Subscription terms not clearly disclosed**: Fix by adding boilerplate disclaimer text underneath the subscribe button describing auto-renew and cancellation mechanics.
- **App crashes on startup on any device**: Fix by thoroughly checking the Pre-launch report in the Play Console to fix any device-specific crashes.
- **Misleading app description**: Fix by ensuring the app actually does what screenshots promise (e.g., "Upscale up to 4K").

## 6. Day 1 Launch Monitoring Plan
- **Monitor Crashlytics**: Check every hour for the first 6 hours to catch early crashes on specific devices.
- **Monitor Android Vitals**: Track crash rate in Play Console to ensure it stays below the 1.09% threshold.
- **Monitor Firebase Analytics**: Keep an eye on the enhancement funnel drop-offs (e.g., opening picker -> uploading -> processing -> downloading). 
- **Real-Time Ratings**: Monitor Play Console ratings. Promptly respond to the early 1-star reviews if users face issues.
- **Hotfix Process**: Have a designated developer ready to push an emergency update using Fastlane (`fastlane production`).
- **Escalation Plan**: If the crash rate exceeds 2%, halt the staged rollout in the Play Console immediately to prevent further bad experiences while the fix is deployed.
