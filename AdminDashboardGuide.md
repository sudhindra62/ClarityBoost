# Admin Dashboard & Growth Guide

## App Health & Analytics

### How to monitor Daily Active Users (DAU)
1. Open Firebase Console > Analytics > Dashboard.
2. View the 'Active users' card. Trend lines will show 1-day, 7-day, and 30-day active users.

### How to monitor Revenue
1. Open Google Play Console > Financial reports > Overview.
2. View 'Estimated earnings' for subscriptions and in-app purchases.
3. For Ad revenue, check your AdMob dashboard (Estimated earnings).

### AdMob Optimization
- Enable adaptive banner ads for better eCPM instead of fixed sizes.
- Enable Ad Mediation:
  1. Go to AdMob > Mediation.
  2. Create a Mediation group targeting India.
  3. Add ad sources like Meta Audience Network and AppLovin.
  4. Target an RPM (Revenue Per Mille) of INR 50-150 for Indian users.

## Remote Config & User Engagement

### How to run a Remote Config A/B test
1. Open Firebase Console > Remote Config > A/B Testing.
2. Create experiment. Select target parameter (e.g., `subscription_monthly_inr`).
3. Set Baseline: 99, Variant A: 149, Variant B: 199.
4. Set goal: Purchase Revenue (or specific analytics events like `premium_purchased`).
5. Start test.

### How to send promotional notifications
1. Open Firebase Console > Cloud Messaging.
2. Create your first campaign > Notification messages.
3. Target: "Users who have not opened the app in 7 days" or "Users in India".
4. Add custom data payloads to handle deep links (e.g., open a promo screen).

### Force Update Minimum App Version
1. Create a Remote Config parameter `min_app_version` (e.g., "1.0.5").
2. In the app, compare `BuildConfig.VERSION_NAME` with `min_app_version`.
3. If the user's version is lower, show a blocking screen directing them to the Play Store.

### Maintenance Mode
1. Create a Remote Config parameter `is_maintenance_mode_enabled` (Boolean).
2. If true, app shows a "Server Under Maintenance" screen and prevents usage.

## Error Monitoring

### Monitoring Cloud Function Errors & Costs
1. Open Google Cloud Console > Cloud Functions.
2. Check the "Metrics" tab for Errors and Latency.
3. Open Google Cloud Console > Billing to monitor daily expenditures for Vertex AI / Cloud Run / Storage.

## Monthly App Health Checklist
- [ ] Review Android Vitals (Crash rate < 1%, ANR < 0.5%).
- [ ] Read and reply to 1/2/3 star reviews using the `ReviewResponseTemplates`.
- [ ] Check Firebase Crashlytics for any new non-fatal or fatal exceptions.
- [ ] Adjust ASO keywords in the Play Console based on Search term analytics.
- [ ] Evaluate current Remote Config A/B tests and roll out winners.
- [ ] Check Cloud Functions logs for unusual activity or spam.
