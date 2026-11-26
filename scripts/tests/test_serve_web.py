import importlib.util
from io import BytesIO
from pathlib import Path
import tempfile
import unittest
from unittest.mock import Mock, patch

spec = importlib.util.spec_from_file_location('serve_web', Path(__file__).resolve().parents[1] / 'serve-web.py')
web = importlib.util.module_from_spec(spec)
spec.loader.exec_module(web)


class StaticWeb(unittest.TestCase):
    def test_only_static_assets_without_following_links(self):
        with tempfile.TemporaryDirectory() as name:
            root = Path(name)
            static = root / 'web'
            static.mkdir()
            private = root / 'private.txt'
            private.write_bytes(b'DATI PRIVATI DI PROVA')
            (static / 'index.html').write_bytes(b'<title>F24Q</title>')
            (static / 'app.mjs').symlink_to(private)
            (static / 'vendor').symlink_to(root, target_is_directory=True)
            (root / 'jsQR.js').write_bytes(b'FILE ESTERNO')

            def request(path, method='do_GET'):
                handler = object.__new__(web.StaticWeb)
                handler.path = path
                handler.wfile = BytesIO()
                handler.send_error = Mock()
                handler.send_response = Mock()
                handler.send_header = Mock()
                handler.end_headers = Mock()
                with patch.object(web, 'ROOT', root):
                    getattr(handler, method)()
                return handler

            index = request('/?v=5')
            index.send_response.assert_called_once_with(200)
            self.assertEqual(index.wfile.getvalue(), b'<title>F24Q</title>')
            self.assertEqual(request('/', 'do_HEAD').wfile.getvalue(), b'')
            for path in ('/app.mjs', '/vendor/jsQR.js', '/vendor/', '/../private.txt', '/%2e%2e/private.txt',
                         '/cert.pem', '/key.pem', '/test/interoperability.test.mjs'):
                with self.subTest(path=path):
                    blocked = request(path)
                    blocked.send_error.assert_called_once_with(404)
                    self.assertEqual(blocked.wfile.getvalue(), b'')

    def test_tls_paths_fail_closed_for_in_repo_files_and_missing_keys(self):
        with tempfile.TemporaryDirectory() as name:
            root = Path(name)
            cert, key = root / 'cert.pem', root / 'key.pem'
            cert.touch()
            with self.assertRaises(FileNotFoundError):
                web.validate_tls(cert, key)
            key.touch()
            with patch.object(web, 'ROOT', root), self.assertRaisesRegex(ValueError, 'esterni'):
                web.validate_tls(cert, key)
