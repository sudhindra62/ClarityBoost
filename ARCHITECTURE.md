# ClarityBoost Architecture & Roadmap

## App Overview
ClarityBoost is a premium AI image and video enhancement application for Android. It operates with an initial local-first architecture to maximize free-tier capabilities, utilizing robust libraries like OpenCV and TensorFlow Lite for on-device enhancement.

## Future Upgrade Roadmap

### Phase 1: Cloud AI Integration (Target: Monthly Ad Revenue > ₹5,000)
- **Enable Cloud Processing**: Switch `CLOUD_AI_ENABLED = true` via Firebase Remote Config.
- **Backend Refactoring**: Uncomment Replicate API integration in `EnhancementRepository`.
- **Premium Upsell**: Offer 'HD Cloud Enhancement' as a premium-only feature, preserving the Local AI as the default for free users.

### Phase 2: Cloud Storage Integration (Target: Monthly Revenue > ₹20,000)
- **Status Update**: Enable `CLOUD_STORAGE_FOR_MEDIA = true`.
- **Data Synchronization**: Premium users gain cross-device history sync through Firebase Storage and Firestore.
- **Free Tier Continuation**: Free users remain local-only to maintain strict cost limits.

### Phase 3: Self-Hosted Inference (Target: Monthly Revenue > ₹50,000)
- **Infrastructure Shift**: Deploy our own inference server on RunPod or Vast.ai (using spot instances for lower costs).
- **Service Replacement**: Deactivate the Replicate integration and rely on a self-hosted Real-ESRGAN or similar advanced model.
- **Product Expansion**: Introduce **4K Upscaling** as the ultimate premium feature tier.

## Firebase Free Tier Limit Strategies (Current Strategy: Local-First)
- **Firestore**: Restrict writes to major progression statuses (Queued -> Processing -> Completed/Failed).
- **Analytics/Crashlytics**: Enabled (Unlimited use).
- **Functions**: Minimally enabled for user status & revenue maintenance tasks.
- **Storage**: Disabled for actual media uploads, keeping us well under the 5GB total and 1GB/day limits.
