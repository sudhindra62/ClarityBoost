# Pre-Launch Testing Strategy

## 1. Play Store Pre-launch Report

**How to submit APK to Play Store pre-launch report:**
1. Generate a release AAB (App Bundle) via Android Studio (Build > Generate Signed Bundle/APK) or the `bundleRelease` Fastlane pipeline.
2. In the Google Play Console, go to **Testing > Pre-launch report > Overview**.
3. Upload your build to a testing track (Internal or Closed). Google will automatically run the Pre-launch report in Firebase Test Lab.

**What Firebase Test Lab checks automatically:**
- Crawls all screens for crashes using Robo testers.
- Tests on 30+ physical devices with various specs and OS versions.
- Checks accessibility (touch targets, contrast, labeling).
- Checks performance (startup time, frame drops, memory leaks).

**How to review and fix:**
- Review the "Crashes", "Performance", and "Accessibility" tabs in the Play Console.
- Filter by Android versions and fix device-specific issues. Provide `contentDescription` on all interactive UI components.

**Device/OS combinations to prioritize for India:**
- Samsung Galaxy A-series (most common in India)
- Redmi/POCO devices (Xiaomi)
- Realme devices
- Vivo/OPPO devices
- OnePlus devices

## 2. Manual Testing Checklist

**Authentication flow:**
- [ ] Splash screen shows correctly, no white flash
- [ ] Onboarding shows on first install only
- [ ] Google Sign-In works
- [ ] Email signup with valid email works
- [ ] Email signup with existing email shows correct error
- [ ] Login with wrong password shows correct error
- [ ] Forgot password sends email
- [ ] User profile created in Firestore on first signup

**Enhancement flow:**
- [ ] File picker opens correctly on Android 9 through 14
- [ ] Camera capture works with FileProvider
- [ ] Oversized file shows validation error
- [ ] All 6 enhancement types selectable
- [ ] Credit deduction happens correctly
- [ ] Upload progress bar works
- [ ] Processing animation shows
- [ ] Before/after slider works
- [ ] Download saves to gallery correctly
- [ ] Share to WhatsApp works
- [ ] Watermark shows for free users, hidden for premium

**Monetization flow:**
- [ ] Ads show for free users
- [ ] Ads hidden for premium users
- [ ] Rewarded ad grants 2 credits
- [ ] Subscription purchase completes
- [ ] Credits unlimited after subscription
- [ ] Restore purchases works

**Edge cases:**
- [ ] No internet: shows offline banner, cached data shown
- [ ] Internet restored: app resumes normally
- [ ] App killed during upload: WorkManager resumes upload
- [ ] App killed during processing: FCM notification still arrives
- [ ] Low storage device: graceful error
- [ ] Low battery: no excessive drain

## 3. Accessibility Testing

- Enable TalkBack and test all screens natively.
- Every interactive element has a valid `contentDescription`.
- Minimum touch target size: 48x48dp (used `Modifier.minimumInteractiveComponentSize()`).
- Color contrast ratio: minimum 4.5:1 for normal text.

## 4. Performance Benchmarks to hit before launch

- Cold start: under 2 seconds on Samsung Galaxy A32.
- Image upload (5MB): under 10 seconds on 4G.
- History screen load (50 items): under 1 second.
- Before/after slider image load: under 2 seconds.
- Memory usage: under 200MB on mid-range device.
- Battery: less than 5% per 30 minutes of active use.

## 5. Beta Testing Program

**How to set up Play Store open beta track:**
1. Navigate to **Testing > Open testing** in Play Console.
2. Create a new release and upload the AAB.
3. Configure the list of countries (Focus on India).
4. Save and rollout.

**How to invite 50 beta testers:**
- Create an opt-in link using the Play Console tester tab.
- Share in localized Facebook/Telegram groups focusing on Android Beta Apps or Indian Photography communities.

**Feedback Collection:**
- Beta builds include the `FeedbackWidget.kt`.
- Shaking the device triggers the feedback dialog.
- Automatically captures the screen, device info, and user text.
- Monitor `beta_feedback` collection in Firestore.
