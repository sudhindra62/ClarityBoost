import * as functions from "firebase-functions";
import * as admin from "firebase-admin";

admin.initializeApp();
const db = admin.firestore();
const storage = admin.storage().bucket();
const auth = admin.auth();

export const deleteUserAccount = functions.https.onCall(
  async (data, context) => {
    // Check if user is authenticated
    if (!context.auth) {
      throw new functions.https.HttpsError(
        "unauthenticated",
        "User must be signed in to delete their account",
      );
    }

    const userId = context.auth.uid;

    try {
      // 1. Delete all Firestore documents for userId
      const userDocRef = db.collection("users").doc(userId);
      await userDocRef.delete();

      // Query and delete all processing history
      const historySnapshot = await db
        .collection("processing_history")
        .where("userId", "==", userId)
        .get();
      const batch = db.batch();
      historySnapshot.docs.forEach((doc) => {
        batch.delete(doc.ref);
      });
      await batch.commit();

      // 2. Delete all Firebase Storage files for userId
      // Assuming structure: users/{userId}/...
      const [files] = await storage.getFiles({ prefix: `users/${userId}/` });
      const deletePromises = files.map((file) => file.delete());
      await Promise.all(deletePromises);

      // 3. Cancel active subscriptions via Play Billing API
      // This typically requires a backend connection to Google Play Developer API
      // which involves Google auth scopes. We would typically log the need to cancel if they have an active sub
      // or handle it with the voided purchases API. For this scope, log it:
      console.log(
        `Note: Subscriptions for user ${userId} must be canceled. In a real environment, call Play Developer API here.`,
      );

      // 4. Log deletion for GDPR compliance
      await db.collection("deletion_logs").add({
        userId: userId,
        deletedAt: admin.firestore.FieldValue.serverTimestamp(),
        reason: "User requested deletion via app",
        status: "COMPLETED",
      });

      // 5. Delete Firebase Auth account
      await auth.deleteUser(userId);

      return { success: true, message: "Account deleted successfully" };
    } catch (error) {
      console.error("Error deleting user account: ", error);
      throw new functions.https.HttpsError(
        "internal",
        "Failed to delete user account.",
      );
    }
  },
);
