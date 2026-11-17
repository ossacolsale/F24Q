"""Involucri sperimentali Z0 (zlib) e D0 (due frammenti), separati da C0/M0."""

import hashlib
import struct
import zlib

import base45

from f24q import compact
from f24q.preliminary import MAX_BYTES, crc32c

DHEADER = struct.Struct(">2s8sBBH")


def envelope(data: dict, compressed: bool = False) -> bytes:
    raw = compact.encode(data)
    if not compressed:
        return raw
    body = b"Z0" + struct.pack(">H", len(raw)) + zlib.compress(raw, level=9)
    result = body + struct.pack(">I", crc32c(body))
    if len(result) > MAX_BYTES:
        raise ValueError("Involucro Z0 oltre limite")
    return result


def decode_wire(wire: bytes) -> dict:
    if wire.startswith(b"C0"):
        return compact.decode(wire)
    if not 10 <= len(wire) <= MAX_BYTES or not wire.startswith(b"Z0"):
        raise ValueError("Involucro sconosciuto o dimensione non valida")
    if crc32c(wire[:-4]) != int.from_bytes(wire[-4:], "big"):
        raise ValueError("CRC Z0 errato")
    size = int.from_bytes(wire[2:4], "big")
    if not 7 <= size <= MAX_BYTES:
        raise ValueError("Dimensione decompressa non valida")
    decoder = zlib.decompressobj()
    try:
        raw = decoder.decompress(wire[4:-4], size + 1)
    except zlib.error as exc:
        raise ValueError("Stream zlib non valido") from exc
    if len(raw) != size or not decoder.eof or decoder.unused_data or decoder.unconsumed_tail:
        raise ValueError("Stream Z0 troncato, concatenato o espansione eccessiva")
    return compact.decode(raw)


def _text(wire: bytes, prefix: str) -> str:
    return prefix + base45.b45encode(wire).decode("ascii")


def _bytes(text: str, prefix: str) -> bytes:
    if not text.startswith(prefix) or len(text) > 2 * MAX_BYTES + 64:
        raise ValueError("Prefisso o lunghezza testo non validi")
    try:
        raw = base45.b45decode(text[len(prefix) :])
    except (ValueError, IndexError) as exc:
        raise ValueError("Base45 non valida") from exc
    if len(raw) > MAX_BYTES or _text(raw, prefix) != text:
        raise ValueError("Base45 non canonica o eccessiva")
    return raw


def texts(wire: bytes, count: int = 1) -> list[str]:
    decode_wire(wire)
    if count == 1:
        return [_text(wire, "F24Q" + wire[:2].decode("ascii") + ":")]
    if count != 2:
        raise ValueError("D0 richiede esattamente due frammenti")
    size = (len(wire) + 1) // 2
    identity = hashlib.sha256(wire).digest()[:8]
    result = []
    for index in range(2):
        body = DHEADER.pack(b"D0", identity, index, 2, len(wire))
        body += wire[index * size : (index + 1) * size]
        result.append(_text(body + struct.pack(">I", crc32c(body)), "F24QD0:"))
    return result


def recover(values: list[str]) -> dict:
    if len(values) == 1 and values[0].startswith(("F24QC0:", "F24QZ0:")):
        prefix = values[0][:7]
        wire = _bytes(values[0], prefix)
        if wire[:2].decode("ascii", errors="replace") != prefix[4:6]:
            raise ValueError("Involucro e prefisso incoerenti")
        return decode_wire(wire)
    group = None
    parts = {}
    for value in values:
        raw = _bytes(value, "F24QD0:")
        if len(raw) < DHEADER.size + 4 or crc32c(raw[:-4]) != int.from_bytes(raw[-4:], "big"):
            raise ValueError("CRC frammento D0 errato")
        magic, identity, index, count, size = DHEADER.unpack(raw[: DHEADER.size])
        if magic != b"D0" or count != 2 or index > 1 or not 7 <= size <= MAX_BYTES:
            raise ValueError("Intestazione D0 non valida")
        if group is not None and group != (identity, size):
            raise ValueError("Frammenti di documenti diversi")
        group = (identity, size)
        part = raw[DHEADER.size : -4]
        if len(part) != min((size + 1) // 2, size - index * ((size + 1) // 2)):
            raise ValueError("Lunghezza frammento D0 incoerente")
        if index in parts and parts[index] != part:
            raise ValueError("Duplicato D0 incoerente")
        parts[index] = part
    if len(parts) != 2:
        raise ValueError("Occorrono entrambi i frammenti D0")
    wire = parts[0] + parts[1]
    if len(wire) != group[1] or hashlib.sha256(wire).digest()[:8] != group[0]:
        raise ValueError("Hash documento D0 errato")
    return decode_wire(wire)
