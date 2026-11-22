"""Genera i PDF di collaudo e verifica il payload sintetico SX."""

import argparse
import io
import json
import zlib
from pathlib import Path

import base45
from pypdf import PdfReader, PdfWriter
from reportlab.lib.colors import HexColor
from reportlab.pdfgen.canvas import Canvas

from f24q.preliminary import MAX_BYTES, make_qr
from f24q.synthetic import full_cases
from f24q.trial_pdf import MM, PAGE, calibration, draw_qr, heading

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "fixtures/templates/f24-semplificato-identificativo-esemplare.pdf"
OUTPUT = ROOT / "output/pdf/f24-semplificato-retro-stress.pdf"
REDUCTION_OUTPUT = ROOT / "output/pdf/f24q-prova-riduzione.pdf"
PREFIX = "F24QSX:"
MODULE_MM = 0.50


def stress_data():
    data = next(case["data"] for case in full_cases() if case["caseId"] == "piene-globali-estesi")
    data["contribuente"].update(
        nome="GIANDOMENICO BARTOLOMEO GIANFRANCESCO SALVATORE MASSIMILIANO",
        cognome="DELLA QUERCIA VENTURI BIANCHETTI ZANARDELLI D'AMBRÒSI",
        denominazione=(
            "CONSORZIO SPERIMENTALE OFFICINE DELLE DOLOMITI, CARTOGRAFIA AERONAUTICA, "
            "RETI IDRICHE E RECUPERO DEL PATRIMONIO INDUSTRIALE COOPERATIVA PER AZIONI"
        ),
        comuneNascita="BORGO DELLE SORGENTI DELL'ALTOPIANO DI SANT'ELIA",
        partitaIva="00000000000",
    )
    data["indirizzi"] = {
        "sedeLegale": {
            "via": (
                "VIALE INTERCOMUNALE DELLE OFFICINE MECCANICHE E DEI MAGAZZINI "
                "DELLA VECCHIA FERROVIA DEL GRAN SAN BERNARDO"
            ),
            "civico": "9876/BIS",
            "dettaglio": "CORPO OVEST, PALAZZINA RAME, SCALA D, INTERNO 217, PIANO UNDICESIMO",
            "frazione": "PIAN DELLE BETULLE E DELLE CASCINE DEL MULINO",
            "comune": "CASTELNUOVO DELLE ROCCHE E DELLA VALLE CENTRALE",
            "provincia": "XX",
            "cap": "00000",
            "paese": "IT",
        },
        "domicilioFiscale": {
            "via": (
                "STRADA PROVINCIALE DELLE ANTICHE SALINE, DELLA DARSENA COMMERCIALE "
                "E DEL PARCO COSTIERO DELLE GINESTRE"
            ),
            "civico": "1234/TER",
            "dettaglio": "EDIFICIO TORRE DEL FARO, SCALA H, INTERNO 349, PIANO DICIASSETTESIMO",
            "frazione": "PORTO VECCHIO DI SANTA MARIA DELLE VELE",
            "comune": "SAN VITALE DELLE LAGUNE E DEGLI ARGANI",
            "provincia": "YY",
            "cap": "00001",
            "paese": "IT",
        },
    }
    data["contatti"] = {
        "email": "amministrazione.contabilita.archivio.versamenti@officine-demo.example",
        "pec": "ufficio.protocollo.adempimenti.direzione@consorzio-sintetico.example",
        "telefono": "+390000000000",
    }
    data["pagamentoDimostrativo"] = {
        "iban": "IT00X0123456789AZ19B3M7P4K2",
        "intestatario": (
            "CENTRO SPERIMENTALE DI CONTABILITÀ PER OPERE CIVILI, "
            "IMPIANTI FERROVIARI E CONSERVAZIONE DEGLI ARCHIVI STORICI"
        ),
        "riferimento": "DEMO/2026/SEZIONE-TRIBUTI/0000195834726802/RICONCILIAZIONE",
    }
    for index, row in enumerate(data["righe"]):
        if index < 8:
            row["debitoCentesimi"] = 999_999_999_999_999 - index * 12_308_746_531
        else:
            row.pop("debitoCentesimi", None)
            row["creditoCentesimi"] = 978_345_612_098_763 - index * 23_450_819_263
        row["detrazioneCentesimi"] = 698_512_034_768_295 - index * 34_765_128_901
    data["saldoFinaleCentesimi"] = sum(
        row.get("debitoCentesimi", 0) - row.get("creditoCentesimi", 0) for row in data["righe"]
    )
    return data


def encode(data):
    raw = json.dumps(data, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    if len(raw) > MAX_BYTES:
        raise ValueError("Documento SX troppo grande")
    return PREFIX + base45.b45encode(zlib.compress(raw, level=9)).decode("ascii")


def decode(text):
    if not text.startswith(PREFIX) or len(text) > len(PREFIX) + 2 * MAX_BYTES:
        raise ValueError("Prefisso o lunghezza SX non validi")
    payload = text[len(PREFIX) :]
    wire = base45.b45decode(payload)
    if base45.b45encode(wire).decode("ascii") != payload:
        raise ValueError("Base45 SX non canonica")
    stream = zlib.decompressobj()
    raw = stream.decompress(wire, MAX_BYTES + 1)
    if len(raw) > MAX_BYTES or not stream.eof or stream.unconsumed_tail or stream.unused_data:
        raise ValueError("Stream SX incompleto, concatenato o troppo grande")
    return json.loads(raw.decode("utf-8"))


def create_pdf(target, qr):
    layers = io.BytesIO()
    canvas = Canvas(layers, pagesize=PAGE, invariant=1)
    canvas.setFillColor(HexColor("#a41919"))
    canvas.setFont("Helvetica-Bold", 8)
    canvas.drawString(275, PAGE[1] - 24, "DEMO SINTETICA - QR SUL RETRO")
    canvas.showPage()
    heading(canvas, "F24Q / Prova QR sul retro", "Stampa A4 fronte-retro al 100%, lato lungo")
    side_mm = (len(qr.matrix) + 8) * MODULE_MM
    draw_qr(canvas, qr, (PAGE[0] / MM - side_mm) / 2, 60, MODULE_MM)
    canvas.setFillColor(HexColor("#16324b"))
    canvas.setFont("Helvetica", 9)
    canvas.drawCentredString(
        PAGE[0] / 2,
        PAGE[1] - (60 + side_mm + 7) * MM,
        f"QR {qr.designator} - lato {side_mm:.1f} mm - modulo {MODULE_MM:.2f} mm",
    )
    calibration(canvas)
    canvas.showPage()
    canvas.save()
    layers.seek(0)

    overlay = PdfReader(layers)
    front = PdfReader(SOURCE).pages[0]
    front.merge_page(overlay.pages[0])
    writer = PdfWriter()
    writer.add_page(front)
    writer.add_page(overlay.pages[1])
    writer.add_metadata({"/Title": "F24Q - Collaudo fronte-retro con dati sintetici"})
    target.parent.mkdir(parents=True, exist_ok=True)
    writer.write(target)


def create_reduction_sheet(target, qr):
    target.parent.mkdir(parents=True, exist_ok=True)
    canvas = Canvas(str(target), pagesize=PAGE, invariant=1)
    canvas.setTitle("F24Q - Prova di riduzione")
    for x_center, y_center, module in (
        (55, 78, 0.45),
        (155, 78, 0.40),
        (55, 215, 0.35),
        (155, 215, 0.30),
    ):
        radius = (len(qr.matrix) + 8) * module / 2
        draw_qr(canvas, qr, x_center - radius, y_center - radius, module)
    canvas.save()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--reduction-sheet", action="store_true", help="Stampa solo quattro QR su A4")
    mode.add_argument(
        "--verify", type=Path, help="File UTF-8 con il testo acquisito dal telefono"
    )
    args = parser.parse_args()
    data = stress_data()
    if args.verify is not None:
        try:
            text = args.verify.read_text(encoding="utf-8").rstrip("\r\n")
            if decode(text) != data:
                raise ValueError("I dati differiscono dalla fixture")
        except (OSError, ValueError, IndexError, zlib.error) as exc:
            parser.exit(2, f"Verifica fallita: {exc}\n")
        print("VERIFICA RIUSCITA: tutti i dati coincidono con la fixture.")
        return
    text = encode(data)
    if decode(text) != data:
        raise ValueError("Dati diversi dopo la ricodifica SX")
    qr = make_qr(text, "M")
    if args.reduction_sheet:
        target = args.output or REDUCTION_OUTPUT
        create_reduction_sheet(target, qr)
    else:
        target = args.output or OUTPUT
        create_pdf(target, qr)
    print(f"{target} - QR {qr.designator}, {len(text)} caratteri")


if __name__ == "__main__":
    main()
