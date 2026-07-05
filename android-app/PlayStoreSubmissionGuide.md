# Google Play Store Submission Guide

## 1. Google Play Console Setup

1.  **Create Developer Account:** Go to the Google Play Console and sign in. Pay the one-time $25 registration fee.
2.  **Create New App:**
    *   Click **Create app**.
    *   Enter the Default language, App name (from your ASO strategy).
    *   App or game: App.
    *   Free or paid: Free.
    *   Accept Developer Program Policies and US export laws.
3.  **Play App Signing:** This is recommended. When creating your first release, Google Play will prompt you to let them manage and protect your app's signing key. Opt-in to Play App Signing.

## 2. Play Console Sections to Complete

Go to the **App content** section on the left menu. You must complete all declarations before publishing.

*   **Privacy Policy:**
    *   Host your `PrivacyPolicy.html` using Firebase Hosting. Provide the HTTPS URL.
    *   *Firebase Hosting Setup:* Run `firebase init hosting`, select your project, put the `.html` files in the `public` directory, and run `firebase deploy`.
*   **App Access:** Select "All or some functionality is available without special access" (since users can sign up freely).
*   **Ads:** Select "Yes, my app contains ads" (because we use AdMob for free users).
*   **Content Rating:** Complete the IARC questionnaire.
    *   Category: Utility/Productivity.
    *   Violence/Sex/Language/Substances: No.
    *   Result: Rated 3+ or comparable.
*   **Target Audience and Content:** Selected age group is "16 to 17" and "18 and over". Appeal to children: No.
*   **News App:** No.
*   **COVID-19:** App is not publicly available COVID-19 contact tracing or status app.

### Store Listing
Go to **Main store listing**.
*   App Name, Short Description, Full Description: Paste values from your ASO strategy.
*   Graphics: Upload App Icon, Feature Graphic, and all 6 framed Screenshots.
*   Categorization: Photography. Tags: Photo Editor, AI.

### Release Section
*   Create a new release under **Production** (or Testing > Closed testing).
*   Upload your signed `app-release.aab`.
*   Add Release Notes for `<en-US>`: "Initial Release! Enhance and upscale your photos with AI magic."
*   Select Countries/Regions: Select all (or target India specifically).

## 3. Data Safety Section

This is critical. If your answers don't match your app's behavior, your app will be rejected or suspended.

**Questionnaire Answers:**

1.  **Data Collection and Security:**
    *   Does your app collect or share any of the required user data types? **Yes**
    *   Is all of the user data collected by your app encrypted in transit? **Yes** (HTTPS via Firebase/Google APIs)
    *   Which of the following methods of account creation does your app support? **Username/password and others**
    *   Can users request that data be deleted? **Yes** (Provide a web link to request deletion, or point to your in-app Delete Account feature).

2.  **Data Types Collected:**
    *   **Personal info:** Name (Yes), Email address (Yes), User IDs (Yes) -> *Firebase Auth*
    *   **Photos and videos:** Photos (Yes), Videos (Yes) -> *Uploaded for AI enhancement*
    *   **App activity:** App interactions (Yes) -> *Firebase Analytics*
    *   **App info and performance:** Crash logs (Yes), Diagnostics (Yes) -> *Crashlytics*
    *   **Device or other IDs:** Device or other IDs (Yes) -> *AdMob / Analytics*
    *   *Financial info: Do NOT select this. Google Play Billing handles this, so your app does not collect it directly.*

3.  **Data Usage & Handling (For each type selected):**
    *   **Name & Email:** Collected (Yes), Shared (No). Ephemeral processing (No). Required for app functionality? (Yes). Purposes: App functionality, Account management.
    *   **User IDs (Firebase Auth UID):** Collected (Yes), Shared (No). Purposes: App functionality, Account management.
    *   **Photos and Videos:** Collected (Yes), Shared (No). Required? (Yes). Purposes: App functionality.
    *   **Crash logs & Diagnostics:** Collected (Yes), Shared (No). Required? (No, optional but usually required to use app). Purposes: Analytics.
    *   **App Interactions:** Collected (Yes), Shared (No). Purposes: Analytics.
    *   **Device IDs:** Collected (Yes), Shared (Yes - with AdMob network). Purposes: Advertising or marketing, Analytics.

## 4. In-App Products Setup

Go to **Monetize > Products > Subscriptions** and **In-app products**.

1.  **Subscriptions (`premium_monthly`, `premium_yearly`):**
    *   Create `premium_monthly`. Base plan: Auto-renewing, Monthly. Sets price in INR (e.g., ₹299), USD (e.g., $4.99), GBP.
    *   *Free Trial:* Add an offer to the base plan -> Free trial, 7 days.
    *   *Introductory Price:* Add an offer -> Single payment, 1 month, 50% discount.
    *   Create `premium_yearly`. Base plan: Auto-renewing, Yearly.
2.  **In-App Products (`credits_10`, `credits_50`, `credits_100`):**
    *   Create one-time products in **In-app products**. Set price and activate them.
3.  **Grace Period & Account Hold:**
    *   Go to **Monetize > Subscription settings**. Active Grace period (3 days) and Account hold.

## 5. Release Strategy

Use the Play Console tracks to progressively release the app and catch bugs early:

*   **Week 1:** Internal testing track (Add your team members' emails).
*   **Week 2:** Closed beta (Invite 50+ testers via email list or Google Group). Integrate `FeedbackWidget.kt`.
*   **Week 3:** Open beta (unlimited, available directly via Play Store listing but marked as unreleased).
*   **Week 4:** Production — 10% staged rollout.
*   **Week 5:** Production — 50% staged rollout.
*   **Week 6:** Production — 100% rollout.

*Criteria to advance stage:* Crash rate < 1.09%, ANR rate < 0.47% (Android Vitals targets).

## 6. Post-Submission Checklist

*   [ ] Monitor the **Android Vitals** dashboard daily for the first 2 weeks.
*   [ ] Respond to all user reviews within 24 hours. Good developer responses boost ASO ranking.
*   [ ] Monitor Firebase **Crashlytics** for new crash signatures that might only happen on specific OEMs.
*   [ ] Monitor **Firebase Analytics** to track drop-offs in your enhancement funnel (e.g., are users dropping out before paying?).
*   [ ] Set up email alerts in Play Console for rating drops below 4 stars.
