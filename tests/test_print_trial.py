import struct
import zlib
from copy import deepcopy

import base45
import pytest

from f24q.layout_search import Search
from f24q.preliminary import crc32c
from f24q.print_codec import decode_wire, envelope, recover, texts
from f24q.synthetic import cases, full_cases


@pytest.mark.parametrize("case", cases() + full_cases(), ids=lambda c: c["caseId"])
@pytest.mark.parametrize("compressed", [False, True])
def test_complete_roundtrip_single_and_two(case, compressed):
    wire = envelope(case["data"], compressed)
    assert decode_wire(wire) == case["data"]
    assert recover(texts(wire)) == case["data"]
    parts = texts(wire, 2)
    assert recover(parts[::-1] + parts) == case["data"]


def test_incomplete_mixed_corrupt_and_m0_rejected():
    data = full_cases()[1]["data"]
    parts = texts(envelope(data, True), 2)
    with pytest.raises(ValueError, match="entrambi"):
        recover(parts[:1])
    other = deepcopy(data)
    other["identificativoOperazione"] = "000000000000000001"
    with pytest.raises(ValueError, match="diversi"):
        recover([parts[0], texts(envelope(other, True), 2)[1]])
    wire = bytearray(base45.b45decode(parts[1][7:]))
    wire[-5] ^= 1
    with pytest.raises(ValueError, match="CRC"):
        recover([parts[0], "F24QD0:" + base45.b45encode(wire).decode()])
    from f24q.multipart import split

    with pytest.raises(ValueError, match="Prefisso"):
        recover(split(envelope(data)))


@pytest.mark.parametrize("kind", ["bomb", "concatenated", "truncated"])
def test_bounded_decompression(kind):
    from f24q.compact import encode

    raw = encode(cases()[0]["data"])
    size = len(raw)
    stream = zlib.compress(raw)
    if kind == "bomb":
        stream = zlib.compress(b"A" * 100000)
    if kind == "concatenated":
        stream += zlib.compress(b"other")
    if kind == "truncated":
        stream = stream[:-3]
    body = b"Z0" + struct.pack(">H", size) + stream
    wire = body + struct.pack(">I", crc32c(body))
    with pytest.raises(ValueError):
        decode_wire(wire)


def test_exhaustive_square_pair_and_margins():
    occupied = [[True] * 20 for _ in range(12)]
    for y in range(2, 7):
        for x in (*range(2, 7), *range(12, 17)):
            occupied[y][x] = False
    search = Search(occupied, 1, step=1)
    assert max(search.extrema) == 5
    assert search.place([5, 5]) is not None
    assert search.place([6]) is None
    for x, y, w, h in search.place([5, 5]):
        assert all(
            not occupied[yy][xx]
            for yy in range(int(y), int(y + h))
            for xx in range(int(x), int(x + w))
        )
    assert Search(occupied, 4, step=1).place([5]) is None
    assert search.place_rectangles([(4, 5), (5, 4)]) is not None
    assert search.place_rectangles([(6, 3)]) is None


def test_local_phone_capture_verifier(tmp_path):
    import subprocess
    import sys
    from pathlib import Path

    data = full_cases()[1]
    captures = tmp_path / "captures.txt"
    captures.write_text("\n".join(texts(envelope(data["data"], True), 2)) + "\n")
    corpus = tmp_path / "cases.json"
    import json

    corpus.write_text(json.dumps([data]))
    result = subprocess.run(
        [
            sys.executable,
            str(Path(__file__).resolve().parents[1] / "scripts/verify_trial.py"),
            str(captures),
            "--cases",
            str(corpus),
        ],
        capture_output=True,
        text=True,
    )
    assert result.returncode == 0, result.stderr
    assert "VERIFICA RIUSCITA" in result.stdout
