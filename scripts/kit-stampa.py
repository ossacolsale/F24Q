"""Produce il kit di stampa e gli allegati F24Q in una directory nuova."""
import argparse
import json
from pathlib import Path
import shutil
import struct
import subprocess

ROOT = Path(__file__).resolve().parents[1]
LEGACY_STRESS = 'src/test/resources/it/f24q/reference-v1-stress.txt'


def comparison(java, output, report):
    destination = output / 'confronto-ottico'
    destination.mkdir()
    text = (ROOT / LEGACY_STRESS).read_text(encoding='ascii').removesuffix('\n')
    render = destination / 'render.json'
    render.write_text(json.dumps([dict(text=text, level='M', file='stress-v1.png')]), encoding='ascii')
    command = [java[0], '-cp', java[-1], str(ROOT / 'research/wire/Bench.java'), 'render', str(render)]
    legacy, = json.loads(subprocess.run(command, check=True, capture_output=True, timeout=30).stdout)
    render.unlink()
    shutil.copyfile(output / 'stress.png', destination / 'stress-v2.png')
    shutil.copyfile(output / 'semplificato-10.png', destination / 'normale-v2.png')
    entries = [
        ('stress-v1.png', 'Stressogeno F24Q1', legacy['version'], 60, len(text), 'stress'),
        ('stress-v2.png', 'Stressogeno F24Q2', report['stress']['versioneQR'], 60,
         report['stress']['caratteri'], 'stress'),
        ('normale-v2.png', 'Dieci righi F24Q2', report['semplificato-10']['versioneQR'], 45,
         report['semplificato-10']['caratteri'], 'semplificato-10'),
    ]
    labels = []
    manifest = {}
    for file, title, version, side, chars, source in entries:
        subprocess.run([*java, 'compare', 'json', str(output / (source + '.json')),
                        'qr-png', str(destination / file)], check=True, capture_output=True, timeout=30)
        labels.append(f'<figure><img src="{file}" style="width:{side}mm" alt="{title}">'
                      f'<figcaption>{title} · v{version}-M · {side} mm</figcaption></figure>')
        manifest[file] = dict(versioneQR=version, correzione='M', caratteri=chars,
                              latoConQuietZoneMm=side, quietZoneModuli=4,
                              mmPerModulo=round(side / (25 + 4 * version), 4))
    (destination / 'manifest.json').write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8')
    (destination / 'index.html').write_text(
        '<!doctype html><html lang="it"><meta charset="utf-8"><title>Confronto ottico F24Q</title>'
        '<style>@page{size:A4;margin:16mm}body{font:11pt system-ui,sans-serif;max-width:170mm;margin:auto}'
        'main{display:grid;grid-template-columns:repeat(2,minmax(66mm,1fr));gap:6mm}'
        'figure{margin:0;break-inside:avoid}img{display:block;max-width:none;image-rendering:pixelated}'
        'hr{box-sizing:border-box;width:100mm;margin:6mm 0 1mm;border:0;border-top:1px solid black}'
        'figcaption{margin-top:1mm}small{font-size:10pt}</style>'
        '<h1>Confronto ottico F24Q</h1><p>Deleghe sintetiche. Dimensioni comprensive del bordo bianco.</p>'
        '<ol><li>Da monitor acquisisci prima lo stressogeno F24Q1, poi lo stressogeno F24Q2.</li>'
        '<li>Stampa in A4 al 100% e misura la linea. Da carta ripeti nello stesso ordine.</li></ol>'
        '<p>Per ogni acquisizione inquadra un solo codice, avvicinati con il bordo bianco interamente visibile '
        'e attendi la messa a fuoco. Annota l’esito e verifica i dieci righi.</p>'
        '<hr><small>100 mm</small><main>' + ''.join(labels) + '</main></html>\n', encoding='utf-8')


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
    comparison(java, args.output, report)
    manifest = args.output / 'manifest.json'
    manifest.write_text(json.dumps(report, indent=2) + '\n')
    print(manifest.read_text(), end='')


if __name__ == '__main__':
    main()
