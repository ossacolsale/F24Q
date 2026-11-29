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
    parser.add_argument('--senza-modulo', action='store_true', help='Prepara i soli allegati F24Q distribuibili')
    parser.add_argument('--template', type=Path, help='Copia locale del modello per aggiungere i PDF demo')
    args = parser.parse_args()
    java = ['java']
    formats = [('xml', '.xml'), ('qr-text', '.txt'), ('qr-png', '.png')]
    if args.template and not args.senza_modulo:
        java.append(f'-Df24q.template={args.template.resolve()}')
        formats.append(('pdf-demo', '.pdf'))
    java.extend(['-jar', str(args.jar)])
    args.output.mkdir(mode=0o700)
    report = {}
    for name, source in {
        'semplificato-10': 'examples/f24-semplificato-10.json',
        'stress': 'src/test/resources/it/f24q/stress.json',
    }.items():
        base = args.output / name
        reference = base.with_suffix('.json')
        reference.write_bytes((ROOT / source).read_bytes())
        for kind, suffix in formats:
            subprocess.run([*java, 'convert', 'json', str(reference),
                            kind, str(base.with_suffix(suffix))], check=True, capture_output=True, timeout=30)
        for kind, suffix in formats:
            subprocess.run([*java, 'compare', 'json', str(reference),
                            kind, str(base.with_suffix(suffix))], check=True, capture_output=True, timeout=30)
        png = base.with_suffix('.png').read_bytes()
        modules = struct.unpack('>I', png[16:20])[0] // 6 - 8
        side = (modules + 8) * 0.40
        base.with_suffix('.html').write_text(
            f'<!doctype html><html lang="it"><meta charset="utf-8"><title>Collaudo {name}</title>'
            f'<style>@page {{size:A4;margin:25mm}} body {{font:16px sans-serif}} img {{width:{side:.2f}mm;image-rendering:pixelated}}'
            'hr {width:100mm;margin:1cm 0 0;border:0;border-top:1px solid black}</style>'
            f'<h1>Allegato F24Q · {name}</h1><p>Delega sintetica per prove di lettura.</p>'
            f'<img src="{name}.png" alt="QR sintetico"><hr><p>100 mm · Stampare al 100%</p></html>', encoding='utf-8')
        report[name] = dict(moduli=modules, versioneQR=(modules - 17) // 4, moduloMm=0.40,
                            latoMm=round(modules * .40, 2), latoConQuietZoneMm=round((modules + 8) * .4, 2),
                            caratteri=len(base.with_suffix('.txt').read_text().rstrip('\n')))
    manifest = args.output / 'manifest.json'
    manifest.write_text(json.dumps(report, indent=2) + '\n')
    print(manifest.read_text(), end='')


if __name__ == '__main__':
    main()
