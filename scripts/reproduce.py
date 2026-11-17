"""Esecuzione offline completa della fase 1; nessun download o invio."""

import argparse
import json
from pathlib import Path

from reportlab.lib.pagesizes import A4
from reportlab.lib.units import mm
from reportlab.pdfgen.canvas import Canvas

from f24q.benchmark import measure, scan
from f24q.pdf_geometry import analyze
from f24q.synthetic import cases

ROOT = Path(__file__).resolve().parents[1]


def geometry_fixture(path: Path) -> None:
    """Due pannelli per provare collisioni asimmetriche; non imita il modulo F24."""
    path.parent.mkdir(parents=True, exist_ok=True)
    canvas = Canvas(str(path), pagesize=A4, invariant=1)
    width, height = A4
    for index in range(2):
        top = height - index * height / 2
        canvas.setFont("Helvetica-Bold", 11)
        canvas.drawString(65 * mm, top - 12 * mm, "GEOMETRY TEST - NON UFFICIALE")
        canvas.setFont("Helvetica", 9)
        canvas.drawString(65 * mm, top - 18 * mm, f"Pannello sintetico {index + 1}")
        canvas.drawString(65 * mm, top - 25 * mm, "Non utilizzabile per pagamenti")
        canvas.setFont("Helvetica", 8)
        for row in range(10):
            canvas.rect(8 * mm, top - (65 + row * 5) * mm, 190 * mm, 5 * mm)
        if index == 1:
            canvas.setFillColorRGB(0.2, 0.2, 0.2)
            canvas.rect(10 * mm, top - 20 * mm, 4 * mm, 4 * mm, fill=1)
            canvas.setFillColorRGB(0, 0, 0)
        canvas.setDash(2, 2)
        canvas.line(0, top - height / 2, width, top - height / 2)
        canvas.setDash()
    canvas.save()


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ROOT / "out")
    args = parser.parse_args()
    output = args.output
    output.mkdir(parents=True, exist_ok=True)
    corpus = cases()
    (output / "cases.json").write_text(
        json.dumps(corpus, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    measure(corpus, output / "benchmark.csv")
    scan(corpus, output / "scans.csv")
    demo = output / "geometry-fixture.pdf"
    geometry_fixture(demo)
    analyze(demo, output / "synthetic")
    for name in ("f24-semplificato-storico", "f24-semplificato-identificativo-esemplare"):
        template = ROOT / "fixtures/templates" / f"{name}.pdf"
        if template.is_file():
            analyze(template, output / name)
        else:
            print(f"NON VERIFICATO: esemplare assente: {template}")
    print(f"Risultati offline: {output.resolve()}")


if __name__ == "__main__":
    main()
