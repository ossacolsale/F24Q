import json
import struct
from copy import deepcopy

import base45
import pytest
import zxingcpp
from segno import DataOverflowError

from f24q.benchmark import raster
from f24q.preliminary import FIELDS, PREFIX, crc32c, make_qr, payload, serialize, validate_sample
from f24q.synthetic import cases


@pytest.mark.parametrize("case", cases(), ids=lambda c: c["caseId"])
def test_all_fields_survive_both_measurement_serializations(case):
    data = case["data"]
    assert json.loads(serialize(data, "json")) == data
    packed = json.loads(serialize(data, "array"))

    def expand(values, kind):
        assert len(values) == len(FIELDS[kind])
        return {
            key: value for key, value in zip(FIELDS[kind], values, strict=True) if value is not None
        }

    restored = expand(packed, "document")
    restored["contribuente"] = expand(restored["contribuente"], "person")
    restored["provenienza"] = expand(restored["provenienza"], "provenienza")
    if "coobbligato" in restored:
        restored["coobbligato"] = expand(restored["coobbligato"], "coobbligato")
    restored["righe"] = [expand(row, "row") for row in restored["righe"]]
    assert restored == data


def test_crc_known_vector_and_p0_envelope():
    assert crc32c(b"123456789") == 0xE3069283
    assert crc32c(b"") == 0
    data = cases()[0]["data"]
    raw, text = payload(data)
    assert text.startswith(PREFIX)
    assert base45.b45decode(text[len(PREFIX) :]) == raw
    assert struct.unpack(">I", raw[-4:])[0] == crc32c(raw[:-4])
    damaged = bytearray(raw[:-4])
    damaged[4] ^= 1
    assert crc32c(damaged) != struct.unpack(">I", raw[-4:])[0]
    assert payload(data) == (raw, text)


@pytest.mark.parametrize(
    "change",
    [
        {"debitoCentesimi": -1},
        {"debitoCentesimi": 1.2},
        {"debitoCentesimi": True},
        {"creditoCentesimi": 0},
        {"sezione": "XX"},
        {"codiceTributo": "ABCD"},
        {"iban": "NON-AMMESSO"},
        {"codiceEnte": None},
        {"codiceEnte": 1},
        {"numeroImmobili": 1.5},
        {"numeroImmobili": 1000},
    ],
)
def test_invalid_samples_rejected(change):
    data = deepcopy(cases()[0]["data"])
    data["righe"][0].update(change)
    with pytest.raises(ValueError):
        validate_sample(data)


def test_balance_row_limit_and_unknown_fields_rejected():
    data = deepcopy(cases()[0]["data"])
    data["saldoFinaleCentesimi"] += 1
    with pytest.raises(ValueError, match="Saldo incoerente"):
        validate_sample(data)
    data = deepcopy(cases()[0]["data"])
    data["righe"] *= 11
    with pytest.raises(ValueError, match="10 righe"):
        validate_sample(data)
    data = deepcopy(cases()[0]["data"])
    data["iban"] = "NON-AMMESSO"
    with pytest.raises(ValueError, match="sconosciuti"):
        serialize(data, "array")


def test_nested_unexpected_data_and_numeric_identifiers_rejected():
    data = deepcopy(cases()[0]["data"])
    data["contribuente"]["nome"] = {"iban": "NON-AMMESSO"}
    with pytest.raises(ValueError, match="testuali"):
        serialize(data, "array")
    data = deepcopy(cases()[0]["data"])
    data["codiceAtto"] = 1
    with pytest.raises(ValueError, match="testuali"):
        serialize(data, "array")


@pytest.mark.parametrize(
    "case", [c for c in cases() if c["caseId"].endswith("-00")], ids=lambda c: c["caseId"]
)
def test_real_qr_clean_decoding(case):
    _, text = payload(case["data"])
    qr = make_qr(text)
    assert qr.error == "Q"
    assert qr.mode == "alphanumeric"
    assert qr.symbol_size(border=4)[0] == len(qr.matrix) + 8
    image = raster(qr, 4)
    decoded = zxingcpp.read_barcodes(image, formats=zxingcpp.BarcodeFormat.QRCode)
    assert any(item.text == text for item in decoded)


def test_oversized_qr_rejected_without_truncation():
    with pytest.raises(DataOverflowError):
        make_qr("A" * 8000)
