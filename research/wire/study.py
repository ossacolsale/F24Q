"""Confronto riproducibile di rappresentazione, compressione e capienza QR."""
import argparse
import base64
import csv
from importlib.metadata import version
import json
import lzma
import math
from pathlib import Path
import platform
import random
import statistics
import string
import time
import zlib

import brotli
import cbor2
from qrcode.constants import ERROR_CORRECT_H, ERROR_CORRECT_L, ERROR_CORRECT_M, ERROR_CORRECT_Q
from qrcode.util import BIT_LIMIT_TABLE
import zopfli.zlib
import zstandard

ROOT = Path(__file__).resolve().parents[2]
SEED = 240129
ALPHABET = '0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:'
LEVELS = dict(L=ERROR_CORRECT_L, M=ERROR_CORRECT_M, Q=ERROR_CORRECT_Q, H=ERROR_CORRECT_H)
SECTIONS = ('ER', 'RG', 'EL')


def compact(obj):
    return json.dumps(obj, sort_keys=True, ensure_ascii=False, separators=(',', ':')).encode()


def load(path):
    return json.loads((ROOT / path).read_text())


def corpus():
    samples = {
        'imu-1': 'examples/f24-semplificato.json',
        'misto-10': 'examples/f24-semplificato-10.json',
        'atto-a196': 'examples/f24a0-atto-a196.json',
        'detrazione': 'examples/f24a0-detrazione-3912.json',
        'ep-credito': 'examples/f24ep-imu-zero.json',
        'stress-storico': 'src/test/resources/it/f24q/stress.json'
    }
    for name, source in samples.items():
        yield name, 'stress' if name == 'stress-storico' else 'realistico', load(source)
    rng = random.Random(SEED)
    for index in range(10):
        count = 1 + index
        rows = []
        for slot in range(count):
            section = SECTIONS[slot % len(SECTIONS)] if index % 3 else 'EL'
            row = dict(sezione=section, codiceTributo={'EL': '3944', 'ER': '4001', 'RG': '3801'}[section],
                       annoRiferimento=str(2026 - slot), debitoCentesimi=rng.randrange(30_000, 250_000))
            if section != 'ER':
                row['codiceEnte'] = 'H501' if section == 'EL' else '01'
            if section == 'EL':
                row.update(numeroImmobili=slot % 4 + 1, acconto=False, saldo=True)
            rows.append(row)
        person = (dict(codiceFiscale='99999990585', denominazione='SOCIETÀ SINTETICA Ω')
                  if index % 2 else dict(codiceFiscale='SNTSMP80A42H501J', nome='ESEMPIO', cognome='SINTETICO'))
        yield f'sintetico-{index + 1:02}', 'realistico', dict(
            schemaVersion=1, contribuente=person, righe=rows, dataVersamento='2026-12-16',
            saldoFinaleCentesimi=sum(row['debitoCentesimi'] for row in rows))
    for mode in ('ripetitivo', 'raramente-comprimibile', 'vicino-al-limite', 'interi-esatti'):
        data = load('examples/f24-semplificato.json')
        if mode == 'interi-esatti':
            row = data['righe'][0]
            data['righe'] = [dict(row, debitoCentesimi=2**63 - 1, ravv=False, numeroImmobili=0),
                            dict(sezione='ER', codiceTributo='4001', creditoCentesimi=1),
                            dict(sezione='RG', codiceTributo='3801', debitoCentesimi=0)]
            data['saldoFinaleCentesimi'] = 2**63 - 2
            data['identificativoOperazione'] = '000012345678901234'
        else:
            def text(n):
                return ('È𐍈 Ω ' * n)[:n] if mode == 'ripetitivo' else ''.join(
                    rng.choices(string.ascii_letters + string.digits + 'ÉΩ中', k=n))
            n = 1000 if mode == 'vicino-al-limite' else 350
            data['indirizzi'] = {
                'sedeLegale': dict(via=text(n), dettaglio=text(n), comune=text(n)),
                'residenza': dict(via=text(n), dettaglio=text(n))}
            data['provenienza'] = {'nota': text(n)}
        yield mode, 'stress', data


def field_keys(node):
    if isinstance(node, dict):
        if 'properties' in node:
            yield from node['properties']
        for value in node.values():
            yield from field_keys(value)
    elif isinstance(node, list):
        for value in node:
            yield from field_keys(value)


def remap(value, mapping, enums=None):
    if isinstance(value, dict):
        return {
            mapping[key]: (enums[item] if enums and key == 'sezione' else remap(item, mapping, enums))
            for key, item in value.items()
        }
    if isinstance(value, list):
        return [remap(child, mapping, enums) for child in value]
    return value


def restore(value, mapping, enums=None):
    if isinstance(value, dict):
        return {
            mapping[key]: (enums[item] if enums and mapping[key] == 'sezione' else restore(item, mapping, enums))
            for key, item in value.items()
        }
    if isinstance(value, list):
        return [restore(child, mapping, enums) for child in value]
    return value


def reverse(mapping):
    return {value: key for key, value in mapping.items()}


def representations():
    schema = load('src/main/resources/it/f24q/schema/f24q-v1.schema.json')
    keys = sorted(set(field_keys(schema)))
    aliases = string.ascii_letters + string.digits
    short = {key: aliases[i] for i, key in enumerate(keys)}
    numeric = {key: i for i, key in enumerate(keys)}
    enums = {key: i for i, key in enumerate(SECTIONS)}

    def cbor(value):
        return cbor2.dumps(value, canonical=True)

    return short, numeric, {
        'json': (compact, json.loads),
        'json-breve': (lambda doc: compact(remap(doc, short)), lambda raw: restore(json.loads(raw), reverse(short))),
        'cbor-testo': (cbor, cbor2.loads),
        'cbor-numerico': (lambda doc: cbor(remap(doc, numeric, enums)),
                          lambda raw: restore(cbor2.loads(raw), reverse(numeric), reverse(enums)))
    }


def compressors():
    codes = {'nessuno': (bytes, bytes), 'zopfli': (zopfli.zlib.compress, zlib.decompress),
             'xz-6': (lambda raw: lzma.compress(raw, preset=6), lzma.decompress)}
    for level in (1, 6, 9):
        codes[f'zlib-{level}'] = (lambda raw, n=level: zlib.compress(raw, n), zlib.decompress)
    for level in (5, 11):
        codes[f'brotli-{level}'] = (lambda raw, n=level: brotli.compress(raw, quality=n), brotli.decompress)
    for level in (3, 19):
        compressor = zstandard.ZstdCompressor(level=level)
        codes[f'zstd-{level}'] = (compressor.compress, zstandard.ZstdDecompressor().decompress)
    return codes


def crc_entry(value):
    for _ in range(8):
        value = (value >> 1) ^ (0x82F63B78 if value & 1 else 0)
    return value


CRC_TABLE = tuple(map(crc_entry, range(256)))


def frame(raw):
    crc = 0xFFFFFFFF
    for byte in raw:
        crc = CRC_TABLE[(crc ^ byte) & 255] ^ (crc >> 8)
    return raw + (crc ^ 0xFFFFFFFF).to_bytes(4, 'big')


def to_base45(data):
    result = []
    for at in range(0, len(data), 2):
        part = data[at:at + 2]
        value = int.from_bytes(part, 'big')
        result.extend((ALPHABET[value % 45], ALPHABET[value // 45 % 45]))
        if len(part) == 2:
            result.append(ALPHABET[value // 2025])
    return ''.join(result)


def from_base45(text):
    result = bytearray()
    for at in range(0, len(text), 3):
        part = text[at:at + 3]
        value = sum(ALPHABET.index(letter) * 45**index for index, letter in enumerate(part))
        result.extend(value.to_bytes(len(part) - 1, 'big'))
    return bytes(result)


def qr_layout(length, level, binary=False):
    payload = length * 8 if binary else length // 2 * 11 + length % 2 * 6
    for ver in range(1, 41):
        count = (8 if ver < 10 else 16) if binary else (9 if ver < 10 else 11 if ver < 27 else 13)
        bits = payload + 4 + count
        if length < 2**count and bits <= BIT_LIMIT_TABLE[LEVELS[level]][ver]:
            return ver, bits, BIT_LIMIT_TABLE[LEVELS[level]][ver] - bits
    return 0, 0, 0


def percentiles(samples):
    return dict(p50=statistics.median(samples), p95=sorted(samples)[math.ceil(len(samples)*.95)-1], worst=max(samples))


def timed(operation, repetitions):
    result = operation()
    costs = []
    for _ in range(repetitions):
        start = time.perf_counter_ns()
        operation()
        costs.append((time.perf_counter_ns() - start) / 1_000_000)
    return result, percentiles(costs)


def dump(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', type=Path)
    parser.add_argument('--repetitions', type=int, default=7, choices=range(3, 31))
    args = parser.parse_args()
    root = args.output.resolve()
    root.mkdir()
    cases = root / 'cases'
    cases.mkdir()
    short, numeric, reps = representations()
    assert frame(b'123456789')[-4:].hex() == 'e3069283'
    encodings = compressors()
    records = []
    texts = {}
    counts = {}
    for name, category, document in corpus():
        (cases / (name + '.json')).write_bytes(compact(document))
        counts[name] = category
        texts[name] = {}
        for representation, (pack, unpack) in reps.items():
            raw = pack(document)
            assert compact(unpack(raw)) == compact(document)
            for codec, (compress, decompress) in encodings.items():
                def encode():
                    return to_base45(compress(frame(pack(document))))

                def decode(text):
                    payload = decompress(from_base45(text))
                    assert frame(payload[:-4]) == payload
                    return unpack(payload[:-4])

                body, encode_ms = timed(encode, args.repetitions)
                result, decode_ms = timed(lambda: decode(body), args.repetitions)
                assert compact(result) == compact(document)
                length = len(body) + 6
                layout = {level: qr_layout(length, level) for level in LEVELS}
                ver, bits, remaining = layout['M']
                modules = 17 + 4 * ver if ver else 0
                compressed = len(from_base45(body))
                occupied = {
                    'binary_m': qr_layout(compressed + 6, 'M', True)[0],
                    'base64_m': qr_layout(len(base64.b64encode(b'F24Q1:' + bytes(compressed))), 'M', True)[0],
                    'base32_m': qr_layout(len(base64.b32encode(b'F24Q1:' + bytes(compressed)).rstrip(b'=')), 'M')[0],
                    'hex_m': qr_layout(6 + 2 * compressed, 'M')[0],
                }
                records.append(dict(case=name, category=category, representation=representation, codec=codec,
                                    raw=len(raw), frame=len(raw)+4, compressed=compressed, text=length,
                                    **{f'qr_{level}': value[0] for level, value in layout.items()}, bits_m=bits,
                                    remaining_m=remaining, modules=modules, area=modules**2,
                                    width_mm=round((modules + 8) * .4, 2) if ver else 0,
                                    module_at_50mm=round(50 / (modules + 8), 4) if ver else 0, **occupied,
                                    **{f'encode_{k}_ms':v for k,v in encode_ms.items()},
                                    **{f'decode_{k}_ms':v for k,v in decode_ms.items()}, round_trip=True))
                if (representation, codec) in [('json','zlib-9'),('json','zopfli'),('json-breve','brotli-11'),
                                                ('cbor-numerico','zlib-9'),('cbor-numerico','brotli-11')]:
                    prefix = 'F24Q1:' if representation == 'json' else 'LAB00:'  # Solo involucro sperimentale.
                    texts[name][representation+'+'+codec] = prefix + body
    with (root/'measurements.csv').open('w', newline='') as file:
        writer = csv.DictWriter(file, fieldnames=records[0].keys())
        writer.writeheader()
        writer.writerows(records)
    summary = {}
    for category in sorted(set(counts.values())):
        summary[category] = {}
        for representation in reps:
            for codec in encodings:
                rows = [r for r in records if (r['category'], r['representation'], r['codec'])
                        == (category, representation, codec)]
                fitted = [r for r in rows if r['qr_M']]
                summary[category][representation+'+'+codec] = dict(
                    fits=len(fitted), count=len(rows), text=percentiles([r['text'] for r in rows]),
                    area=percentiles([r['area'] for r in fitted]) if fitted else None,
                    encode=percentiles([r['encode_p50_ms'] for r in rows]),
                    decode=percentiles([r['decode_p50_ms'] for r in rows]))
    dump(root/'summary.json', summary)
    dump(root/'finalists.json', texts)
    dump(root/'environment.json', dict(seed=SEED, repetitions=args.repetitions, python=platform.python_version(),
         machine=platform.machine(), system=platform.platform(), zlib=zlib.ZLIB_RUNTIME_VERSION,
         deps={p:version(p) for p in ('Brotli','cbor2','Pillow','qrcode','zopfli','zstandard')},
         maps=dict(short=short,numeric=numeric,sections=SECTIONS), cases=counts))


if __name__ == '__main__':
    main()
