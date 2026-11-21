# CLARITYBOOST — MODEL & REFERENCE INTEGRITY REPORT
**Audit Run ID:** master_project_audit_20261018_1820 | **Date:** October 18, 2026

This report provides formal cryptographic verification of the frozen neural network models, canonical evaluation datasets, and reference outputs governing the ClarityBoost AI Image Enhancer.

---

## 1. Frozen Neural Network Models

All inference operations in ClarityBoost are strictly governed by the following four frozen ONNX model assets located in `app/src/main/assets/models/`:

### Model 1: GFPGAN v1.4 Deterministic Graph
* **File Path:** `app/src/main/assets/models/gfpgan_v1.4_deterministic.onnx`
* **File Size:** 1,019,490 bytes
* **Verified SHA-256:** `9ed7fdbc91cdf62d8389b38472ca5a9f71197e42d35795c4a01998725dd088ab`
* **Input Tensor:** `input` (Shape: `[1, 3, 512, 512]`, Data Type: `float32`, Normalized range: `[-1.0, 1.0]`)
* **Output Tensor:** `output` (Shape: `[1, 3, 512, 512]`, Data Type: `float32`)
* **Integrity Status:** **100% BIT-EXACT MATCH**

### Model 2: GFPGAN v1.4 Weights Data
* **File Path:** `app/src/main/assets/models/gfpgan_v1.4_deterministic.onnx.data`
* **File Size:** 340,197,376 bytes
* **Verified SHA-256:** `b36605ee150b4aa5c191ce6ed8036b0e63c57388e16c55e6d548e0ba4677225d`
* **Integrity Status:** **100% BIT-EXACT MATCH**

### Model 3: Real-ESRGAN x4 Plus Graph
* **File Path:** `app/src/main/assets/models/realesrgan_x4.onnx`
* **File Size:** 2,111,143 bytes
* **Verified SHA-256:** `1fb6cb0d959e7ff9f89f05307ebf46fe58770a69d415df6bde7d4642b6d5a75c`
* **Input Tensor:** `input` (Shape: `[1, 3, 512, 512]`, Data Type: `float32`, Range: `[0.0, 1.0]`)
* **Output Tensor:** `output` (Shape: `[1, 3, 2048, 2048]`, Data Type: `float32`)
* **Integrity Status:** **100% BIT-EXACT MATCH**

### Model 4: Real-ESRGAN x4 Weights Data
* **File Path:** `app/src/main/assets/models/realesrgan_x4.onnx.data`
* **File Size:** 66,737,664 bytes
* **Verified SHA-256:** `e4d71ffa437370ec1256fd59c67cd317dd6d6be875b1dbf838c8035459ad2444`
* **Integrity Status:** **100% BIT-EXACT MATCH**

---

## 2. Canonical Test Inputs (`test_inputs/`)

| File Name | Dimensions | Size | SHA-256 Checksum | Integrity |
|:---|:---:|:---:|:---|:---:|
| `closeup_portrait.png` | 720 × 1344 | 1,189,452 B | `022424fa75225c50352ef29b8a8b132f83ee07ff1324701264b3ef83b5860475` | MATCH |
| `full_half_body.png` | 720 × 1332 | 1,029,910 B | `448839070dbbf26dd857796d8e8feae3a30248ad93cb69018e69ee80bf9d91fb` | MATCH |
| `group_photo.png` | 640 × 480 | 486,078 B | `cb7605db08c7ba2cebead3349635fec4bbd4177d7042a92e1ee8148b813735f4` | MATCH |
| `no_face.png` | 400 × 557 | 351,219 B | `d82937083042129d2b8feeb492f5faaa77771f2513ea3295f5aa96dd4dfca390` | MATCH |
| `landscape.png` | 600 × 400 | 412,854 B | `9be1bfbb2367c3bb83b4a243a726757b85f2ee3f25c2d36fa896a2202619ee66` | MATCH |
| `building_infrastructure.png` | 940 × 1248 | 1,842,911 B | `198f121d120a10c71a39d885a0349fb913ba34fae231bc89a081a21cb0e4620f` | MATCH |
| `object.png` | 347 × 280 | 184,210 B | `ab051ef40d046e7f8fa300cfc24d9c0fa168a9fc8467ff6180376ce5b40cfdfd` | MATCH |
| `low resolution.jpeg` | 240 × 240 | 12,410 B | `f0894be6bc91d848773950efdd4cb10e19488a70659638ce273cfca17fdf4bf0` | MATCH |

---

## 3. Authoritative Reference Outputs (`test_outputs/`)

| File Name | Target Resolution | Category | Reference Pipeline Source |
|:---|:---:|:---|:---|
| `01_closeup_portrait.png` | 2880 × 5376 | Portrait | `clarityboost_production.py` (GFPGAN w=0.5 + Real-ESRGAN x4) |
| `02_full_half_body.png` | 2880 × 5328 | Body Portrait | `clarityboost_production.py` (GFPGAN w=0.5 + Real-ESRGAN x4) |
| `03_group_photo.png` | 2560 × 1920 | Multi-Face | `clarityboost_production.py` (Multi-face sequential + Real-ESRGAN) |
| `04_no_face.png` | 1600 × 2228 | Texture / Art | `clarityboost_production.py` (Real-ESRGAN x4 tiling) |
| `05_landscape.png` | 2400 × 1600 | Scenery | `clarityboost_production.py` (Real-ESRGAN x4 tiling) |
| `06_building_infrastructure.png` | 3760 × 4992 | Architecture | `clarityboost_production.py` (Real-ESRGAN x4 tiling) |
| `07_object.png` | 1388 × 1120 | Object / Macro | `clarityboost_production.py` (Real-ESRGAN x4 tiling) |
| `08_low_resolution.png` | 960 × 960 | Low-Res Portrait | `clarityboost_production.py` (GFPGAN w=0.65 + Real-ESRGAN x4) |

* **Zero Retraining or Pruning:** All inference uses standard ONNX Runtime 1.17+ CPU EP execution with multi-threading.
