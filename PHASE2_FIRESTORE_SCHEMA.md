# Phase 2: Firestore Database Architecture

## Collections Overview

### 1. `users`
**Kotlin Data Class:** `com.clarityboost.app.data.model.UserModel`
**Indexes:** None strictly required unless querying all users by subscription, dailyCredits. For typical profile fetches, single field `userId` (Document ID) is sufficient.
**Sample Document:**
```json
{
  "userId": "user123456789",
  "email": "user@example.com",
  "displayName": "John Doe",
  "photoUrl": "https://example.com/photo.jpg",
  "createdAt": {
    "_seconds": 1698765432,
    "_nanoseconds": 0
  },
  "subscriptionType": "premium",
  "dailyCredits": 100,
  "totalEnhancements": 15,
  "lastCreditReset": {
    "_seconds": 1698765432,
    "_nanoseconds": 0
  },
  "fcmToken": "fcm_xyz123...",
  "isActive": true,
  "storageUsedBytes": 1548293,
  "preferredEnhancementType": "restore_face",
  "notificationsEnabled": true,
  "appLanguage": "en",
  "referralCode": "A1B2C3",
  "referredBy": "user987654",
  "bonusCredits": 50
}
```

### 2. `processing_history`
**Kotlin Data Class:** `com.clarityboost.app.data.model.ProcessingHistory`
**Composite Indexes Required:**
- `userId` (ASC), `createdAt` (DESC) - To load history ordered by most recent.
- `userId` (ASC), `isDeleted` (ASC), `createdAt` (DESC) - To load non-deleted history ordered by most recent.
- `userId` (ASC), `isFavorited` (ASC), `createdAt` (DESC) - To load favorited history.

**Sample Document:**
```json
{
  "jobId": "job_123abc",
  "userId": "user123456789",
  "originalFileUrl": "gs://clarityboost-app.appspot.com/uploads/user123456789/img_01.jpg",
  "enhancedFileUrl": "gs://clarityboost-app.appspot.com/enhanced/user123456789/img_01_enhanced.jpg",
  "fileType": "image",
  "enhancementType": "restore_face",
  "status": "completed",
  "progress": 100,
  "errorMessage": null,
  "fileSizeBytes": 2048000,
  "processingTimeMs": 3500,
  "createdAt": {
    "_seconds": 1698766000,
    "_nanoseconds": 0
  },
  "completedAt": {
    "_seconds": 1698766004,
    "_nanoseconds": 0
  },
  "creditsUsed": 1,
  "isFavorited": true,
  "isDeleted": false
}
```

### 3. `processing_queue`
**Kotlin Data Class:** `com.clarityboost.app.data.model.ProcessingQueue`
**Composite Indexes Required:**
- `priority` (DESC), `createdAt` (ASC) - For Cloud Functions to prioritize fetching Premium tasks.
- `userId` (ASC), `createdAt` (DESC) - For a user to query their specific queued items.

**Sample Document:**
```json
{
  "jobId": "job_456def",
  "userId": "user123456789",
  "fileUrl": "gs://clarityboost-app.appspot.com/uploads/user123456789/vid_01.mp4",
  "fileType": "video",
  "enhancementType": "upscale",
  "priority": 1,
  "retryCount": 0,
  "createdAt": {
    "_seconds": 1698767000,
    "_nanoseconds": 0
  }
}
```

### 4. `app_config`
**Kotlin Data Class:** `com.clarityboost.app.data.model.AppConfig`
**Indexes Required:** None (accessed directly by configId, e.g., 'global_config')

**Sample Document:**
```json
{
  "configId": "global_config",
  "freeUserDailyCredits": 5,
  "premiumUserDailyCredits": 100,
  "maxFileSizeMbFree": 10,
  "maxFileSizeMbPremium": 50,
  "maxVideoLengthSecFree": 15,
  "maxVideoLengthSecPremium": 60,
  "maintenanceMode": false,
  "minimumAppVersion": "1.0.0"
}
```

### 5. `referrals`
**Kotlin Data Class:** `com.clarityboost.app.data.model.Referral`
**Composite Indexes Required:**
- `referrerId` (ASC), `createdAt` (DESC) - To show a user all who they have referred.

**Sample Document:**
```json
{
  "referralId": "ref_999xyz",
  "referrerId": "user987654",
  "referredUserId": "user123456789",
  "createdAt": {
    "_seconds": 1698760000,
    "_nanoseconds": 0
  },
  "bonusAwarded": true
}
```
