# Verifiche eseguite

Sessione del 17 novembre 2026, Python 3.14.4, Linux; dettaglio versioni in
[`reports/environment.json`](../reports/environment.json).

- Installazione modificabile `pip install -e '.[dev]'`: riuscita; CLI `f24q --help`
  verificata. L'installazione ha costruito una wheel modificabile, non una release.
- Primo passaggio completo `pytest -q`: 135 test superati, inclusi i due test
  geometrici (bordo/collisione e due copie asimmetriche, sorgente invariato).
- Dopo i controlli aggiuntivi sui tipi testuali/numero immobili e la normalizzazione
  della prospettiva: `pytest tests/test_preliminary.py tests/test_benchmark_cli.py -q`,
  137 test superati. I due test geometrici restano validi perché né il renderer
  della fixture né il modulo geometrico sono cambiati. **139 casi unici verificati.**
- `ruff check .`: superato dopo l'ultima modifica al codice.
- `scripts/reproduce.py --output reports`: completato offline su 108 campioni,
  due esemplari locali e fixture geometrica. Dopo la sola correzione della mappa
  prospettica è stato rigenerato `scans.csv`; capacità e geometria non influenzate.
- 2.592 misure di capacità; overflow esplicitamente registrati. 168 letture software:
  151 stringhe integre recuperate, 17 insuccessi documentati nel benchmark.
- Ispezione visiva dei rendering, candidati e heatmap: confermate collisioni
  nell'intestazione e differenza tra i due pannelli sintetici.

Non eseguiti: Python 3.12/3.13, validazione ufficiale AdE/CBI, verifica giuridica
delle regole fiscali, stampa/scansione fisica o con dispositivi mobili, collaudo
di un protocollo v1, XML/XSD e generazione del modello compilato/allegato (non
implementati in questa fase). I PDF sono esemplari istituzionali, senza attestazione
che coincidano con la modulistica approvata corrente.

Il piano originale è conservato perché contiene requisiti per le fasi successive.
Nessun commit, push, deployment o invio verso servizi di pagamento effettuato.

## Aggiornamento: studio di tre QR

- Prima suite completa dopo C0/M0 e nuovi stress: **257 test superati**.
- Dopo allineamento dell'identificativo alle 18 caselle del PDF e aggiunta di
  tre casi di input manipolati con CRC ricalcolato: **121 test mirati superati**
  (`tests/test_compact_multipart.py`). I 139 test precedenti restano validi;
  `cases()` e le funzioni precedenti non sono cambiate. **260 casi unici verificati.**
- `ruff check .` superato dopo l'ultima modifica al codice.
- Studio riprodotto su 30 casi da dieci righe, 360 misure. Demo vettoriale con
  zero collisioni dei sei riquadri QR e lettura esatta di 6/6 simboli sia a 300
  sia a 600 dpi. Prove di degradazione: 41/42, insuccesso documentato.
- Ispezione visiva del PDF finale: campi compilati, identificativo allineato,
  tre simboli per copia nello spazio bianco. Nessun elemento ufficiale spostato.

La prova su carta/telefoni e il modulo minimo di 0,30 mm non sono convalidati.
Il [report dello studio](three-qr-study.md) distingue esito geometrico, leggibilità
software e condizioni ancora da provare. In `AGENTS.md` commit e push sono ora
autorizzati dall'utente alla chiusura del lavoro sostanziale, dopo le verifiche.
