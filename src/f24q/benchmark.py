"""Misure effettive, senza stime di capacità da tabelle byte-mode."""

import csv
import io
import math
from pathlib import Path

from PIL import Image, ImageEnhance, ImageFilter
from segno import DataOverflowError

from f24q.preliminary import make_qr, payload


def write_csv(path: Path, rows: list[dict]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
        writer.writeheader()
        writer.writerows(rows)


def measure(cases: list[dict], output: Path) -> list[dict]:
    results = []
    for case in cases:
        for encoding in ("json", "array"):
            raw, text = payload(case["data"], encoding)
            for error in ("L", "M", "Q", "H"):
                try:
                    qr = make_qr(text, error)
                    version, modules, status = qr.version, len(qr.matrix), "ok"
                except DataOverflowError:
                    version, modules, status = "", "", "overflow"
                for module_mm in (0.30, 0.35, 0.40):
                    results.append(
                        {
                            "caseId": case["caseId"],
                            "profile": case["profile"],
                            "rows": len(case["data"]["righe"]),
                            "encoding": encoding,
                            "payload_bytes": len(raw),
                            "qr_characters": len(text),
                            "error": error,
                            "status": status,
                            "version": version,
                            "modules": modules,
                            "quiet_zone_modules_per_side": 4,
                            "module_mm": module_mm,
                            "side_mm": round((modules + 8) * module_mm, 3) if modules else "",
                        }
                    )
    if not results:
        raise ValueError("Corpus vuoto")
    write_csv(output, results)
    return results


def raster(qr, pixels_per_module: float) -> Image.Image:
    stream = io.BytesIO()
    qr.save(stream, kind="png", scale=8, border=4)
    image = Image.open(stream).convert("L")
    size = math.ceil(qr.symbol_size(border=4)[0] * pixels_per_module)
    return image.resize((size, size), Image.Resampling.NEAREST)


def distortions(image: Image.Image) -> dict[str, Image.Image]:
    size = image.width
    photocopy = ImageEnhance.Contrast(image.filter(ImageFilter.GaussianBlur(0.6))).enhance(1.6)
    return {
        "clean": image,
        "blur_0.6px": image.filter(ImageFilter.GaussianBlur(0.6)),
        "rotation_90": image.transpose(Image.Transpose.ROTATE_90),
        "rotation_7": image.rotate(7, expand=True, fillcolor=255),
        "reduction_65pct": image.resize(
            (round(size * 0.65), round(size * 0.65)),
            Image.Resampling.LANCZOS,
        ),
        "perspective": image.transform(
            image.size,
            Image.Transform.PERSPECTIVE,
            (1, 0.04, -0.02 * size, 0.02, 1, -0.01 * size, 0.03 / size, 0.02 / size),
            Image.Resampling.BICUBIC,
            fillcolor=255,
        ),
        "photocopy_simulated": photocopy.point(lambda p: 255 if p > 150 else 0),
    }


def scan(cases: list[dict], output: Path) -> list[dict]:
    import zxingcpp

    results = []
    for case in cases:
        if not case["caseId"].endswith("-00"):
            continue
        _, text = payload(case["data"], "array")
        try:
            qr = make_qr(text, "Q")
        except DataOverflowError:
            results.append(
                {
                    "caseId": case["caseId"],
                    "dpi": "",
                    "module_mm": 0.35,
                    "pixels_per_module": "",
                    "transform": "not_run_overflow",
                    "success": False,
                }
            )
            continue
        for dpi in (300, 600):
            ppm = 0.35 * dpi / 25.4
            for name, image in distortions(raster(qr, ppm)).items():
                found = zxingcpp.read_barcodes(image, formats=zxingcpp.BarcodeFormat.QRCode)
                results.append(
                    {
                        "caseId": case["caseId"],
                        "dpi": dpi,
                        "module_mm": 0.35,
                        "pixels_per_module": round(ppm, 5),
                        "transform": name,
                        "success": any(item.text == text for item in found),
                    }
                )
    if not results:
        raise ValueError("Nessun rappresentante -00 nel corpus")
    write_csv(output, results)
    return results
