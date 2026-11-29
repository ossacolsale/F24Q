# F24Q v2 · Codifica del QR

F24Q2 è la rappresentazione raccomandata per generare nuovi QR. Il [modello dati](protocol.md#documento-e-dizionario-dei-campi), il suo `schemaVersion: 1`, JSON, XML e il namespace XML restano riferimenti semantici comuni. La versione del software è indipendente. I lettori di riferimento accettano anche F24Q1, la codifica storica [descritta nella specifica v1](protocol.md).

## Produzione e lettura

1. Validare integralmente il documento secondo il dizionario comune. Per il limite logico di 32.768 byte, contare il JSON compatto in UTF-8 senza BOM e senza spazi di formattazione. Usare gli scalari Unicode direttamente, con escape solo per virgolette e barra inversa nelle stringhe, e gli interi come cifre decimali. L’ordine delle chiavi JSON è ininfluente per il conteggio.
2. Codificare l'oggetto in CBOR deterministico secondo le regole qui sotto, con un massimo di 32.768 byte CBOR.
3. Accodare il CRC-32C Castagnoli sui byte **CBOR esatti**, in quattro byte big endian. I parametri sono quelli della [specifica v1](protocol.md#codifica), compreso il vettore di controllo `123456789 → E3069283`.
4. Comprimere CBOR e CRC in un solo stream zlib secondo RFC 1950, senza dizionario. Il produttore può scegliere il livello o un altro compressore che emetta uno stream zlib conforme.
5. Codificare lo stream con Base45 RFC 9285 e anteporre il prefisso ASCII `F24Q2:`. Il testo completo occupa al massimo 3.391 caratteri. Il QR Model 2 utilizza un segmento alfanumerico, correzione M e quiet zone di almeno quattro moduli su ogni lato.

In lettura, conservare ogni spazio di Base45. Un file può terminare con un solo LF o CRLF. Validare prefisso e Base45, poi decomprimere con un limite imposto durante la lettura di 32.772 byte inclusi i quattro byte di CRC. Rifiutare troncamenti, dizionari, dati residui, stream concatenati e checksum incoerenti. Verificare il CRC prima di analizzare il CBOR. Accettare un solo oggetto completo, validarlo contro il modello e ricontrollare il limite JSON compatto prima di restituirlo. Il CRC rileva alterazioni accidentali e la provenienza richiede una verifica separata. [CBOR RFC 8949](https://www.rfc-editor.org/rfc/rfc8949.html#section-4.2) · [zlib RFC 1950](https://www.rfc-editor.org/rfc/rfc1950) · [Base45 RFC 9285](https://www.rfc-editor.org/rfc/rfc9285.html)

La selezione della maschera segue QR Model 2. Il lettore ottico è a scelta dell'integratore. L'interfaccia tra lettore e decoder F24Q è il testo alfanumerico integrale descritto sopra.

## Sottoinsieme CBOR

Sono ammessi interi senza segno da zero a `9223372036854775807`, testo UTF-8 rigoroso, array, mappe e i primitivi booleani `false` e `true`. Tutte le lunghezze sono definite e le intestazioni usano la codifica più corta. Le chiavi delle mappe sono gli interi globali della tabella, in ordine numerico crescente. Duplicati, chiavi sconosciute, tag, byte string, numeri in virgola mobile, interi negativi, null e tipi semplici diversi dai booleani sono rifiutati. Il parser limita l'annidamento a otto e gli array a dieci elementi. La struttura del modello limita i campi ammessi nelle singole mappe.

Il campo `sezione` usa `0=ER`, `1=RG`, `2=EL`. Gli altri identificativi testuali sono stringhe e conservano gli zeri iniziali. Le stringhe preservano la sequenza Unicode. L'assenza si codifica omettendo la chiave. Il valore zero e il booleano `false` hanno ciascuno la propria rappresentazione.

| ID e campo | ID e campo | ID e campo | ID e campo |
|---|---|---|---|
| 0 · `acconto` | 1 · `annoRiferimento` | 2 · `attendibilita` | 3 · `cap` |
| 4 · `civico` | 5 · `codiceAtto` | 6 · `codiceEnte` | 7 · `codiceFiscale` |
| 8 · `codiceIdentificativo` | 9 · `codiceTributo` | 10 · `codiceUfficio` | 11 · `cognome` |
| 12 · `comune` | 13 · `comuneNascita` | 14 · `contatti` | 15 · `contribuente` |
| 16 · `coobbligato` | 17 · `creditoCentesimi` | 18 · `dataNascita` | 19 · `dataVersamento` |
| 20 · `debitoCentesimi` | 21 · `denominazione` | 22 · `detrazioneCentesimi` | 23 · `dettaglio` |
| 24 · `domicilioFiscale` | 25 · `email` | 26 · `frazione` | 27 · `identificativoOperazione` |
| 28 · `immobVariati` | 29 · `indirizzi` | 30 · `nome` | 31 · `nota` |
| 32 · `numeroImmobili` | 33 · `paese` | 34 · `partitaIva` | 35 · `pec` |
| 36 · `provenienza` | 37 · `provincia` | 38 · `provinciaNascita` | 39 · `rateazioneMeseRif` |
| 40 · `ravv` | 41 · `residenza` | 42 · `righe` | 43 · `saldo` |
| 44 · `saldoFinaleCentesimi` | 45 · `schemaVersion` | 46 · `sedeLegale` | 47 · `sesso` |
| 48 · `sezione` | 49 · `telefono` | 50 · `tipo` | 51 · `via` |

Gli identificativi restano fissi per F24Q2. Una modifica incompatibile, inclusa l'introduzione di chiavi che i lettori F24Q2 rifiuterebbero, richiede una nuova versione wire.

## Vettori

- [Testo F24Q2 indipendente](../src/test/resources/it/f24q/reference-v2.txt) e [JSON atteso](../examples/f24-semplificato.json).
- [Caso denso](../src/test/resources/it/f24q/reference-v2-stress.txt) e [JSON atteso](../src/test/resources/it/f24q/stress.json).
- [Importi esatti](../src/test/resources/it/f24q/reference-v2-exact.txt) e [JSON atteso](../src/test/resources/it/f24q/exact-v2.json).
- [Vettore Unicode ad alta occupazione](../src/test/resources/it/f24q/reference-v2-unicode.txt) e [costruzione del JSON atteso](../sdk/conformance/README.md).
- [Vettore storico F24Q1](../src/test/resources/it/f24q/reference-v1.txt).

I tre vettori classici F24Q2 sono stati prodotti indipendentemente con cbor2, CRC-32C e zlib di Python. Il vettore Unicode è stato prodotto in Node.js per il confronto con Java. La compressione può cambiare i byte del testo pur lasciando identico il documento. [Studio e motivazioni](wire-optimization-study.md)

Le indicazioni per la stampa e le tecniche di campionamento del dimostratore sono documentate nelle [prove di acquisizione](acquisizione-ottica.md).
