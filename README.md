# F24Q

CLI Java 17 offline per convertire le deleghe F24 semplificate tra QR, JSON
e PDF dimostrativi. La versione `1.0.0-rc.2` aggiunge profili bidirezionali
**storici e sperimentali** F24A0 2015 e CBI F4 6.15, e l'import di AcroForm
con una mappa esplicita. Il protocollo QR F24Q v1 conserva i vettori esistenti.

I profili telematici hanno test locali. La convalida con Desktop Telematico
e con gli istituti resta aperta. F24Q lavora su file locali e il PDF demo
riporta la dicitura di non pagabilità.

## Avvio

Servono Java 17 o successivo e Maven. Il primo build scarica le dipendenze.
Il JAR risultante funziona offline.

```bash
mvn package
JAR=target/f24q-1.0.0-rc.2.jar
java -jar "$JAR" formats
java -jar "$JAR" convert json examples/f24a0-contribuente.json qr-text prova-qr.txt
java -jar "$JAR" convert qr-text prova-qr.txt f24a0-contribuente-2015 prova.f24
java -jar "$JAR" convert f24a0-contribuente-2015 prova.f24 qr-png ritorno.png
```

## Documentazione

- [Guida con esempi, forniture multiple e PDF](docs/user-guide.md)
- [Specifica candidata F24Q v1](docs/protocol.md)
- [Matrice di interoperabilità](docs/interoperability-matrix.md)
- [Registro delle specifiche](docs/format-specifications.md)
- [Corrispondenza dei campi e limiti](docs/field-mapping.md)
- [Procedura di convalida ufficiale](docs/official-validation.md)
- [Verifiche e prove di stampa](docs/validation.md)
