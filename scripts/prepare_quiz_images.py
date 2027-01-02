from pathlib import Path
import cv2
import numpy as np
import pytesseract

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "ecorche-test"
OUT = ROOT / "quiz-demo" / "assets"
OUT.mkdir(parents=True, exist_ok=True)

FILES = [
    "biceps-brachii.jpg", "brachialis.jpg", "deltoid-1.jpg",
    "triceps-1.jpg", "supraspinatus.jpg", "infraspinatus.jpg",
    "scalene-muscles.jpg"
]

for filename in FILES:
    src = SOURCE / filename
    image = cv2.imread(str(src))
    if image is None:
        raise RuntimeError(f"Cannot read {src}")
    h, w = image.shape[:2]
    gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
    data = pytesseract.image_to_data(gray, config="--psm 11", output_type=pytesseract.Output.DICT)
    mask = np.zeros((h, w), dtype=np.uint8)
    for i, raw in enumerate(data["text"]):
        word = raw.strip()
        try:
            confidence = float(data["conf"][i])
        except (ValueError, TypeError):
            confidence = -1
        if not word or confidence < 25:
            continue
        x, y = int(data["left"][i]), int(data["top"][i])
        bw, bh = int(data["width"][i]), int(data["height"][i])
        if bw <= 0 or bh <= 0:
            continue
        pad = max(5, int(max(bw, bh) * 0.12))
        x0, y0 = max(0, x-pad), max(0, y-pad)
        x1, y1 = min(w, x+bw+pad), min(h, y+bh+pad)
        cv2.rectangle(mask, (x0, y0), (x1, y1), 255, -1)
    # Also clear a possible large title strip at the top while retaining the anatomy below.
    # The strip is replaced with a neutral background matching the source's light header.
    top = int(h * 0.17)
    mask[:top, :] = 255
    cleaned = cv2.inpaint(image, mask, 7, cv2.INPAINT_TELEA)
    cv2.imwrite(str(OUT / ("bersih-" + filename)), cleaned, [cv2.IMWRITE_JPEG_QUALITY, 94])
    print(f"Created {OUT / ('bersih-' + filename)}")

# Trigger image-preparation workflow.
