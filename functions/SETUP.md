# Firebase Cloud Functions & Google Play Setup Guide

## 1. Google Play Console Setup

### Create a Service Account for Google Play Developer API
1. Go to the [Google Cloud Console](https://console.cloud.google.com/).
2. Select your Firebase project.
3. In the navigation menu, go to **IAM & Admin** > **Service Accounts**.
4. Click **Create Service Account**.
5. Name it something like `play-billing-verify`.
6. For roles, you generally don't need excessive GCP roles, but the service account must be linked in the Google Play Console:
   - Go to the [Google Play Console](https://play.google.com/console).
   - Go to **Setup** > **API access**.
   - Under "Service Accounts", find the account you just created (or click "Link" if it's a new project).
   - Click **Grant Access**.
   - Select the permissions needed. Typically, **"View financial data"** and **"Manage orders and subscriptions"** are required to verify purchases and acknowledge them.
7. Back in the Cloud Console (Service Accounts list), click the three dots next to your new service account, select **Manage Keys**, and click **Add Key** > **Create New Key** (JSON format). Download this key. 

### Store Credentials Securely in Cloud Functions
**Never hardcode the JSON credentials in your code.**
Instead, use Firebase Secret Manager (or Google Cloud Secret Manager).

1. In your terminal, run:
```bash
firebase functions:secrets:set GOOGLE_PLAY_SERVICE_ACCOUNT_JSON
```
2. Paste the contents of your downloaded JSON key when prompted.
3. Modify `functions/index.js` to use this secret:

```javascript
// Modify the imports and runWith:
const { defineSecret } = require("firebase-functions/params");
const playCredentials = defineSecret("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON");

exports.verifyPurchase = functions
  .runWith({ secrets: [playCredentials] })
  .https.onCall(async (data, context) => {
    // Inside your function, use:
    const credentials = JSON.parse(playCredentials.value());
    const auth = new google.auth.GoogleAuth({
      credentials,
      scopes: ["https://www.googleapis.com/auth/androidpublisher"]
    });
    // ...
  });
```

*Note: If your Firebase Cloud Functions run in the same GCP project as the Play Console link, you can often just rely on Application Default Credentials (ADC) inherently provided by the Cloud Functions environment.*

## 2. Google Play Real-time Developer Notifications (Pub/Sub)

### Set up Pub/Sub Topic and Push Subscription
1. In the **Google Cloud Console**, go to **Pub/Sub** > **Topics**.
2. Click **Create Topic** (e.g., `play-subs`).
3. Add permissions to allow Google Play to publish to this topic:
   - Select the topic, click **Show Info Panel**, click **Add Principal**.
   - Add `google-play-developer-notifications@system.gserviceaccount.com`.
   - Assign the **Pub/Sub Publisher** role.
4. Set up a Push Subscription to trigger your Cloud Function:
   - Click **Create Subscription** inside your new topic.
   - Choose **Push** as the delivery type.
   - For the Endpoint URL, enter the HTTPS trigger URL of the `handleSubscriptionWebhook` Cloud Function:
     `https://<region>-<project-id>.cloudfunctions.net/handleSubscriptionWebhook`
   - Alternatively, you can change the Cloud Function to use `functions.pubsub.topic('play-subs').onPublish(...)` which auto-creates the subscription. The HTTPS webhook approach is great if you want to use external webhooks too.

### Link Topic in Play Console
1. Go to the [Google Play Console](https://play.google.com/console).
2. Select your app.
3. Go to **Monetize** > **Monetization setup**.
4. Under "Real-time developer notifications", enter the full topic name (e.g., `projects/<your-project-id>/topics/play-subs`).
5. Click **Send Test Notification** to ensure your Cloud Function logs the test event successfully.
