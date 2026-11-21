import cv2
import torch
import numpy as np

from facexlib.detection import init_detection_model
from facexlib.detection.retinaface import (
    batched_decode,
    batched_decode_landm,
    generate_config
)
from facexlib.detection.retinaface_utils import PriorBox


# ============================================================
# SETTINGS
# ============================================================

IMAGE = r"WhatsApp Image 2026-08-24 at 9.53.37 AM (1).jpeg"

OUTPUT = "aligned_face.png"

DEVICE = "cpu"

FACE_THRESHOLD = 0.5

NMS_THRESHOLD = 0.4

FACE_SIZE = 512


# ============================================================
# 1. LOAD IMAGE
# ============================================================

img = cv2.imread(IMAGE)

if img is None:
    raise FileNotFoundError(IMAGE)

h, w = img.shape[:2]

print("=" * 60)
print("FACE ALIGNMENT TEST")
print("=" * 60)

print("Original image:", (w, h))


# ============================================================
# 2. LOAD RETINAFACE
# ============================================================

print()
print("Loading RetinaFace...")

model = init_detection_model(
    "retinaface_resnet50",
    half=False,
    device=DEVICE
)

model.eval()

print("RetinaFace loaded.")


# ============================================================
# 3. PREPARE IMAGE
# ============================================================

rgb = cv2.cvtColor(
    img,
    cv2.COLOR_BGR2RGB
)

tensor = torch.from_numpy(
    rgb.transpose(2, 0, 1)
).float().unsqueeze(0)

tensor = tensor.to(DEVICE)

mean = torch.tensor(
    [104.0, 117.0, 123.0],
    dtype=torch.float32
).view(1, 3, 1, 1)

tensor = tensor - mean.to(DEVICE)


# ============================================================
# 4. RUN RETINAFACE
# ============================================================

print()
print("Detecting face...")

with torch.no_grad():
    loc, conf, landms = model(tensor)


# ============================================================
# 5. GENERATE PRIORS
# ============================================================

cfg = generate_config("resnet50")

priorbox = PriorBox(
    cfg,
    image_size=(h, w)
)

priors = priorbox.forward().unsqueeze(0)


# ============================================================
# 6. DECODE
# ============================================================

boxes = batched_decode(
    loc,
    priors,
    cfg["variance"]
)

landmarks = batched_decode_landm(
    landms,
    priors,
    cfg["variance"]
)

boxes = boxes[0].cpu().numpy()

landmarks = landmarks[0].cpu().numpy()

scores = conf[0, :, 1].cpu().numpy()


# ============================================================
# 7. CONVERT TO PIXELS
# ============================================================

boxes[:, [0, 2]] *= w
boxes[:, [1, 3]] *= h

landmarks[:, [0, 2, 4, 6, 8]] *= w
landmarks[:, [1, 3, 5, 7, 9]] *= h


# ============================================================
# 8. FILTER DETECTIONS
# ============================================================

valid = np.where(
    scores >= FACE_THRESHOLD
)[0]

if len(valid) == 0:
    raise RuntimeError("No face detected.")


# ============================================================
# 9. APPLY NMS
# ============================================================

nms_boxes = []
nms_scores = []
nms_indices = []

for i in valid:

    x1, y1, x2, y2 = boxes[i]

    nms_boxes.append([
        float(x1),
        float(y1),
        float(x2 - x1),
        float(y2 - y1)
    ])

    nms_scores.append(
        float(scores[i])
    )

    nms_indices.append(i)


keep = cv2.dnn.NMSBoxes(
    nms_boxes,
    nms_scores,
    FACE_THRESHOLD,
    NMS_THRESHOLD
)

if len(keep) == 0:
    raise RuntimeError("NMS removed all faces.")


keep = np.array(keep).reshape(-1)

final_indices = [
    nms_indices[int(k)]
    for k in keep
]

final_indices.sort(
    key=lambda i: float(scores[i]),
    reverse=True
)


# ============================================================
# 10. SELECT BEST FACE
# ============================================================

face_index = final_indices[0]

face_box = boxes[face_index]

face_landmarks = landmarks[face_index].reshape(
    5,
    2
)

confidence = float(
    scores[face_index]
)


print()
print("Face detected.")
print("Confidence:", confidence)

print("Bounding box:")
print(face_box)

print("Landmarks:")
print(face_landmarks)


# ============================================================
# 11. ALIGN FACE USING LANDMARKS
# ============================================================

print()
print("Aligning face...")


# Standard GFPGAN / face-restoration landmark layout:
#
# 0 = left eye
# 1 = right eye
# 2 = nose
# 3 = left mouth
# 4 = right mouth

reference_points = np.array(
    [
        [192.0, 208.0],
        [320.0, 208.0],
        [256.0, 288.0],
        [208.0, 368.0],
        [304.0, 368.0]
    ],
    dtype=np.float32
)


# ------------------------------------------------------------
# Estimate similarity transformation
# ------------------------------------------------------------

transform, _ = cv2.estimateAffinePartial2D(
    face_landmarks.astype(np.float32),
    reference_points,
    method=cv2.LMEDS
)


if transform is None:
    raise RuntimeError(
        "Could not calculate face alignment transform."
    )


# ============================================================
# 12. WARP FACE
# ============================================================

aligned_face = cv2.warpAffine(
    img,
    transform,
    (FACE_SIZE, FACE_SIZE),
    flags=cv2.INTER_LINEAR,
    borderMode=cv2.BORDER_REFLECT
)


# ============================================================
# 13. SAVE ALIGNED FACE
# ============================================================

success = cv2.imwrite(
    OUTPUT,
    aligned_face
)

if not success:
    raise RuntimeError(
        f"Could not save {OUTPUT}"
    )


# ============================================================
# 14. COMPLETE
# ============================================================

print()
print("=" * 60)
print("FACE ALIGNMENT COMPLETE")
print("=" * 60)

print()
print("Input face:", face_box)

print(
    "Aligned output:",
    aligned_face.shape
)

print(
    "Saved:",
    OUTPUT
)

print()
print("Next stage:")
print("aligned_face.png -> GFPGAN restoration")

print("=" * 60)