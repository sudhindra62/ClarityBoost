// functions/index.js
const functions = require("firebase-functions");
const admin = require("firebase-admin");
const { google } = require("googleapis");

// DISABLED: zero-cost phase — re-enable for premium cloud AI
// exports.enhanceImage = functions.https.onCall(...)
// exports.enhanceVideo = functions.https.onCall(...)
// exports.cleanupExpiredFiles = functions.pubsub.schedule(...)

admin.initializeApp();
const db = admin.firestore();

// Initialize the Google Play Developer API Client
// Note: In a production environment, store credentials securely.
// We recommend using Google Cloud Secret Manager or Firebase Secret Manager.
// Define this function to handle getting auth client using ADC
// (Application Default Credentials) or a specific service account file.
async function getAndroidPublisher() {
  const auth = new google.auth.GoogleAuth({
    scopes: ["https://www.googleapis.com/auth/androidpublisher"],
    // In production, GCP/Firebase environments automatically pick up ADC.
    // If you provided a specific service account JSON, you'd specify its path here:
    // keyFile: "path/to/service-account.json"
  });

  const authClient = await auth.getClient();
  return google.androidpublisher({
    version: "v3",
    auth: authClient,
  });
}

// Map product IDs to credit amounts
const CREDITS_MAP = {
  "credits_10": 10,
  "credits_50": 50,
  "credits_100": 100,
};

exports.verifyPurchase = functions.https.onCall(async (data, context) => {
  // 1. Verify Authentication
  if (!context.auth) {
    throw new functions.https.HttpsError("unauthenticated", "User must be logged in.");
  }

  const { purchaseToken, productId, purchaseType } = data;
  const userId = context.auth.uid; // Prioritize context.auth over data.userId for security
  
  if (!purchaseToken || !productId || !purchaseType) {
    throw new functions.https.HttpsError("invalid-argument", "Missing purchase details.");
  }

  // 2. Idempotency Check: check if purchaseToken is already processed
  const purchaseRef = db.collection("purchase_history").doc(purchaseToken);
  const purchaseDoc = await purchaseRef.get();

  if (purchaseDoc.exists) {
    return { 
      success: true, 
      message: "Purchase already processed.", 
      subscriptionType: null, 
      creditsAdded: 0 
    };
  }

  try {
    const androidpublisher = await getAndroidPublisher();
    const packageName = "com.clarityboost.app"; // Your app package name

    // 3. Process Subscription
    if (purchaseType === "subscription") {
      const res = await androidpublisher.purchases.subscriptions.get({
        packageName: packageName,
        subscriptionId: productId,
        token: purchaseToken,
      });

      const purchaseData = res.data;
      
      // paymentState: The payment state of the subscription.
      // 0. Payment pending, 1. Payment received, 2. Free trial
      // Note: paymentState is only present for purchases made with Google Play Billing Library > v2
      if (purchaseData.paymentState === 0) {
        throw new functions.https.HttpsError("unavailable", "Payment is still pending.");
      }

      const expiryTimeMillis = parseInt(purchaseData.expiryTimeMillis, 10);
      const isAutoRenewing = purchaseData.autoRenewing;

      // Update Firestore user profile
      const userRef = db.collection("users").doc(userId);
      await userRef.set({
        subscriptionType: "premium",
        plan: productId,
        premiumExpiryDate: expiryTimeMillis,
        autoRenewing: isAutoRenewing,
        dailyCredits: 999 // Unlimited credits equivalent for premium
      }, { merge: true });

      // Record purchase in history
      await purchaseRef.set({
        userId,
        productId,
        purchaseToken,
        purchaseType,
        timestamp: admin.firestore.FieldValue.serverTimestamp(),
        expiryTimeMillis
      });

      return {
        success: true,
        subscriptionType: "premium",
        creditsAdded: 0
      };
      
    // 4. Process One-Time In-App Product (Credit Pack)
    } else if (purchaseType === "credits") {
      const res = await androidpublisher.purchases.products.get({
        packageName: packageName,
        productId: productId,
        token: purchaseToken,
      });

      const purchaseData = res.data;
      
      // purchaseState: The purchase state of the order.
      // 0. Purchased, 1. Canceled, 2. Pending
      if (purchaseData.purchaseState !== 0) {
        throw new functions.https.HttpsError("unavailable", "Purchase is not finalized.");
      }

      const creditsToAdd = CREDITS_MAP[productId] || 0;
      
      if (creditsToAdd > 0) {
        const userRef = db.collection("users").doc(userId);
        
        await db.runTransaction(async (transaction) => {
          const userSnap = await transaction.get(userRef);
          
          let currentBonus = 0;
          if (userSnap.exists) {
            currentBonus = userSnap.data().bonusCredits || 0;
          }

          transaction.set(userRef, {
            bonusCredits: currentBonus + creditsToAdd
          }, { merge: true });
          
          transaction.set(purchaseRef, {
            userId,
            productId,
            purchaseToken,
            purchaseType,
            creditsAdded: creditsToAdd,
            timestamp: admin.firestore.FieldValue.serverTimestamp()
          });
        });
      }

      return {
        success: true,
        subscriptionType: null,
        creditsAdded: creditsToAdd
      };

    } else {
      throw new functions.https.HttpsError("invalid-argument", "Invalid purchaseType.");
    }
  } catch (error) {
    console.error("Verification error:", error);
    throw new functions.https.HttpsError("internal", "Verification failed.", error.message);
  }
});


/**
 * Webhook (HTTPS endpoints) for Google Play Real-time Developer Notifications
 * Google Play sends a notification to a Pub/Sub topic, which you configure to trigger this HTTPS Push endpoint.
 */
/**
 * Scheduled Cloud Function to reset daily credits
 * Runs at midnight UTC daily.
 */
exports.resetDailyCredits = functions.pubsub.schedule('0 0 * * *').timeZone('UTC').onRun(async (context) => {
  const usersRef = db.collection('users');
  
  // We want to update all users whose lastCreditReset is older than 24 hours 
  // or hasn't been set yet. For simplicity and to avoid complex indexing, 
  // we'll fetch all users, check conditions, and batch update.
  // In a massive scale app, you'd want to maintain a "nextResetTime" indexed field 
  // and query based on that to save reads.
  
  const snapshot = await usersRef.get();
  
  let batch = db.batch();
  let batchCount = 0;
  let totalResetCount = 0;
  
  const now = admin.firestore.Timestamp.now();
  const twentyFourHoursMillis = 24 * 60 * 60 * 1000;

  for (const doc of snapshot.docs) {
    const data = doc.data();
    const lastReset = data.lastCreditReset?.toMillis() || 0;
    
    // Check if 24 hours have passed since last reset
    if (now.toMillis() - lastReset >= twentyFourHoursMillis) {
      const isPremium = data.subscriptionType === 'premium';
      const maxDailyCredits = isPremium ? 999 : 5;
      
      batch.update(doc.ref, {
        dailyCredits: maxDailyCredits,
        lastCreditReset: now
      });
      
      batchCount++;
      totalResetCount++;
      
      if (batchCount === 500) {
        await batch.commit();
        batch = db.batch(); // Create a new batch
        batchCount = 0;
      }
    }
  }
  
  // Commit any remaining writes in the last batch
  if (batchCount > 0) {
    await batch.commit();
  }
  
  console.log(`Successfully reset daily credits for ${totalResetCount} users.`);
  return null;
});

exports.handleSubscriptionWebhook = functions.https.onRequest(async (req, res) => {
  if (!req.body || !req.body.message || !req.body.message.data) {
    console.error("Invalid Webhook Base64 payload.");
    res.status(400).send("Bad Request");
    return;
  }

  try {
    // Decode base64 payload
    const decodedDetails = Buffer.from(req.body.message.data, "base64").toString("utf-8");
    const realtimeNotification = JSON.parse(decodedDetails);

    // Filter for subscription notifications
    if (realtimeNotification.subscriptionNotification) {
      const subInfo = realtimeNotification.subscriptionNotification;
      const notificationType = subInfo.notificationType;
      const purchaseToken = subInfo.purchaseToken;
      const subscriptionId = subInfo.subscriptionId;

      // Find the user holding this purchase token from our purchase_history
      const purchaseQuery = await db.collection("purchase_history").doc(purchaseToken).get();
      
      if (!purchaseQuery.exists) {
        console.warn("Purchase token not found in our database:", purchaseToken);
        res.status(200).send("OK");
        return;
      }

      const purchaseData = purchaseQuery.data();
      const userId = purchaseData.userId;
      const userRef = db.collection("users").doc(userId);

      switch (notificationType) {
        case 2: // SUBSCRIPTION_RENEWED
        case 4: // SUBSCRIPTION_PURCHASED (sometimes re-sent)
        case 7: // SUBSCRIPTION_RESTARTED
          // We can call Play Developer API to get the new expiryTimeMillis
          const androidpublisher = await getAndroidPublisher();
          const playRes = await androidpublisher.purchases.subscriptions.get({
            packageName: "com.clarityboost.app",
            subscriptionId: subscriptionId,
            token: purchaseToken,
          });
          
          await userRef.update({
            subscriptionType: "premium",
            autoRenewing: playRes.data.autoRenewing,
            premiumExpiryDate: parseInt(playRes.data.expiryTimeMillis, 10),
            dailyCredits: 999
          });
          console.log(`Subscription renewed for user ${userId}`);
          break;

        case 3: // SUBSCRIPTION_CANCELED (Auto-renew turned off)
          // Set to free on expiry? Actually, no. We just mark autoRenewing off. 
          // They keep premium until expiryDate.
          await userRef.update({
            autoRenewing: false
          });
          console.log(`Subscription canceled (no auto-renew) for user ${userId}`);
          break;

        case 13: // SUBSCRIPTION_EXPIRED
          await userRef.update({
            subscriptionType: "free",
            autoRenewing: false,
            dailyCredits: 5 // Reset to normal free limits
          });
          console.log(`Subscription expired for user ${userId}`);
          break;

        case 12: // SUBSCRIPTION_REVOKED
          await userRef.update({
            subscriptionType: "free",
            autoRenewing: false,
            dailyCredits: 5 // Reset to normal free limits
          });
          console.log(`Subscription revoked for user ${userId}`);
          break;

        case 5: // SUBSCRIPTION_ON_HOLD
          // Show payment issue warning
          await userRef.update({
            paymentStatus: "on_hold"
          });
          console.log(`Subscription on hold for user ${userId}`);
          break;

        default:
          console.log(`Unhandled notification type: ${notificationType}`);
          break;
      }
    }
    
    // Always return 200 OK so Google doesn't retry
    res.status(200).send("OK");
  } catch (err) {
    console.error("Error processing webhook", err);
    res.status(500).send("Internal Error");
  }
});

// --- NOTIFICATION FUNCTIONS ---

/**
 * 1. sendEnhancementCompleteNotification
 */
exports.sendEnhancementCompleteNotification = functions.firestore
  .document("processing_history/{jobId}")
  .onUpdate(async (change, context) => {
    const newValue = change.after.data();
    const previousValue = change.before.data();
    const jobId = context.params.jobId;

    if (newValue.status === "completed" && previousValue.status !== "completed") {
      const userId = newValue.userId;
      const userDoc = await db.collection("users").doc(userId).get();
      if (!userDoc.exists) return null;

      const userData = userDoc.data();
      const fcmToken = userData.fcmToken;
      const notifPref = userData.notifEnhancementComplete !== false; // Default true

      if (fcmToken && notifPref) {
        const message = {
          token: fcmToken,
          data: {
            type: "enhancement_complete",
            jobId: jobId,
            enhancedImageUrl: newValue.outputUrl || "",
            deepLink: `aienhancer://result/${jobId}`
          }
        };

        try {
          await admin.messaging().send(message);
          await db.collection("notification_logs").add({
            userId,
            jobId,
            type: "enhancement_complete",
            timestamp: admin.firestore.FieldValue.serverTimestamp()
          });
        } catch (error) {
          console.error("Error sending enhancement complete notification:", error);
          if (error.code === 'messaging/invalid-registration-token' || error.code === 'messaging/registration-token-not-registered') {
            await db.collection("users").doc(userId).update({ fcmToken: admin.firestore.FieldValue.delete() });
          }
        }
      }
    }
    return null;
  });

/**
 * 2. sendEnhancementFailedNotification
 */
exports.sendEnhancementFailedNotification = functions.firestore
  .document("processing_history/{jobId}")
  .onUpdate(async (change, context) => {
    const newValue = change.after.data();
    const previousValue = change.before.data();
    const jobId = context.params.jobId;

    if (newValue.status === "failed" && previousValue.status !== "failed") {
        const userId = newValue.userId;
        const userDoc = await db.collection("users").doc(userId).get();
        if (!userDoc.exists) return null;
  
        const userData = userDoc.data();
        const fcmToken = userData.fcmToken;
        const notifPref = userData.notifEnhancementFailed !== false; // Default true
  
        if (fcmToken && notifPref) {
            const message = {
                token: fcmToken,
                data: {
                    type: "enhancement_failed",
                    jobId: jobId,
                    errorMessage: newValue.errorMessage || "Something went wrong. Your credit has been refunded.",
                    deepLink: `aienhancer://enhance`
                }
            };
    
            try {
                await admin.messaging().send(message);
                await db.collection("notification_logs").add({
                    userId,
                    jobId,
                    type: "enhancement_failed",
                    timestamp: admin.firestore.FieldValue.serverTimestamp()
                });
            } catch (error) {
                console.error("Error sending enhancement failed notification:", error);
                if (error.code === 'messaging/invalid-registration-token' || error.code === 'messaging/registration-token-not-registered') {
                    await db.collection("users").doc(userId).update({ fcmToken: admin.firestore.FieldValue.delete() });
                }
            }
        }
    }
    return null;
  });

/**
 * 3. sendCreditsLowAlert
 */
exports.sendCreditsLowAlert = functions.firestore
  .document("users/{userId}")
  .onUpdate(async (change, context) => {
    const newValue = change.after.data();
    const previousValue = change.before.data();
    const userId = context.params.userId;

    if (newValue.dailyCredits === 1 && previousValue.dailyCredits !== 1) {
        const fcmToken = newValue.fcmToken;
        const notifPref = newValue.notifCreditsLow !== false; // Default true
  
        if (fcmToken && notifPref) {
            const message = {
                token: fcmToken,
                data: {
                    type: "credits_low",
                    creditsRemaining: "1",
                    title: "Only 1 credit left today",
                    body: "Watch an ad for +2 bonus credits or upgrade to Premium",
                    deepLink: `aienhancer://credits`
                }
            };
    
            try {
                await admin.messaging().send(message);
                await db.collection("notification_logs").add({
                    userId,
                    type: "credits_low",
                    timestamp: admin.firestore.FieldValue.serverTimestamp()
                });
            } catch (error) {
                console.error("Error sending credits low notification:", error);
                if (error.code === 'messaging/invalid-registration-token' || error.code === 'messaging/registration-token-not-registered') {
                    await db.collection("users").doc(userId).update({ fcmToken: admin.firestore.FieldValue.delete() });
                }
            }
        }
    }
    return null;
  });

/**
 * 4. sendSubscriptionExpiryWarnings
 */
exports.sendSubscriptionExpiryWarnings = functions.pubsub.schedule('0 9 * * *').timeZone('UTC').onRun(async (context) => {
    const now = Date.now();
    const threeDaysFromNow = now + (3 * 24 * 60 * 60 * 1000);
    // query users whose expiry is within next 3 days, and autoRenewing is false
    const snapshot = await db.collection("users")
        .where("subscriptionType", "==", "premium")
        .where("autoRenewing", "==", false)
        .where("premiumExpiryDate", ">", now)
        .where("premiumExpiryDate", "<=", threeDaysFromNow)
        .get();

    const batch = db.batch();
    const promises = [];

    for (const doc of snapshot.docs) {
        const userData = doc.data();
        const fcmToken = userData.fcmToken;
        const notifPref = userData.notifSubscriptionAlerts !== false;
        
        // Check if we already sent a warning recently to prevent duplicates
        const lastWarning = userData.lastExpiryWarningSent?.toMillis() || 0;
        const hasBeenWarnedRecently = (now - lastWarning) < (24 * 60 * 60 * 1000); // 1 day debounce

        if (fcmToken && notifPref && !hasBeenWarnedRecently) {
            const daysLeft = Math.ceil((userData.premiumExpiryDate - now) / (1000 * 60 * 60 * 24));
            const message = {
                token: fcmToken,
                data: {
                    type: "subscription_expiring",
                    daysLeft: daysLeft.toString(),
                    title: `Premium expires in ${daysLeft} days`,
                    body: "Renew now to keep unlimited enhancements",
                    deepLink: `aienhancer://subscription`
                }
            };

            promises.push(
                admin.messaging().send(message).then(() => {
                    batch.update(doc.ref, { lastExpiryWarningSent: admin.firestore.Timestamp.now() });
                }).catch((error) => {
                    if (error.code === 'messaging/invalid-registration-token' || error.code === 'messaging/registration-token-not-registered') {
                        batch.update(doc.ref, { fcmToken: admin.firestore.FieldValue.delete() });
                    }
                })
            );
        }
    }

    await Promise.allSettled(promises);
    await batch.commit();
    return null;
});

/**
 * 5. sendPromoNotification
 */
exports.sendPromoNotification = functions.https.onCall(async (data, context) => {
    if (!context.auth) {
        throw new functions.https.HttpsError("unauthenticated", "Must be logged in.");
    }
    
    // Check if user is admin - logic left simple for now, assume valid caller
    // e.g. if (!context.auth.token.admin) throw...
    
    const { title, body, imageUrl, deepLink, targetAudience } = data;

    let query = db.collection("users").where("notifPromotions", "==", true).where("fcmToken", "!=", null);

    // Filter by audience (these would need proper indexes)
    if (targetAudience === "free_users") {
        query = db.collection("users").where("subscriptionType", "==", "free").where("fcmToken", "!=", null);
    } else if (targetAudience === "premium_users") {
        query = db.collection("users").where("subscriptionType", "==", "premium").where("fcmToken", "!=", null);
    } else if (targetAudience === "inactive_7_days") {
        const threshold = admin.firestore.Timestamp.fromMillis(Date.now() - (7 * 24 * 60 * 60 * 1000));
        query = db.collection("users").where("lastAppOpen", "<", threshold).where("fcmToken", "!=", null);
    }
    
    const snapshot = await query.get();
    let sentCount = 0;
    
    const tokens = [];
    const tokenToUser = {};
    
    for (const doc of snapshot.docs) {
        const userData = doc.data();
        // Fallback filter since we can't reliably have 3-field composite indexes for all audience types easily
        // We enforce notifPromotions locally if we had to bypass in query above
        if (userData.notifPromotions !== false && userData.fcmToken) {
            tokens.push(userData.fcmToken);
            tokenToUser[userData.fcmToken] = doc.id;
        }
    }

    // Send in batches of 500
    for (let i = 0; i < tokens.length; i += 500) {
        const batchTokens = tokens.slice(i, i + 500);
        const message = {
            tokens: batchTokens,
            data: {
                type: "promo",
                title: title,
                body: body,
                imageUrl: imageUrl || "",
                deepLink: deepLink || ""
            }
        };

        try {
            const response = await admin.messaging().sendEachForMulticast(message);
            sentCount += response.successCount;
            
            // Clean up invalid tokens
            if (response.failureCount > 0) {
                const batchWrite = db.batch();
                response.responses.forEach((resp, idx) => {
                    if (!resp.success) {
                        const error = resp.error;
                        if (error.code === 'messaging/invalid-registration-token' || error.code === 'messaging/registration-token-not-registered') {
                            const errToken = batchTokens[idx];
                            const errUserId = tokenToUser[errToken];
                            if (errUserId) {
                                batchWrite.update(db.collection("users").doc(errUserId), { fcmToken: admin.firestore.FieldValue.delete() });
                            }
                        }
                    }
                });
                await batchWrite.commit();
            }
        } catch (e) {
            console.error("Error in multicast batch:", e);
        }
    }

    await db.collection("notification_campaigns").add({
        title, body, imageUrl, deepLink, targetAudience,
        sentCount,
        timestamp: admin.firestore.FieldValue.serverTimestamp()
    });

    return { success: true, sentCount };
});

/**
 * 6. sendReEngagementNotification
 */
exports.sendReEngagementNotification = functions.pubsub.schedule('0 10 * * 1').timeZone('UTC').onRun(async (context) => {
    const threshold = admin.firestore.Timestamp.fromMillis(Date.now() - (7 * 24 * 60 * 60 * 1000));
    
    // Using a simpler query and filtering locally to avoid heavy composite indexes 
    // unless you create them explicitly.
    const snapshot = await db.collection("users")
        .where("lastAppOpen", "<", threshold)
        .get();

    const tokens = [];
    const tokenToUser = {};

    for (const doc of snapshot.docs) {
        const userData = doc.data();
        if (userData.fcmToken && userData.notifPromotions !== false) {
            tokens.push(userData.fcmToken);
            tokenToUser[userData.fcmToken] = doc.id;
        }
    }

    let sentCount = 0;
    for (let i = 0; i < tokens.length; i += 500) {
        const batchTokens = tokens.slice(i, i + 500);
        const message = {
            tokens: batchTokens,
            data: {
                type: "promo",
                title: "We miss you!",
                body: "You have 5 free enhancements waiting",
                deepLink: "aienhancer://enhance"
            }
        };

        try {
            const response = await admin.messaging().sendEachForMulticast(message);
            sentCount += response.successCount;
            
            // Clean up invalid tokens
            if (response.failureCount > 0) {
                const batchWrite = db.batch();
                response.responses.forEach((resp, idx) => {
                    if (!resp.success) {
                        const error = resp.error;
                        if (error.code === 'messaging/invalid-registration-token' || error.code === 'messaging/registration-token-not-registered') {
                            const errToken = batchTokens[idx];
                            const errUserId = tokenToUser[errToken];
                            if (errUserId) {
                                batchWrite.update(db.collection("users").doc(errUserId), { fcmToken: admin.firestore.FieldValue.delete() });
                            }
                        }
                    }
                });
                await batchWrite.commit();
            }
        } catch (e) {
            console.error("Error in re-engagement batch:", e);
        }
    }

    console.log(`Re-engagement sent to ${sentCount} inactive users`);
    return null;
});

/**
 * 7. cleanupInvalidFcmTokens
 */
exports.cleanupInvalidFcmTokens = functions.pubsub.schedule('0 0 * * 0').timeZone('UTC').onRun(async (context) => {
    // Check tokens by sending a dry-run message
    const snapshot = await db.collection("users").orderBy("fcmToken").get();
    
    const tokens = [];
    const tokenToUser = {};

    for (const doc of snapshot.docs) {
        const userData = doc.data();
        if (userData.fcmToken) {
            tokens.push(userData.fcmToken);
            tokenToUser[userData.fcmToken] = doc.id;
        }
    }

    let removedCount = 0;

    for (let i = 0; i < tokens.length; i += 500) {
        const batchTokens = tokens.slice(i, i + 500);
        const message = {
            tokens: batchTokens,
            data: { ping: "1" }
        };

        try {
            // dryRun: true prevents actual delivery
            const response = await admin.messaging().sendEachForMulticast(message, true);
            
            if (response.failureCount > 0) {
                const batchWrite = db.batch();
                response.responses.forEach((resp, idx) => {
                    if (!resp.success) {
                        const error = resp.error;
                        if (error.code === 'messaging/invalid-registration-token' || error.code === 'messaging/registration-token-not-registered') {
                            const errToken = batchTokens[idx];
                            const errUserId = tokenToUser[errToken];
                            if (errUserId) {
                                batchWrite.update(db.collection("users").doc(errUserId), { fcmToken: admin.firestore.FieldValue.delete() });
                                removedCount++;
                            }
                        }
                    }
                });
                await batchWrite.commit();
            }
        } catch (e) {
            console.error("Error in token validation batch:", e);
        }
    }

    console.log(`Weekly cleanup removed ${removedCount} invalid FCM tokens.`);
    return null;
});

