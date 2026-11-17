"""Candidato binario C0 per misure. Non è il protocollo F24Q v1.

Maschere di presenza, interi unsigned, testo UTF-8 o cifre impacchettate.
Nessuna compressione, rete o perdita di campi.
"""

import struct

from f24q.preliminary import FIELDS, MAX_BYTES, crc32c, validate_sample

MAGIC = b"C0"
FLAGS = ("ravv", "immobVariati", "acconto", "saldo")
INTEGERS = {
    "schemaVersion",
    "numeroImmobili",
    "detrazioneCentesimi",
    "debitoCentesimi",
    "creditoCentesimi",
    "saldoFinaleCentesimi",
}
SECTIONS = ("ER", "RG", "EL")


def _uint(value: int) -> bytes:
    if not 0 <= value < 2**70:
        raise ValueError("Intero fuori dal profilo C0")
    result = bytearray()
    while value >= 128:
        result.append((value & 127) | 128)
        value >>= 7
    result.append(value)
    return bytes(result)


def _text(value: str) -> bytes:
    # La lunghezza originale preserva anche gli zeri iniziali, senza padding ambiguo.
    if value and value.isascii() and value.isdigit() and len(value) <= 63:
        size = ((10 ** len(value) - 1).bit_length() + 7) // 8
        return bytes([128 | len(value)]) + int(value).to_bytes(size, "big")
    encoded = value.encode("utf-8")
    if len(encoded) < 127:
        return bytes([len(encoded)]) + encoded
    return b"\x7f" + _uint(len(encoded)) + encoded


def _object(value: dict, kind: str) -> bytes:
    fields = FIELDS[kind]
    mask = sum(1 << i for i, field in enumerate(fields) if field in value)
    result = bytearray(mask.to_bytes((len(fields) + 7) // 8, "big"))
    if kind == "row":
        result.append(sum(1 << i for i, field in enumerate(FLAGS) if value.get(field)))
    for field in fields:
        if field not in value or field in FLAGS:
            continue
        item = value[field]
        if field in ("contribuente", "coobbligato", "provenienza"):
            child = "person" if field == "contribuente" else field
            result.extend(_object(item, child))
        elif field == "righe":
            result.append(len(item))
            for row in item:
                result.extend(_object(row, "row"))
        elif field in INTEGERS:
            result.extend(_uint(item))
        elif field == "sezione":
            result.append(SECTIONS.index(item))
        elif field == "codiceTributo":
            result.extend(int(item).to_bytes(2, "big"))
        else:
            result.extend(_text(item))
    return bytes(result)


def encode(data: dict) -> bytes:
    validate_sample(data)
    body = MAGIC + _object(data, "document")
    wire = body + struct.pack(">I", crc32c(body))
    if len(wire) > MAX_BYTES:
        raise ValueError("Payload C0 eccessivo")
    return wire


class _Reader:
    def __init__(self, data: bytes):
        self.data = data
        self.offset = 0

    def take(self, size: int) -> bytes:
        if size < 0 or self.offset + size > len(self.data):
            raise ValueError("Payload C0 troncato")
        value = self.data[self.offset : self.offset + size]
        self.offset += size
        return value

    def uint(self) -> int:
        result = 0
        for i in range(10):
            byte = self.take(1)[0]
            result |= (byte & 127) << (7 * i)
            if not byte & 128:
                if i and byte == 0:
                    raise ValueError("Intero non canonico")
                return result
        raise ValueError("Intero C0 eccessivo")

    def text(self) -> str:
        tag = self.take(1)[0]
        if tag & 128:
            length = tag & 127
            if not 1 <= length <= 63:
                raise ValueError("Lunghezza numerica C0 non valida")
            size = ((10**length - 1).bit_length() + 7) // 8
            number = int.from_bytes(self.take(size), "big")
            if number >= 10**length:
                raise ValueError("Identificatore numerico C0 fuori intervallo")
            return str(number).zfill(length)
        length = self.uint() if tag == 127 else tag
        return self.take(length).decode("utf-8")

    def object(self, kind: str) -> dict:
        fields = FIELDS[kind]
        mask = int.from_bytes(self.take((len(fields) + 7) // 8), "big")
        if mask >> len(fields):
            raise ValueError("Campi C0 sconosciuti")
        flags = self.take(1)[0] if kind == "row" else 0
        if flags & 0xF0:
            raise ValueError("Flag C0 sconosciuti")
        result = {}
        for i, field in enumerate(fields):
            if not mask & (1 << i):
                if field in FLAGS and flags & (1 << FLAGS.index(field)):
                    raise ValueError("Flag C0 privo di presenza")
                continue
            if field in FLAGS:
                result[field] = bool(flags & (1 << FLAGS.index(field)))
            elif field in ("contribuente", "coobbligato", "provenienza"):
                result[field] = self.object("person" if field == "contribuente" else field)
            elif field == "righe":
                count = self.take(1)[0]
                if not 1 <= count <= 10:
                    raise ValueError("Numero righe C0 non valido")
                result[field] = [self.object("row") for _ in range(count)]
            elif field in INTEGERS:
                result[field] = self.uint()
            elif field == "sezione":
                section = self.take(1)[0]
                if section >= len(SECTIONS):
                    raise ValueError("Sezione C0 non valida")
                result[field] = SECTIONS[section]
            elif field == "codiceTributo":
                code = int.from_bytes(self.take(2), "big")
                if code > 9999:
                    raise ValueError("Codice tributo C0 non valido")
                result[field] = str(code).zfill(4)
            else:
                result[field] = self.text()
        return result


def decode(wire: bytes) -> dict:
    if not 7 <= len(wire) <= MAX_BYTES or not wire.startswith(MAGIC):
        raise ValueError("Prefisso o dimensioni C0 non validi")
    if crc32c(wire[:-4]) != struct.unpack(">I", wire[-4:])[0]:
        raise ValueError("CRC-32C C0 non valido")
    reader = _Reader(wire[2:-4])
    result = reader.object("document")
    if reader.offset != len(reader.data):
        raise ValueError("Byte C0 residui")
    validate_sample(result)
    if encode(result) != wire:
        raise ValueError("Codifica C0 non canonica")
    return result
