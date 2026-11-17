# F24Q — studio di fattibilità e piano operativo per Codex

**Stato:** proposta tecnica sperimentale, non standard ufficiale dell'Agenzia delle Entrate, di ABI o CBI.  
**Data dell'analisi:** 17 novembre 2026.  
**Scopo:** rendere i modelli F24 semplificati machine-readable mediante QR autonomo, generare PDF con codice e facilitare l'esportazione verso i canali F24 già esistenti. **Non** effettuare pagamenti, non aggirare autenticazioni o trasmissioni ufficiali.

## 1. Fattibilità e limiti

1. **Tecnicamente fattibile:** un QR standard può trasportare una delega F24 semplificata, se si usa un formato compatto e tipizzato.
2. **Vincolo fisico serio:** il semplificato ha fino a **dieci righe per copia** e sul foglio compaiono **due copie** (contribuente e banca/posta). La parte alta è in gran parte impegnata da logo e intestazione. Non è stato dimostrato che un QR leggibile abbastanza capiente da contenere tutti i casi possa stare nell'area libera in alto a sinistra, senza spostare o coprire elementi ufficiali. Per l'MVP adottare un **allegato QR** e sperimentare l'overlay solo dopo l'analisi geometrica e la verifica di non sovrapposizione. Se il documento deve essere tagliato in due, le copie devono essere gestite coerentemente.
3. **Vincolo di ecosistema:** senza implementazione da parte di banca/PSP/Agenzia, il QR F24Q non sarà interpretato come pagamento. In compenso può funzionare subito con un lettore open source e con gli strumenti di scambio da sviluppare.
4. **Vincolo normativo:** dal 1° luglio 2024, un F24 contenente crediti in compensazione richiede, in generale, i canali telematici dell'Agenzia, anche in presenza di saldo positivo. L'esportazione di dati non conferisce il diritto a usare un canale non ammesso.
5. **Identità del contribuente:** includere almeno il **codice fiscale** nel profilo QR realmente destinato a precompilare un pagamento. Cognome/nome/altri dati estesi possono essere omessi dal QR soltanto se recuperati in modo attendibile da un'altra fonte e se il lettore indica l'eventuale incompletezza. Se presenti, coobbligato/identificativo, codice atto, codice ufficio e identificativo operazione non possono essere scartati silenziosamente.
6. **Integrità ≠ autenticità:** i codici Reed–Solomon del QR correggono errori di lettura. Un CRC-32C controlla corruzioni accidentali del messaggio. Nessuno dei due attesta che l'emittente o il contenuto siano genuini: la conferma visiva prima del pagamento resta obbligatoria; firma digitale e gestione della fiducia saranno eventuali estensioni.

## 2. Standard di riferimento effettivamente identificati

| Fonte / ecosistema | Formato o evidenza | Implicazione |
|---|---|---|
| Agenzia delle Entrate, specifiche F24 telematico (provvedimento 9 marzo 2015, allegati) | Flussi **posizionali**, record di **1.900 caratteri**, tipi `A`, `M`, `V`, `Z`, codice fornitura `F24A0` | Adapter dedicato `f24a0`. Non è XML. Per invio reale servono controllo formale, autenticazione e autorizzazioni previsti dall'Agenzia. |
| Agenzia delle Entrate, controlli 12 novembre 2026 | Modulo `F24A0` **7.4.6**, pubblicato in Desktop Telematico | Le regole fiscali e i codici tributo evolvono: il generatore deve avere validazione aggiornata e test col controllo ufficiale. |
| CBI, `CBI-F24-001` (documento storico v6.15 del 2015) | Flussi bancari a record, inclusi `F4`, `A4`, `R4`, `Q4` | Adapter bancario distinto, subordinato alla **versione corrente verificata** e alle specifiche dell'istituto. Non assumere un formato XML universalmente importabile dalle banche. |
| ABI, servizio F24/I24 | Convenzione e distinzione servizio F24 / I24 | La disposizione bancaria è un servizio istituzionale distinto dal payload nel QR. |
| Gestionali | Vari esportano tracciati Agenzia, CBI e propri layout (p.es. Excel) | Adapter su domanda, con documentazione di versione e banco di prova, non conversioni presunte. |
| XML progetto | XSD proposto da F24Q | **Formato aperto del progetto, non ufficiale**. È il livello di interscambio stabile fra gestionali e applicazioni F24Q. |

## 3. Modello dati normalizzato

`F24Semplificato`:
- `schemaVersion`: numero di versione del documento logico.
- `contribuente`: codice fiscale (obbligatorio per QR precompilabile), nome/cognome o denominazione, informazioni anagrafiche opzionali nei limiti del caso concreto.
- `coobbligato?`: codice fiscale e codice identificativo (se entrambi applicabili).
- `codiceUfficio?`, `codiceAtto?`, `identificativoOperazione?`: campi distinti, preservati se presenti; annotare per quali tributi sono ammessi o richiesti.
- `righe`: da 1 a 10 per il layout semplificato; ciascuna contiene `sezione` (`ER`/`RG`/`EL`), `codiceTributo`, `codiceEnte?`, `annoRiferimento?`, `rateazioneMeseRif?`, flag IMU (`ravv`, `immobVariati`, `acconto`, `saldo`), `numeroImmobili?`, `detrazioneCentesimi?`, `debitoCentesimi?`, `creditoCentesimi?`. Non trattare ogni campo come universalmente obbligatorio o ammesso: dipende dal codice tributo e dal canale.
- `saldoFinaleCentesimi`: somma dei debiti meno somma dei crediti, verificata; non negativa. Distinguere da saldo di un singolo rigo.
- `dataVersamento?`: metadata operativo separato dalle annualità dei tributi.
- `provenienza`: provenienza dei dati e livello di attendibilità, **non** dimostrazione di autenticità.

Regole principali:
- Importi rappresentati **solo in interi di centesimi**, mai floating point.
- Su ogni rigo importo a debito e a credito non possono coesistere. Non usare importi negativi per rappresentare il credito.
- Nessuna perdita silenziosa di campi nell'andata/ritorno QR/XML/JSON/tracciati; `capability report` per indicare ciò che non è rappresentabile in un adapter.
- Normalizzazione Unicode per i dati testuali, ma identificatori fiscali preservati esattamente (inclusi eventuali zeri iniziali).
- Validazione formale CF/PI, codici tributo e congruenze contestuali come regole **separate**, aggiornabili e auditabili. Un codice fiscale formalmente valido non certifica l'identità del titolare.
- XML parser con DTD, entità esterne e rete disabilitate.
- Niente IBAN nel QR; eventuali IBAN aggiunti nel flusso verso Agenzia/CBI solo in contesto locale e autorizzato.

## 4. Protocollo proposto F24Q v1

**Identificatore leggibile:** `F24Q1:`; il contenuto dopo i due punti usa **Base45** e il set alfanumerico ammesso dai QR standard.

**Payload binario, da definire esattamente in una RFC di progetto:**
- magic bytes, versione, feature flags, numero righe e maschere di presenza;
- codice fiscale del contribuente, identificativi globali e righe fiscali, con lunghezze esplicite;
- codici testuali compatti (solo caratteri realmente ammessi, senza ambiguità di padding), anno e importi interi in centesimi;
- saldo finale, per controllo incrociato;
- CRC-32C sugli esatti byte del messaggio prima dell'aggiunta del CRC.

Regole di compatibilità e sicurezza:
- Ordine di campi deterministico e test vector immutabili.
- Estensioni TLV con distinzione fra *critical* (lettore deve rifiutare se ignote) e *non-critical*.
- Nessuna compressione nella v1, a meno che il benchmark dimostri un beneficio reale e si specifichino dimensione massima decompattata e algoritmo esatto.
- Le applicazioni mostrano sempre i dati analizzati e richiedono conferma esplicita prima di inviare un pagamento.
- Codice QR classico **Model 2**, preferibilmente correzione **Q (~25% dei codeword danneggiati recuperabili)**, area bianca di **4 moduli per lato**.
- Non confondere il numero di caratteri Base45 con la capienza in *byte mode*: il generatore deve misurare la versione QR realmente richiesta dalla stringa finale.
- Non accettare URI di rete, redirect o contenuti remoti come sostituti invisibili del payload offline; un eventuale profilo URL deve essere una futura variante distinta, esplicitamente opt-in.

### Dimensionamento preliminare (QR in byte mode, livello Q)

Adottando come **ipotesi progettuale** un modulo stampato di 0,35 mm (da validare sperimentalmente) e includendo gli 8 moduli totali di quiet zone:

| Versione | Griglia | Capacità massima byte/Q | Lato stampato |
|---|---:|---:|---:|
| 4 | 33 × 33 | 46 byte | 14,35 mm |
| 7 | 45 × 45 | 86 byte | 18,55 mm |
| 10 | 57 × 57 | 151 byte | 22,75 mm |
| 13 | 69 × 69 | 241 byte | 26,95 mm |
| 15 | 77 × 77 | 292 byte | 29,75 mm |
| 16 | 81 × 81 | 322 byte | 31,15 mm |

Con 30–40 byte di testata/identificativi e 16–28 byte per rigo, **dieci righe richiederebbero indicativamente da 190 a oltre 320 byte**, prima di eventuali ulteriori campi. Questa non è la misura definitiva della codifica: Codex dovrà produrre un benchmark della serializzazione scelta per i profili *minimo*, *tipico*, *massimo*, in versioni QR L/M/Q/H e con stampa a 0,30/0,35/0,40 mm per modulo. Si rifiuta esplicitamente la tron­catura di campi per far stare il codice nel riquadro.

## 5. Strategia di rendering PDF

- Scaricare o ricevere il **modello approvato corrente** come input; il programma non deve inventare la modulistica.
- Misurare nel PDF dimensioni reali (pt/mm), contenuto grafico e testo occupati, aree libere, esatta posizione delle due copie e margini.
- Generare una **heatmap di occupazione** e un report `placement_report.json` con riquadri candidati e collisioni; verificare anche sul modello aggiornato con campo "identificativo operazione".
- Modalità `annex` **sempre disponibile e predefinita**: PDF originale compilato + pagina aggiuntiva con QR, testo riassuntivo, codice fiscale parzialmente mascherato, saldo, versione payload e hash del documento logico.
- Modalità `overlay` **sperimentale**: solo se un riquadro sufficiente risulta libero e sicuro su **entrambe** le copie. Il QR va inserito come grafica vettoriale, conservando quiet zone; nessun elemento ufficiale coperto/spostato; *fail closed* se non c'è spazio.
- Modalità `demo`: facsimile identificato chiaramente come non utilizzabile per pagamenti, utile per test di interazione.
- Non sostituire le firme o altri requisiti legali con un QR.

## 6. Piano a fasi, stop/go

| Fase | Attività e deliverable | Gate di accettazione |
|---|---|---|
| **0 — Ricognizione** | `docs/sources.md`, `docs/regulatory-gaps.md`, comparativa versioni Agenzia/CBI, scoping dei campi, accesso alle fonti | Nessuna integrazione supposta; tracciati classificati come verificati/da verificare |
| **1 — Geometria e benchmark** | Ispezione PDF, riquadri e collisioni; 100+ casi sintetici; benchmark capienza/versioni/leggibilità | Evidenza riproducibile dei casi in cui l'overlay è possibile e di quelli in cui è impossibile |
| **2 — Dominio e contratto** | `schema/f24q-v1.schema.json`, `schema/f24q-v1.xsd`, regole formali, spec `docs/protocol.md`, test vector | JSON ⇄ XML ⇄ dominio senza perdita; schema e casi limite documentati |
| **3 — QR e PDF** | Encoder/decoder, CLI, render overlay sicuro/annex, test QR; `README.md` | Encoder→decoder restituisce dati equivalenti; nessuna collisione rilevata, rifiuto degli overflows |
| **4 — Adapter** | `adapters/agenzia_f24a0` e `adapters/cbi_f24` **solo dopo** acquisizione versione di tracciato vigente, con export/import e avvisi sulle perdite | File approvato dal validatore ufficiale appropriato dove accessibile, oppure adapter marcato sperimentale/non abilitato all'invio |
| **5 — Pilot** | Demo lettore mobile/web, stampa 300/600dpi e scansione su dispositivi differenti, collaborazione con uno o più gestionali/PSP | Misurare successo scansione, corrispondenza fiscale, tempi rispetto all'inserimento manuale, feedback istituzionale |

**Casi di test obbligatori:** 1/2/5/10 righe; ER/RG/EL; diversi codici tributo e codici ente; importi grandi, centesimi, zero; credito e compensazione; identificativo operazione presente/assente; identificativi del coobbligato; codice atto/ufficio; caratteri non standard; input troncato o manipolato; codici invalidi; QR affetto da sfocatura, rotazione, prospettiva, riduzione e fotocopia; documento a due copie; rigetto quando la capienza è insufficiente; inserimento senza IBAN; prevenzione importi e CF incoerenti.

**KPI proposti (obiettivi sperimentali, non risultati):** zero dati fiscali persi nei round trip; zero collisioni PDF nei placement dichiarati sicuri; zero invii/pagamenti automatici; tasso di lettura QR e tempo di precompilazione misurati in prova reale.

## 7. Struttura repository consigliata

```text
f24q/
  pyproject.toml
  README.md
  docs/
    sources.md
    regulatory-gaps.md
    protocol.md
    placement-report.md
    interoperability.md
  schema/
    f24q-v1.schema.json
    f24q-v1.xsd
  src/f24q/
    domain.py
    validation.py
    codec.py
    qr.py
    xml_io.py
    json_io.py
    pdf_geometry.py
    pdf_renderer.py
    cli.py
    adapters/
      agenzia_f24a0/
      cbi_f24/
  fixtures/
    synthetic/
    golden_vectors/
  tests/
    test_domain.py
    test_xml_roundtrip.py
    test_codec.py
    test_qr.py
    test_pdf.py
    test_adapters.py
```

**Stack indicativo:** Python 3.12+, Pydantic (tipi), `lxml` (XSD, configurazione sicura) e/o `defusedxml`, `segno` (QR), `pypdf`+`reportlab` (PDF), `zxing-cpp` (decodifica test); `pytest`, `hypothesis`, `ruff`. Valutare licenze prima di inserire qualsiasi dipendenza, in particolare per librerie di rendering PDF alternative.

**CLI desiderata (semantica, non comandi già implementati):**

```bash
f24q validate input.xml
f24q encode input.xml --output qr.svg
f24q decode qr.png --output decoded.xml
f24q render input.xml --template f24-semplificato.pdf --placement annex --output f24q.pdf
f24q render input.xml --template f24-semplificato.pdf --placement overlay --output f24q-overlay.pdf
f24q benchmark --fixtures fixtures/synthetic --output out/benchmark.csv
f24q export agenzia-f24a0 input.xml --output out/deleghe.txt
```

L'ultima riga deve restare **disabilitata** finché l'adapter non è convalidato con le specifiche vigenti e non è esplicitamente attivato; un export tecnico non è un invio.

## 8. Prompt pronti per Codex

### Prompt A — acquisizione fonti e prova di fattibilità

**Modello:** GPT-6 Sol (oppure GPT-6.1 Sol se disponibile nel selettore Codex). **Sforzo:** High.

```text
Progetto F24Q: codifica offline dei dati del modello F24 semplificato in un QR interoperabile e generazione di PDF sperimentali. Non eseguire pagamenti e non affermare che il formato è ufficiale.

Leggi il file F24Q_piano_di_lavoro_Codex.md e crea un repository Python 3.12+. Parti SOLO dalle fasi 0 e 1: inventario delle fonti tecniche, distinzioni AdE/CBI/XML, valutazione della modulistica, estrazione delle dimensioni reali e delle zone libere, report di collisione e benchmark empirico preliminare del QR. Usa come input un PDF ufficiale salvato localmente; se manca, segnala il blocco ed esegui comunque benchmark e analisi su fixture etichettate come non ufficiali. Mai spostare o coprire campi. Misura entrambe le copie del modulo, compreso il campo identificativo operazione.

Produci docs/sources.md, docs/placement-report.md, docs/benchmark.md, fixtures sintetiche, script di riproduzione, test e una decisione documentata overlay/annex. Non implementare ancora F24A0/CBI né invii reali. Elenca esattamente le fonti non disponibili o non verificabili, senza inventare standard, versioni, import bank o autorizzazioni.
```

### Prompt B — modello di dominio, protocollo, XML, QR e PDF

**Modello:** GPT-6 Sol (oppure GPT-6.1 Sol se disponibile nel selettore Codex). **Sforzo:** High.

```text
Prosegui il progetto F24Q partendo dai risultati validati della fase 0/1 e da F24Q_piano_di_lavoro_Codex.md. Implementa le fasi 2 e 3 per l'F24 semplificato (ER, RG, EL, fino a 10 righe): modello di dominio tipizzato, validazione dei dati, schema JSON, XSD XML di progetto, serializzazione binaria deterministica e versionata, CRC-32C, codifica Base45 con prefisso F24Q1:, encoder/decoder QR Model 2 e generazione PDF in modalità annex e overlay solo quando il layout è geometricamente sicuro.

Requisiti: codice fiscale nel profilo QR precompilabile; preservazione di identificativo operazione, codice atto/ufficio e coobbligato quando applicabili; importi interi in centesimi; saldo ricalcolato; nessuna perdita silenziosa; nessun IBAN nel QR; rifiuto di QR mutili, ambigui o troppo grandi; niente rete durante la decodifica; niente pagamenti e nessuna API bancaria. Prepara fixture sintetiche 1/2/5/10 righe, test vettoriali, property-based round trip e prove di lettura/ridimensionamento. Se 10 righe non entrano nell'area stabilita, segnala il limite e usa allegato, senza eliminare dati.

Documenta CLI, security model, compatibilità di versione e test. Esegui test e lint; consegna report con risultati e limiti residui. Non aggiungere adapter Agenzia/CBI finché non siano documentate e disponibili specifiche correnti verificabili.
```

### Prompt C — adapter, conformità e integrazione pilota

**Modello:** GPT-6 Sol (oppure GPT-6.1 Sol se disponibile nel selettore Codex). **Sforzo:** Extra High (`xhigh`) per mapping e regole di validazione.

```text
Realizza la fase 4 di F24Q solo sulla base di specifiche tecniche ufficiali e versionate effettivamente disponibili nel repository. Separa gli adapter Agenzia F24A0 (record posizionali A/M/V/Z, 1900 caratteri) e CBI F24 (tracciato della versione corrente verificata). Non interpretare XML F24Q come tracciato ufficiale: è il formato aperto interno al progetto. Non implementare trasmissione, autenticazione, firma dell'utente o avvio automatico di pagamenti.

Per ogni adapter crea una matrice field-by-field con cardinalità, obbligatorietà contestuale, vincoli, eventuali dati bancari richiesti solo al momento dell'export, versioni delle fonti, round trip dove possibile, test con golden files e prova con validatore ufficiale se disponibile. Se una versione non è verificata o manca accesso a uno standard CBI, disabilita l'export corrispondente e documenta il motivo anziché fabbricare un file apparentemente valido.

Aggiungi un esito di validazione che distingua dati tecnicamente codificabili, dati fiscalmente plausibili, file conforme al tracciato e pagamento effettivamente accettato/eseguito: queste quattro situazioni non sono sinonimi.
```

## 9. Riferimenti verificati (fonti utili per Codex)

- Modello semplificato, copia Agenzia ospitata dalla Camera di commercio di Firenze (esemplare con due copie e 10 righe): https://www.fi.camcom.gov.it/sites/default/files/uploads/F24%20SEMPLIFICATO.pdf
- Facsimile più recente con campo identificativo operazione (generatore di terzi, NON testo normativo): https://servizi.accatre.it/iuc/enego/pdf/pdf_icf24rav.php?idanag=967&imu=1&ravvedimentotmp=1&tasi=1&tipo_stampa=1
- Provvedimento AdE, 9 marzo 2015, n. 33665, specifiche tecniche F24 telematico: https://www.cgiamestre.com/wp-content/uploads/2015/03/Agenzia-delle-Entrate-Provvedimento-9-marzo-2015-n.-33665.pdf
- Avviso AdE del 12 novembre 2026, controllo F24A0 v7.4.6: https://telematici.agenziaentrate.gov.it/Main/Avviso?id=20261112135937
- Istruzioni AdE pagamenti F24: https://telematici.agenziaentrate.gov.it/Main/Versamenti.jsp
- F24 Web AdE: https://telematici.agenziaentrate.gov.it/Main/F24web.jsp
- ABI, servizio F24/I24 e convenzione: https://www.abi.it/i-macro-trend/regolamentazione/pagamenti-page/
- CBI-F24-001 v6.15, documento tecnico storico (copia pubblica di terzi; **non presumere vigente**): https://babons.it/wp-content/uploads/CBI-F24.pdf
- Esempio reale di gestionale con import/export Agenzia, CBI ed Excel: https://www.c2sistemi.it/modelli-f24/
- Circolare 16/E 2024 e uso esclusivo dei canali AdE per compensazioni: https://www.fiscooggi.it/print/pdf/node/103475
- DENSO WAVE, capacità QR: https://www.qrcode.com/en/about/version.html
- DENSO WAVE, correzione errori: https://www.qrcode.com/en/about/error_correction.html
- DENSO WAVE, quiet zone: https://www.qrcode.com/en/howto/code.html
- Poste Italiane, possibilità di scansione/caricamento di F24 ordinario/semplificato (non prova supporto di F24Q): https://www.poste.it/f24/

## 10. Decisione consigliata

Avviare **solo un PoC offline** basato su un formato aperto e indipendente, QR, decoder, XML/XSD, benchmark, PDF allegato e prova di overlay controllato. Non subordinare la bontà del progetto all'adozione immediata da parte delle banche. Rimandare l'export Agenzia/CBI all'acquisizione dei tracciati vigenti e dei validatori, e mantenere le conferme del contribuente fuori dal protocollo QR.
