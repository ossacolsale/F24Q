# Ispezione CBI F4/EF

```bash
java -jar "$JAR" inspect-cbi fornitura.txt
java -jar "$JAR" inspect-cbi fornitura.txt --fiscal > rapporto-locale.json
```

Il comando restituisce JSON. Il codice di uscita 0 indica un contenitore
riconosciuto, 3 un contenitore o una sequenza irregolare, 2 un errore di
invocazione o lettura. Il rapporto distingue tre esiti:

- `contenitore` controlla record ASCII di 120 byte, sequenza F4, deleghe ed EF,
  conteggi per tipo e sottotipo, record contigui o separati da CRLF uniformi
  e presenza del CRLF finale. Un CRLF finale assente è ammesso in ispezione.
- `specificaStorica` confronta i campi controllati con il §7.1, con intervalli
  inclusivi e numerazione a partire da 1. Un saldo invalido resta `null`.
  L'esito `verifica-parziale` significa che i controlli implementati non hanno
  trovato anomalie. Il rapporto elenca al massimo 10.000 anomalie e indica
  il totale e il numero di quelle omesse. Le tabelle SIA e le verifiche di
  canale restano esterne.
- `modelloV1` identifica le sezioni strutturalmente fuori modello. Per
  ER/RG/EL prova l'adapter storico. In caso di rifiuto restituisce il campo e
  il motivo, anche quando servono regole di formalizzazione prima di valutare
  la rappresentabilità. Il convertitore mantiene i propri vincoli.

Il rapporto predefinito contiene progressivi, importi, sezioni, subtotali e
saldi. Anagrafica e coordinate di addebito restano escluse anche con
`--fiscal`. Quest'ultima opzione espone anche gli identificativi fiscali
Accise, da conservare in locale.

## Posizioni Accise verificate

| Record | Posizioni | Campo |
| --- | --- | --- |
| 40-13 | 4–10, 13–14 | Progressivi di delega e tributo |
| 40-13 | 15–16, 17–18, 19–22 | Ente, provincia, codice tributo |
| 40-13 | 23–36, 37–42 | Identificativo, riferimento mese/anno |
| 40-13 | 43–57, 58–72 | Debito e credito in centesimi. Il credito previsto è zero |
| 40-13 | 73–75, 76–86, 87–90 | Ufficio, atto, rateazione |
| 40-13 | 91–120 | Filler a spazi |
| 40-14 | 13–27, 28–42 | Subtotali a debito e credito |
| 40-14 | 43, 44–58 | Segno P, saldo |
| 40-14 | 59–120 | Filler a spazi |

I valori testuali con `--fiscal` conservano zeri iniziali, larghezze e spazi.
Gli importi sono esposti in centesimi e i relativi campi originali sono
disponibili con la stessa opzione. Le regole del singolo tributo dipendono
dalle tabelle SIA. Per ufficio e atto si controllano anche costanza nella
delega ed esclusione quando il campo omonimo è valorizzato in Erario.
[CBI-F24-001, §§7.1.17–18](https://babons.it/wp-content/uploads/CBI-F24.pdf)

La scheda 2806 mostra la sezione Accise, ente D, provincia e identificativo,
con rateazione, mese e anno vuoti. Il campione usa ente D, riferimento
`000000` e rateazione a spazi. La scheda descrive la compilazione del
modello. La codifica CBI dei riferimenti richiede U/U1.
[Scheda AdE 2806](https://www1.agenziaentrate.gov.it/servizi/codici/ricerca/SezioneAccise.php?CT=2806&Ord=1200&Q1=CONTRIBUENTE+PER+IMPOSTE+PROPRIE&Q2=PER+AUTOLIQUIDAZIONE&Q3=&Q4=)

## Campione cumulativo indipendente

Fornitura prodotta da software indipendente e anonimizzata dall'utente.
Sono pubblicati solo risultati aggregati. Originale e diagnostici
restano locali, con anonimizzazione e diritti di redistribuzione da verificare.

| Evidenza | Riscontro |
| --- | --- |
| ZIP fornito dall'utente | SHA-256 `295110a4c584736672130d1961b5a302bc38af65b0d763dc170cdea012350213` |
| TXT contenuto | SHA-256 `1ea76b6d6235ce4010d3f5787753dea5c8cb5eb9a17a514cfe47e9fcb56b66f1` |
| Struttura | 37.818 byte ASCII, 310 record × 120 byte, 309 CRLF, nessun terminatore dopo EF |
| Conteggi | 1 F4, 26×10, 26×20, 178×40-13, 26×40-14, 26×50-01, 26×50-02, 1 EF |
| Righi e importi | 22 deleghe con 7 righi, 4 con 6. Solo tributo 2806. 174 righi da 10 centesimi e 4 da 20, tutti a debito. 70 centesimi per delega. |
| Totali | Righi e 40-14 concordanti. EF dichiara 26 deleghe, 310 record, 1820 centesimi e zero crediti. |
| Sequenze e campi | Progressivi di delega 1–26, protocolli crescenti, progressivi tributo coerenti, date di pagamento coincidenti e filler a spazi. Testa e coda concordano in mittente, ricevente, creazione, supporto, riferimenti e divisa. |
| Pagamento 50-01 | ABI 13–17 coerente con F4, CAB 18–22 numerico e positivo, conto 23–34 occupato. In 35 c'è una cifra in tutte le deleghe, fuori dal formato CIN quando il campo è valorizzato. I campi IBAN 97–100 sono vuoti. |
| Saldo 50-01 | In 36 c'è `B` in tutti i record. Il saldo 36–50 è illeggibile. Usare 37–51 darebbe 700 centesimi e includerebbe il flag firmatario della specifica storica. |
| Confini successivi | Flag in 51, filler 52–53, titolare 54–69, tipo 70, data 71–78, crediti 79–93, filler 94–95 e tipo codice in 96 coerenti nelle posizioni storiche. Destinatario 50-02 tipo 1, ABI di attestazione costante. |

Le 52 anomalie interessano soltanto le posizioni 35 e 36 di 50-01 nel
perimetro verificato. I confini successivi e la differenza fra 700 e 70
centesimi escludono una correzione automatica tramite traslazione del
saldo. Un'alterazione delle coordinate durante l'anonimizzazione o una
variante del produttore sono ipotesi. Per distinguerle serve una conferma
del produttore sull'offset e sui campi riscritti, oppure un suo esempio
sintetico di confronto. La fornitura è strutturalmente riconoscibile,
storicamente non conforme nei campi indicati e incompatibile con F24Q v1.
Il suo esito bancario è ignoto.
[CBI-F24-001, §§7.1.1–4 e 7.1.21–22](https://babons.it/wp-content/uploads/CBI-F24.pdf)

Per riprodurre l'ispezione localmente con il campione ricevuto, estrarre
soltanto il membro indicato dall'utente in una directory privata,
verificarne lo SHA-256 e passarlo a `inspect-cbi`. I test Git costruiscono
record sintetici indipendenti dagli originali e dall'encoder F24Q.

## Fonti e modello futuro

Il portale CBI riserva gli standard agli utenti registrati, inclusi gli
Interessati. La copia SIA su Yumpu richiede JavaScript e verifica anti-bot.
Le ricerche mirate non hanno prodotto copie verificabili delle appendici
R.1/R.2, S, T e U/U1, né aggiornamenti applicabili. Per un confronto
servono anche l'appendice D per le province, esempi ER/RG/EL con riferimenti
valorizzati e la versione supportata dal canale. Il contatto tecnico
indicato è `standard@cbi-org.eu`.
[Portale CBI](https://www.cbi-org.eu/Selezione-Tipo-Registrazione)
· [Copia SIA storica](https://www.yumpu.com/it/document/view/15712067/rete-interbancaria-versamenti-unificati-equitalia-servizi)

La futura estensione dovrebbe dichiarare la variante del modello e
definire schemi distinti per i righi. L'ordinario estende ER/RG/EL con
INPS (40-03/04), INAIL (40-09/10) e altri enti (40-11/12). I contributi
richiedono sede, causale, matricola o posizione, periodi e campi specifici
dell'ente. Accise richiede identificativo, ente, provincia, riferimento,
rateazione e attribuzione di ufficio/atto al rigo. ELIDE (40-17/18)
richiede tipo e identificativo dell'elemento, riferimento, ufficio/atto e
vincoli distinti di sezione. Identificativi e riferimenti restano stringhe.
La rappresentazione distingue valori assenti, zero e spazi significativi
quando richiesto dai formati di origine.

Un nuovo schema richiede versionamento esplicito, regole di rifiuto in
presenza di perdita di dati, vettori indipendenti e prove di andata e
ritorno per ogni adapter. Il QR v1 resta il nucleo del semplificato.
L'export Accise resta bloccato dalle tabelle e dall'assenza di un caso
conforme verificato.

AdE F24A0 usa per Accise il modello B nel record V, con struttura diversa
fra 1371 e 1792: ufficio e atto di sezione, posizione propria per
rateazione e periodo, soli debiti nei righi Accise. L'adapter F24Q legge
il modello A. Il modulo autonomo è un possibile oracolo per un futuro
profilo AdE B verificato su fornitura sintetica. La sua validazione
riguarderebbe il solo tracciato AdE.
[Provvedimento 2015/33665, allegati 1 e 2, record V](https://www.cgiamestre.com/wp-content/uploads/2015/03/Agenzia-delle-Entrate-Provvedimento-9-marzo-2015-n.-33665.pdf)
· [Avviso AdE sul controllo Accise](https://telematici.agenziaentrate.gov.it/Main/Avviso?id=20171020120307)
