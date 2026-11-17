"""Serializzazioni di misura P0: NON implementano il protocollo F24Q v1."""

import json
import struct

import base45
import segno

PREFIX = "F24QP0:"
MAX_BYTES = 32_768
# La posizione identifica il nome del campo; null indica esclusivamente assenza.
FIELDS = {
    "document": (
        "schemaVersion",
        "contribuente",
        "coobbligato",
        "codiceUfficio",
        "codiceAtto",
        "identificativoOperazione",
        "righe",
        "saldoFinaleCentesimi",
        "dataVersamento",
        "provenienza",
    ),
    "person": (
        "codiceFiscale",
        "nome",
        "cognome",
        "denominazione",
        "comuneNascita",
        "provinciaNascita",
        "dataNascita",
        "sesso",
    ),
    "coobbligato": ("codiceFiscale", "codiceIdentificativo"),
    "row": (
        "sezione",
        "codiceTributo",
        "codiceEnte",
        "annoRiferimento",
        "rateazioneMeseRif",
        "ravv",
        "immobVariati",
        "acconto",
        "saldo",
        "numeroImmobili",
        "detrazioneCentesimi",
        "debitoCentesimi",
        "creditoCentesimi",
    ),
    "provenienza": ("tipo", "attendibilita", "nota"),
}


def canonical(value: object) -> bytes:
    return json.dumps(
        value,
        ensure_ascii=False,
        sort_keys=True,
        separators=(",", ":"),
        allow_nan=False,
    ).encode("utf-8")


def crc32c(data: bytes) -> int:
    """CRC-32C Castagnoli, riflesso, init e xorout FFFFFFFF."""
    crc = 0xFFFFFFFF
    for byte in data:
        crc ^= byte
        for _ in range(8):
            crc = (crc >> 1) ^ (0x82F63B78 if crc & 1 else 0)
    return crc ^ 0xFFFFFFFF


def _check_object(value: dict, kind: str) -> None:
    if not isinstance(value, dict) or set(value) - set(FIELDS[kind]):
        raise ValueError(f"Campi sconosciuti o struttura non valida: {kind}")
    if any(v is None for v in value.values()):
        raise ValueError("null non ammesso: omettere il campo assente")
    if kind in ("person", "coobbligato", "provenienza") and any(
        not isinstance(v, str) for v in value.values()
    ):
        raise ValueError(f"Campi testuali richiesti: {kind}")


def validate_sample(data: dict) -> None:
    """Controlli strutturali per misure, senza validazione fiscale CF/tributi."""
    _check_object(data, "document")
    if type(data.get("schemaVersion")) is not int or data["schemaVersion"] != 0:
        raise ValueError("Solo schemaVersion 0 sperimentale")
    _check_object(data.get("contribuente"), "person")
    cf = data["contribuente"].get("codiceFiscale")
    if not isinstance(cf, str) or not cf or len(cf) not in (11, 16):
        raise ValueError("Codice fiscale testuale di 11 o 16 caratteri richiesto")
    _check_object(data.get("provenienza"), "provenienza")
    for field in ("codiceUfficio", "codiceAtto", "identificativoOperazione", "dataVersamento"):
        if field in data and not isinstance(data[field], str):
            raise ValueError("Identificatori e date devono essere testuali")
    if "coobbligato" in data:
        _check_object(data["coobbligato"], "coobbligato")
        if set(data["coobbligato"]) != set(FIELDS["coobbligato"]):
            raise ValueError("Coobbligato: servono entrambi gli identificatori")
    rows = data.get("righe")
    if not isinstance(rows, list) or not 1 <= len(rows) <= 10:
        raise ValueError("Servono da 1 a 10 righe")
    for row in rows:
        _check_object(row, "row")
        for field in ("codiceEnte", "annoRiferimento", "rateazioneMeseRif"):
            if field in row and not isinstance(row[field], str):
                raise ValueError("Identificatori di rigo devono essere testuali")
        if row.get("sezione") not in ("ER", "RG", "EL"):
            raise ValueError("Sezione non riconosciuta")
        code = row.get("codiceTributo")
        if not isinstance(code, str) or len(code) != 4 or not code.isascii() or not code.isdigit():
            raise ValueError("Codice tributo testuale di quattro cifre richiesto")
        if "debitoCentesimi" in row and "creditoCentesimi" in row:
            raise ValueError("Debito e credito non possono coesistere")
        if not ({"debitoCentesimi", "creditoCentesimi"} & set(row)):
            raise ValueError("Importo mancante")
        for field in ("debitoCentesimi", "creditoCentesimi", "detrazioneCentesimi"):
            if field in row and (type(row[field]) is not int or not 0 <= row[field] < 2**63):
                raise ValueError("Importi in centesimi interi non negativi")
        for field in ("ravv", "immobVariati", "acconto", "saldo"):
            if field in row and type(row[field]) is not bool:
                raise ValueError("Flag booleani richiesti")
        if "numeroImmobili" in row and (
            type(row["numeroImmobili"]) is not int or not 0 <= row["numeroImmobili"] <= 999
        ):
            raise ValueError("Numero immobili intero fra 0 e 999")
    total = sum(r.get("debitoCentesimi", 0) - r.get("creditoCentesimi", 0) for r in rows)
    if type(data.get("saldoFinaleCentesimi")) is not int or total < 0:
        raise ValueError("Saldo non negativo in centesimi interi richiesto")
    if total != data["saldoFinaleCentesimi"]:
        raise ValueError("Saldo incoerente")
    if len(canonical(data)) > MAX_BYTES:
        raise ValueError("Campione oltre il limite P0 di 32768 byte")


def _array(value: dict, kind: str) -> list:
    return [value.get(key) for key in FIELDS[kind]]


def serialize(data: dict, encoding: str) -> bytes:
    validate_sample(data)
    if encoding == "json":
        return canonical(data)
    if encoding != "array":
        raise ValueError("Serializzazione sconosciuta")
    packed = dict(data)
    packed["contribuente"] = _array(data["contribuente"], "person")
    if "coobbligato" in data:
        packed["coobbligato"] = _array(data["coobbligato"], "coobbligato")
    packed["righe"] = [_array(row, "row") for row in data["righe"]]
    packed["provenienza"] = _array(data["provenienza"], "provenienza")
    return canonical(_array(packed, "document"))


def payload(data: dict, encoding: str = "array") -> tuple[bytes, str]:
    body = b"P0" + (b"J" if encoding == "json" else b"A") + serialize(data, encoding)
    raw = body + struct.pack(">I", crc32c(body))
    return raw, PREFIX + base45.b45encode(raw).decode("ascii")


def make_qr(text: str, error: str = "Q") -> segno.QRCode:
    # Un mask fisso velocizza il benchmark; la versione non dipende dal mask scelto.
    return segno.make_qr(text, error=error, mode="alphanumeric", boost_error=False, mask=0)
