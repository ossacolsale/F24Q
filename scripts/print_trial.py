"""Genera ricerca, benchmark e cinque PDF per il collaudo fisico F24Q."""

import argparse
import csv
import functools
import json
import re
import subprocess
from pathlib import Path

import base45
import zxingcpp
from PIL import Image, ImageChops
from segno import DataOverflowError

from f24q.benchmark import write_csv
from f24q.layout_search import analyze_all
from f24q.multipart import raw_capacity
from f24q.preliminary import FIELDS, make_qr
from f24q.print_codec import envelope, recover, texts
from f24q.synthetic import cases, full_cases
from f24q.trial_pdf import comparison, make_trial

ROOT = Path(__file__).resolve().parents[1]
capacity = functools.lru_cache(None)(raw_capacity)


def save_json(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def alternative_study(corpus, searches, output):
    results = []
    representatives = [
        c for c in corpus if c["caseId"].endswith("-00") or c["caseId"].startswith("piene-")
    ]
    for case in representatives:
        for compressed in (False, True):
            for count in (1, 2):
                content = texts(envelope(case["data"], compressed), count)
                for name, options in (
                    ("RMQRCode", {"ec_level": "M"}),
                    ("RMQRCode", {"ec_level": "H"}),
                    ("DataMatrix", {"version": 30}),
                    ("PDF417", {}),
                ):
                    row = {
                        "caseId": case["caseId"],
                        "compressed": compressed,
                        "symbols": count,
                        "format": name,
                        "options": json.dumps(options),
                        "status": "ok",
                        "actual_sizes_modules": "",
                        "actual_ec": "",
                        "readback": False,
                        "error": "",
                    }
                    try:
                        codes = [
                            zxingcpp.create_barcode(
                                t, getattr(zxingcpp.BarcodeFormat, name), **options
                            )
                            for t in content
                        ]
                        sizes = [
                            c.to_image().shape for c in codes
                        ]  # Quiet zone incluse dal writer.
                        row["actual_sizes_modules"] = json.dumps(sizes)
                        row["actual_ec"] = "/".join(c.ec_level or "ECC200" for c in codes)
                        row["readback"] = all(
                            any(
                                b.text == t
                                for b in zxingcpp.read_barcodes(
                                    Image.fromarray(c.to_image(scale=4))
                                )
                            )
                            for c, t in zip(codes, content, strict=True)
                        )
                        for module in (0.30, 0.35, 0.40):
                            for margin, search in searches.items():
                                dims = [(w * module, h * module) for h, w in sizes]
                                position = search.place_rectangles(dims)
                                row[f"fit_{module}_{margin}"] = bool(position)
                                row[f"position_{module}_{margin}"] = json.dumps(position)
                            row[f"physical_mm_{module}"] = json.dumps(dims)
                    except (ValueError, RuntimeError) as exc:
                        row["status"], row["error"] = "overflow_or_unsupported", str(exc)
                    results.append(row)
    # Colonne comuni anche per gli overflow.
    keys = list(dict.fromkeys(k for r in results for k in r))
    with (output / "alternatives.csv").open("w", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=keys)
        writer.writeheader()
        writer.writerows(results)


def scalar_values(data):
    if isinstance(data, dict):
        for value in data.values():
            yield from scalar_values(value)
    elif isinstance(data, list):
        for value in data:
            yield from scalar_values(value)
    else:
        yield json.dumps(data, ensure_ascii=False)


def check_pdf(path, source, data, expected, output):
    """Lettura di tutto il PDF, confronto dei dati stampati e della seconda copia."""
    from pypdf import PdfReader

    work = ROOT / "tmp/pdfs/print-trial" / path.stem
    work.mkdir(parents=True, exist_ok=True)
    printed = subprocess.run(
        ["pdftotext", str(path), "-"], capture_output=True, text=True, check=True
    ).stdout
    normalized = re.sub(r"\s+", "", printed)
    first = subprocess.run(
        ["pdftotext", "-f", "1", "-l", "1", "-layout", str(path), "-"],
        capture_output=True,
        text=True,
        check=True,
    ).stdout
    first = re.sub(r"[\s,]+", "", first)
    required = [data["contribuente"]["codiceFiscale"], str(data["saldoFinaleCentesimi"])]
    required += [r["codiceTributo"] for r in data["righe"]]
    required += [r["codiceEnte"] for r in data["righe"] if "codiceEnte" in r]
    if any(value not in first for value in required):
        raise ValueError("Dati fiscali della prima copia non stampati correttamente")
    # Tutti gli scalari sono presenti nel transcript integrale; non solo nei QR.
    for value in scalar_values(data):
        if re.sub(r"\s+", "", value) not in normalized:
            raise ValueError(f"Dato non stampato in {path.name}: {value}")
    rows = []
    for dpi in (300, 600):
        subprocess.run(
            ["pdftoppm", "-r", str(dpi), "-png", str(path), str(work / f"page-{dpi}")],
            check=True,
            timeout=60,
        )
        actual = []
        pages = sorted(work.glob(f"page-{dpi}-*.png"))
        for index, image_path in enumerate(pages):
            with Image.open(image_path) as opened:
                image = opened.convert("RGB")
            if index == 0:
                original_prefix = ROOT / f"tmp/pdfs/print-trial/original-{dpi}"
                if not original_prefix.with_suffix(".png").exists():
                    subprocess.run(
                        [
                            "pdftoppm",
                            "-r",
                            str(dpi),
                            "-png",
                            "-singlefile",
                            str(source),
                            str(original_prefix),
                        ],
                        check=True,
                        timeout=60,
                    )
                with Image.open(original_prefix.with_suffix(".png")) as original:
                    cut = int(421 * dpi / 72)
                    if ImageChops.difference(
                        image.crop((0, cut, image.width, image.height)),
                        original.convert("RGB").crop((0, cut, image.width, image.height)),
                    ).getbbox():
                        raise ValueError("La seconda copia è stata alterata")
            found = zxingcpp.read_barcodes(image, formats=zxingcpp.BarcodeFormat.QRCode)
            actual.extend(b.text for b in found)
        if sorted(set(actual)) != sorted(set(expected)) or recover(actual) != data:
            raise ValueError(f"Lettura dati incompleta: {path.name}/{dpi}")
        rows.append(
            {
                "file": path.name,
                "dpi": dpi,
                "symbols": len(actual),
                "exact_data": True,
                "second_copy_unchanged": True,
                "printed_scalars_verified": True,
                "pages": len(PdfReader(path).pages),
            }
        )
    # Anteprima di ogni pagina da verificare visivamente, a 100 dpi.
    subprocess.run(
        ["pdftoppm", "-r", "100", "-png", str(path), str(output / path.stem)],
        check=True,
        timeout=60,
    )
    return rows


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ROOT / "out/print-trial")
    parser.add_argument(
        "--margins",
        type=float,
        nargs="+",
        default=[5, 7, 10],
        help="Margini di stampa in mm; predefiniti 5 7 10",
    )
    args = parser.parse_args()
    output = args.output.resolve()
    output.mkdir(parents=True, exist_ok=True)
    source = ROOT / "fixtures/templates/f24-semplificato-identificativo-esemplare.pdf"
    searches = analyze_all(source, output / "geometry", args.margins)
    print("Geometria completata", flush=True)
    corpus = cases() + full_cases()
    save_json(output / "cases.json", corpus)
    records = []
    coverage = []
    for case in corpus:
        raw = envelope(case["data"])
        packed = envelope(case["data"], True)
        for kind, objects in (
            ("document", [case["data"]]),
            ("person", [case["data"]["contribuente"]]),
            ("row", case["data"]["righe"]),
        ):
            for field in FIELDS[kind]:
                coverage.append(
                    {
                        "caseId": case["caseId"],
                        "kind": kind,
                        "field": field,
                        "present": sum(field in obj for obj in objects),
                        "objects": len(objects),
                    }
                )
        for compressed, wire in ((False, raw), (True, packed)):
            for count in (1, 2):
                values = texts(wire, count)
                if recover(values) != case["data"]:
                    raise ValueError("Round trip non integro")
                for error in ("M", "Q"):
                    try:
                        symbols = [make_qr(t, error) for t in values]
                    except DataOverflowError:
                        symbols = []
                    for module in (0.30, 0.35, 0.40):
                        sides = [(len(q.matrix) + 8) * module for q in symbols]
                        for margin, search in searches.items():
                            placement = search.place(sides) if sides else None
                            records.append(
                                {
                                    "caseId": case["caseId"],
                                    "rows": len(case["data"]["righe"]),
                                    "c0_bytes": len(raw),
                                    "wire_bytes": len(wire),
                                    "compressed": compressed,
                                    "symbols": count,
                                    "error": error,
                                    "module_mm": module,
                                    "margin_mm": margin,
                                    "versions": "/".join(str(q.version) for q in symbols),
                                    "sides_mm": json.dumps(sides),
                                    "coordinates_mm": json.dumps(placement),
                                    "status": "overflow"
                                    if not symbols
                                    else "fits"
                                    if placement
                                    else "no_space",
                                    "residual_raw_bytes": json.dumps(
                                        [
                                            capacity(q.version, error)
                                            - len(base45.b45decode(t[7:]))
                                            for q, t in zip(symbols, values, strict=True)
                                        ]
                                    ),
                                    "rejection": ""
                                    if placement
                                    else "capacity"
                                    if not symbols
                                    else "raster/semantic/margin",
                                }
                            )
    write_csv(output / "benchmark.csv", records)
    write_csv(output / "field-coverage.csv", coverage)
    print("Benchmark QR completato", flush=True)
    alternative_study(corpus, searches, output)
    print("Confronto simbologie completato", flush=True)
    by_id = {c["caseId"]: c["data"] for c in corpus}
    base = by_id["piene-diverse"]
    extended = by_id["piene-globali-estesi"]
    variants = []
    scan_rows = []
    for filename, data, compressed, count in [
        ("01-single-qr.pdf", base, False, 1),
        ("02-double-qr.pdf", base, False, 2),
        ("03-compressed-qr.pdf", base, True, 1),
        ("04-extended-stress.pdf", extended, True, 1),
    ]:
        # Migliore configurazione compressa per questo profilo: preferisce un simbolo, Q e 0,35 mm.
        error, module, margin = "Q", 0.35, min(searches)
        if filename.startswith(("03", "04")):
            viable = [
                r
                for r in records
                if r["caseId"] == ("piene-diverse" if data is base else "piene-globali-estesi")
                and r["compressed"]
                and r["status"] == "fits"
            ]
            if viable:
                choice = max(
                    viable,
                    key=lambda r: (
                        r["error"] == "Q",
                        r["module_mm"],
                        -r["symbols"],
                        r["margin_mm"],
                    ),
                )
                count = choice["symbols"]
                error, module, margin = choice["error"], choice["module_mm"], choice["margin_mm"]
        wire = envelope(data, compressed)
        values = texts(wire, count)
        symbols = [make_qr(t, error) for t in values]
        placement = searches[margin].place([(len(q.matrix) + 8) * module for q in symbols])
        note = (
            "Configurazione interna impossibile con i vincoli scelti: QR collocati su allegato."
            if placement is None
            else "QR nella prima copia: posizione verificata, seconda copia inalterata."
        )
        omitted = make_trial(
            source, output / filename, filename[:-4], data, symbols, module, placement, note
        )
        variant = {
            "file": filename,
            "caseId": "piene-diverse" if data is base else "piene-globali-estesi",
            "compressed": compressed,
            "wire_bytes": len(wire),
            "texts": values,
            "symbols": count,
            "error": error,
            "module_mm": module,
            "margin_mm": margin,
            "sides_mm": [(len(q.matrix) + 8) * module for q in symbols],
            "placement": placement,
            "annex": placement is None,
            "reason": note,
            "fields_only_in_transcript": omitted,
        }
        variants.append(variant)
        scan_rows += check_pdf(output / filename, source, data, values, output)
        print("Verificato", filename, flush=True)
    single = make_qr(texts(envelope(base, True))[0], "Q")
    double = [make_qr(t, "Q") for t in texts(envelope(base, True), 2)]
    comparison(output / "05-comparison-sheet.pdf", single, double)
    # Stesso contenuto decodificabile ripetuto in tre misure, su pagina completa.
    for dpi in (300, 600):
        prefix = ROOT / f"tmp/pdfs/print-trial/comparison-{dpi}"
        subprocess.run(
            [
                "pdftoppm",
                "-r",
                str(dpi),
                "-png",
                "-singlefile",
                str(output / "05-comparison-sheet.pdf"),
                str(prefix),
            ],
            check=True,
            timeout=60,
        )
        found = zxingcpp.read_barcodes(
            Image.open(str(prefix) + ".png"), formats=zxingcpp.BarcodeFormat.QRCode
        )
        expected = set(texts(envelope(base, True)) + texts(envelope(base, True), 2))
        if len(found) != 9 or {x.text for x in found} != expected:
            raise ValueError("Confronto QR incompleto")
        scan_rows.append(
            {
                "file": "05-comparison-sheet.pdf",
                "dpi": dpi,
                "symbols": 9,
                "exact_data": True,
                "second_copy_unchanged": "n/a",
                "printed_scalars_verified": "n/a",
                "pages": 1,
            }
        )
    save_json(output / "variants.json", variants)
    write_csv(output / "software-checks.csv", scan_rows)
    results = output / "physical-results.csv"
    if not results.exists():
        results.write_text(
            "phase,case_id,variant,phone,os,scanner_app,printer,dpi,paper,scale_percent,calibration_mm,attempt,symbols_read,complete,exact_data,seconds,notes\n"
        )
    summary = {
        "prior_physical_result": "3 QR of 12.3 mm unreliable per user; device details unknown",
        "cases": len(corpus),
        "qr_measurements": len(records),
        "variants": variants,
        "software_checks": scan_rows,
        "physical_new_results": "NOT RUN - requires user",
        "recommended_first": "05-comparison-sheet.pdf, single Q/Z0 at module 0.40 mm",
        "max_square_mm": {str(m): max(s.extrema) * s.step for m, s in searches.items()},
    }
    save_json(output / "summary.json", summary)
    print("Collaudo generato:", output, flush=True)


if __name__ == "__main__":
    main()
