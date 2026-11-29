# F24Q · Modello dati e codifica storica v1

Proposta di protocollo di Giancarlo Mangiagli. [Attribuzione e genesi](../AUTHORS.md) · [Citazione](../CITATION.cff)

Il wire raccomandato per nuovi QR è [F24Q2](wire-v2.md). Il modello dati riportato qui si applica a entrambe le versioni. Le sezioni sulla codifica v1 documentano la lettura dei simboli storici.

## Scopo e terminologia

F24Q rappresenta una singola delega F24 semplificata in un QR leggibile offline. Un **produttore** parte dai dati della delega. Un **lettore** restituisce il documento strutturato o un errore. Per F24Q1 il **payload** è il JSON UTF-8. Il **testo QR** comprende prefisso e Base45. Il modello comprende le sezioni Erario (ER), Regioni (RG) ed Enti locali (EL).

## Identificazione e versionamento

Per il wire storico il prefisso ASCII è esattamente `F24Q1:`. Per entrambi i wire la versione interna del documento è l’intero `1`. Una revisione incompatibile richiede un identificatore distinto. Le implementazioni di riferimento leggono F24Q1 e generano F24Q2. Il dizionario dei campi è normativo per entrambi. Per il framing F24Q2 vale la sua specifica. CLI, nomi dei file, layout del PDF dimostrativo e strategie della fotocamera sono scelte delle implementazioni. [Wire F24Q2](wire-v2.md)

## Documento e dizionario dei campi


Tutti i campi elencati sono facoltativi, salvo quelli marcati come
obbligatori. I nomi sono sensibili alle maiuscole. Sono rifiutati campi
sconosciuti, chiavi duplicate e valori `null`. Le stringhe generiche hanno
una lunghezza massima di 1.024 unità UTF-16, devono avere almeno un carattere
diverso da spazio bianco e devono contenere solo scalari Unicode validi,
senza caratteri di controllo ISO. Il lettore preserva la sequenza di caratteri.
Date di calendario valide in formato `AAAA-MM-GG`, con anno da 0001 a 9999.
Gli importi sono interi non negativi da 0 a 9223372036854775807, espressi in
centesimi e scritti in notazione decimale intera JSON, senza frazione o esponente. Il segno di zero non cambia il valore. Per il controllo del testo bianco si considerano U+0020, U+1680, U+2000–2006, U+2008–200A, U+2028–2029, U+205F e U+3000. I controlli ISO esclusi sono U+0000–001F e U+007F–009F.

| Campo | Tipo e vincoli |
|---|---|
| `schemaVersion` (obbligatorio) | Intero `1`. |
| `contribuente` (obbligatorio) | Oggetto. `codiceFiscale` obbligatorio, 16 caratteri ASCII maiuscoli alfanumerici o 11 cifre. `partitaIva` 11 cifre. Testi `nome`, `cognome`, `denominazione`, `comuneNascita`, `provinciaNascita`. `dataNascita` data e `sesso` pari a `M` o `F`. |
| `coobbligato` | Oggetto con entrambi i campi obbligatori. `codiceFiscale` come sopra, `codiceIdentificativo` di due cifre. |
| `codiceUfficio`, `codiceAtto`, `identificativoOperazione` | Stringhe. Ufficio da 1 a 3 caratteri maiuscoli alfanumerici ASCII, atto da 1 a 11 cifre, operazione da 1 a 20 caratteri maiuscoli alfanumerici ASCII. |
| `righe` (obbligatorio) | Array ordinato di 1–10 oggetti riga. |
| `saldoFinaleCentesimi` (obbligatorio) | Importo uguale alla somma dei debiti meno i crediti. |
| `dataVersamento` | Data. |
| `indirizzi` | Oggetto con `sedeLegale`, `domicilioFiscale`, `residenza`. Ogni indirizzo è un oggetto con testi `via`, `civico`, `dettaglio`, `frazione`, `comune`, `provincia`, `cap`, `paese`. |
| `contatti` | Oggetto con testi `email`, `pec`, `telefono`. |
| `provenienza` | Oggetto con testi `tipo`, `attendibilita`, `nota`. |

Oggetto riga:

| Campo | Tipo e vincoli |
|---|---|
| `sezione` (obbligatorio) | Stringa `ER`, `RG` o `EL`. |
| `codiceTributo` (obbligatorio) | Stringa di quattro caratteri maiuscoli alfanumerici ASCII. |
| `codiceEnte` | Stringa da 1 a 4 caratteri maiuscoli alfanumerici ASCII. |
| `annoRiferimento`, `rateazioneMeseRif` | Stringhe di quattro cifre. |
| `ravv`, `immobVariati`, `acconto`, `saldo` | Booleani. |
| `numeroImmobili` | Intero da 0 a 999. |
| `detrazioneCentesimi` | Importo. |
| `debitoCentesimi`, `creditoCentesimi` | Importi. Deve comparire esattamente uno dei due anche quando il valore è zero. |

Identificativi come `0000` restano stringhe. Un campo assente è distinto da
`false` e da zero. L'IBAN è escluso da entrambi i wire. Gli eventuali dati di addebito
richiesti dal canale si acquisiscono separatamente al momento dell'export.


Il codice ente identifica il destinatario territoriale della riga. Ufficio, atto e operazione conservano i riferimenti presenti nella delega. Le caselle `ravv`, `immobVariati`, `acconto` e `saldo` corrispondono rispettivamente a ravvedimento, variazione degli immobili, acconto e saldo. Rateazione/mese e anno si copiano nel formato indicato sul modello. Gli indirizzi e i contatti sono informazioni aggiuntive del contribuente. La provenienza descrive ciò che dichiara il produttore.

## Codifica

1. Validare il documento e serializzare in JSON UTF-8 senza BOM (massimo 32.768 byte). Ordine delle chiavi, escape equivalenti e spaziatura JSON sono liberi. Il riferimento Java ordina le chiavi e usa JSON compatto.
2. Calcolare CRC-32C Castagnoli sui byte **esatti** del JSON. Parametri riflessi, polinomio riflesso `82F63B78`, iniziale e XOR finale `FFFFFFFF`. Su ASCII `123456789` il risultato è `E3069283`. Accodare quattro byte dal più significativo al meno significativo.
3. Comprimere il blocco JSON+CRC con un solo stream zlib (DEFLATE con intestazione e Adler-32), senza dizionario. Livello e compressore sono liberi.
4. Usare l’alfabeto Base45 `0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:`. Per ciascuna coppia di byte porre `n = 256*a+b` ed emettere gli indici `n % 45`, `(n div 45) % 45`, `n div 2025`. Per l’ultimo byte spaiato emettere solo le prime due cifre. Anteporre il prefisso. Rifiutare testi oltre 3.391 caratteri complessivi.

## Decodifica ed errori

1. Controllare lunghezza e prefisso. Un file di testo può terminare con **un solo** LF o CRLF delimitatore. Conservare gli spazi Base45, anche in coda. Nel simbolo sono ammessi solo i caratteri del testo QR.
2. Tradurre ogni terna di indici in `n = d0 + 45*d1 + 2025*d2`, rifiutando valori oltre 65535. Emettere due byte big endian. Un gruppo finale di due indici deve dare al massimo 255. Rifiutare gruppi di un carattere o caratteri fuori alfabeto.
3. Decomprimere con un limite imposto **durante** l’espansione di 32.772 byte. Richiedere la fine esatta dello stream, nessun dizionario, troncamento, residuo o secondo stream.
4. Richiedere almeno un byte JSON oltre ai quattro di CRC. Verificare il CRC sul prefisso binario espanso esclusi gli ultimi quattro byte, poi decodificare UTF-8 in modo rigoroso. Rifiutare BOM, sintassi invalida, chiavi duplicate (anche dopo interpretazione degli escape), valori o dati residui.
5. Validare il documento completo prima di esporlo come delega. Un prefisso ignoto o una versione interna diversa va segnalata come non supportata. Il vecchio prefisso diagnostico `F24QSX:` ha un lettore separato. Un lettore dal vivo può continuare la ricerca dopo un simbolo estraneo.

## Validazione e precisione

Applicare il dizionario a ogni oggetto. Conservare ordine delle righe, valori facoltativi presenti e sequenze Unicode, senza normalizzazione. Calcolare il saldo con un accumulatore esatto anche quando un totale intermedio supera il massimo del singolo importo. La detrazione è un dato della riga, escluso da questo calcolo.

```text
saldo = somma(debitoCentesimi presenti) - somma(creditoCentesimi presenti)
accetta solo se 0 <= saldo <= 9223372036854775807 e saldo == saldoFinaleCentesimi
```

In JavaScript e negli ambienti con numeri IEEE 754, leggere il token decimale prima di qualsiasi conversione a double. Oltre 9.007.199.254.740.991 usare interi esatti, ad esempio BigInt. Serializzare gli importi come numeri interi JSON, senza virgolette.

Il [JSON Schema](../src/main/resources/it/f24q/schema/f24q-v1.schema.json) descrive la struttura. Lo [schema XSD](../src/main/resources/it/f24q/schema/f24q-v1.xsd) descrive la conversione XML, nel namespace `urn:f24q:documento:1`. La radice XML è `f24q`, le righe sono elementi `righe/riga`. Per i campi di testo che contengono scalari non rappresentabili in XML 1.0 (U+FFFE o U+FFFF), codificare il testo UTF-8 in Base64 e aggiungere l’attributo `encoding="base64"`. Omettere gli elementi dei campi assenti. Leggere il risultato con le stesse regole del modello JSON, anche quando un validatore di schema accetta più forme lessicali. Gli schemi da soli lasciano al lettore controlli applicativi: duplicati JSON, forma lessicale dei numeri, date effettive, esclusività debito/credito nell’XML, testi Unicode misurati in unità UTF-16 e saldo. L’XML usa `encoding="base64"` sui testi generici per preservare i valori non rappresentabili in XML 1.0, codificati in UTF-8.

## Simbolo, stampa e riservatezza

Produrre un solo QR Model 2 in modalità alfanumerica con correzione M e quiet zone libera di almeno quattro moduli per lato. Usare moduli quadrati ad alto contrasto, senza loghi sovrapposti. Il kit usa moduli di 0,40 mm e una scala di controllo di 100 mm. Sono scelte di stampa da collaudare sul supporto reale. Collocare l’allegato separatamente dalla modulistica.

QR e CRC rilevano errori di lettura o trasporto. Chi ottiene il QR può leggere o sostituire i dati e ricalcolare il CRC. Verificare provenienza e legittimità attraverso un canale fidato. [Sicurezza](security.md)

## Esempio IMU e vettori di conformità

Il [caso sintetico IMU](../examples/f24-semplificato.json) contiene un rigo EL per il tributo 3918, saldo 123,45 euro. Questi sono gli esatti 668 byte UTF-8 del [vettore indipendente](../src/test/resources/it/f24q/reference-v1.txt), escluso l’a capo tipografico.

```json
{"codiceAtto":"00000000001","codiceUfficio":"001","contribuente":{"codiceFiscale":"AAAAAA00A00A000A","cognome":"SINTETICO","comuneNascita":"LOCALITÀ DI PROVA","dataNascita":"1980-01-02","nome":"ESEMPIO","provinciaNascita":"XX","sesso":"F"},"coobbligato":{"codiceFiscale":"BBBBBB00B00B000B","codiceIdentificativo":"07"},"identificativoOperazione":"001234567890123456","provenienza":{"tipo":"sintetica"},"righe":[{"acconto":false,"annoRiferimento":"2026","codiceEnte":"H501","codiceTributo":"3918","debitoCentesimi":12345,"detrazioneCentesimi":0,"numeroImmobili":1,"rateazioneMeseRif":"0000","saldo":true,"sezione":"EL"}],"saldoFinaleCentesimi":12345,"schemaVersion":1}
```

CRC-32C big endian `C957B144`. Lo stream zlib del vettore occupa 387 byte. Il testo seguente è una sola riga.

```text
F24Q1:NCFI CQVPIUOS626.I74DNWJ1-F4H88 8$1NV12JH25FSXUJUIA*3BWWPNML.AOH07QTSIGRHG89RLEM8STM7O76/PY+S+CORK8$YHS41C18Y87EGL:QMEQ3-1N3.M.76 AG+24XYR0LD6*6MT2%I4I39/8VGHQM$L$JLR$NG6JG IWYQXWKP.8ELAZR3*F4O0K1WOCZJO-F+4MM7SL+D5GO7*G4UTFP4Q8IVGL:+9C8K%*9AQNH 2096L0MHZUHJ7ASG-5LTOO6ABC7W.LC+NAA0JQDNQ/VVSCU9JJ99K.BSKNY845JTI69P55%2E*$H%YPT:7 CBAWKDLQVBDXTTC+JBQ1 TK+EVKDFV+H49S76I1EN4Y5LR2MJ4X0JRCERL9S9QKIK4%1OD1OZA/37GI9ERETV4O8BS8P-5CP.0:SHTBS:FNH87B:B8XL/+KNXS+$OKI8R3Q4GFO$29O2R4ESHEWCB5FS%.K0KLCB6N$BAO1P$5XTG B86NN J1EGLLPE-JDSU2W PQN3H*REUKS5T$EV3IMM QW2V69028O%*L7EKP$Q5KTC%VR$UI:0B51D4
```

Il produttore deve generare un simbolo che un lettore indipendente ricostruisce nello stesso documento (oggetti confrontati per campo, array in ordine). Il lettore deve recuperare integralmente il vettore precedente e il [caso normale a dieci righe](../examples/f24-semplificato-10-qr.txt), gestire il [caso stressogeno](../src/test/resources/it/f24q/stress.json) e rifiutare il [vettore danneggiato](../src/test/resources/it/f24q/invalid-v1.txt). Verificare anche prefisso sconosciuto, Base45 fuori intervallo, stream incompleto o eccessivo, saldo errato e campi sconosciuti. L’uguaglianza dei byte compressi tra produttori diversi non è un criterio di conformità.

## Standard sottostanti

[JSON · RFC 8259](https://www.rfc-editor.org/rfc/rfc8259) · [UTF-8 · RFC 3629](https://www.rfc-editor.org/rfc/rfc3629) · [CRC-32C · RFC 3720, appendice B](https://www.rfc-editor.org/rfc/rfc3720#appendix-B) · [zlib · RFC 1950](https://www.rfc-editor.org/rfc/rfc1950) · [DEFLATE · RFC 1951](https://www.rfc-editor.org/rfc/rfc1951) · [Base45 · RFC 9285](https://www.rfc-editor.org/rfc/rfc9285) · [QR Model 2 · capacità per versione](https://www.qrcode.com/en/about/version.html).
