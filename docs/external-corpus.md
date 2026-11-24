# Corpus esterno F24Q

Acquisizione del 24 novembre 2026 da `main` a `da1bed95`.
Il [manifest](external-corpus.json) registra URL HTTPS, SHA-256 dei byte,
tipologia, natura dimostrativa e modalità di conservazione. La pubblicazione
dei PDF consente di acquisire localmente le copie. Per questi artefatti
non è stata trovata un'autorizzazione specifica alla redistribuzione.
Tax Automation Lab dichiara proprietari il software e i materiali originali,
e il repository marca il pacchetto `UNLICENSED`. Il repository F24Q contiene
metadati, asserzioni fiscali su dati dimostrativi e codice di collaudo
originale. Alcune guide usano anagrafiche di cui non è verificata
l'identità. I valori attesi sotto riportano soltanto dati fiscali di esempio.
[Licenze Tax Automation Lab](https://taxautomationlab.com/licenses/)

## Riproduzione locale

```bash
CORPUS=$(mktemp -d)
python3 scripts/acquire-corpus.py "$CORPUS" \
  bnl_s bnl_e fatt sella ven_imu ven_tasi veritas genzano mida iren sei tal-source.html
npm install --ignore-scripts --no-audit --no-fund --prefix "$CORPUS" jsdom@26.1.0
node scripts/reproduce-tal.cjs "$CORPUS"
mvn -Df24q.corpus="$CORPUS" package
```

L'acquisizione accetta solo HTTPS, verifica i certificati e segnala
gli hash cambiati. Senza un elenco di nomi verifica anche le fonti
documentali e i binari di supporto del manifest. Alcuni indirizzi
puntano a pagine aggiornabili. Per vbF24 può servire riaprire
la [scheda della demo](https://www.luigimicco.altervista.org/download/vbf24_demo/)
per ottenere un URL con il parametro `refresh` valido e verificare
poi l'hash del pacchetto.

Il generatore viene eseguito in jsdom, con le risorse esterne disabilitate
e la data fissata al 24 novembre 2026, ora di Roma. Il commit e il sorgente
coincidono byte per byte con la pagina acquisita. Si usa la funzione demo
originale per i quattro PDF e la funzione di export del generatore per
i tre file F24A0. La demo senza coordinate blocca l'export dei saldi
positivi. Per produrre i byte in laboratorio si imposta un IBAN artificiale
con ABI e CAB a zero. Nel caso cumulativo E la configurazione della
convenzione è un flag locale di collaudo. Il PDF misto aggiunge una riga
regionale e imposta dati sintetici per esercitare anagrafica PF,
identificativo operazione e flag locali. Gli export e i PDF rimangono
nella directory di collaudo.

## Valori attesi dei PDF

Valori rilevati con `pdfinfo`, `pdftotext -layout`, `pdfimages -list`
e rendering Poppler. I righi seguenti riportano gli importi in centesimi.
Una cella vuota resta assente. I totali di rigo e di sezione sono stati
confrontati con quelli stampati o con la guida del produttore.

| File nel manifest | Righi e valori attesi | Esito per F24Q |
|---|---|---|
| `bnl_s` p. 1 | ER 1989 e 8901, anno 2011, debiti 149 e 584, saldo 733. Il modello cartaceo mostra H501 nella colonna ente per entrambi, assente nelle schermate ER. | Caso negativo per conversione senza perdita. Modello raster e differenza tra le due rappresentazioni. |
| `bnl_s` pp. 2–3 | EL 3944, H501, 0102, 2013, un immobile, debito e saldo 10000. RG 3801, regione 12, 0101, 2011, debito e saldo 5527. | Moduli raster. Riferimento di lettura manuale. |
| `bnl_e` pp. 1–2 | ER 4001, 0101, 2023, debito e saldo 35000. Nel secondo esempio RG 3801, regione 16, 0101, 2023, debito 5527. EL 3918, H501 e L182, anno 2023, acconto per entrambi, 2 e 1 immobili, debiti 8200 e 8500. Saldi EL 16700 e generale 22227. | Dati nei riquadri raster, guide e schermate sulla stessa pagina. Test di rifiuto del layout. |
| `fatt` pp. 1–3 | ER 6033, 2026, debito, totale e saldo 14643 in tutte le copie. Oltre all'anno del rigo il PDF stampa `2026` accanto alla casella dell'anno non solare, prevista come flag. Data di versamento vuota. | Caso parziale. Il contratto F24Q v1 non rappresenta il valore nell'intestazione. Nessuna interpretazione automatica di quella casella. |
| `sella` pp. 4–5 | Esempio EL 3912, B056, acconto, un immobile, 0101, 2012, debito e saldo 15000 nelle schermate semplificato e ordinario/Accise. La guida indica la detrazione come obbligatoria per il caso e la schermata la lascia vuota. | Caso parziale. Guida con schermate senza una delega completa. |
| `ven_imu`, `ven_tasi` | EL L736. IMU ravv. e acconto, 3918 e 3919, 2012, un immobile per rigo, 100600 ciascuno, totale 201200. TASI ravv. e acconto, 3961, 2014, un immobile, 100600. | Raster, riferimenti manuali. Gli importi concordano con la [guida del Comune](https://www.comune.venezia.it/it/node/3781). |
| `veritas` | EL 3955, L736, 0101, 2013, debito e saldo 3089. Identificativo operazione stampato. Data di versamento e più campi anagrafici vuoti. | Caso parziale e raster per i dati. Gli avvisi digitali ricoprono aree del modello. |
| `genzano` | Modello senza delega compilata. 132 terminali AcroForm, fra cui 11 combo box e 3 pulsanti, con default e seconda pagina di istruzioni. | Riconosciuto come AcroForm. Mancano valori per una delega. Tipi e controlli richiedono una mappa compatibile. |
| `iren`, `sei` | Facsimili TARI con righi di esempio vuoti o coperti da callout. Il modulo editabile di SEI ha 144 terminali senza valori fiscali compilati. | Casi parziali. Riferimenti al barcode sotto. |
| `mida` | Specifica di importazione in una pagina. | Rifiutato come delega PDF. |

Il PDF FattureNet è dichiarato dimostrativo dal produttore. Il suo
sfondo contiene un'immagine, ma i valori fiscali ispezionati sono testo
digitale. [Esempi FattureNet](https://fatturenet.it/esempi-documenti.php)

| PDF Tax Automation Lab, valori in centesimi | Atteso |
|---|---|
| `tal-demo-0.pdf` | ER 1040 da 550000 con 0011 e anno 2026, ER 6099 a credito da 200000 e anno 2025. Saldo 350000. |
| `tal-demo-1.pdf` | ER 1001 da 1248055, INPS DM10 da 2814000. Saldo 4062055. Rifiuto per il rigo INPS fuori dal modello v1. |
| `tal-demo-2.pdf` | ER 1001 da 901240, 0011, 2026. Saldo 901240. |
| `tal-demo-3.pdf` | EL 3918 da 340000, H501, acconto, tre immobili, 2026. Saldo 340000. |
| `tal-mixed.pdf` | ER 1001 da 901240, RG 3802 da 3742 con regione 01 e rateazione 0101, EL 3918 da 340000 con quattro flag. Identificativo `000000000000000032`. Saldo 1244982. |

I riferimenti vengono dalla demo e dallo scenario di collaudo, dal testo
estratto e dal confronto visivo delle pagine. La data stampata è il
16 dicembre 2026. `ExternalCorpusTest` asserisce questi dati con valori
attesi espliciti e usa i documenti scaricati per verificare i rifiuti.

## Confini del profilo PDF piatto

`pdf-f24` identifica le tre copie A4 di Tax Automation Lab F24 1.0.1
attraverso i loro sfondi con hash verificati e la struttura dei comandi
grafici. Estrae il testo ASCII da caselle note con posizioni in punti.
Controlla ogni cifra dei campi a caselle, i centesimi, i saldi di sezione,
il saldo finale stampato e l'identità dei dati tra le copie. L'anagrafica
prevede sia persone fisiche sia giuridiche. Sono importati domicilio, data,
identificativo operazione ed ER/RG/EL nei campi coperti. Il profilo rifiuta
campi residui, date senza le cifre previste, caselle duplicate, sovrapposizioni
grafiche, importi incompleti, copie discordanti, AcroForm, scansioni e layout
diversi. Restano fuori le sezioni previdenziali, la detrazione EL
aggregata, IBAN e altri campi privi di mappatura verificata. Se il generatore
lascia il saldo zero non stampato, il PDF resta incompleto per questo
profilo.

## Confronto F24A0 e CBI

Il riferimento è il provvedimento AdE 2015/33665. Nei tre export TAL
i record sono ASCII stampabile da 1898 byte più CRLF (trailer
`A 0D 0A`). Si confermano A 16–20 per il codice fornitura e A 522–527
per i contatori, M/V 18–25 per il progressivo del gruppo, V 90 per il
modello A e Z 16–33 per i contatori V/M.

| Export TAL | Record e progressivi | Controlli degli importi |
|---|---|---|
| `tal-direct-0.txt` | AMVVZ, A 525 = 001, un M e due V con progressivo 1 | M 1873 = 44.120,55. V 133 e 206 per 550000 a debito e 200000 a credito del primo V. V 499–506 del secondo V per sede 1234 e DM10. V 767 per 2814000 a debito INPS. |
| `tal-direct-1.txt` | AMVVZ, A 525 = 001, un M e due V con progressivo 1 | M 1873 = 12.412,40. V 105–147 per 1001 con 0011, 2026 e 901240. V 1053–1105 per H501, tre immobili, acconto e 340000. |
| `tal-inter.txt` | AMVVMVVZ, A 440 = E, A 525 = 002. M/V progressivi 1 e 2, Z quattro V e due M | Riprende i due gruppi e gli stessi saldi V. M 1768/1770 per tipo e CF del titolare. |

Il confronto integrale del file diretto BETA con l'export F24Q ottenuto
dagli stessi dati attesi rileva soltanto spazi in TAL al posto degli
zeri F24Q, nelle posizioni A 84–91 e 211–215, M 93, 110, 156–163,
248–252 e 482–489. Gli allegati 1 e 2 specificano questi campi come
NU (record A, data di nascita PF e CAP PF, record M, flag e tipo
versante, data e CAP del versante e data di nascita del contribuente).
Il primo rifiuto di F24Q è A 84 in tutti e tre gli export. Il modulo
AdE 7.4.6 conferma per A 84 e A 211 l'errore di formato numerico e
interrompe l'elaborazione prima dei record M/V.
La sezione INPS osservabile nei byte del gruppo ALFA è fuori dal
modello F24Q, secondo le tabelle del record V 499–812. I test
confrontano le posizioni sul campione originale. Il lettore mantiene
il rifiuto dei file non conformi, senza sostituzione dei filler.
[Esiti del modulo ufficiale](official-validation.md)

Il test di import CBI distingue i file TAL da `cbi-f24-f4-2015`.
CBI-F24-001 6.15, § 7.1, specifica record logici da 120 caratteri
e tipo `F4` a posizioni 2–3 della testata, con coda `EF`.
I file TAL riportano `A` a 1 e `F24A0` a 16–20. Il rifiuto è
atteso. La demo pubblica vbF24 produce tracciati AdE secondo
l'autore. Lo ZIP acquisito contiene un eseguibile Windows a 32 bit,
un archivio `f24.dat` e directory di output vuote. Wine in isolamento
si ferma all'inizializzazione del socket e alla directory runtime
in sola lettura. Nessun export vbF24 è disponibile.
CbiXtractor pubblica un video e una richiesta demo commerciale,
senza un file F4 o un eseguibile di prova F24 nel download pubblico.
La prova positiva con un F4 prodotto da terzi resta aperta.
[vbF24](https://www.luigimicco.altervista.org/vbf24/)
· [Download CBIService](https://www.cbiservice.com/download.php)
· [Specifiche storiche CBI](https://babons.it/wp-content/uploads/CBI-F24.pdf)

## Mida4 e barcode F24

Mida4 2.03 del 31 marzo 2016 definisce 15 campi a lunghezza variabile,
virgola ASCII come separatore, punto per i decimali e CRLF fra i record.
La sezione è numerica al campo 3, il segno e la modalità di utilizzo del
credito sono ai campi 2 e 9. Il tributo o la causale sono al 5,
anno o periodo al 7, ente all'8, importo al 10, rateazione all'11,
scadenza al 12, coobbligato ai 13–14 e accodamento al 15.
L'importazione dipende dallo stato in `Versamenti / Modelli liberi`.
La data del primo record per CF è significativa per una nuova delega,
e l'utilizzo del credito interagisce con l'archivio crediti Mida4.
Con il solo documento di specifica, senza un esempio eseguito sul
gestionale, tali regole restano documentate.
[Specifica Mida4](https://specifiche.mida4.it/SpecificheImportazione_F24_da_file_di_testo_v_02_03.pdf)

Le guide Iren (pp. 8–9) e SEI Toscana (pp. 3–4) chiamano `G` il barcode
del modello semplificato TARI e lo associano al pagamento presso punti
abilitati. Sul facsimile Iren si leggono stringhe numeriche con delimitatori
angolari, mentre nell'area corrispondente di SEI il contenuto è assente.
I rendering delle pagine indicate non mostrano barre leggibili al
riferimento G. La simbologia, la struttura del contenuto, l'emittente
e le regole di accettazione restano indeterminati. Il precedente riguarda
la presenza del riferimento al barcode nelle guide, quindi non consente
una mappatura F24Q.

## Verifiche ancora aperte

- Desktop Telematico grafico, bloccato dalla verifica TLS su due mirror.
  L'indice AdE dichiara 7.4.7 e il JAR ufficiale ricevuto esegue 7.4.6.
- Controlli formali sull'intero profilo F24A0, incluse forniture E prodotte
  da F24Q e altri casi fiscali del tracciato corrente.
- Export vbF24, F4 indipendente e accettazione da parte di un istituto.
- Importazione FattureNet con un campione privo di campi ambigui, altri
  layout digitali, PDF con coordinate o campi extra, scansioni e OCR.
- Interoperabilità Mida4 e decodifica del barcode con dati dimostrativi
  verificati e una specifica del produttore.
