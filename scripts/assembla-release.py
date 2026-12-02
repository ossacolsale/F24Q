"""Crea il kit di stampa e lo ZIP locale di F24Q."""
import argparse
import gzip
import hashlib
from pathlib import Path
import posixpath
import re
import subprocess
import sys
import tarfile
from tempfile import TemporaryDirectory
from urllib.parse import quote, unquote, urlsplit
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
VERSION = '1.0.0'
RELEASE_SOURCE = f'https://github.com/ossacolsale/F24Q/blob/v{VERSION}/'
MARKDOWN_LINK = re.compile(r'(?<=\]\()([^\s)]+)(?=\))')
FILES = '''
README.md AUTHORS.md CITATION.cff SECURITY.md CHANGELOG.md LICENSE.md
LICENSES/Apache-2.0.txt LICENSES/CC-BY-4.0.txt LICENSES/DejaVu.txt pom.xml
docs/integration-guide.md docs/profili-storici.md docs/security.md docs/presentazione.html docs/presentazione.pdf
docs/brand/README.md docs/brand/copertina.svg docs/brand/copertina.png docs/brand/logo-mono.svg docs/brand/simbolo.svg
web/brand/logo.svg web/brand/favicon.svg
docs/cbi-ispezione.md docs/decisions.md docs/dependencies.md docs/external-corpus.json docs/external-corpus.md
docs/field-mapping.md docs/format-specifications.md docs/interoperability-matrix.md docs/official-validation.md docs/f24ep.md
docs/protocol.md docs/user-guide.md docs/validation.md
docs/wire-v2.md docs/wire-optimization-study.md
research/wire/study.py research/wire/requirements.txt research/wire/Bench.java research/wire/native.mjs research/wire/optical.py
research/wire/acquisition.mjs docs/acquisizione-ottica.md
examples/f24-semplificato-10-qr.txt examples/f24-semplificato-10.json examples/f24-semplificato-10.xml
examples/f24-semplificato-piatto.json examples/f24-semplificato.json examples/f24a0-atto-4001.json
examples/f24a0-atto-a196.json examples/f24a0-contribuente.json examples/f24a0-detrazione-3912.json
examples/f24ep-imu-zero.json examples/f24ep-imu-zero-contesto.json
scripts/acquire-corpus.py scripts/assembla-release.py scripts/check-ade.py scripts/collaudo-ade.py
scripts/kit-stampa.py scripts/serve-web.py scripts/CollaudoAde.java scripts/CompilaPiatto.java
scripts/CompilaSemplificato.java scripts/reproduce-tal.cjs
src/main/java/it/f24q/F24Q.java
src/main/java/it/f24q/FormatSpec.java src/main/java/it/f24q/ConversionError.java
src/main/resources/it/f24q/schema/f24q-v1.schema.json src/main/resources/it/f24q/schema/f24q-v1.xsd
src/test/resources/it/f24q/reference-v1.txt src/test/resources/it/f24q/invalid-v1.txt
src/test/resources/it/f24q/reference-v1-stress.txt
src/test/resources/it/f24q/f24a0-2015-golden.f24 src/test/resources/it/f24q/f24ep-2016-golden.f24
src/test/resources/it/f24q/stress.json
src/test/resources/it/f24q/reference-v2.txt src/test/resources/it/f24q/reference-v2-stress.txt
src/test/resources/it/f24q/reference-v2-exact.txt src/test/resources/it/f24q/exact-v2.json
src/test/resources/it/f24q/reference-v2-unicode.txt
src/test/resources/it/f24q/invalid-v2-crc.txt src/test/resources/it/f24q/invalid-v2-duplicato.txt
src/test/resources/it/f24q/invalid-v2-limite.txt
sdk/java/pom.xml sdk/java/src/main/java/F24QExample.java sdk/javascript/example.mjs
sdk/javascript/package.template.json sdk/javascript/f24q.d.mts sdk/javascript/README.md sdk/browser/index.html sdk/browser/example.mjs
sdk/conformance/README.md sdk/conformance/check.py
web/index.html web/style.css web/app.mjs web/protocol.mjs web/cbor.mjs web/f24q.mjs web/qr-image.mjs web/package.json
web/package-lock.json web/vendor/jsQR.js web/vendor/jsqr.LICENSE.txt
web/vendor/qrcode.mjs web/vendor/qrcode.LICENSE.txt
'''.split()


def npm_archive(path):
    inputs = {
        'package.json': 'sdk/javascript/package.template.json',
        'f24q.d.mts': 'sdk/javascript/f24q.d.mts',
        'README.md': 'sdk/javascript/README.md',
        'LICENSE': 'LICENSES/Apache-2.0.txt',
    }
    inputs.update({name: f'web/{name}' for name in ('f24q.mjs', 'protocol.mjs', 'cbor.mjs')})
    with path.open('xb') as raw, gzip.GzipFile(fileobj=raw, mode='wb', filename='', mtime=0) as compressed:
        with tarfile.open(fileobj=compressed, mode='w') as tar:
            for name, source in sorted(inputs.items()):
                file = ROOT / source
                info = tarfile.TarInfo('package/' + name)
                info.size = file.stat().st_size
                with file.open('rb') as data:
                    tar.addfile(info, data)


def standalone_links(name, data, files, distribution):
    """Rimanda all'albero della release per i soli documenti esclusi dal kit."""
    def replace(match):
        destination = urlsplit(match[1])
        if destination.scheme or destination.netloc or not destination.path:
            return match[0]
        target = posixpath.normpath(posixpath.join(posixpath.dirname(name), unquote(destination.path)))
        if target in files or target not in distribution:
            return match[0]
        return RELEASE_SOURCE + quote(target) + ('#' + destination.fragment if destination.fragment else '')

    return MARKDOWN_LINK.sub(replace, data.decode('utf-8')).encode('utf-8')


def archive_files(archive, files, distribution=None):
    with ZipFile(archive, 'x') as zipfile:
        sums = []
        for archive_path, path in sorted(files.items()):
            info = ZipInfo(archive_path)
            info.external_attr = (0o100644 << 16)
            data = path.read_bytes()
            if distribution is not None and archive_path.endswith('.md'):
                data = standalone_links(archive_path, data, files, distribution)
            zipfile.writestr(info, data, compress_type=ZIP_DEFLATED)
            sums.append(f'{hashlib.sha256(data).hexdigest()}  {archive_path}\n')
        zipfile.writestr(ZipInfo('SHA256SUMS'), ''.join(sums))
    with ZipFile(archive) as zipfile:
        if zipfile.testzip() is not None:
            raise OSError('ZIP non integro')


def checksum(archive, sidecar):
    with archive.open('rb') as data:
        digest = hashlib.file_digest(data, 'sha256').hexdigest()
    with sidecar.open('x', encoding='ascii') as output:
        output.write(f'{digest}  {archive.name}\n')
    print(f'{digest}  {archive.name}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jar', type=Path)
    parser.add_argument('--sdk-jar', type=Path)
    parser.add_argument('--kit', type=Path)
    parser.add_argument('--archive', type=Path)
    args = parser.parse_args()
    name = f'f24q-{VERSION}'
    kit = 'output/pdf/' + name
    args.jar = args.jar or ROOT / 'target' / (name + '.jar')
    sdk_jar = args.sdk_jar or args.jar.with_name(name + '-sdk.jar')
    args.kit = args.kit or ROOT / kit
    args.archive = args.archive or ROOT / 'target' / (name + '.zip')
    if not args.jar.is_file() or not sdk_jar.is_file():
        parser.error('JAR eseguibile o SDK assente. Eseguire mvn package.')
    sidecar = args.archive.with_suffix('.sha256')
    npm = args.archive.with_name(name + '.tgz')
    conformance = args.archive.with_name(args.archive.stem + '-conformance.zip')
    conformance_sha = conformance.with_suffix('.sha256')
    npm_sha = npm.with_name(npm.name + '.sha256')
    for file in (args.jar, sdk_jar):
        with ZipFile(file) as jar:
            if any(entry.lower().endswith('.pdf') for entry in jar.namelist()):
                parser.error('Il JAR distribuibile non deve contenere PDF.')
            properties = jar.read('META-INF/maven/it.f24q/f24q/pom.properties').decode().splitlines()
            if f'version={VERSION}' not in properties:
                parser.error('Versione del JAR diversa dalla distribuzione richiesta.')
    if any(path.exists() for path in (args.kit, args.archive, sidecar, npm, npm_sha, conformance, conformance_sha)):
        parser.error('Scegliere nuove destinazioni per il kit e lo ZIP.')
    args.kit.parent.mkdir(parents=True, exist_ok=True)
    args.archive.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run([sys.executable, str(ROOT / 'scripts/kit-stampa.py'),
                    str(args.jar.resolve()), str(args.kit.resolve()), '--senza-modulo'], check=True)

    files = {file: ROOT / file for file in FILES}
    files['target/' + name + '.jar'] = args.jar
    files['target/' + name + '-sdk.jar'] = sdk_jar
    npm_archive(npm)
    files['sdk/javascript/' + npm.name] = npm
    files[kit + '/manifest.json'] = args.kit / 'manifest.json'
    for sample in ('semplificato-10', 'stress'):
        for suffix in ('json', 'xml', 'txt', 'png', 'html'):
            file = f'{sample}.{suffix}'
            files[kit + '/' + file] = args.kit / file
    for file in ('index.html', 'manifest.json', 'stress-v1.png', 'stress-v2.png', 'normale-v2.png'):
        name_in_kit = 'confronto-ottico/' + file
        files[kit + '/' + name_in_kit] = args.kit / name_in_kit
    for path in files.values():
        if not path.is_file() or path.resolve() != path.absolute():
            parser.error(f'Atteso un file regolare senza collegamenti simbolici: {path}')
    vector_files = {key: value for key, value in files.items() if key.startswith((
        'examples/', 'src/test/resources/it/f24q/', 'src/main/resources/it/f24q/schema/',
        'sdk/conformance/', 'LICENSES/', kit + '/')) or key in ('LICENSE.md', 'AUTHORS.md',
                                                              'CITATION.cff', 'docs/dependencies.md',
                                                              'docs/security.md', 'SECURITY.md',
                                                              'docs/protocol.md', 'docs/wire-v2.md',
                                                              'docs/acquisizione-ottica.md',
                                                              'docs/wire-optimization-study.md')}
    with TemporaryDirectory(prefix='f24q-javadoc-') as temporary:
        api_docs = Path(temporary)
        java_api = [str(files[f'src/main/java/it/f24q/{name}.java'])
                    for name in ('F24Q', 'ConversionError', 'FormatSpec')]
        subprocess.run(['javadoc', '-quiet', '-notimestamp', '--no-platform-links', '-Xdoclint:all,-missing',
                        '-classpath', str(args.jar), '-d', str(api_docs), *java_api], check=True)
        files.update({f'docs/api/java/{path.relative_to(api_docs).as_posix()}': path
                      for path in api_docs.rglob('*') if path.is_file()})
        archive_files(args.archive, files)
    archive_files(conformance, vector_files, files)
    checksum(args.archive, sidecar)
    checksum(conformance, conformance_sha)
    checksum(npm, npm_sha)


if __name__ == '__main__':
    main()
