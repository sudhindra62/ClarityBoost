# CLARITYBOOST — IMPLEMENTATION PRIORITY & HANDOFF PLAN
**Audit Run ID:** master_project_audit_20261018_1820 | **Date:** October 18, 2026

This plan defines the sequential actions required to advance ClarityBoost from its verified audit state to commercial release on Google Play.

---

## 1. Prioritized Workstream Roadmap

```
[Phase 1: External Config] ──► [Phase 2: Video Test Run] ──► [Phase 3: Play Asset Delivery] ──► [Phase 4: Store Release]
  • Firebase SHA-1               • Automated MP4 Test           • Separate 406MB ONNX models       • Upload Signed AAB
  • Play Console SKUs            • Verify Worker Pipeline       • Fast base APK download           • Internal Testing Track
  • Keystore Ingestion           • Benchmark frame rate         • Stay under 150MB base            • Production Rollout
```

---

## 2. Priority 1 — External Configuration Handoff (Owner Required)

| Task ID | Item | Owner | Target Service | Instructions |
|:---:|:---|:---:|:---:|:---|
| **CFG-01** | Add SHA-1 Fingerprint | Developer | Firebase Console | Run `keytool -list -v -keystore ~/.android/debug.keystore` and add SHA-1/SHA-256 to Firebase project settings. |
| **CFG-02** | Configure In-App SKUs | Developer | Google Play Console | Create In-app products `credits_10`, `credits_50` and subscription `premium_monthly`. Set status to Active. |
| **CFG-03** | Provide Production Keystore | Developer | CI/CD Secrets | Configure `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` in environment or secret manager. |

---

## 3. Priority 2 — Video Enhancement Validation (Autonomous Agent Ready)

| Task ID | Item | Effort | Prerequisites | Execution Details |
|:---:|:---|:---:|:---:|:---|
| **VID-01** | Synthesize Test MP4 | 15 mins | None | Generate a 1-second 360p 30fps test MP4 video using Android `MediaMuxer` or synthetic test asset. |
| **VID-02** | Automated Video Test | 30 mins | VID-01 | Create `LocalVideoEnhancerTest.kt` in `androidTest` and execute on `emulator-5554` to verify end-to-end enhancement. |

---

## 4. Priority 3 — Play Asset Delivery (PAD) Optimization

| Task ID | Item | Benefit | Technical Approach |
|:---:|:---|:---:|:---|
| **PAD-01** | Create `asset_pack` Module | Reduce APK from 678MB to ~35MB | Configure Play Asset Delivery with `install-time` delivery mode for `assets/models/`. |
| **PAD-02** | Asset Pack Extraction | High install conversion | Load ONNX model bytes directly from asset pack path via `AssetPackManager`. |

---

## 5. Definition of Done for Final Release
* [x] Core 100% on-device AI enhancement engine verified bit-exact with Python reference.
* [x] Full 8-category visual parity test suite passes on Android emulator.
* [x] Room offline persistence and Guest Mode operational with zero false authentication.
* [x] 105/105 JVM unit tests pass.
* [x] R8 release build compilation passes (`assembleRelease`).
* [ ] External credentials configured (Firebase SHA-1, Play Console SKUs, Signing Keystore).
* [ ] Automated video enhancement pipeline verified with live MP4 test run.
