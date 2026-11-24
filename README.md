# F24Q

CLI Java 17 e dimostratore web per lavorare offline su deleghe F24
semplificate. F24Q converte QR v1, JSON, XML e PDF con il motore Java.
La rc.4 aggiunge il lettore e compilatore per smartphone, l'importazione
del semplificato statico nel profilo verificato e verifiche AdE più
rigorose. I profili F24A0 e CBI restano storici e sperimentali.

## Avvio

Servono Java 17 o successivo e Maven. Il primo build scarica le dipendenze.
Il JAR risultante funziona offline.

```bash
mvn package
JAR=target/f24q-1.0.0-rc.4.jar
java -jar "$JAR" formats
java -jar "$JAR" convert json examples/f24a0-contribuente.json qr-text prova-qr.txt
java -jar "$JAR" convert qr-text prova-qr.txt f24a0-contribuente-2015 prova.f24
java -jar "$JAR" convert f24a0-contribuente-2015 prova.f24 qr-png ritorno.png
```

Avvia il dimostratore web in locale.

```bash
python3 -m http.server 8000 --bind 127.0.0.1 --directory web
```

Apri `http://localhost:8000/`. Per telefono, prove AdE e kit di stampa
segui la [guida rc.4](docs/rc4.md).

## Documentazione

- [rc.3, API e schemi](docs/rc3.md)
- [Guida con esempi, forniture multiple e PDF](docs/user-guide.md)
- [Specifica candidata F24Q v1](docs/protocol.md)
- [Matrice di interoperabilità](docs/interoperability-matrix.md)
- [Corpus esterno e riproduzione del collaudo](docs/external-corpus.md)
- [Registro delle specifiche](docs/format-specifications.md)
- [Corrispondenza dei campi e limiti](docs/field-mapping.md)
- [Procedura di convalida ufficiale](docs/official-validation.md)
- [Verifiche e prove di stampa](docs/validation.md)
