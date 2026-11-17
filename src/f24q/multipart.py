"""Frammenti M0 indipendenti dal QR Structured Append: richiedono tutti i tre simboli."""

import hashlib
import math
import struct

import base45
import segno

from f24q.preliminary import MAX_BYTES, crc32c

PREFIX = "F24QM0:"
HEADER = struct.Struct(">2s8sBBH")
OVERHEAD = HEADER.size + 4


def split(data: bytes) -> list[str]:
    if not 3 <= len(data) <= MAX_BYTES:
        raise ValueError("Dimensione documento M0 non valida")
    identity = hashlib.sha256(data).digest()[:8]
    width = math.ceil(len(data) / 3)
    parts = []
    for index in range(3):
        body = HEADER.pack(b"M0", identity, index, 3, len(data))
        body += data[index * width : (index + 1) * width]
        wire = body + struct.pack(">I", crc32c(body))
        parts.append(PREFIX + base45.b45encode(wire).decode("ascii"))
    return parts


def join(parts: list[str]) -> bytes:
    fragments = {}
    group = None
    for text in parts:
        if not isinstance(text, str) or not text.startswith(PREFIX):
            raise ValueError("Prefisso M0 non valido")
        encoded = text[len(PREFIX) :]
        if len(encoded) > 2 * (MAX_BYTES + OVERHEAD):
            raise ValueError("Frammento M0 eccessivo")
        try:
            wire = base45.b45decode(encoded)
        except (ValueError, IndexError) as exc:
            raise ValueError("Base45 M0 non valida") from exc
        if len(wire) < OVERHEAD or len(wire) > MAX_BYTES + OVERHEAD:
            raise ValueError("Dimensione frammento M0 non valida")
        if base45.b45encode(wire).decode("ascii") != encoded:
            raise ValueError("Base45 M0 non canonica")
        if crc32c(wire[:-4]) != struct.unpack(">I", wire[-4:])[0]:
            raise ValueError("CRC-32C frammento M0 non valido")
        magic, identity, index, count, size = HEADER.unpack(wire[: HEADER.size])
        if magic != b"M0" or count != 3 or index >= 3 or not 3 <= size <= MAX_BYTES:
            raise ValueError("Intestazione M0 non valida")
        current = (identity, size)
        if group is not None and group != current:
            raise ValueError("Frammenti appartenenti a documenti diversi")
        group = current
        fragment = wire[HEADER.size : -4]
        expected_size = min(math.ceil(size / 3), size - index * math.ceil(size / 3))
        if len(fragment) != expected_size:
            raise ValueError("Lunghezza frammento M0 incoerente")
        if index in fragments and fragments[index] != fragment:
            raise ValueError("Frammenti M0 duplicati incoerenti")
        fragments[index] = fragment
    if len(fragments) != 3:
        raise ValueError("Documento incompleto: servono tutti e tre i QR")
    result = b"".join(fragments[index] for index in range(3))
    if len(result) != group[1] or hashlib.sha256(result).digest()[:8] != group[0]:
        raise ValueError("Integrita del documento M0 non valida")
    return result


def raw_capacity(version: int, error: str) -> int:
    """Capacità empirica in byte, incluso involucro M0 ma escluso prefisso testuale."""
    low, high = 0, 4096
    while low + 1 < high:
        middle = (low + high) // 2
        text = PREFIX + base45.b45encode(bytes(middle)).decode("ascii")
        try:
            segno.make_qr(
                text,
                version=version,
                error=error,
                mode="alphanumeric",
                boost_error=False,
                mask=0,
            )
            low = middle
        except segno.DataOverflowError:
            high = middle
    return low
