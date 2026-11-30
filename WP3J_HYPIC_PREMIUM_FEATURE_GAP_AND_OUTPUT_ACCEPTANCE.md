# WP3J — Hypic Premium Feature Gap and Output Acceptance

**Audit Target:** Master Prompt 10 — Part E (`E1–E2`)  
**Target Competitor:** Hypic Android (`com.xt.retouchoversea`, v4.2.0 / build 42007, `competitors/Hypic/base.apk`, SHA-256 `199be18102aa0f2db663fbefcc11fa1648c5c9c755bdb213d961a5ed5a83d223`)  

## Evidence Ledger

- **[DIRECT HYPIC OBSERVATION]** REA (`jadx-headless-mcp v0.7.1`) verified `20,372` classes, `10,197` resources, `minSdk=21`, `targetSdk=33`, `com.android.vending.BILLING`, `PicEnhanceType` (`NONE`, `LEVEL_NORMAL`, `LEVEL_ONE`, `LEVEL_GLOBAL`), `ImgEnhanceABConfig`, `ImageEnhanceViewModel` -> `BusinessPicEnhanceRepo`, `BeautyFaceShowVipDialog`, `BrillianceShowVipDialog`, `SubscribeDetailActivity`, and `com.xt.edit.aigc.*`.
- **[DIRECT HYPIC OBSERVATION]** REA `inspect_native_exports` on `lib/arm64-v8a/libbytenn.so` (`2,856,952` bytes, SHA-256 `b95ae4daeee7f1463928e108023c372389ae9336717c1e9531df3211982c715d`) observed `193` exported symbols across `372` dynamic symbol entries (`0` issues).
- **[VERIFIED SOURCE FACT]** All 14 canonical ClarityBoost modes are preserved in `EnhancementRegistry.kt`: `4 AVAILABLE_NEURAL` (`ai_auto_enhance`, `ai_face_restoration`, `ai_uhd_upscaling`, `ai_deblur`), `6 AVAILABLE_NATIVE` (`ai_denoise`, `scratch_removal`, `background_enhance`, `color_correction`, `low_light_enhancement`, `smart_sharpening`), `3 PROTOTYPE` (`old_photo_restoration`, `ai_beautify`, `jpeg_artifact_removal`), and `1 PLANNED_PHASE6` (`ai_colorization`, throws `UnsupportedOperationException`).
- **[VERIFIED SOURCE FACT]** `HY01`, `HY02`, `HY03`, `HY21`, and `HY22` were updated to remove false `VERIFIED` colorization/TFLite/SegFormer/Wireshark claims.
- **[UNKNOWN]** Live Hypic server-side A/B flags and cloud AIGC endpoint responses without authenticated runtime packet capture.
- **[BLOCKED]** Commercial Play Store redistribution of `nafnet_gopro_width32.onnx` remains blocked under Megvii Research Non-Commercial License pending licensing clearance.
