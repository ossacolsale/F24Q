# Matrice di interoperabilità

Stato della verifica dei formati pubblici al 29 novembre 2026. Le conversioni operano offline. La CLI e la facciata Java condividono gli ID della matrice. Il modulo JavaScript espone il testo QR e il modello JSON. Per i PDF conta il profilo esatto. [Guida all’SDK](integration-guide.md)

## Protocollo nativo

| ID CLI | Direzione | Versione / stato | Campi e dati aggiuntivi |
|---|---|---|---|
| `qr-text`, `qr-png` | Entrambe | F24Q2 in generazione, F24Q1 e F24Q2 in lettura | Una delega per simbolo, nessun dato di addebito. [Wire F24Q2](wire-v2.md) |

## Conversioni verificate

| ID CLI | Direzione | Versione / stato | Campi e dati aggiuntivi |
|---|---|---|---|
| `json`, `json-batch` | Entrambe | Modello dati v1, testato localmente | Modello completo. L'array è un contenitore locale di deleghe. |
| `xml` | Entrambe | Modello dati v1, XSD e validatore applicativo | Stesso modello del JSON, namespace dedicato. |
| `pdf-demo` | Entrambe | PDF dimostrativo, testato localmente | Il QR conserva il modello dati F24Q. Il fronte è confrontato con la ricostruzione dal QR. |
| `pdf-semplificato` | Entrambe | Fondo statico AdE identificato per SHA-256, collaudo locale | Una pagina A4, due copie concordanti, livello testuale controllato. Fondo fornito dall’utente. L’export rifiuta perdite di campi, flag espliciti non distinguibili e valori fuori dalle caselle. [Esempio e limiti](user-guide.md#convertire-il-pdf-semplificato-statico-in-entrambe-le-direzioni) |

## Import da profili PDF

| ID CLI | Direzione | Versione / stato | Campi e dati aggiuntivi |
|---|---|---|---|
| `pdf-acroform` | Import | Profilo mappa F24Q, testato localmente | Mappatura predefinita del semplificato Genzano. Gli altri layout richiedono una mappa esplicita e valori visuali verificabili. Risultato e avvisi disponibili in JSON. |
| `pdf-f24` | Import | Tax Automation Lab F24 1.0.1, quattro PDF importabili | F24 ordinario digitale con tre copie concordanti, ER/RG/EL, anagrafica, domicilio, data, righi e totali. Limiti nel [corpus](external-corpus.md). |

## Tracciati storici sperimentali

| ID CLI | Direzione | Versione / stato | Campi e dati aggiuntivi |
|---|---|---|---|
| `f24a0-contribuente-2015` | Entrambe | 2015 allegato 1, storico. Golden e A196 positivi con AdE 7.4.8 | Modello A, ER/RG/EL, un M con uno o più V, data e anagrafica. Export Tax Automation Lab rifiutato per campi numerici a spazi. |
| `f24a0-intermediario-2015` | Entrambe | 2015 allegato 2, storico. Y cumulativo ed E a saldo zero positivi con AdE 7.4.8 | Modello A, ER/RG/EL, gruppi M/V. Per E a saldo positivo servono coordinate locali e un campione sintetico verificato. Export cumulativo E di Tax Automation Lab rifiutato per campi numerici a spazi. |
| `f24ep-zero-2016` | Entrambe | Modello D v. 2016. Campione indipendente e varianti positivi con AdE F24EP 2.1.4 | Ente in proprio, saldo zero, IMU/TARI e crediti selezionati, anche cumulativi. Contesto separato per recapito e gruppi. [Codici, contratto e prova](f24ep.md) |
| `cbi-f24-f4-2015` | Entrambe | CBI-F24-001 6.15, storico. Test locali | F4/EF, ER/RG/EL, saldo positivo, progressivi e coordinate separati. Servono un campione indipendente ER/RG/EL e le tabelle di formalizzazione. |
| `inspect-cbi` | Ispezione | CBI-F24-001 6.15 §7.1. Fixture sintetiche e campione indipendente Accise | Analisi strutturale, saldi e codifica posizionale Accise. Campione riconosciuto con saldo 50-01 invalido. [Rapporto](cbi-ispezione.md) |

## Formati e canali fuori perimetro

| ID CLI | Direzione | Versione / stato | Campi e dati aggiuntivi |
|---|---|---|---|
| `f24a0-contribuente`, `f24a0-intermediario`, `cbi-f24` | Nessuna | Bloccati per il canale corrente | Specifiche/controlli correnti da verificare. |
| `sister-xml`, `f24-accise`, `f24-elide`, `f24-web` | Nessuna | Bloccati | Requisiti mancanti nel [registro](format-specifications.md). |
| `f24ep` generale | Nessuna | Bloccato | Il profilo limitato `f24ep-zero-2016` ha un ID dedicato. |
| Mida4 2.03, barcode Iren e SEI Toscana | Nessuna | Documentati | Formato proprietario dipendente dal gestionale e riferimenti al barcode in guide TARI. [Analisi](external-corpus.md) |

## Integrazioni future

Il perimetro del pilota offline comprende QR, JSON, XML F24Q, il PDF semplificato statico verificato e i profili F24A0 2015. I riscontri del validatore AdE 7.4.8 documentano quattro campioni dei profili storici. Per SISTER sono disponibili istruzioni pubbliche. L’interoperabilità XML con SISTER resta da dimostrare.

Su decisione del maintainer, lo sviluppo di CBI, F24EP, ELIDE e Accise è congelato. I profili storici sperimentali già disponibili restano utilizzabili per riprodurre le prove. Per un nuovo adapter o l’abilitazione di una revisione corrente servono un contratto pubblico verificabile, equivalenza dei dati fiscali e riscontri indipendenti applicabili. [Registro dei formati](format-specifications.md) · [Manuale storico](profili-storici.md) · [Esiti AdE](official-validation.md)

## Come interpretare un esito

| Livello | Evidenza |
|---|---|
| Integrità | Il CRC coincide con quello dei byte letti. |
| Conformità F24Q | Prefisso, stream, struttura, campi e limiti sono validi per la versione wire dichiarata. |
| Correttezza aritmetica | Il saldo coincide con debiti meno crediti. |
| Controllo fiscale formale | Esito limitato alle regole verificate localmente o al campione e alla versione del validatore ministeriale documentati. |
| Ammissibilità del canale | Dipende dalla disciplina applicabile alla delega e alla data del versamento. |
| Autenticità | Richiede un riscontro indipendente sul mittente. |
| Accettazione del pagamento | Richiede l’esito del soggetto ricevente. Il progetto non esegue versamenti. |

## Quadro dei canali al 26 novembre 2026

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
