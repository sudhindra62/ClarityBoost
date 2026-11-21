# Analytics Dashboard & Business Metrics Setup Guide

This guide will walk you through setting up custom dashboards for Daily Active Users, Enhancement funnels, and Monetization in the Firebase Console, as well as integrating with Google Analytics 4 (GA4).

## 1. Google Analytics 4 Integration

1. Go to your [Firebase Console](https://console.firebase.google.com/).
2. Click the gear icon (Project settings) in the top left corner.
3. Select the **Integrations** tab.
4. Locate the **Google Analytics** card and click **Enable** (or **Manage** if already enabled).
5. Follow the on-screen instructions to create a new GA4 property or link an existing one.
6. Make sure to toggle on **Enable Google Signals** during setup to allow cross-device tracking.

## 2. Converting Events to Conversions in GA4

1. Open your GA4 property at [analytics.google.com](https://analytics.google.com/).
2. On the left navigation bar, click **Admin** (gear icon at bottom left).
3. Under the Data display column, click **Events**.
4. You will see a list of events logged by your app. Find the following events:
   - `sign_up`
   - `purchase` (this is automatically tracked for subscriptions, but our custom `subscription_purchase_completed` maps to `purchase`)
5. Toggle the **Mark as conversion** switch ON for `sign_up` and `purchase`.
6. For `enhancement_completed`, leave the switch OFF, but click the 3 vertical dots next to it and mark it as a **Key Event**.

## 3. Creating Custom Dashboards in Firebase

To visualize your metrics, create custom reports in GA4 (which reflects in the Firebase Console's custom dashboards or Looker Studio).
In Google Analytics, go to the **Explore** tab.

### Dashboard A: Daily Active Users & Stickiness

1. Create a new **Blank** Exploration.
2. Under "Dimensions", import **Date** and **User Type** (New vs Returning).
3. Under "Metrics", import **Active users** (DAU) and **30-day active users** (MAU).
4. Drag these dimensions and metrics into a line chart.
5. Create a calculated metric for `DAU/MAU ratio` (Stickiness) by dividing Active Users by 30-day active users.
6. Set up Cohort Exploration for User Retention by selecting "Cohort exploration" template. Focus on Return users on Day 1, Day 7, Day 30.

### Dashboard B: Enhancement Funnel

1. Create a new **Funnel exploration**.
2. Define the steps in order:
   - Step 1: `file_selected`
   - Step 2: `enhancement_started`
   - Step 3: `enhancement_completed`
   - Step 4: `result_downloaded`
3. The funnel chart will automatically show drop-off rates at each step.
4. For average enhancements per user, create a free-form exploration with `enhancement_completed` count divided by Active Users.
5. For the pie chart of enhancement types, create a Donut Chart with the Dimension **type** (event parameter of `enhancement_completed`) and Metric **Event count**.

### Dashboard C: Monetization

1. Create a new **Free form** exploration.
2. For Free to Premium conversion rate, create a segment of users where `monetization_status` changes from `never_paid` to `subscriber` or simply compare the ratio of users with `subscription_purchase_completed` event against `app_open`.
3. Add the **Purchase Revenue** metric for MRR and average revenue per user (ARPU).
4. To view Credit pack vs subscription revenue split, use the dimension **Event name** filtered by `purchase` (Subscriptions) and `credit_pack_purchased` and analyze the total **Event value**.
5. For Rewarded ad completion rate, use a Funnel exploration:
   - Step 1: `rewarded_ad_started`
   - Step 2: `earn_virtual_currency` (logged upon reward ad completion).

Your `BusinessMetricsLogger.kt` is already tracking custom business segments (`user_ltv_segment`, `monetization_status`, `engagement_level`) which will appear as User Properties in your GA4 Explorations! You can use these to filter your reports.
