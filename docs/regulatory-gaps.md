# Lacune, versioni e gate

## Confronto dei canali

| Canale | Evidenza disponibile | Cosa manca | Stato export |
|---|---|---|---|
| Agenzia F24A0 | Avviso ufficiale 7.4.0 del 23/09/2026; riferimento storico 2015 nel piano | Specifiche vigenti complete, regole aggiornate, installazione del validatore e golden file | Non implementato, nessun comando di export |
| CBI F24 | Servizio individuato; riferimento storico 6.15 nel piano | Versione corrente autorizzata, specifica dell'istituto, validatore e casi accettati | Non implementato, nessun comando di export |
| XML F24Q | Proposta progettuale | Modello tipizzato, XSD, contratto stabile e prove senza perdita (fase 2) | Non implementato; non formato ufficiale |

F24A0 e CBI richiedono adapter distinti. Il piano descrive record posizionali AdE
A/M/V/Z da 1900 caratteri, fornitura F24A0, e record bancari F4/A4/R4/Q4: sono
indicazioni da confermare sugli allegati versionati, non layout implementati.
Non è stato dedotto alcun XML bancario universalmente importabile.

## Gate 0/1

- Inventario fonti, geometria esemplari, fixture e benchmark: disponibili.
- Modello corrente approvato scaricato direttamente da AdE: **mancante**. Le misure
  locali non certificano la modulistica vigente.
- Evidenza di un riquadro sicuro su entrambe le copie: **non disponibile**. Nessun
  overlay autorizzato; scelta annex per le fasi successive.
- Leggibilità su raster simulati: misurata. Stampa fisica, fotocopie e scansione con
  telefoni diversi: **non eseguite**; gate fisico aperto.

Il perimetro iniziale 0/1 è consegnabile con questi limiti espliciti; ciò non
autorizza a dichiarare validato un protocollo di pagamento o un overlay ufficiale.

## Scoping dei campi per la fase 2

| Gruppo | Preservazione richiesta | Regole ancora da verificare |
|---|---|---|
| Contribuente | CF obbligatorio, nomi/denominazione e anagrafica se presenti | CF/PI e omocodia; dati sufficienti per ogni canale |
| Coobbligato | CF e identificativo congiunti | Codici e applicabilità contestuale |
| Globali | Codice ufficio, atto e identificativo operazione distinti | Lunghezze, zeri e obbligatorietà per tributo |
| Righe 1–10 | ER/RG/EL, tributo, ente, annualità, rateazione, flag e dati IMU | Tributi attivi e combinazioni ammesse |
| Importi | Interi in centesimi, debito/credito esclusivi, saldo verificato | Limiti ufficiali del campo e regole detrazione |
| Metadata | Data versamento separata dalle annualità; provenienza non autenticante | Profilo minimo e gestione incompletezza |

La compensazione può cambiare il canale ammesso: acquisire la normativa vigente
e le eccezioni prima di codificare regole di instradamento. La circolare citata nel
piano non è stata acquisita e questa versione non dà indicazioni sul canale legale.

Le fasi 2–3 richiedono un nuovo contratto binario, RFC e test vector, JSON Schema,
XSD con parser XML sicuro, encoder/decoder applicativo, compilazione del PDF e
allegato. Le fasi 4–5 richiedono fonti/validatori ufficiali e sperimentazione fisica
e istituzionale. Nessuna di queste attività è dichiarata completata.
