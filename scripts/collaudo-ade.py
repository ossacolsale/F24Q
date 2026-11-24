"""Batteria differenziale F24Q, con forniture rigenerate per isolare gli scarti."""
import argparse
import importlib.util
import itertools
import json
import os
from collections import Counter, defaultdict
from pathlib import Path
import random
import subprocess

spec = importlib.util.spec_from_file_location('check_ade', Path(__file__).with_name('check-ade.py'))
ade = importlib.util.module_from_spec(spec)
spec.loader.exec_module(ade)
SEED = 240031
BASE = json.loads((ade.ROOT / 'examples/f24a0-contribuente.json').read_text())
PEOPLE = {
    'PF': BASE['contribuente'],
    'PG': {'codiceFiscale': '99999990585', 'denominazione': 'COLLAUDO SINTETICO'},
}
VERSANTE = dict(codiceFiscale='SNTCLD80A02H501P', cognome='SINTETICO', nome='COLLAUDO',
                sesso='M', dataNascita='1980-01-02', comuneNascita='ROMA', provinciaNascita='RM')
DIRECT = 'f24a0-contribuente-2015'
MIDDLE = 'f24a0-intermediario-2015'


def pairs(choice):
    return set(itertools.combinations(enumerate(choice), 2))


def cases():
    randomizer = random.Random(SEED)
    universe = [
        (person, channel, count, shape, settlement, installment)
        for person, channel, count, shape, settlement, installment in itertools.product(
            PEOPLE, ('D', 'E', 'Y'), (1, 2, 5, 10), ('ER', 'RG', 'EL', 'mista'),
            ('debito', 'credito', 'zero'), ('0101', '0102'))
        if (count < 5 or shape in ('ER', 'mista')) and (count != 10 or shape == 'mista')
        and (count != 1 or shape != 'mista')
        and (settlement == 'debito' or count >= 2 and shape in ('ER', 'mista'))
        and (channel != 'E' or settlement == 'zero')
        and (shape != 'EL' or installment == '0101')
        and (count != 1 or settlement == 'debito')
    ]
    randomizer.shuffle(universe)
    pending = [(choice, pairs(choice)) for choice in universe]
    uncovered = set.union(*(coverage for _, coverage in pending))
    selected = []
    while uncovered:
        best = max(range(len(pending)), key=lambda i: len(uncovered & pending[i][1]))
        choice, coverage = pending.pop(best)
        selected.append(choice)
        uncovered -= coverage
    largest = ('PF', 'D', 10, 'mista', 'debito', '0101')
    if largest not in selected:
        selected.append(largest)
    selected.extend(choice for choice, _ in pending if choice not in selected and len(selected) < 36)
    return selected, randomizer, len(set.union(*(pairs(c) for c in universe)))


def tax_rows(choice, rng):
    person, _, count, shape, settlement, installment = choice
    er = '4001' if person == 'PF' else '2003'
    rg = '3801' if person == 'PF' else '3800'
    available = {
        'ER': [(er, '2025', None), (er, '2024', None), (er, '2023', None),
               (er, '2022', None), (er, '2021', None)],
        'RG': [(rg, '2025', '12'), (rg, '2024', '12'), (rg, '2023', '12')],
        'EL': [('3918', '2026', 'H501'), ('3918', '2026', 'F205')],
    }
    if shape == 'mista':
        slots = {2: ('ER', 'EL'), 5: ('ER', 'ER', 'RG', 'EL', 'EL'),
                 10: ('ER',) * 5 + ('RG',) * 3 + ('EL',) * 2}[count]
    else:
        slots = (shape,) * count
    rows = []
    for section in slots:
        tributo, year, entity = available[section].pop(0)
        row = dict(sezione=section, codiceTributo=tributo, annoRiferimento=year,
                   debitoCentesimi=rng.randrange(12000, 70000))
        if section != 'EL':
            row['rateazioneMeseRif'] = installment
        else:
            row.update(numeroImmobili=1, saldo=True)
        if entity:
            row['codiceEnte'] = entity
        rows.append(row)
    if settlement != 'debito':
        row = rows[0]
        row.pop('debitoCentesimi')
        sum_debt = sum(item['debitoCentesimi'] for item in rows[1:])
        row['creditoCentesimi'] = sum_debt if settlement == 'zero' else sum_debt // 2
        row['rateazioneMeseRif'] = '0101'
    return rows


def delegation(choice, rng):
    rows = tax_rows(choice, rng)
    return dict(schemaVersion=1, contribuente=PEOPLE[choice[0]], dataVersamento=BASE['dataVersamento'],
                righe=rows, saldoFinaleCentesimi=sum(r.get('debitoCentesimi', 0) - r.get('creditoCentesimi', 0)
                                                   for r in rows))


def write_json(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


def riscontro(groups, payments):
    def date(document):
        year, month, day = document['dataVersamento'].split('-')
        return '-'.join((day, month, year))

    def totals(subgroups):
        return [(date(items[0]['documento']), sum(item['documento']['saldoFinaleCentesimi'] for item in items))
                for items in subgroups]

    received = [(payment['data'], payment['saldoCentesimi']) for payment in payments]
    individual = [[item] for members in groups for item in members]
    if received == totals(individual):
        return 'delega', {items[0]['id'] for items in individual}
    if received == totals(groups):
        return 'gruppo-M', {members[0]['id'] for members in groups if len(members) == 1}
    return 'non-riscontrato', set()


class Suite:
    def __init__(self, oracle, jar):
        self.oracle = oracle
        self.jar = str(jar)
        self.work = oracle.work
        self.results = []
        self.runs = []
        self.serial = 0

    def command(self, arguments):
        return subprocess.run(['java', *arguments], stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                              timeout=30, check=False, text=True)

    def run_batch(self, cases, mode):
        groups = []
        for case in cases:
            key = (case['documento']['contribuente']['codiceFiscale'], case['documento']['dataVersamento'],
                   case.get('versante', {}).get('codiceFiscale'))
            if not groups or groups[-1][0] != key:
                groups.append((key, []))
            groups[-1][1].append(case)
        context = dict(gruppi=[dict(numeroDeleghe=len(members), **(
            {'versante': members[0]['versante']} if 'versante' in members[0] else {}))
            for _, members in groups])
        format = DIRECT if mode == 'D' else MIDDLE
        if mode != 'D':
            context.update(origine=mode, fornitore=VERSANTE)
            if mode == 'Y':
                context['accettaAddebitoIntermediario'] = True
        self.serial += 1
        prefix = self.work / f'{mode}-{self.serial:03d}'
        wire = prefix.with_suffix('.f24')
        # Lo stesso nome è riutilizzabile in una seconda esecuzione con cache.
        plan = dict(formato=format, contesto=context, deleghe=[c['documento'] for c in cases])
        write_json(prefix.with_suffix('.json'), plan)
        process = self.command(['-cp', self.jar, str(ade.ROOT / 'scripts/CollaudoAde.java'),
                                str(prefix.with_suffix('.json')), str(wire)])
        if process.returncode:
            prefix.with_suffix('.log').write_text(process.stdout)
            if len(cases) == 1:
                self.results.append(dict(id=cases[0]['id'], confronto='indeterminato', locale='rifiutato',
                                         motivo='Conversione locale', fornitura=wire.name, attesoAdE='positivo', conforme=False))
                return
            return self.split(cases, mode)
        result = self.oracle.check(ade.read(wire))
        self.runs.append(dict(fornitura=wire.name, casi=[c['id'] for c in cases], **ade.public_result(result)))
        outcome = result['esito']
        matching = riscontro([members for _, members in groups], result.get('pagamentiElencati', []))
        granularity, confirmed = matching if outcome == 'positivo' else ('non-riscontrato', set())
        if outcome == 'negativo' and len(cases) > 1:
            # Senza un indice univoco, l'elenco parziale non attribuisce uno scarto.
            return self.split(cases, mode)
        self.runs[-1].update(granularita=granularity, gruppiM=len(groups), delegheEffettive=len(cases))
        for case in cases:
            comparison = {'positivo': 'entrambi-accettano', 'avvertimenti': 'ade-con-avvertimenti',
                          'negativo': 'solo-f24q-accetta', 'indeterminato': 'indeterminato'}[outcome]
            self.results.append(dict(id=case['id'], confronto=comparison, fornitura=wire.name,
                                     esitoAdE=outcome, attesoAdE='positivo', locale='accettato',
                                     fornituraPositiva=outcome == 'positivo', granularita=granularity,
                                     riscontroIndividuale=case['id'] in confirmed,
                                     conforme=outcome == 'positivo' and granularity != 'non-riscontrato'))

    def split(self, cases, mode):
        half = len(cases) // 2
        self.run_batch(cases[:half], mode)
        self.run_batch(cases[half:], mode)

    def negatives(self):
        golden = (ade.ROOT / 'src/test/resources/it/f24q/f24a0-2015-golden.f24').read_bytes()
        def change(record, position, value):
            offset = record * 1900 + position - 1
            return golden[:offset] + value + golden[offset + len(value):]

        mutations = {
            'filler': change(0, 2, b'Z'),
            'progressivo': change(2, 25, b'2'),
            'lunghezza': golden[:-1],
            'importo': change(2, 147, b'X'),
            'totale': change(2, 1807, b'1'),
            'codice-formale': change(1, 17, b'X'),
            'sequenza': golden[:1900] + golden[3800:5700] + golden[1900:3800] + golden[5700:],
            'obbligatorio': change(2, 105, b'    '),
            'riferimento': change(2, 94, b'0000000000X'),
        }
        for name, data in mutations.items():
            wire = self.work / (name + '.f24')
            wire.write_bytes(data)
            local = self.command(['-jar', self.jar, 'validate', DIRECT, str(wire), '--json'])
            result = self.oracle.check(data)
            self.runs.append(dict(fornitura=wire.name, casi=[name], **ade.public_result(result)))
            local_state = 'accettato' if local.returncode == 0 else 'indeterminato'
            if local.returncode == 2:
                try:
                    issue = json.loads(local.stdout)
                    if issue.get('ok') is False and issue.get('codice') in {
                        'INVALID_RECORD', 'INVALID_SEQUENCE', 'INVALID_FIELD', 'FISCAL_CHECK',
                        'INCONSISTENT', 'UNREPRESENTABLE', 'INVALID_DATA'
                    }:
                        local_state = 'rifiutato'
                except (ValueError, AttributeError):
                    pass
            outcome = result['esito']
            expected = 'avvertimenti' if name == 'filler' else 'negativo'
            if local_state == 'indeterminato' or outcome == 'indeterminato':
                comparison = 'indeterminato'
            elif outcome == 'avvertimenti':
                comparison = 'ade-con-avvertimenti'
            elif (outcome == 'positivo') == (local_state == 'accettato'):
                comparison = 'entrambi-accettano' if outcome == 'positivo' else 'entrambi-rifiutano'
            else:
                comparison = 'solo-ade-accetta' if outcome == 'positivo' else 'solo-f24q-accetta'
            self.results.append(dict(id=name, confronto=comparison, esitoAdE=outcome, attesoAdE=expected,
                                     locale=local_state, conforme=local_state == 'rifiutato' and outcome == expected))


def main():
    os.umask(0o077)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jar-dir', required=True, type=Path)
    parser.add_argument('--jar', required=True, type=Path)
    parser.add_argument('--work', required=True, type=Path)
    args = parser.parse_args()
    suite = Suite(ade.Oracle(args.jar_dir.resolve(), args.work.resolve(), 20), args.jar.resolve())
    combinations, rng, pair_count = cases()
    lots = defaultdict(list)
    for i, choice in enumerate(combinations, 1):
        doc = delegation(choice, rng)
        person, mode, count, shape, settlement, installment = choice
        case = dict(id=f'P{i:02d}', documento=doc)
        group = (mode, person if mode == 'D' else mode)
        lots[group].append(case)
        if choice == ('PF', 'D', 10, 'mista', 'debito', '0101'):
            write_json(suite.work / 'stampa-10.json', doc)
    # Caso di frontiera separato per versante e identificativo operazione.
    special = delegation(('PF', 'D', 2, 'mista', 'debito', '0101'), rng)
    special['identificativoOperazione'] = '000000000000000032'
    special['coobbligato'] = dict(codiceFiscale=VERSANTE['codiceFiscale'], codiceIdentificativo='02')
    lots['D', 'versante'].append(dict(id='versante-operazione', documento=special, versante=VERSANTE))
    for (mode, _), members in lots.items():
        suite.run_batch(members, mode)
    suite.negatives()
    counts = Counter(result['confronto'] for result in suite.results)
    report = dict(seed=SEED, coppie=pair_count, candidatiPositivi=len(combinations)+1,
                  riepilogo=counts, regressioni=sum(not result['conforme'] for result in suite.results),
                  deleghe=suite.results, esecuzioni=suite.runs)
    write_json(suite.work / 'differenziale.json', report)
    print(json.dumps(counts, ensure_ascii=False), 'regressioni:', report['regressioni'], suite.work / 'differenziale.json')
    return int(report['regressioni'] != 0)


if __name__ == '__main__':
    raise SystemExit(main())
