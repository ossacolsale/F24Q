# F24Q 1.0.0-rc.5

La rc.5 consolida il QR v1 e il dimostratore offline. L'ispezione
sperimentale CBI legge anche forniture Accise fuori dal modello v1.
[Istruzioni e riscontri CBI](cbi-ispezione.md)

## Collaudo fisico

L'utente ha acquisito un semplificato da dieci righi e lo stress da dieci
righi su schermo, carta e da fotografia JPEG. Il server HTTPS locale ha
funzionato. Una migliore illuminazione artificiale ha permesso di
superare le difficoltà incontrate nella scansione diretta.

Con `compare json ... json ... --json` e con la riscrittura canonica
`convert json ... json ...`, tutte e quattro le acquisizioni
corrispondono integralmente ai riferimenti del repository. I tre JSON
stress sono anche identici byte per byte fra loro. I saldi ricalcolati
sono 474791 centesimi per il normale e 6043362794827069 per lo stress.
Il controllo fiscale formale del normale passa. Lo stress contiene
un codice fiscale deliberatamente sintetico che il controllo formale
rifiuta. Il collaudo fisico riguarda le quattro acquisizioni completate.
Telefono, browser, numero di tentativi e tasso di riuscita non
sono stati rilevati.

## Lettura sul telefono

La fotocamera preferisce 1920 × 1080 e comincia con un fotogramma
ridotto a un lato massimo di 1050 px. In caso di mancata lettura prova un
ritaglio centrale fino a 1150 px e, periodicamente, l'intera inquadratura
fino a 1800 px. Riusa la tela e distanzia il tentativo più costoso. Per le
immagini parte da 1500 px, poi usa il ritaglio centrale e, sulle immagini
più grandi, arriva a 2100 px. Il riquadro aiuta a centrare il QR.
Torcia, zoom e messa a fuoco continua dipendono dalle capacità esposte
dal browser. **Scatta una foto** apre la cattura nativa sui dispositivi
che la supportano. **Scegli immagine** apre un PNG o JPEG esistente.

Sul banco Firefox 146.0.1 (Playwright 1.58.2), sette scene sintetiche
da 1920 × 1080 hanno usato gli stessi pixel e jsQR per entrambe le
strategie. Il test verifica il testo integrale del QR.

| Scene sintetiche | Limite fotocamera rc.4 / adattivo rc.5 | Limite foto rc.4 / adattivo rc.5 |
| --- | --- | --- |
| Normale integro | sì / sì | sì / sì |
| Stress integro | sì / sì | no / sì |
| Stress ridotto | no / sì | sì / sì |
| Normale ruotato di 8° | no / sì | sì / sì |
| Stress con sfocatura moderata | sì / sì | sì / sì |
| Stress con luce ridotta | sì / sì | sì / sì |
| Stress decentrato | no / sì | sì / sì |
| Totale | 4/7 → 7/7 | 6/7 → 7/7 |

La misura riguarda il campionamento di immagini sintetiche. La nuova
scansione dal vivo, torcia, zoom e autofocus restano da provare sullo
smartphone. La geometria di stampa, la codifica e la compressione v1
seguono i vettori precedenti.

## Canale corrente e controlli

Alla data del 26 novembre 2026, per le deleghe F24 con compensazione
tramite il modello, anche a saldo positivo, dal 1° luglio 2024 si usano
esclusivamente i servizi telematici dell'Agenzia delle Entrate, anche
tramite intermediari abilitati a quei servizi. Una delega con
compensazione e saldo positivo non va presentata sul canale bancario.
Riferimenti: art. 11, comma 2, lett. a), DL 66/2014, come modificato
dall'art. 1, commi 95–96, legge 213/2023, e art. 37, comma 49-bis,
DL 223/2006 per le fattispecie ivi previste. Il Testo unico in materia
di versamenti e riscossione si applica dal 1° gennaio 2027.
[Legge 213/2023](https://www.gazzettaufficiale.it/atto/serie_generale/caricaArticoloDefault/originario?atto.dataPubblicazioneGazzetta=2023-12-30&atto.codiceRedazionale=23G00223&atto.tipoProvvedimento=LEGGE)
· [Circolare AdE 16/E del 28 giugno 2024, §1, copia](https://fiscoeprassi.it/wp-content/uploads/2026/04/AdE-Circolare-16-del-2024.pdf)
· [D.Lgs. 33/2025 e decorrenza](https://www.agenziaentrateriscossione.gov.it/it/Per-saperne-di-piu/ultimi-provvedimenti-normativi-riscossione/decreto-legislativo-n.-33-2025/)

| Verifica | Evidenza richiesta |
| --- | --- |
| Compatibilità tecnica storica | Posizioni, encoding, progressivi e corrispondenza dei dati nella conversione offline |
| Ammissibilità corrente | Tipo di delega, modalità di compensazione e disciplina del canale applicabile alla data del versamento |
| Controllo formale AdE | Esito del campione specifico con versione effettiva del modulo |
| Accettazione effettiva | Riscontro del soggetto che ha ricevuto la fornitura. Fuori dal perimetro sperimentale F24Q. |

## Riproduzione del pacchetto locale

```bash
mvn package
python3 -m unittest discover -s scripts/tests
npm ci --ignore-scripts --prefix web
npm test --prefix web
python3 scripts/assembla-release.py
```

Lo ZIP è in `target/f24q-1.0.0-rc.5.zip`. Il kit con i soli due casi
sintetici è in `output/pdf/f24q-rc.5/`. La CI usa Firefox e non carica
artefatti. Restano aperti il controllo AdE E a saldo positivo con
coordinate dimostrative autorizzate, il riscontro fisico del nuovo
lettore, le tabelle e i campioni CBI descritti sopra. L'esito A196 è in
[Convalida ufficiale](official-validation.md#caso-a196-in-rc5).
