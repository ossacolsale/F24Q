"""Acquisisce copie esatte del corpus in una directory locale esterna al repository."""

import argparse
import hashlib
import json
from pathlib import Path
from urllib.error import URLError
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, build_opener


ROOT = Path(__file__).resolve().parents[1]
MAX_BYTES = 24 * 1024 * 1024


class HttpsOnly(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        if urlsplit(newurl).scheme != 'https':
            raise ValueError('Redirect verso una risorsa priva di HTTPS')
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('directory', type=Path)
    parser.add_argument('fonti', nargs='*', help='nomi esatti nel manifest. Vuoto per tutte le fonti.')
    args = parser.parse_args()
    directory = args.directory.resolve()
    if directory.is_relative_to(ROOT):
        parser.error('Scegliere una directory esterna al repository')
    manifest = json.loads((ROOT / 'docs/external-corpus.json').read_text(encoding='utf-8'))
    sources = {source['file']: source for source in manifest['fonti']}
    if set(args.fonti) - sources.keys():
        parser.error('Nome di fonte assente dal manifest')
    directory.mkdir(mode=0o700, parents=True, exist_ok=True)
    opener = build_opener(HttpsOnly())
    failed = False
    for name in args.fonti or sources.keys():
        source = sources[name]
        path = directory / name
        try:
            if path.is_symlink() or urlsplit(source['url']).scheme != 'https':
                raise ValueError('Destinazione o URL non ammessi')
            if path.exists():
                data = path.read_bytes()
            else:
                with opener.open(source['url'], timeout=25) as response:
                    data = response.read(MAX_BYTES + 1)
            if len(data) > MAX_BYTES or hashlib.sha256(data).hexdigest() != source['sha256']:
                raise ValueError('Hash o dimensione differente dal manifest')
            if not path.exists():
                with path.open('xb') as output:
                    output.write(data)
            print(f'{name}: SHA-256 verificato')
        except (URLError, OSError, ValueError) as failure:
            print(f'{name}: {failure}')
            failed = True
    return int(failed)


if __name__ == '__main__':
    raise SystemExit(main())
