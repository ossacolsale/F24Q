"""Serve il dimostratore statico con HTTPS locale (Python 3.14+)."""
import argparse
from http import server
import ipaddress
import os
from pathlib import Path
import shutil
import socket
import ssl
import stat
import time

ROOT = Path(__file__).resolve().parents[1]
TLS = Path(os.environ.get('XDG_CONFIG_HOME') or Path.home() / '.config') / 'f24q/tls'
ASSETS = {
    '/': ('index.html', 'text/html'),
    '/index.html': ('index.html', 'text/html'),
    '/brand/logo.svg': ('brand/logo.svg', 'image/svg+xml'),
    '/brand/favicon.svg': ('brand/favicon.svg', 'image/svg+xml'),
    '/style.css': ('style.css', 'text/css'),
    '/app.mjs': ('app.mjs', 'text/javascript'),
    '/protocol.mjs': ('protocol.mjs', 'text/javascript'),
    '/cbor.mjs': ('cbor.mjs', 'text/javascript'),
    '/qr-image.mjs': ('qr-image.mjs', 'text/javascript'),
    '/vendor/jsQR.js': ('vendor/jsQR.js', 'text/javascript'),
    '/vendor/qrcode.mjs': ('vendor/qrcode.mjs', 'text/javascript'),
    '/vendor/jsqr.LICENSE.txt': ('vendor/jsqr.LICENSE.txt', 'text/plain'),
    '/vendor/qrcode.LICENSE.txt': ('vendor/qrcode.LICENSE.txt', 'text/plain'),
}


def validate_tls(cert, key):
    cert, key = (path.resolve(strict=True) for path in (cert, key))
    for path in (cert, key):
        if path.is_relative_to(ROOT) or not path.is_file():
            raise ValueError('Certificato e chiave devono essere file esterni al repository')
    if key.stat().st_mode & 0o077:
        raise ValueError('Rendere privata la chiave con chmod 600')
    # Il decoder PEM di CPython espone le date del certificato foglia.
    from _ssl import _test_decode_cert
    info = _test_decode_cert(str(cert))
    now = time.time()
    if not ssl.cert_time_to_seconds(info['notBefore']) <= now < ssl.cert_time_to_seconds(info['notAfter']):
        raise ValueError('Il certificato è scaduto o non ancora valido')
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.load_cert_chain(cert, key, password='')
    return cert, key


class StaticWeb(server.BaseHTTPRequestHandler):
    def do_GET(self):
        self.asset(body=True)

    def do_HEAD(self):
        self.asset(body=False)

    def asset(self, body):
        entry = ASSETS.get(self.path.partition('?')[0])
        if entry is None:
            self.send_error(404)
            return
        path, mime = entry
        folder, _, name = path.rpartition('/')
        flags = os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW
        try:
            root = os.open(ROOT / 'web', flags)
            try:
                parent = os.open(folder, flags, dir_fd=root) if folder else root
                try:
                    fd = os.open(name, os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK, dir_fd=parent)
                finally:
                    if parent != root:
                        os.close(parent)
            finally:
                os.close(root)
            stream = os.fdopen(fd, 'rb')
        except OSError:
            self.send_error(404)
            return
        with stream:
            info = os.fstat(stream.fileno())
            if not stat.S_ISREG(info.st_mode):
                self.send_error(404)
                return
            self.send_response(200)
            self.send_header('Content-Type', mime + '; charset=utf-8')
            self.send_header('Content-Length', str(info.st_size))
            self.send_header('X-Content-Type-Options', 'nosniff')
            self.end_headers()
            if body:
                shutil.copyfileobj(stream, self.wfile)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--bind', type=ipaddress.ip_address, default='127.0.0.1')
    parser.add_argument('--port', type=int, default=8443)
    parser.add_argument('--cert', type=Path, default=TLS / 'cert.pem')
    parser.add_argument('--key', type=Path, default=TLS / 'key.pem')
    args = parser.parse_args()
    if not hasattr(server, 'ThreadingHTTPSServer'):
        parser.error('Serve Python 3.14 o successivo')
    if not 1 <= args.port <= 65535:
        parser.error('Porta fuori intervallo')
    try:
        cert, key = validate_tls(args.cert, args.key)
    except (OSError, ValueError) as error:
        parser.error(f'TLS: {error}')

    class HTTPS(server.ThreadingHTTPSServer):
        address_family = socket.AF_INET6 if args.bind.version == 6 else socket.AF_INET

    with HTTPS((str(args.bind), args.port), StaticWeb, certfile=str(cert), keyfile=str(key)) as httpd:
        host = f'[{args.bind}]' if args.bind.version == 6 else str(args.bind)
        print(f'https://{host}:{args.port}/', flush=True)
        try:
            httpd.serve_forever()
        except KeyboardInterrupt:
            pass


if __name__ == '__main__':
    main()
