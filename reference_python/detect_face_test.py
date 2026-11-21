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

DEVICE = "cpu"

FACE_THRESHOLD = 0.5

NMS_THRESHOLD = 0.4

MAX_IMAGE_SIZE = 2048

OUTPUT = "face_detection_test.jpg"


# ============================================================
# 1. LOAD IMAGE
# ============================================================

img = cv2.imread(IMAGE)

if img is None:
    raise FileNotFoundError(
        f"Could not load image:\n{IMAGE}"
    )

original = img.copy()

h, w = img.shape[:2]

print("=" * 60)
print("RETINAFACE DETECTION TEST")
print("=" * 60)

print("Image size:", (w, h))


# ============================================================
# 2. LOAD RETINAFACE MODEL
# ============================================================

print()
print("Loading RetinaFace...")

model = init_detection_model(
    "retinaface_resnet50",
    half=False,
    device=DEVICE
)

model.eval()

print("RetinaFace loaded successfully.")


# ============================================================
# 3. PREPARE IMAGE
# ============================================================

scale = min(
    1.0,
    MAX_IMAGE_SIZE / max(h, w)
)

if scale != 1.0:

    test_img = cv2.resize(
        img,
        None,
        fx=scale,
        fy=scale,
        interpolation=cv2.INTER_LINEAR
    )

else:

    test_img = img.copy()


th, tw = test_img.shape[:2]

print()
print("Detector image size:", (tw, th))
print("Scale:", scale)


# ============================================================
# 4. CONVERT IMAGE TO TENSOR
# ============================================================

rgb = cv2.cvtColor(
    test_img,
    cv2.COLOR_BGR2RGB
)

tensor = torch.from_numpy(
    rgb.transpose(2, 0, 1)
).float()

tensor = tensor.unsqueeze(0)

tensor = tensor.to(DEVICE)


# ============================================================
# 5. RETINAFACE NORMALIZATION
# ============================================================

mean = torch.tensor(
    [104.0, 117.0, 123.0],
    dtype=torch.float32
).view(1, 3, 1, 1)

tensor = tensor - mean.to(DEVICE)


# ============================================================
# 6. RUN FACE DETECTOR
# ============================================================

print()
print("Running face detector...")

with torch.no_grad():

    loc, conf, landms = model(tensor)


print()
print("Raw detector output:")

print(" loc   :", tuple(loc.shape))
print(" conf  :", tuple(conf.shape))
print(" landms:", tuple(landms.shape))


# ============================================================
# 7. GENERATE RETINAFACE PRIORS
# ============================================================

print()
print("Generating RetinaFace priors...")

cfg = generate_config("resnet50")

print("Configuration loaded.")
print("Network:", cfg["name"])
print("Image size:", (th, tw))
print("Variance:", cfg["variance"])


priorbox = PriorBox(
    cfg,
    image_size=(th, tw)
)

priors = priorbox.forward()

priors = priors.unsqueeze(0)

print("Priors:", tuple(priors.shape))


# ============================================================
# 8. DECODE FACE BOXES
# ============================================================

print()
print("Decoding face boxes...")

boxes = batched_decode(
    loc,
    priors,
    cfg["variance"]
)


# ============================================================
# 9. DECODE FACIAL LANDMARKS
# ============================================================

print("Decoding facial landmarks...")

landmarks = batched_decode_landm(
    landms,
    priors,
    cfg["variance"]
)


# ============================================================
# 10. CONVERT TO NUMPY
# ============================================================

boxes = boxes[0].cpu().numpy()

landmarks = landmarks[0].cpu().numpy()

scores = conf[0, :, 1].cpu().numpy()


# ============================================================
# 11. CONVERT NORMALIZED BOXES TO PIXELS
# ============================================================

boxes[:, [0, 2]] *= tw
boxes[:, [1, 3]] *= th


# ============================================================
# 12. CONVERT LANDMARKS TO PIXELS
# ============================================================

landmarks[:, [0, 2, 4, 6, 8]] *= tw

landmarks[:, [1, 3, 5, 7, 9]] *= th


# ============================================================
# 13. RESTORE ORIGINAL IMAGE SCALE
# ============================================================

if scale != 1.0:

    boxes /= scale

    landmarks /= scale


# ============================================================
# 14. FILTER BY CONFIDENCE
# ============================================================

valid = np.where(
    scores >= FACE_THRESHOLD
)[0]


print()
print(
    f"Detections above {FACE_THRESHOLD}:",
    len(valid)
)


if len(valid) == 0:

    print()
    print("No face detected.")
    print("Try lowering FACE_THRESHOLD to 0.3.")

    raise RuntimeError(
        "RetinaFace did not detect a face."
    )


# ============================================================
# 15. PREPARE DETECTIONS FOR NMS
# ============================================================

nms_boxes = []

nms_scores = []

nms_indices = []


for i in valid:

    x1, y1, x2, y2 = boxes[i]

    width = max(0, x2 - x1)

    height = max(0, y2 - y1)

    nms_boxes.append(
        [
            float(x1),
            float(y1),
            float(width),
            float(height)
        ]
    )

    nms_scores.append(
        float(scores[i])
    )

    nms_indices.append(i)


# ============================================================
# 16. NON-MAXIMUM SUPPRESSION
# ============================================================

print()
print("Applying Non-Maximum Suppression...")
print("NMS threshold:", NMS_THRESHOLD)


keep = cv2.dnn.NMSBoxes(
    nms_boxes,
    nms_scores,
    FACE_THRESHOLD,
    NMS_THRESHOLD
)


# ============================================================
# 17. NORMALIZE NMS RESULT
# ============================================================

if len(keep) == 0:

    raise RuntimeError(
        "NMS removed all detections."
    )


keep = np.array(keep).reshape(-1)


final_indices = [
    nms_indices[int(k)]
    for k in keep
]


# ============================================================
# 18. SORT FINAL FACES BY CONFIDENCE
# ============================================================

final_indices.sort(
    key=lambda i: float(scores[i]),
    reverse=True
)


print()
print("NMS complete.")

print(
    "Unique faces after NMS:",
    len(final_indices)
)


# ============================================================
# 19. DRAW FINAL FACE DETECTIONS
# ============================================================

print()
print("Detected faces:")


for face_number, i in enumerate(
    final_indices,
    start=1
):

    # --------------------------------------------------------
    # Bounding box
    # --------------------------------------------------------

    x1, y1, x2, y2 = boxes[i].astype(int)


    # --------------------------------------------------------
    # Keep coordinates inside image
    # --------------------------------------------------------

    x1 = max(
        0,
        min(x1, w - 1)
    )

    y1 = max(
        0,
        min(y1, h - 1)
    )

    x2 = max(
        0,
        min(x2, w - 1)
    )

    y2 = max(
        0,
        min(y2, h - 1)
    )


    # --------------------------------------------------------
    # Draw bounding box
    # --------------------------------------------------------

    cv2.rectangle(
        original,
        (x1, y1),
        (x2, y2),
        (0, 255, 0),
        3
    )


    # --------------------------------------------------------
    # Draw five facial landmarks
    # --------------------------------------------------------

    points = landmarks[i].reshape(
        5,
        2
    )


    for x, y in points:

        x = int(x)

        y = int(y)

        if (
            0 <= x < w
            and
            0 <= y < h
        ):

            cv2.circle(
                original,
                (x, y),
                5,
                (0, 0, 255),
                -1
            )


    # --------------------------------------------------------
    # Confidence
    # --------------------------------------------------------

    confidence = float(
        scores[i]
    )


    cv2.putText(
        original,
        f"Face {face_number}: {confidence:.3f}",
        (x1, max(30, y1 - 10)),
        cv2.FONT_HERSHEY_SIMPLEX,
        0.9,
        (0, 255, 0),
        2
    )


    # --------------------------------------------------------
    # Print information
    # --------------------------------------------------------

    print()

    print(
        "FACE",
        face_number
    )

    print(
        "Box:",
        (x1, y1, x2, y2)
    )

    print(
        "Width:",
        x2 - x1
    )

    print(
        "Height:",
        y2 - y1
    )

    print(
        "Confidence:",
        confidence
    )

    print(
        "Landmarks:"
    )

    print(
        points
    )


# ============================================================
# 20. SAVE RESULT
# ============================================================

success = cv2.imwrite(
    OUTPUT,
    original
)


if not success:

    raise RuntimeError(
        f"Could not save {OUTPUT}"
    )


# ============================================================
# 21. COMPLETE
# ============================================================

print()
print("=" * 60)
print("FACE DETECTION COMPLETE")
print("=" * 60)

print()

print(
    "Raw detections:",
    len(valid)
)

print(
    "Unique faces after NMS:",
    len(final_indices)
)

print(
    "Detection image saved:",
    OUTPUT
)

print()
print("Next stage:")
print("Face crop -> alignment -> GFPGAN restoration")

print("=" * 60)