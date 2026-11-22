# F24Q

Protocollo sperimentale e CLI Java per codificare offline una delega F24
semplificata in un solo QR. Questa versione candidata legge e scrive
`F24Q1:`, PNG con QR e PDF dimostrativi. La conversione in formati di
versamento è in attesa delle verifiche per ciascun tracciato ufficiale.

## Avvio

Servono JDK 17 o successivo e Maven. Il primo build scarica le dipendenze.
Il JAR risultante funziona offline.

```bash
mvn package
JAR=target/f24q-1.0.0-rc.1.jar
java -jar "$JAR" formats
java -jar "$JAR" convert json examples/f24-semplificato.json qr-png f24.png
java -jar "$JAR" convert qr-png f24.png pdf-demo f24-demo.pdf
java -jar "$JAR" convert pdf-demo f24-demo.pdf qr-text acquisito.txt
java -jar "$JAR" convert qr-text acquisito.txt json recuperato.json
```

`json` contiene i dati del progetto. `pdf-demo` compila entrambe le copie
dell'esemplare AdE e stampa il QR sul retro. In lettura recupera il QR del
retro. Per una scansione telefonica, salva il testo esatto del QR in un file
e usa `qr-text`, conservando eventuali spazi finali. La CLI rifiuta di
sovrascrivere un file esistente.

Per leggere una stringa storica del collaudo SX:

```bash
java -jar "$JAR" inspect-sx captured_duplex.txt collaudo-sx.json
```

## Specifica e stato

- [Specifica candidata F24Q v1](docs/protocol.md)
- [Requisiti di interoperabilità](docs/decisions.md)
- [Fonti e compatibilità](docs/sources.md)
- [Verifiche e prove di stampa](docs/validation.md)

Il progetto opera su file locali. L'output PDF è dimostrativo e identificato
come non pagabile. Nessun comando esegue trasmissioni o versamenti.
