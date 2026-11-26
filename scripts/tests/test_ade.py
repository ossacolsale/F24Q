import importlib.util
import json
from pathlib import Path
import tempfile
import unittest

SCRIPTS = Path(__file__).resolve().parents[1]


def load(name, file):
    spec = importlib.util.spec_from_file_location(name, SCRIPTS / file)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


ade = load('check_ade', 'check-ade.py')
suite = load('suite_ade', 'collaudo-ade.py')
RAW = ' F24A0 v.7.4.6 del 12-11-2026\r\n'
POSITIVE = 'ESITO DEI CONTROLLI : VALIDAZIONE OK!\npagamento del 16-12-2026 di EURO 12,34\n'


class Diagnostics(unittest.TestCase):
    def test_results_and_malformed_output(self):
        for content, expected in [
            (POSITIVE, 'positivo'), (POSITIVE + 'ATTENZIONE! FILLER', 'avvertimenti'),
            ('ESITO DEI CONTROLLI : RILEVATI ERRORI BLOCCANTI', 'negativo'),
            ("+>*** Controllo F24 Telematici ***Dati anagrafici del fornitore mancanti.", 'negativo'),
            ('', 'indeterminato'), (POSITIVE * 2, 'indeterminato'),
            (POSITIVE + 'ERRORE! Incoerenza', 'indeterminato'),
        ]:
            self.assertEqual(ade.parse_diagnostic(content, RAW)['esito'], expected)
        self.assertEqual(ade.parse_diagnostic(POSITIVE, RAW.replace('7.4.6', '7.4.7'))['esito'], 'indeterminato')
        self.assertEqual(ade.parse_diagnostic(POSITIVE, RAW.replace('7.4.6', '7.4.8'), '7.4.8')['esito'], 'positivo')
        mixed = ade.parse_diagnostic('Pagamenti con Modello F24 7.4.6\n' + POSITIVE,
                                     RAW.replace('7.4.6', '7.4.7'))
        self.assertEqual(mixed['esito'], 'indeterminato')

    def test_grouped_diagnostics_compare_dates_totals_and_singletons(self):
        def item(case, amount):
            return dict(id=case, documento=dict(dataVersamento='2026-12-16', saldoFinaleCentesimi=amount))
        groups = [[item('A', 100), item('B', 150)], [item('C', 300)]]
        payments = [dict(data='16-12-2026', saldoCentesimi=v) for v in (250, 300)]
        self.assertEqual(suite.riscontro(groups, payments), ('gruppo-M', {'C'}))
        payments[1]['data'] = '17-12-2026'
        self.assertEqual(suite.riscontro(groups, payments), ('non-riscontrato', set()))
        exact = [dict(data='16-12-2026', saldoCentesimi=v) for v in (100, 150, 300)]
        self.assertEqual(suite.riscontro(groups, exact), ('delega', {'A', 'B', 'C'}))


class Cache(unittest.TestCase):
    def test_replays_and_validates_complete_evidence(self):
        with tempfile.TemporaryDirectory() as temporary:
            work = Path(temporary)
            directory = work / 'controllo-f24'
            directory.mkdir()
            input_wire = b'sintetico'
            (directory / 'input.txt').write_bytes(input_wire)
            evidence = {'output.wri': POSITIVE.encode(), 'output.dgn': RAW.encode()}
            for name, data in evidence.items():
                (directory / name).write_bytes(data)
            key = dict(versioneAttesa='7.4.6', jar={'validatore': 'a'}, sha256Input=ade.digest(input_wire))
            result = dict(ade.parse_diagnostic(POSITIVE, RAW), chiave=key, directory=directory.name,
                          evidenze={name: ade.digest(data) for name, data in evidence.items()})
            saved = work / 'cache.json'

            def write(data):
                saved.write_text(json.dumps(data))

            write(result)
            self.assertTrue(ade.verified_cache(saved, work, key)['cache'])
            self.assertIsNone(ade.verified_cache(saved, work, dict(key, jar={'validatore': 'b'})))
            write(dict(result, esito='negativo'))
            self.assertIsNone(ade.verified_cache(saved, work, key))
            write(dict(result, pagamentiElencati=[]))
            self.assertIsNone(ade.verified_cache(saved, work, key))
            write(dict(result, evidenze={'output.wri': result['evidenze']['output.wri']}))
            self.assertIsNone(ade.verified_cache(saved, work, key))
            write(dict(result, directory='../controllo-f24'))
            self.assertIsNone(ade.verified_cache(saved, work, key))
            write(result)
            (directory / 'output.dgn').write_bytes(b'alterato')
            self.assertIsNone(ade.verified_cache(saved, work, key))
            (directory / 'output.dgn').write_bytes(evidence['output.dgn'])
            (directory / 'input.txt').unlink()
            self.assertIsNone(ade.verified_cache(saved, work, key))
