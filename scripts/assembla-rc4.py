"""Crea il kit di stampa e lo ZIP locale di F24Q rc.4."""
import argparse
import hashlib
from pathlib import Path
import subprocess
import sys
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
VERSION = '1.0.0-rc.4'
JAR = f'f24q-{VERSION}.jar'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jar', type=Path, default=ROOT / 'target' / JAR)
    parser.add_argument('--kit', type=Path, default=ROOT / 'output/pdf/f24q-rc.4')
    parser.add_argument('--archive', type=Path, default=ROOT / 'target' / f'f24q-{VERSION}.zip')
    args = parser.parse_args()
    if not args.jar.is_file():
        parser.error('JAR assente. Eseguire mvn package.')
    if args.kit.exists() or args.archive.exists():
        parser.error('Scegliere nuove destinazioni per il kit e lo ZIP.')
    args.kit.parent.mkdir(parents=True, exist_ok=True)
    args.archive.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run([sys.executable, str(ROOT / 'scripts/kit-stampa.py'),
                    str(args.jar.resolve()), str(args.kit.resolve())], check=True)

    sources = [ROOT / 'README.md', *sorted((ROOT / 'docs').glob('*.md')), ROOT / 'docs/external-corpus.json',
               *sorted((ROOT / 'examples').glob('*')),
               *sorted((ROOT / 'scripts').glob('*.py')), *sorted((ROOT / 'scripts').glob('*.java')),
               *sorted((ROOT / 'scripts/tests').glob('*.py')),
               *sorted((ROOT / 'src/main/resources/it/f24q/schema').glob('*')),
               ROOT / 'src/main/java/it/f24q/F24Q.java']
    for name in ('reference-v1.txt', 'invalid-v1.txt', 'f24a0-2015-golden.f24', 'stress.json'):
        sources.append(ROOT / 'src/test/resources/it/f24q' / name)
    # Elenco chiuso delle risorse web distribuite. Esclude node_modules e dati di lavoro.
    for name in ('index.html', 'style.css', 'app.mjs', 'protocol.mjs', 'qr-image.mjs', 'package.json',
                 'package-lock.json', 'test/interoperability.test.mjs', 'vendor/jsQR.js', 'vendor/jsqr.LICENSE.txt',
                 'vendor/qrcode.mjs', 'vendor/qrcode.LICENSE.txt'):
        sources.append(ROOT / 'web' / name)

    files = {file.relative_to(ROOT).as_posix(): file for file in sources}
    files['target/' + JAR] = args.jar
    files.update({'output/pdf/f24q-rc.4/' + file.name: file for file in args.kit.iterdir()})
    with ZipFile(args.archive, 'x') as zipfile:
        for name, path in sorted(files.items()):
            info = ZipInfo(name)
            info.external_attr = (0o100644 << 16)
            zipfile.writestr(info, path.read_bytes(), compress_type=ZIP_DEFLATED)
    with ZipFile(args.archive) as zipfile:
        if zipfile.testzip() is not None:
            raise OSError('ZIP non integro')
    checksum = hashlib.sha256()
    with args.archive.open('rb') as data:
        for chunk in iter(lambda: data.read(1024 * 1024), b''):
            checksum.update(chunk)
    print(f'{checksum.hexdigest()}  {args.archive.resolve()}')


if __name__ == '__main__':
    main()
