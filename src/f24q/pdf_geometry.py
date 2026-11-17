"""Analisi raster conservativa: non certifica la disponibilità semantica degli spazi."""

import hashlib
import json
import math
import subprocess
import tempfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter
from pypdf import PdfReader

PT_TO_MM = 25.4 / 72


def collision(mask: Image.Image, rect: tuple[float, float, float, float]) -> dict:
    x, y, right, bottom = rect
    bounds = (math.floor(x), math.floor(y), math.ceil(right), math.ceil(bottom))
    in_bounds = x >= 0 and y >= 0 and right <= mask.width and bottom <= mask.height
    pixels = mask.crop(bounds).histogram()[255] if in_bounds else 0
    return {"in_bounds": in_bounds, "ink_pixels": pixels, "raster_clear": in_bounds and pixels == 0}


def analyze(pdf: Path, output: Path, page_number: int = 1) -> dict:
    reader = PdfReader(pdf)
    if reader.is_encrypted and not reader.decrypt(""):
        raise ValueError("PDF protetto: fornire un esemplare leggibile")
    if not 1 <= page_number <= len(reader.pages):
        raise ValueError("Pagina non disponibile")
    page = reader.pages[page_number - 1]
    if page.rotation or page.user_unit != 1:
        raise ValueError("Normalizzare rotazione e UserUnit prima della misurazione")
    width_pt, height_pt = float(page.cropbox.width), float(page.cropbox.height)
    width_mm, height_mm = width_pt * PT_TO_MM, height_pt * PT_TO_MM
    output.mkdir(parents=True, exist_ok=True)
    # pdftoppm include la grafica vettoriale, le immagini e gli aspetti delle annotazioni.
    with tempfile.TemporaryDirectory(prefix="f24q-") as work:
        prefix = str(Path(work) / "page")
        subprocess.run(
            [
                "pdftoppm",
                "-f",
                str(page_number),
                "-l",
                str(page_number),
                "-singlefile",
                "-cropbox",
                "-r",
                "144",
                "-gray",
                "-png",
                str(pdf.resolve()),
                prefix,
            ],
            check=True,
            capture_output=True,
            timeout=60,
        )
        with Image.open(prefix + ".png") as rendered:
            image = rendered.convert("RGB")
    px_mm_x, px_mm_y = image.width / width_mm, image.height / height_mm
    mask = image.convert("L").point(lambda p: 255 if p < 245 else 0)
    # Un mm di guardia attorno a qualsiasi segno, oltre alla quiet zone già nel lato QR.
    radius = math.ceil(max(px_mm_x, px_mm_y))
    mask = mask.filter(ImageFilter.MaxFilter(radius * 2 + 1))
    candidates = []
    annotated = image.copy()
    draw = ImageDraw.Draw(annotated)
    # Regione ipotizzata in alto a sinistra; split a metà foglio da verificare visivamente.
    for copy, origin_y in (("contribuente", 0), ("banca", height_mm / 2)):
        for x, y in ((3, 3), (8, 5), (15, 8), (35, 5)):
            for side in (15, 20, 25, 30, 35, 40, 50):
                box = (x, origin_y + y, x + side, origin_y + y + side)
                rect = (box[0] * px_mm_x, box[1] * px_mm_y, box[2] * px_mm_x, box[3] * px_mm_y)
                hit = collision(mask, rect)
                candidates.append(
                    {
                        "copy": copy,
                        "bbox_mm_top_left": [round(v, 3) for v in box],
                        "side_mm_including_quiet_zone": side,
                        **hit,
                        "semantic_space_verified": False,
                        "overlay_allowed": False,
                    }
                )
                if side == 30:
                    draw.rectangle(
                        rect, outline="red" if not hit["raster_clear"] else "orange", width=2
                    )
    annotated.save(output / "candidates.png")
    heatmap = image.copy()
    heat = ImageDraw.Draw(heatmap, "RGBA")
    cell = max(1, round(2 * px_mm_x))
    for y in range(0, image.height, cell):
        for x in range(0, image.width, cell):
            if mask.crop((x, y, min(x + cell, image.width), min(y + cell, image.height))).getbbox():
                heat.rectangle((x, y, x + cell - 1, y + cell - 1), fill=(230, 50, 20, 100))
    heatmap.save(output / "occupancy.png")
    text = subprocess.run(
        [
            "pdftotext",
            "-f",
            str(page_number),
            "-l",
            str(page_number),
            "-enc",
            "UTF-8",
            str(pdf.resolve()),
            "-",
        ],
        check=True,
        capture_output=True,
        text=True,
        timeout=60,
    ).stdout
    report = {
        "input_sha256": hashlib.sha256(pdf.read_bytes()).hexdigest(),
        "page": page_number,
        "pages_in_input": len(reader.pages),
        "media_box_pt": [float(v) for v in page.mediabox],
        "crop_box_pt": [float(v) for v in page.cropbox],
        "page_mm": [round(width_mm, 3), round(height_mm, 3)],
        "render_dpi": 144,
        "ink_threshold": 245,
        "guard_mm": 1,
        "coordinate_system": "mm da angolo superiore sinistro del CropBox",
        "copy_regions_mm": [
            [0, 0, width_mm, height_mm / 2],
            [0, height_mm / 2, width_mm, height_mm],
        ],
        "copy_regions_status": "ipotesi metà pagina; richiede ispezione visiva del modello",
        "identificativo_operazione_labels": text.upper().count("IDENTIFICATIVO OPERAZIONE"),
        "candidates": candidates,
        "decision": "annex",
        "overlay_allowed": False,
        "reason": "Nessuna area semanticamente autorizzata; raster libero non basta.",
    }
    (output / "placement_report.json").write_text(
        json.dumps(report, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    return report
