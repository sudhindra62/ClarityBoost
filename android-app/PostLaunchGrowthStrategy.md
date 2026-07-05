# Post-Launch Growth Strategy

## 1. User Acquisition Strategy

*   **ASO Updates:** Refresh keywords monthly based on Play Console search analytics. Look at what users search for and adapt your short description.
*   **Referral Program Amplification:** Send push notifications to highly active users (e.g., completed 5 enhancements) prompting them to "Share with a friend to get 10 free credits!".
*   **Social Media Auto-Generation:** Implement a feature to export a beautiful "Before/After" side-by-side card with your app's watermark. Users can post these instantly to Instagram/WhatsApp.
*   **YouTube Shorts Strategy:** Create short form video content showing the dramatic "before and after" of damaged photos being fixed. Have a clear Call To Action in the pinned comment. Viral potential is huge for visual transformations.

## 2. Retention Optimization

**Retention Targets:**
*   Day 1: 40%
*   Day 7: 20%
*   Day 30: 10%

**Retention Tactics Built-In:**
*   Daily Streak rewards.
*   Credits reset push notification ("Your free daily credits are ready!").
*   Re-engagement FCM campaigns.

**Additional Tactics:**
*   **Personalized Push Notifications:** If a user mostly uses "Colorize", send a push note: "Got old B&W photos? Colorize 3 photos for free today!"
*   **Weekly Enhancement Challenge:** "Enhance 5 portraits this week to unlock 10 bonus credits." (Tracked via Firestore user profiles).

## 3. Revenue Optimization

*   **A/B Test Subscription Pricing:** Utilizing `PricingOptimizer.kt` and Firebase Remote Config.
    *   Monthly: Test INR 99 vs INR 149 vs INR 199
    *   Yearly: Test INR 799 vs INR 999 vs INR 1199
*   **AdMob Optimization:**
    *   Utilize Adaptive Banner ads for higher eCPM.
    *   Enable Ad Mediation (Meta Audience Network, AppLovin) targeting an RPM of INR 50-150 in India.

## 4. Admin Dashboard Guide & Templates

See `AdminDashboardGuide.md` for daily/monthly workflows, and the codebase `com/clarityboost/app/presentation/strategy/` for code-based templates and planned update strategies.
