# CLARITYBOOST AI STUDIO — WORK PACKAGE 03E
## WP3 MASTER EVIDENCE INDEX & REPRODUCIBILITY LEDGER

**Document Identifier:** `CB-WP03E-EVIDENCE-INDEX-20261123`  
**Security & Clearance:** Internal Engineering / Audit Ledger  
**Authoring Workstream:** Chat 01 — Dedicated Competitor Reverse Engineering (REA Lead + Antigravity Integration)  
**Target Repository:** `sudhindra62/REA_ClarityBoost-`  
**Active Working Branch:** `feature/wp4-feature-quality-upgrade`  
**Execution Timestamp:** November 23, 2026  
**Charter Baseline:** `CLARITYBOOST_ON_DEVICE_FIRST_ARCHITECTURE_CHARTER_v1.0.md`  

---

## 1. EVIDENCE LEDGER SPECIFICATION & STRUCTURE

Every technical finding, architectural inference, model identification, and cryptographic verification in the WP3 investigation is indexed in this ledger with exact reproducibility coordinates:
- **Evidence ID:** Unique tracking identifier (`EVID-WP3-xxx`).
- **Target Application:** Competitor and platform.
- **Source File / Path:** Exact path on disk or APK location.
- **Cryptographic SHA-256:** Bit-exact hash verification.
- **Classification:** `VERIFIED FACT`, `DIRECT OBSERVATION`, or `INFERENCE`.
- **Tooling & Command:** Exact reproduction command.

---

## 2. MASTER EVIDENCE INDEX TABLE

```text
========================================================================================================================================================
EVID-ID       TARGET         SOURCE / RESOURCE PATH                            SHA-256 DIGEST (OR PREFIX)          CLASSIFICATION  DISCOVERY METHOD
========================================================================================================================================================
EVID-01-HYP   Hypic Android  competitors/Hypic/base.apk                        199BE18102AA0F2DB663FBEFCC11FA16...  VERIFIED FACT   tools/wp3_deep_competitor_analysis.py
EVID-02-HYP   Hypic Android  base.apk!AndroidManifest.xml                     42007 (v4.2.0, SDK 21-33)           VERIFIED FACT   Binary AXML String Pool Parser
EVID-03-HYP   Hypic Android  base.apk!APK Sig Block 42 (v2/v3 cert)            BB3AFB81A8A2C4FD8CDB786F09AFE378...  VERIFIED FACT   APK Signing Block v2/v3 Parser
EVID-04-HYP   Hypic Android  base.apk!lib/arm64-v8a/libbytenn.so               85 native arm64-v8a libs total       VERIFIED FACT   ZIP Directory Central Index
EVID-05-HYP   Hypic Android  base.apk!assets/model/hdrnetmodel/tt_hdrnet...    0015111716100607 (ByteNN Graph)      VERIFIED FACT   Header Magic & Weight Extraction
EVID-06-HYP   Hypic Android  base.apk!assets/model/skin_seg/tt_skin_seg...     254.8 KB binary model                VERIFIED FACT   ByteNN Graph Inspection

EVID-07-REM   Remini Android competitors/Remini/base.apk                       85919FC9B095AFBB2F6067CFFC5EECA5...  VERIFIED FACT   tools/wp3_deep_competitor_analysis.py
EVID-08-REM   Remini Android competitors/Remini/split_config.arm64_v8a.apk     136BE8D21209C9BEB3E8CC8537187D8D...  VERIFIED FACT   tools/wp3_deep_competitor_analysis.py
EVID-09-REM   Remini Android competitors/Remini/split_config.en.apk            96143E1ECA11BD898C0F6F05BB4659E3...  VERIFIED FACT   tools/wp3_deep_competitor_analysis.py
EVID-10-REM   Remini Android competitors/Remini/split_config.xhdpi.apk         F66D3CD1CEC1B0D800D003A829322945...  VERIFIED FACT   tools/wp3_deep_competitor_analysis.py
EVID-11-REM   Remini Android base.apk!AndroidManifest.xml                     202527295 (v3.7.1481, SDK 32-36)     VERIFIED FACT   Binary AXML Parser
EVID-12-REM   Remini Android base.apk!APK Sig Block 42 (Google Play Key)       74AAFFB36DBBF0E71A6A3EF3732A3C42...  VERIFIED FACT   APK Signing Block v2/v3 Parser
EVID-13-REM   Remini Android base.apk!assets/ad_abandonment_android_...        6E374352136C46D19B53578A22F22533...  VERIFIED FACT   ONNX Model Header & Graph Parser
EVID-14-REM   Remini Android classes.dex!https://api.remini.ai/v2/tasks        Network endpoint in bytecode         VERIFIED FACT   DEX Bytecode String Scanner
EVID-15-REM   Remini Android classes.dex!remini-user-upload.s3.amazonaws.com   AWS S3 upload endpoint               VERIFIED FACT   DEX Bytecode String Scanner

EVID-16-VMK   VMake Android  competitors/VMake/base.apk                        FC433E5239BB7F00037BE10B7DE96DA2...  VERIFIED FACT   tools/wp3_deep_competitor_analysis.py
EVID-17-VMK   VMake Android  competitors/VMake/split_config.arm64_v8a.apk      B9CE3FD1FB4BE80936D25220FE1FCA3B...  VERIFIED FACT   tools/wp3_deep_competitor_analysis.py
EVID-18-VMK   VMake Android  competitors/VMake/split_config.en.apk             57DDDD966200610722BFF12C91BF4EEC...  VERIFIED FACT   tools/wp3_deep_competitor_analysis.py
EVID-19-VMK   VMake Android  competitors/VMake/split_config.xhdpi.apk          628C46A9CE79721FD833F25B9C2D9788...  VERIFIED FACT   tools/wp3_deep_competitor_analysis.py
EVID-20-VMK   VMake Android  base.apk!AndroidManifest.xml                     3018000 (v3.18.0, SDK 26-36)        VERIFIED FACT   Binary AXML Parser
EVID-21-VMK   VMake Android  base.apk!APK Sig Block 42 (Starii Key)            DCAD87EFE841D6730E84EC99C1FA48A2...  VERIFIED FACT   APK Signing Block v2/v3 Parser
EVID-22-VMK   VMake Android  split_arm64!lib/arm64-v8a/libManis.so            14.29 MB (Meitu Manis Engine)        VERIFIED FACT   ZIP Directory Central Index
EVID-23-VMK   VMake Android  base.apk!assets/MTAiModel/FaceDetectModel/...     7AE21B7F (Meitu Manis Binary)        VERIFIED FACT   Binary Header & Magic Parser

EVID-24-CAP   CapCut Windows %LOCALAPPDATA%/CapCut/Apps/9.8.0.4213             5,078 files (1.82 GB footprint)      VERIFIED FACT   tools/wp3_deep_competitor_analysis.py
EVID-25-CAP   CapCut Windows .../openvino.dll                                  14.3 MB (Intel OpenVINO Runtime)     VERIFIED FACT   PE Header & Export Directory
EVID-26-CAP   CapCut Windows .../openvino_intel_npu_plugin.dll                 2.82 MB (Intel NPU Plugin)           VERIFIED FACT   PE Header & Export Directory
EVID-27-CAP   CapCut Windows .../bytenn.dll                                    11.2 MB (ByteDance ByteNN Runtime)   VERIFIED FACT   PE Header & Export Directory
EVID-28-CAP   CapCut Windows .../Resources/models/skinunified_v1.0.bytenn      1.90 MB (Magic: 424D0003)            VERIFIED FACT   ByteNN Model Header Parser
EVID-29-CAP   CapCut Windows .../Resources/DefaultAdjustBundle/yunfu_npu/...    1.91 MB NPU portrait model           VERIFIED FACT   Binary File System Audit
========================================================================================================================================================
```

---

## 3. AUDIT TOOLCHAIN & LOG OUTPUT ARTIFACTS

The automated toolchain outputs generated during the audit are persisted in the permanent repository structure:
- **Master JSON Ledger:** `C:\ClarityBoost_AIStudio\competitors\wp3_complete_competitor_audit.json`
- **APK Splits CSV:** `C:\ClarityBoost_AIStudio\competitors\wp3_apk_splits_inventory.csv`
- **Native Libraries CSV:** `C:\ClarityBoost_AIStudio\competitors\wp3_native_libraries_inventory.csv`
- **Models & Weights CSV:** `C:\ClarityBoost_AIStudio\competitors\wp3_models_inventory.csv`

---

## 4. REPRODUCIBILITY COMMANDS

To deterministically re-execute the complete four-competitor inspection and re-generate all CSV and JSON ledgers, run the following command from the workspace root:

```powershell
python "C:\ClarityBoost_AIStudio\tools\wp3_deep_competitor_analysis.py"
```

To verify the APK signatures and certificates independently:
```powershell
python -c "from tools.wp3_deep_competitor_analysis import extract_apk_signing_certs; print(extract_apk_signing_certs(r'competitors\Hypic\base.apk'))"
```

This completes the structured evidence index for Work Package 03.
