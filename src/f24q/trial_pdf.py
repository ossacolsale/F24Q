"""PDF di collaudo: originale conservato, prima copia soltanto, QR vettoriali."""

import io
import json
import textwrap
from pathlib import Path

from pypdf import PdfReader, PdfWriter
from reportlab.lib.colors import HexColor
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfgen.canvas import Canvas

MM = 72 / 25.4
PAGE = (595, 842)


def draw_qr(canvas, qr, x_mm, y_top_mm, module_mm):
    """Quiet zone 4 moduli per lato; nessun fondino opaco per occultare collisioni."""
    unit = module_mm * MM
    x = x_mm * MM
    bottom = PAGE[1] - y_top_mm * MM - (len(qr.matrix) + 8) * unit
    canvas.setFillColor(HexColor("#000000"))
    for y, row in enumerate(qr.matrix):
        for col, bit in enumerate(row):
            if bit:
                canvas.rect(
                    x + (col + 4) * unit,
                    bottom + (len(qr.matrix) - y + 3) * unit,
                    unit,
                    unit,
                    fill=1,
                    stroke=0,
                )


def calibration(canvas):
    canvas.setStrokeColor(HexColor("#16324b"))
    canvas.line(20 * MM, 18 * MM, 120 * MM, 18 * MM)
    for x in (20, 120):
        canvas.line(x * MM, 16 * MM, x * MM, 20 * MM)
    canvas.setFont("Helvetica", 8)
    canvas.drawString(20 * MM, 22 * MM, "100 mm - controllare con un righello")


def heading(canvas, title, subtitle):
    canvas.setFillColor(HexColor("#16324b"))
    canvas.setFont("Helvetica-Bold", 16)
    canvas.drawString(20 * MM, 277 * MM, title)
    canvas.setFont("Helvetica", 9)
    canvas.drawString(20 * MM, 270 * MM, subtitle)
    canvas.setFillColor(HexColor("#a41919"))
    canvas.setFont("Helvetica-Bold", 9)
    canvas.drawString(20 * MM, 260 * MM, "SPERIMENTALE - DATI SINTETICI - NON PAGABILE")


def fill_first(canvas, data):
    """Dati fiscali nelle caselle note; gli altri dati sono trascritti integralmente in allegato."""
    height = PAGE[1]

    def center(x, y, value, size=6):
        canvas.setFont("Helvetica", size)
        canvas.drawCentredString(x, height - y, str(value))

    def money(x, dec, y, value):
        canvas.setFont("Helvetica", 6)
        canvas.drawRightString(x, height - y, str(value // 100))
        canvas.drawString(dec, height - y, f"{value % 100:02d}")

    canvas.setFillColor(HexColor("#a41919"))
    canvas.setFont("Helvetica-Bold", 6)
    canvas.drawString(275, height - 24, "DEMO NON PAGABILE - DATI COMPLETI IN ALLEGATO")
    canvas.setFillColor(HexColor("#000000"))
    for index, char in enumerate(data["contribuente"]["codiceFiscale"]):
        center(121.5 + 14.88 * index, 106.5, char, 8)
    for x, key in ((115, "cognome"), (417, "nome")):
        canvas.setFont("Helvetica", 8)
        canvas.drawString(x, height - 129, data["contribuente"].get(key, ""))
    operation = data.get("identificativoOperazione", "")
    omitted = []
    if len(operation) <= 18:
        for i, char in enumerate(operation):
            center(321.8 + 14.4 * i, 189, char)
    else:
        omitted.append(
            "identificativoOperazione: supera le 18 caselle; valore integrale in allegato"
        )
    for index, row in enumerate(data["righe"]):
        y = 216 + 12 * index
        for x, key in (
            (48, "sezione"),
            (96, "codiceTributo"),
            (140, "codiceEnte"),
            (254, "numeroImmobili"),
            (286, "rateazioneMeseRif"),
            (326, "annoRiferimento"),
        ):
            if key in row:
                center(x, y, row[key])
        for x, key in ((174, "ravv"), (194, "immobVariati"), (214, "acconto"), (233, "saldo")):
            if row.get(key):
                center(x, y, "X")
        for key, x, dec in (
            ("detrazioneCentesimi", 380, 387),
            ("debitoCentesimi", 465, 472.5),
            ("creditoCentesimi", 548.5, 556),
        ):
            if key in row:
                money(x, dec, y, row[key])
    money(548.5, 556, 333.5, data["saldoFinaleCentesimi"])
    # Esplicitamente non proiettati nel modulo di questo dimostratore; mai eliminati dal payload.
    for key in ("coobbligato", "codiceUfficio", "codiceAtto", "dataVersamento"):
        if key in data:
            omitted.append(key + ": riportato integralmente nelle pagine dati")
    for key in sorted(set(data["contribuente"]) - {"codiceFiscale", "nome", "cognome"}):
        omitted.append("contribuente." + key + ": riportato nelle pagine dati")
    return omitted


def make_trial(
    source: Path,
    target: Path,
    title: str,
    data: dict,
    qrs: list,
    module: float,
    placements: list | None,
    note: str,
):
    buffer = io.BytesIO()
    canvas = Canvas(buffer, pagesize=PAGE, invariant=1)
    omitted = fill_first(canvas, data)
    if placements:
        for qr, box in zip(qrs, placements, strict=True):
            draw_qr(canvas, qr, box[0], box[1], module)
    canvas.showPage()
    # Allegato sempre presente: legenda, calibrazione e dati non rappresentabili sul modello.
    heading(canvas, title, "Collaudo di lettura: stampare A4 al 100%, senza adattamento")
    canvas.setFillColor(HexColor("#16324b"))
    canvas.setFont("Helvetica", 9)
    for i, line in enumerate(textwrap.wrap(note, 95)):
        canvas.drawString(20 * MM, (248 - i * 5) * MM, line)
    for index, qr in enumerate(qrs):
        x, y = 20 + index * 88, 65
        if not placements:
            draw_qr(canvas, qr, x, y, module)
        canvas.setFont("Helvetica", 9)
        label = (
            f"Frammento {index + 1}/{len(qrs)} - v{qr.version}/{qr.error} - "
            f"{(len(qr.matrix) + 8) * module:.2f} mm - modulo {module:.2f} mm"
        )
        for line_number, line in enumerate(textwrap.wrap(label, 48)):
            canvas.setFont("Helvetica", 8)
            canvas.drawString(x * MM, (238 - line_number * 3.5) * MM, line)
    canvas.setFont("Helvetica", 9)
    canvas.drawString(20 * MM, 170 * MM, "Contenuto offline: nessun link, invio o pagamento.")
    canvas.drawString(
        20 * MM,
        164 * MM,
        "Due frammenti richiedono la ricomposizione con lo strumento Python locale.",
    )
    for i, line in enumerate(omitted):
        canvas.setFont("Helvetica", 8)
        canvas.drawString(20 * MM, (151 - i * 5) * MM, line)
    calibration(canvas)
    canvas.showPage()
    font_path = "/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf"
    pdfmetrics.registerFont(TTFont("TrialMono", font_path))
    lines = []
    for line in json.dumps(data, ensure_ascii=False, indent=2).splitlines():
        lines.extend(
            textwrap.wrap(line, 100, replace_whitespace=False, drop_whitespace=False) or [""]
        )
    for start in range(0, len(lines), 70):
        heading(
            canvas, "Dati integrali del payload", "Controllare identificativi, dieci righe e saldo"
        )
        canvas.setFillColor(HexColor("#16324b"))
        canvas.setFont("TrialMono", 7.5)
        for index, line in enumerate(lines[start : start + 70]):
            canvas.drawString(15 * MM, (248 - index * 3) * MM, line)
        calibration(canvas)
        canvas.showPage()
    canvas.save()
    buffer.seek(0)
    additions = PdfReader(buffer)
    original = PdfReader(source)
    page = original.pages[0]
    page.merge_page(additions.pages[0])
    writer = PdfWriter()
    writer.add_page(page)
    for extra in additions.pages[1:]:
        writer.add_page(extra)
    writer.add_metadata({"/Title": title, "/Subject": "Collaudo sperimentale, nessun pagamento"})
    writer.write(target)
    return omitted


def comparison(target, single, double):
    canvas = Canvas(str(target), pagesize=PAGE, invariant=1)
    heading(
        canvas, "F24Q / confronto dimensioni", "Stesso payload piene-diverse, zlib Z0, correzione Q"
    )
    for col, module in enumerate((0.30, 0.35, 0.40)):
        x = 12 + col * 65
        canvas.setFillColor(HexColor("#16324b"))
        canvas.setFont("Helvetica-Bold", 10)
        canvas.drawString(x * MM, 244 * MM, f"Modulo {module:.2f} mm")
        draw_qr(canvas, single, x, 59, module)
        canvas.setFont("Helvetica", 8)
        canvas.drawString(
            x * MM,
            184 * MM,
            f"Singolo v{single.version}/Q: {(len(single.matrix) + 8) * module:.2f} mm",
        )
        for index, qr in enumerate(double):
            draw_qr(canvas, qr, x, 130 + index * 54, module)
            canvas.setFillColor(HexColor("#16324b"))
            canvas.setFont("Helvetica", 8)
            canvas.drawString(
                x * MM,
                (126 - index * 54) * MM,
                f"Parte {index + 1}/2: v{qr.version}/Q, {(len(qr.matrix) + 8) * module:.2f} mm",
            )
    calibration(canvas)
    canvas.showPage()
    canvas.save()
