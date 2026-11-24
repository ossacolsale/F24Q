# F24Q

CLI Java 17 offline per convertire le deleghe F24 semplificate tra QR, JSON
XML e PDF dimostrativi. La versione `1.0.0-rc.3` include batch, API Java,
importazione del semplificato editabile Genzano e collaudo automatico AdE.
Il QR conserva il protocollo candidato v1. I profili F24A0 e CBI rimangono
storici e sperimentali. Gli esiti AdE riguardano i singoli campioni.

## Avvio

Servono Java 17 o successivo e Maven. Il primo build scarica le dipendenze.
Il JAR risultante funziona offline.

```bash
mvn package
JAR=target/f24q-1.0.0-rc.3.jar
java -jar "$JAR" formats
java -jar "$JAR" convert json examples/f24a0-contribuente.json qr-text prova-qr.txt
java -jar "$JAR" convert qr-text prova-qr.txt f24a0-contribuente-2015 prova.f24
java -jar "$JAR" convert f24a0-contribuente-2015 prova.f24 qr-png ritorno.png
```

## Documentazione

- [rc.3, API, schemi, collaudo e stampa](docs/rc3.md)
- [Guida con esempi, forniture multiple e PDF](docs/user-guide.md)
- [Specifica candidata F24Q v1](docs/protocol.md)
- [Matrice di interoperabilità](docs/interoperability-matrix.md)
- [Corpus esterno e riproduzione del collaudo](docs/external-corpus.md)
- [Registro delle specifiche](docs/format-specifications.md)
- [Corrispondenza dei campi e limiti](docs/field-mapping.md)
- [Procedura di convalida ufficiale](docs/official-validation.md)
- [Verifiche e prove di stampa](docs/validation.md)
