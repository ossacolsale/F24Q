"""Studio offline riproducibile: dieci righe complete in tre QR sulla stessa copia."""

import argparse
import hashlib
import io
import json
import math
import subprocess
from pathlib import Path

import base45
import zxingcpp
from PIL import Image, ImageFilter
from pypdf import PdfReader, PdfWriter
from reportlab.lib.colors import HexColor
from reportlab.pdfgen.canvas import Canvas

from f24q.benchmark import distortions, write_csv
from f24q.compact import decode, encode
from f24q.multipart import OVERHEAD, PREFIX, join, raw_capacity, split
from f24q.preliminary import make_qr
from f24q.synthetic import cases, full_cases

ROOT = Path(__file__).resolve().parents[1]
PT_PER_MM = 72 / 25.4
COPY_OFFSETS = (0, 407.783)  # Calibrazione dell'esemplare; non una regola generale F24.
SIDE_MM = 12.3
GAP_MM = 0.2


def boxes(side_mm: float) -> list[tuple]:
    side, gap = side_mm * PT_PER_MM, GAP_MM * PT_PER_MM
    return [
        (
            137 + index * (side + gap),
            15 + offset,
            137 + index * (side + gap) + side,
            15 + offset + side,
        )
        for offset in COPY_OFFSETS
        for index in range(3)
    ]


def clear(mask: Image.Image, rectangles: list[tuple]) -> bool:
    return all(
        x >= 0
        and y >= 0
        and right * 4 <= mask.width
        and bottom * 4 <= mask.height
        and not mask.crop(
            (math.floor(x * 4), math.floor(y * 4), math.ceil(right * 4), math.ceil(bottom * 4))
        ).getbbox()
        for x, y, right, bottom in rectangles
    )


def render_demo(source: Path, target: Path, data: dict, symbols: list) -> None:
    reader = PdfReader(source)
    if reader.get_fields() or any(
        a.get_object().get("/Subtype") == "/Widget" for a in reader.pages[0].get("/Annots", [])
    ):
        raise ValueError("Questo dimostratore richiede l'esemplare statico calibrato")
    stream = io.BytesIO()
    width, height = 595, 842
    canvas = Canvas(stream, pagesize=(width, height), invariant=1)
    for number, (x, _top, right, bottom) in enumerate(boxes(SIDE_MM)):
        qr = symbols[number % 3]
        unit = (right - x) / (len(qr.matrix) + 8)
        canvas.setFillColor(HexColor("#000000"))
        for row_index, row in enumerate(qr.matrix):
            for col_index, bit in enumerate(row):
                if bit:
                    canvas.rect(
                        x + (col_index + 4) * unit,
                        height - bottom + (len(qr.matrix) - row_index + 3) * unit,
                        unit,
                        unit,
                        fill=1,
                        stroke=0,
                    )

    def centered(x, y, value, size=6):
        canvas.setFont("Helvetica", size)
        canvas.drawCentredString(x, height - y, str(value))

    def money(end_x, decimals_x, y, cents):
        canvas.setFont("Helvetica", 6)
        canvas.drawRightString(end_x, height - y, str(cents // 100))
        canvas.drawString(decimals_x, height - y, f"{cents % 100:02d}")

    for offset in COPY_OFFSETS:
        canvas.setFillColor(HexColor("#a41919"))
        canvas.setFont("Helvetica-Bold", 6)
        canvas.drawString(275, height - (24 + offset), "DEMO - 3 QR - DATI SINTETICI")
        canvas.drawString(275, height - (33 + offset), "MODULO RIDOTTO SPERIMENTALE - NON PAGABILE")
        canvas.setFillColor(HexColor("#000000"))
        for index, char in enumerate(data["contribuente"]["codiceFiscale"]):
            centered(121.5 + 14.88 * index, 106.5 + offset, char, 8)
        canvas.setFont("Helvetica", 8)
        canvas.drawString(115, height - (129 + offset), data["contribuente"]["cognome"])
        canvas.drawString(417, height - (129 + offset), data["contribuente"]["nome"])
        for index, char in enumerate(data["identificativoOperazione"]):
            centered(321.8 + 14.4 * index, 189 + offset, char, 6)
        for index, row in enumerate(data["righe"]):
            y = 216 + 12 * index + offset
            for x, field in (
                (48, "sezione"),
                (96, "codiceTributo"),
                (140, "codiceEnte"),
                (254, "numeroImmobili"),
                (286, "rateazioneMeseRif"),
                (326, "annoRiferimento"),
            ):
                centered(x, y, row[field])
            for x in (174, 194, 214, 233):
                centered(x, y, "X")
            money(380, 387, y, row["detrazioneCentesimi"])
            if "debitoCentesimi" in row:
                money(465, 472.5, y, row["debitoCentesimi"])
            else:
                money(548.5, 556, y, row["creditoCentesimi"])
        money(548.5, 556, 333.5 + offset, data["saldoFinaleCentesimi"])
    canvas.setFillColor(HexColor("#a41919"))
    canvas.setFont("Helvetica", 7)
    canvas.drawCentredString(
        width / 2, 9, "Studio 3 QR: leggere tutti i frammenti - stampa fisica non verificata"
    )
    canvas.showPage()
    canvas.save()
    stream.seek(0)
    page = reader.pages[0]
    page.merge_page(PdfReader(stream).pages[0])
    writer = PdfWriter()
    writer.add_page(page)
    writer.add_metadata(
        {
            "/Title": "F24Q demo - dieci righe e identificativo operazione in tre QR",
            "/Subject": "Studio sperimentale, dati sintetici non pagabili",
        }
    )
    writer.write(target)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ROOT / "output/pdf/three-qr")
    args = parser.parse_args()
    output = args.output.resolve()
    output.mkdir(parents=True, exist_ok=True)
    source = ROOT / "fixtures/templates/f24-semplificato-identificativo-esemplare.pdf"
    if hashlib.sha256(source.read_bytes()).hexdigest() != (
        "ff6548cec0dff819cd4b8c9dbf50eacf171d7f46b7243ae1c5bf1239f2506cb1"
    ):
        raise ValueError("Modello differente: ricalibrare prima di generare overlay")
    work = ROOT / "tmp/pdfs/three-qr"
    work.mkdir(parents=True, exist_ok=True)
    prefix = work / "original"
    subprocess.run(
        ["pdftoppm", "-r", "288", "-png", "-singlefile", str(source), str(prefix)],
        check=True,
        timeout=60,
    )
    with Image.open(str(prefix) + ".png") as image:
        mask = image.convert("L").point(lambda p: 255 if p < 250 else 0)
    mask = mask.filter(ImageFilter.MaxFilter(9))  # 1 pt oltre la quiet zone.
    if not clear(mask, boxes(SIDE_MM)):
        raise ValueError("Tre riquadri collidenti sul modello calibrato")
    corpus = full_cases() + [c for c in cases() if len(c["data"]["righe"]) == 10]
    (output / "cases.json").write_text(json.dumps(corpus, ensure_ascii=False, indent=2) + "\n")
    capacity = []
    for error in ("L", "M", "Q", "H"):
        maximum = raw_capacity(4, error)
        capacity.append(
            {
                "error": error,
                "version": 4,
                "module_mm": 0.30,
                "side_mm": SIDE_MM,
                "raw_bytes_per_qr": maximum,
                "fragment_overhead_bytes": OVERHEAD,
                "document_bytes_in_three_qr": 3 * (maximum - OVERHEAD),
            }
        )
    write_csv(output / "capacity.csv", capacity)
    rows = []
    for case in corpus:
        wire = encode(case["data"])
        fragments = split(wire)
        if decode(join(fragments)) != case["data"]:
            raise ValueError("Perdita dati nel round trip")
        for error in ("L", "M", "Q", "H"):
            symbols = [make_qr(fragment, error) for fragment in fragments]
            for module in (0.30, 0.35, 0.40):
                required = max((len(qr.matrix) + 8) * module for qr in symbols)
                rows.append(
                    {
                        "caseId": case["caseId"],
                        "payload_bytes": len(wire),
                        "largest_fragment_bytes": max(
                            len(base45.b45decode(t[len(PREFIX) :])) for t in fragments
                        ),
                        "error": error,
                        "versions": "/".join(str(q.version) for q in symbols),
                        "module_mm": module,
                        "required_side_mm": round(required, 3),
                        "fits_12_3_mm": required <= SIDE_MM + 1e-9,
                        "module_mm_if_forced_into_12_3": round(
                            min(SIDE_MM / (len(q.matrix) + 8) for q in symbols), 6
                        ),
                    }
                )
    write_csv(output / "benchmark.csv", rows)
    selected = next(case for case in corpus if case["caseId"] == "piene-diverse")
    wire = encode(selected["data"])
    fragments = split(wire)
    symbols = [make_qr(t, "Q") for t in fragments]
    target = output / "f24-10-righe-3-qr-demo.pdf"
    render_demo(source, target, selected["data"], symbols)
    scans = []
    degradation_rows = []
    for dpi in (300, 600):
        prefix = work / f"render-{dpi}"
        subprocess.run(
            ["pdftoppm", "-r", str(dpi), "-png", "-singlefile", str(target), str(prefix)],
            check=True,
            timeout=60,
        )
        with Image.open(str(prefix) + ".png") as opened:
            image = opened.convert("L")
        all_found = zxingcpp.read_barcodes(image, formats=zxingcpp.BarcodeFormat.QRCode)
        scans.append(
            {
                "dpi": dpi,
                "full_page_qr_read": len(all_found),
                "full_page_complete_document": len(all_found) >= 3
                and decode(join([item.text for item in all_found])) == selected["data"],
            }
        )
        for copy in range(2):
            texts = []
            for index, box in enumerate(boxes(SIDE_MM)[copy * 3 : copy * 3 + 3]):
                x, y, right, bottom = box
                # Il crop include integralmente le quiet zone verificate.
                crop = image.crop(
                    (
                        math.floor(x * dpi / 72),
                        math.floor(y * dpi / 72),
                        math.ceil(right * dpi / 72),
                        math.ceil(bottom * dpi / 72),
                    )
                )
                found = zxingcpp.read_barcodes(crop, formats=zxingcpp.BarcodeFormat.QRCode)
                exact = [item.text for item in found if item.text == fragments[index]]
                texts.extend(exact)
                if copy == 0:
                    for name, transformed in distortions(crop).items():
                        readings = zxingcpp.read_barcodes(
                            transformed,
                            formats=zxingcpp.BarcodeFormat.QRCode,
                        )
                        degradation_rows.append(
                            {
                                "dpi": dpi,
                                "fragment": index + 1,
                                "transform": name,
                                "exact_payload": any(
                                    item.text == fragments[index] for item in readings
                                ),
                            }
                        )
            scans[-1][f"copy_{copy + 1}_qr_read_by_crop"] = len(texts)
            scans[-1][f"copy_{copy + 1}_exact_data"] = (
                len(texts) == 3 and decode(join(texts)) == selected["data"]
            )
    preview = work / "preview"
    subprocess.run(
        ["pdftoppm", "-r", "144", "-png", "-singlefile", str(target), str(preview)],
        check=True,
        timeout=60,
    )
    (output / "preview.png").write_bytes(Path(str(preview) + ".png").read_bytes())
    report = {
        "source_sha256": hashlib.sha256(source.read_bytes()).hexdigest(),
        "geometry": {
            "side_mm": SIDE_MM,
            "gap_mm": GAP_MM,
            "overall_width_mm": 3 * SIDE_MM + 2 * GAP_MM,
            "boxes_pt_top_left": boxes(SIDE_MM),
            "guard_pt": 1,
            "collision_dpi": 288,
            "ink_threshold": 250,
            "guarded_ink_pixels": 0,
            "three_of_previous_size_clear_at_same_origin": clear(mask, boxes(14.7)),
        },
        "capacity": capacity,
        "selected_case": {
            "id": selected["caseId"],
            "payload_bytes": len(wire),
            "fragment_versions": [qr.version for qr in symbols],
            "qr_side_mm": SIDE_MM,
            "error": "Q",
            "actual_module_mm": SIDE_MM / (len(symbols[0].matrix) + 8),
            "within_0_30_mm_design_target": all(
                (len(q.matrix) + 8) * 0.30 <= SIDE_MM for q in symbols
            ),
        },
        "scan_results": scans,
        "required_fragments": 3,
        "warning": "Demo a modulo ridotto: non equivale a validazione su carta o telefono.",
    }
    (output / "report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n")
    write_csv(output / "degradation.csv", degradation_rows)
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
