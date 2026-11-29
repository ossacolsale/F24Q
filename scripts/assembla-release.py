"""Crea il kit di stampa e lo ZIP locale di F24Q."""
import argparse
import hashlib
from pathlib import Path
import subprocess
import sys
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
VERSION = '1.0.0'
FILES = '''
README.md AUTHORS.md CITATION.cff SECURITY.md CHANGELOG.md LICENSE.md
LICENSES/Apache-2.0.txt LICENSES/CC-BY-4.0.txt LICENSES/DejaVu.txt pom.xml
docs/integration-guide.md docs/profili-storici.md docs/security.md docs/presentazione.html docs/presentazione.pdf
docs/brand/README.md docs/brand/copertina.svg docs/brand/copertina.png docs/brand/logo-mono.svg docs/brand/simbolo.svg
web/brand/logo.svg web/brand/favicon.svg
docs/cbi-ispezione.md docs/decisions.md docs/dependencies.md docs/external-corpus.json docs/external-corpus.md
docs/field-mapping.md docs/format-specifications.md docs/interoperability-matrix.md docs/official-validation.md docs/f24ep.md
docs/protocol.md docs/rc3.md docs/rc4.md docs/rc5.md docs/sources.md docs/user-guide.md docs/validation.md
examples/f24-semplificato-10-qr.txt examples/f24-semplificato-10.json examples/f24-semplificato-10.xml
examples/f24-semplificato-piatto.json examples/f24-semplificato.json examples/f24a0-atto-4001.json
examples/f24a0-atto-a196.json examples/f24a0-contribuente.json examples/f24a0-detrazione-3912.json
examples/f24ep-imu-zero.json examples/f24ep-imu-zero-contesto.json
scripts/acquire-corpus.py scripts/assembla-release.py scripts/check-ade.py scripts/collaudo-ade.py
scripts/kit-stampa.py scripts/serve-web.py scripts/CollaudoAde.java scripts/CompilaPiatto.java
scripts/CompilaSemplificato.java scripts/reproduce-tal.cjs scripts/tests/test_ade.py scripts/tests/test_serve_web.py
src/main/java/it/f24q/F24Q.java
src/main/resources/it/f24q/schema/f24q-v1.schema.json src/main/resources/it/f24q/schema/f24q-v1.xsd
src/test/resources/it/f24q/reference-v1.txt src/test/resources/it/f24q/invalid-v1.txt
src/test/resources/it/f24q/f24a0-2015-golden.f24 src/test/resources/it/f24q/f24ep-2016-golden.f24
src/test/resources/it/f24q/stress.json
web/index.html web/style.css web/app.mjs web/protocol.mjs web/cbor.mjs web/qr-image.mjs web/package.json
web/package-lock.json web/test/interoperability.test.mjs web/vendor/jsQR.js web/vendor/jsqr.LICENSE.txt
web/vendor/qrcode.mjs web/vendor/qrcode.LICENSE.txt
'''.split()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jar', type=Path)
    parser.add_argument('--kit', type=Path)
    parser.add_argument('--archive', type=Path)
    args = parser.parse_args()
    name = f'f24q-{VERSION}'
    kit = 'output/pdf/' + name
    args.jar = args.jar or ROOT / 'target' / (name + '.jar')
    args.kit = args.kit or ROOT / kit
    args.archive = args.archive or ROOT / 'target' / (name + '.zip')
    if not args.jar.is_file():
        parser.error('JAR assente. Eseguire mvn package.')
    sidecar = args.archive.with_suffix('.sha256')
    with ZipFile(args.jar) as jar:
        if any(name.lower().endswith('.pdf') for name in jar.namelist()):
            parser.error('Il JAR distribuibile non deve contenere PDF.')
        properties = jar.read('META-INF/maven/it.f24q/f24q/pom.properties').decode().splitlines()
        if f'version={VERSION}' not in properties:
            parser.error('Versione del JAR diversa dalla distribuzione richiesta.')
    if args.kit.exists() or args.archive.exists() or sidecar.exists():
        parser.error('Scegliere nuove destinazioni per il kit e lo ZIP.')
    args.kit.parent.mkdir(parents=True, exist_ok=True)
    args.archive.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run([sys.executable, str(ROOT / 'scripts/kit-stampa.py'),
                    str(args.jar.resolve()), str(args.kit.resolve()), '--senza-modulo'], check=True)

    files = {file: ROOT / file for file in FILES}
    files['target/' + name + '.jar'] = args.jar
    files[kit + '/manifest.json'] = args.kit / 'manifest.json'
    for sample in ('semplificato-10', 'stress'):
        for suffix in ('json', 'xml', 'txt', 'png', 'html'):
            file = f'{sample}.{suffix}'
            files[kit + '/' + file] = args.kit / file
    for path in files.values():
        if not path.is_file() or path.resolve() != path.absolute():
            parser.error(f'Atteso un file regolare senza collegamenti simbolici: {path}')
    with ZipFile(args.archive, 'x') as zipfile:
        sums = []
        for archive_path, path in sorted(files.items()):
            info = ZipInfo(archive_path)
            info.external_attr = (0o100644 << 16)
            data = path.read_bytes()
            zipfile.writestr(info, data, compress_type=ZIP_DEFLATED)
            sums.append(f'{hashlib.sha256(data).hexdigest()}  {archive_path}\n')
        zipfile.writestr(ZipInfo('SHA256SUMS'), ''.join(sums))
    with ZipFile(args.archive) as zipfile:
        if zipfile.testzip() is not None:
            raise OSError('ZIP non integro')
    checksum = hashlib.sha256()
    with args.archive.open('rb') as data:
        for chunk in iter(lambda: data.read(1024 * 1024), b''):
            checksum.update(chunk)
    with sidecar.open('x', encoding='ascii') as output:
        output.write(f'{checksum.hexdigest()}  {args.archive.name}\n')
    print(f'{checksum.hexdigest()}  {args.archive.name}')


if __name__ == '__main__':
    main()
