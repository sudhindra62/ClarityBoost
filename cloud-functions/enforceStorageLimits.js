const functions = require('firebase-functions');
const admin = require('firebase-admin');
admin.initializeApp();

exports.enforceStorageLimits = functions.pubsub.schedule('every 24 hours').onRun(async (context) => {
    const db = admin.firestore();
    const usersRef = db.collection('users');
    const usersSnapshot = await usersRef.get();

    for (const userDoc of usersSnapshot.docs) {
        const userData = userDoc.data();
        const isPremium = userData.isPremium || false;
        const storageLimit = isPremium ? 5 * 1024 * 1024 * 1024 : 500 * 1024 * 1024;
        const currentStorage = userData.storageUsedBytes || 0;

        // Soft-delete oldest original files for users over limit
        if (currentStorage > storageLimit) {
            let currentUsed = currentStorage;
            let spaceFreed = 0;
            
            const jobsSnapshot = await db.collection('jobs')
                .where('userId', '==', userDoc.id)
                .where('softDeleted', '==', false)
                .orderBy('createdAt', 'asc')
                .get();

            for (const jobDoc of jobsSnapshot.docs) {
                if (currentUsed <= storageLimit) break;
                
                const jobData = jobDoc.data();
                const fileSizeBytes = jobData.originalSizeBytes || 0;
                
                await jobDoc.ref.update({
                    softDeleted: true
                });
                
                currentUsed -= fileSizeBytes;
                spaceFreed += fileSizeBytes;
            }

            if (spaceFreed > 0) {
                await userDoc.ref.update({
                    storageUsedBytes: admin.firestore.FieldValue.increment(-spaceFreed)
                });
            }
        }

        // Send FCM notification: 'Storage nearly full — manage your files'
        if (currentStorage >= storageLimit * 0.9) {
            const fcmToken = userData.fcmToken;
            if (fcmToken) {
                const payload = {
                    notification: {
                        title: 'Storage warning',
                        body: 'Storage nearly full \u2014 manage your files'
                    }
                };
                try {
                    await admin.messaging().sendToDevice(fcmToken, payload);
                } catch (error) {
                    console.error('Error sending FCM:', error);
                }
            }
        }
    }
    
    return null;
});
