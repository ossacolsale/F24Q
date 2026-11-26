"""Esegue il modulo autonomo F24A0 esclusivamente in modalità diagnostica."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import resource
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
JARS = ('ControlliF24A0.jar', 'SuppTelem.jar')
SIGNER = 'EE:91:EB:3D:21:A3:1C:17:9D:B0:82:22:98:AF:11:C9:47:65:E9:BC:6F:B6:D3:19:6D:60:D9:09:B0:01:8F:DC'
VERSION = '7.4.6'
INTERPRETER = 2
LIMIT = 8 * 1024 * 1024


def digest(data):
    return hashlib.sha256(data).hexdigest()


def read(path, limit=LIMIT):
    with path.open('rb') as source:
        data = source.read(limit + 1)
    if len(data) > limit:
        raise ValueError(f'Limite superato: {path.name}')
    return data


def limits():
    resource.setrlimit(resource.RLIMIT_FSIZE, (LIMIT, LIMIT))
    resource.setrlimit(resource.RLIMIT_CORE, (0, 0))


def parse_diagnostic(text, raw, expected_version=VERSION):
    version = re.search(r'Pagamenti con Modello F24\s+(\d+\.\d+\.\d+)', text)
    raw_version = re.match(r"\s*F24A0 v\.(\d+\.\d+\.\d+) del ", raw)
    consistent = raw_version is not None and (version is None or version[1] == raw_version[1])
    if version is None:
        version = raw_version
    outcomes = re.findall(r'ESITO DEI CONTROLLI\s*:\s*([^!<\r\n]+)', text)
    warnings = re.findall(r'^.*(?:ATTENZIONE!|AVVERTIMENTO!|ANOMALIA!).*$', text, re.M)
    errors = re.findall(r'^.*ERRORE!.*$', text, re.M)
    positions = [
        {'record': match[0], 'posizione': int(match[1]), 'byte': int(match[2])}
        for match in re.findall(r"Record '([AMVZ])' da posizione (\d+) per (\d+) bytes?", text)
    ]
    payments = [
        {'indice': i, 'data': date, 'saldoCentesimi': int(euro.replace('.', '')) * 100 + int(cents)}
        for i, (date, euro, cents) in enumerate(re.findall(
            r"pagamento(?: con 'F24 Telematico')? del (\d\d-\d\d-\d{4}) di EURO ([\d.]+),(\d\d)", text, re.I), 1)
    ]
    outcome = 'indeterminato'
    if len(outcomes) == 1 and consistent and version[1] == expected_version:
        if outcomes[0].strip() == 'VALIDAZIONE OK' and not errors and 'ERRORE BLOCCANTE' not in text.upper():
            outcome = 'avvertimenti' if warnings else 'positivo'
        elif 'ERRORI BLOCCANTI' in outcomes[0]:
            outcome = 'negativo'
    if not outcomes and consistent and version[1] == expected_version and re.match(
            r"^\+>\*\*\* Controllo F24 Telematici \*\*\*(File non completo, mancano i dati di riepilo"
            r"|Dati anagrafici del fornitore mancanti\.)", text):
        outcome = 'negativo'
        errors.append(text.splitlines()[0].strip())
    return dict(esito=outcome, versione=version[1] if version else None, avvertimenti=warnings,
                errori=errors, posizioni=positions, pagamentiElencati=payments)


EVIDENCE = {'output.dgn', 'output.wri'}


def verified_cache(path, work, key):
    """Controlla sia il contenuto dei due file sia l'esito derivato dai loro byte."""
    try:
        if path.is_symlink():
            return None
        result = json.loads(read(path))
        name = result['directory']
        if (result['chiave'] != key or not re.fullmatch(r'controllo-[a-z0-9_]+', name)
                or set(result['evidenze']) != EVIDENCE):
            return None
        directory = work / name
        if directory.is_symlink():
            return None
        files = {name: directory / name for name in EVIDENCE | {'input.txt'}}
        if any(item.is_symlink() or not item.is_file() for item in files.values()):
            return None
        if digest(read(files['input.txt'])) != key['sha256Input']:
            return None
        evidence = {name: read(files[name]) for name in EVIDENCE}
        if any(digest(data) != result['evidenze'][name] for name, data in evidence.items()):
            return None
        replay = parse_diagnostic(evidence['output.wri'].decode('iso-8859-1'),
                                  evidence['output.dgn'].decode('iso-8859-1'), key['versioneAttesa'])
        if replay['esito'] == 'indeterminato' or any(result.get(k) != v for k, v in replay.items()):
            return None
        return dict(replay, chiave=key, directory=name, evidenze=result['evidenze'], cache=True)
    except (OSError, ValueError, KeyError, TypeError, AttributeError):
        return None


def public_result(result):
    """Il report strutturato espone contatori e posizioni. Le prove grezze rimangono locali."""
    return dict({k: v for k, v in result.items() if k not in ('errori', 'avvertimenti')},
                numeroErrori=len(result.get('errori', [])), numeroAvvertimenti=len(result.get('avvertimenti', [])))


class Oracle:
    def __init__(self, jars, work, timeout):
        self.work = work
        self.timeout = timeout
        self.work.mkdir(mode=0o700, parents=True, exist_ok=True)
        self.tools = {name: Path(shutil.which(name)).resolve() for name in ('java', 'jarsigner', 'keytool')}
        self.env = dict(PATH=os.defpath, TZ='Europe/Rome', LC_ALL='C.UTF-8', HOME=str(self.work))
        manifest = json.loads((ROOT / 'docs/external-corpus.json').read_text())
        expected = {source['file']: source for source in manifest['fonti'] if source['file'] in JARS}
        module = read(jars / JARS[0])
        module_hash = digest(module)
        version = VERSION
        if module_hash != expected[JARS[0]]['sha256']:
            versions = manifest['versioniControlloF24A0']
            version = next((v for v, info in versions.items() if info['sha256'] == module_hash), None)
            if version is None:
                raise ValueError(f'Hash del JAR ufficiale non riconosciuto: {JARS[0]}')
            expected[JARS[0]] = dict(expected[JARS[0]], sha256=module_hash, dati=f'Modulo {version}')
        self.private = tempfile.TemporaryDirectory(prefix='jar-', dir=self.work)
        self.jar_dir = Path(self.private.name)
        for name in JARS:
            data = module if name == JARS[0] else read(jars / name)
            if digest(data) != expected[name]['sha256']:
                raise ValueError(f'Hash del JAR ufficiale non riconosciuto: {name}')
            (self.jar_dir / name).write_bytes(data)
            signature = self.run('jarsigner', ['-J-Duser.language=en', '-verify', '-strict', name], self.jar_dir,
                                 name + '.signature.log')
            signer = self.run('keytool', ['-J-Duser.language=en', '-printcert', '-jarfile', name], self.jar_dir,
                              name + '.signer.log')
            if signature[0] or signer[0] or 'jar verified' not in signature[1] or SIGNER not in signer[1]:
                raise ValueError(f'Firma SOGEI del JAR non verificata: {name}')
        status, java_version = self.run('java', ['-version'], self.jar_dir, 'version.log')
        if status:
            raise ValueError('Versione Java non verificata')
        self.identity = dict(modalita='solo-diagnostico', versioneAttesa=version, interprete=INTERPRETER,
                             ambiente=dict(java=java_version.strip(), binario=str(self.tools['java']),
                                           sistema=list(os.uname())[0:3:2], architettura=os.uname().machine,
                                           locale='it_IT', codifica='ISO-8859-1', tz=self.env['TZ']),
                             jar=expected, firmaSogei=SIGNER)
        self.cp = os.pathsep.join(str(self.jar_dir / name) for name in JARS)

    def run(self, tool, args, directory, name):
        path = directory / name
        with path.open('wb') as log:
            process = subprocess.run([str(self.tools[tool]), *args], cwd=directory, env=self.env, stdout=log,
                                     stderr=subprocess.STDOUT, timeout=self.timeout, preexec_fn=limits, check=False)
        return process.returncode, read(path).decode('utf-8', errors='replace')

    def check(self, source):
        key = dict(self.identity, sha256Input=digest(source))
        cache_id = digest(json.dumps(key, sort_keys=True).encode())
        cached = self.work / (cache_id + '.json')
        verified = verified_cache(cached, self.work, key)
        if verified is not None:
            return verified
        directory = Path(tempfile.mkdtemp(prefix='controllo-', dir=self.work))
        (directory / 'input.txt').write_bytes(source)
        java = ['-Xmx256m', '-Djava.awt.headless=true', '-Duser.language=it', '-Duser.country=IT',
                '-Dfile.encoding=ISO-8859-1', '-Duser.home=' + str(directory), '-cp', self.cp]
        try:
            status, _ = self.run('java', java + ['finanze.BQJCB102.main.CtrlFile', 'input.txt', 'output.dgn'],
                                 directory, 'controllo.log')
            rendered, _ = self.run('java', java + ['finanze.BQJCB102.generale.MakeDgn', 'output.dgn'],
                                   directory, 'interprete.log')
            result = parse_diagnostic(read(directory / 'output.wri').decode('iso-8859-1'),
                                      read(directory / 'output.dgn').decode('iso-8859-1'), key['versioneAttesa'])
            if status or rendered or list(directory.glob('*.dcm')):
                result.update(esito='indeterminato', motivo='Errore di esecuzione o output inatteso')
        except (OSError, ValueError, subprocess.TimeoutExpired) as failure:
            result = dict(esito='indeterminato', versione=None, motivo=type(failure).__name__)
        files = [directory / name for name in ('output.dgn', 'output.wri')]
        result.update(chiave=key, directory=directory.name, cache=False,
                      evidenze={path.name: digest(read(path)) for path in files if path.is_file()})
        if result['esito'] != 'indeterminato':
            tmp = directory / 'cache.json'
            tmp.write_text(json.dumps(result, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
            tmp.replace(cached)
        return result


def main():
    os.umask(0o077)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jar-dir', required=True, type=Path)
    parser.add_argument('--work', required=True, type=Path)
    parser.add_argument('--timeout', default=20, type=int)
    parser.add_argument('inputs', nargs='+', type=Path)
    args = parser.parse_args()
    if not 1 <= args.timeout <= 120 or len(args.inputs) > 100:
        parser.error('Timeout o numero di file oltre limite')
    try:
        oracle = Oracle(args.jar_dir.resolve(), args.work.resolve(), args.timeout)
        results = []
        for item in args.inputs:
            result = oracle.check(read(item))
            results.append(dict(file=item.name, **public_result(result)))
            print(f"{item.name}: {result['esito']} ({result['versione'] or 'versione ignota'})")
        report = oracle.work / 'report.json'
        report.write_text(json.dumps(results, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
        print(report)
        outcomes = {r['esito'] for r in results}
        return 2 if 'indeterminato' in outcomes else 1 if 'negativo' in outcomes else 3 if 'avvertimenti' in outcomes else 0
    except (OSError, ValueError, TypeError, subprocess.TimeoutExpired) as failure:
        parser.exit(2, str(failure) + '\n')


if __name__ == '__main__':
    raise SystemExit(main())
