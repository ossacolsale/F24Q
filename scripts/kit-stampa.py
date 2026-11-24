"""Produce il kit di stampa e gli artefatti v1 in una directory nuova."""
import argparse
import json
from pathlib import Path
import struct
import subprocess

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('jar', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    args.output.mkdir(mode=0o700)
    report = {}
    for name, source in {
        'semplificato-10': 'examples/f24-semplificato-10.json',
        'stress': 'src/test/resources/it/f24q/stress.json',
    }.items():
        base = args.output / name
        reference = base.with_suffix('.json')
        reference.write_bytes((ROOT / source).read_bytes())
        for kind, suffix in [('xml', '.xml'), ('qr-text', '.txt'), ('qr-png', '.png'), ('pdf-demo', '.pdf')]:
            subprocess.run(['java', '-jar', str(args.jar), 'convert', 'json', str(reference),
                            kind, str(base.with_suffix(suffix))], check=True, capture_output=True, timeout=30)
        for kind, suffix in [('xml', '.xml'), ('qr-png', '.png'), ('pdf-demo', '.pdf')]:
            subprocess.run(['java', '-jar', str(args.jar), 'compare', 'json', str(reference),
                            kind, str(base.with_suffix(suffix))], check=True, capture_output=True, timeout=30)
        png = base.with_suffix('.png').read_bytes()
        modules = struct.unpack('>I', png[16:20])[0] // 6 - 8
        report[name] = dict(moduli=modules, versioneQR=(modules - 17) // 4, moduloMm=0.40,
                            latoMm=round(modules * .40, 2), latoConQuietZoneMm=round((modules + 8) * .4, 2),
                            caratteri=len(base.with_suffix('.txt').read_text().rstrip('\n')))
    manifest = args.output / 'manifest.json'
    manifest.write_text(json.dumps(report, indent=2) + '\n')
    print(manifest.read_text(), end='')


if __name__ == '__main__':
    main()
