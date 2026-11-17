import itertools
import struct
from copy import deepcopy

import base45
import pytest

from f24q.compact import decode, encode
from f24q.multipart import PREFIX, join, raw_capacity, split
from f24q.preliminary import crc32c
from f24q.synthetic import cases, full_cases


@pytest.mark.parametrize("case", cases() + full_cases(), ids=lambda c: c["caseId"])
def test_lossless_compact_and_three_fragments(case):
    data = case["data"]
    wire = encode(data)
    assert decode(wire) == data
    parts = split(wire)
    for order in itertools.permutations(parts):
        assert decode(join(list(order))) == data
    assert decode(join(parts + parts)) == data


def test_incomplete_mixed_and_corrupted_fragments_rejected():
    data = cases()[0]["data"]
    wire = encode(data)
    parts = split(wire)
    with pytest.raises(ValueError, match="incompleto"):
        join(parts[:2])
    other = deepcopy(data)
    other["identificativoOperazione"] = "00000000000000000001"
    with pytest.raises(ValueError, match="documenti diversi"):
        join([parts[0], *split(encode(other))[1:]])
    bad = bytearray(base45.b45decode(parts[1][len(PREFIX) :]))
    bad[-5] ^= 1
    parts[1] = PREFIX + base45.b45encode(bad).decode()
    with pytest.raises(ValueError, match="CRC-32C"):
        join(parts)
    with pytest.raises(ValueError, match="CRC-32C"):
        decode(wire[:-1])


def test_preserves_identifiers_false_zero_and_unicode():
    data = deepcopy(cases()[0]["data"])
    data["identificativoOperazione"] = "00000000000000000123"
    data["codiceAtto"] = "00000000001"
    data["codiceUfficio"] = "001"
    data["contribuente"]["nome"] = "È Ω 漢字"
    data["righe"][0].update(ravv=False, detrazioneCentesimi=0, numeroImmobili=0)
    assert decode(encode(data)) == data


def test_qr_capacity_includes_fragment_overhead():
    assert raw_capacity(4, "Q") == 40
    assert raw_capacity(4, "M") == 55
    assert raw_capacity(4, "L") == 71


def test_valid_fragment_crc_cannot_hide_changed_document():
    fragments = split(encode(cases()[0]["data"]))
    wire = bytearray(base45.b45decode(fragments[0][len(PREFIX) :]))
    wire[-5] ^= 1
    wire[-4:] = struct.pack(">I", crc32c(wire[:-4]))
    fragments[0] = PREFIX + base45.b45encode(wire).decode()
    with pytest.raises(ValueError, match="documento M0"):
        join(fragments)


@pytest.mark.parametrize("change", ["unknown_field", "trailing_data"])
def test_recomputed_crc_does_not_bypass_structural_validation(change):
    body = bytearray(encode(cases()[0]["data"])[:-4])
    if change == "unknown_field":
        body[2] |= 0x80
    else:
        body.append(0)
    wire = body + struct.pack(">I", crc32c(body))
    with pytest.raises(ValueError, match="sconosciuti|residui"):
        decode(wire)


@pytest.mark.parametrize("value", [b"", b"C0", b"F24Q1:", b"C0" + bytes(40_000)])
def test_rejects_invalid_payload_sizes(value):
    with pytest.raises(ValueError):
        decode(value)
