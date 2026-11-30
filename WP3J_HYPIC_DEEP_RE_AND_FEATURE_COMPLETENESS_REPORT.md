# WP3J — Hypic Deep Reverse Engineering & Feature Completeness Report

**Work Package:** WP3J (Master Prompt 10 — Continuation and Completion Order)  
**Target Competitor:** Hypic Android ONLY (`com.xt.retouchoversea`, v4.2.0, Build 42007)  
**Artifact Inspected:** `competitors/Hypic/base.apk` (`141,626,247` bytes, SHA-256 `199be18102aa0f2db663fbefcc11fa1648c5c9c755bdb213d961a5ed5a83d223`)  
**Tooling:** REA MCP (`jadx-headless-mcp v0.7.1`, `inspect_native_exports`)  
**Date:** 2026-11-30  

---

## 1. REA-Verified Static Findings on `base.apk`

- **Manifest & Package Metadata:** `com.xt.retouchoversea` v4.2.0 (`versionCode=42007`, `minSdk=21`, `targetSdk=33`), `20,372` classes, `10,197` resources, `169` bundled `.so` libraries (`lib/arm64-v8a/...`). Declares `com.android.vending.BILLING`, `INTERNET`, `ACCESS_NETWORK_STATE`, `READ_MEDIA_IMAGES`, `CAMERA`.
- **Image Enhance Dispatch:**
  - `com.xt.retouch.painter.model.enhance.PicEnhanceType`: enum (`NONE=0`, `LEVEL_NORMAL=1`, `LEVEL_ONE=2`, `LEVEL_GLOBAL=3`).
  - `com.xt.retouch.edit.base.ab.ImgEnhanceABConfig`: A/B configuration wrapper (`getType(): int`).
  - `com.xt.retouch.business.image.plugin.enhance.impl.viewmodel.ImageEnhanceViewModel` routes user enhance actions through `BusinessPicEnhanceRepo` (`HashMap<Integer, String>` / `HashMap<Integer, Boolean>`), alongside bundled config zips (`assets/image_enhance.zip`, `assets/image_enhance_global.zip`, `assets/business_image_enhance.zip`).
- **Paywall & Cloud AIGC Surfaces:**
  - Confirmed `BeautyFaceShowVipDialog`, `BrillianceShowVipDialog`, `SubscribeDetailActivity`, and `com.xt.edit.aigc.*` (`AIGCLoadingActivity`, `AIGCTemplateFlow`, `AIGCOfflineTaskManager`).
- **Native Runtime (`libbytenn.so`):**
  - `lib/arm64-v8a/libbytenn.so` (`2,856,952` bytes, ELF arm64 little-endian, SHA-256 `b95ae4daeee7f1463928e108023c372389ae9336717c1e9531df3211982c715d`): `193` exported symbols across `372` dynamic symbol entries (`0` analysis issues).
- **Unknowns & Limitations:** Static JADX inspection does not observe live server A/B responses or dynamic cloud API payloads; runtime server entitlement gates remain `UNKNOWN` without live authenticated capture.

---

## 2. ClarityBoost Feature Completeness & Truthfulness Matrix

- **14 Canonical Modes Accounted For:**
  - **4 `AVAILABLE_NEURAL`:** `ai_auto_enhance`, `ai_face_restoration`, `ai_uhd_upscaling`, `ai_deblur`.
  - **6 `AVAILABLE_NATIVE`:** `ai_denoise`, `scratch_removal`, `background_enhance`, `color_correction`, `low_light_enhancement`, `smart_sharpening`.
  - **3 `PROTOTYPE`:** `old_photo_restoration`, `ai_beautify`, `jpeg_artifact_removal`.
  - **1 `PLANNED_PHASE6` (Non-Runnable):** `ai_colorization` (`EnhancementRegistry.buildPlan` throws `UnsupportedOperationException`; verified by unit and instrumentation tests).
- **Zero Competitor Asset Reuse:** Zero Hypic `.model`, `.zip`, or `.so` artifacts exist in ClarityBoost.
