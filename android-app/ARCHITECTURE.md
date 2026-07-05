# System Architecture

## Current Architecture (Phase 8 Complete)
- **Local AI:** Uses TensorFlow Lite for image enhancement and OpenCV for fallback operations.
- **Video Processing:** Uses FFmpegKit for fast hardware-accelerated video filtering.
- **Backend:** Firebase Firestore (job history tracking) and Authentication. Storage is local.
- **Monetization:** AdMob Interstitial, Rewarded Ads, and RevenueCat subscriptions.

## Future Upgrade Roadmap
**Phase 1 of cloud upgrade (when monthly ad revenue > ₹5,000):**
- Enable `CLOUD_AI_ENABLED = true` via Remote Config
- Uncomment Replicate API in `EnhancementRepository`
- Offer 'HD Cloud Enhancement' as premium-only feature
- Local AI remains default for free users

**Phase 2 (when revenue > ₹20,000/month):**
- Enable `CLOUD_STORAGE_FOR_MEDIA = true`
- Premium users get cross-device history sync
- Free users remain local-only

**Phase 3 (when revenue > ₹50,000/month):**
- Deploy own inference server on RunPod/Vast.ai (spot instances = cheap)
- Replace Replicate with self-hosted Real-ESRGAN
- Add 4K upscaling as top-tier premium feature
