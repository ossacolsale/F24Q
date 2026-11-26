# F24Q

CLI Java 17 e dimostratore web per lavorare offline su deleghe F24
semplificate. F24Q converte QR v1, JSON, XML e PDF con il motore Java.
La rc.5 migliora l'acquisizione da smartphone e aggiunge l'ispezione CBI
F4/EF, inclusi i righi Accise. I profili F24A0 e CBI restano storici e
sperimentali. Il QR v1 rappresenta il F24 semplificato.

## Avvio

Servono Java 17 o successivo e Maven. Il primo build scarica le dipendenze.
Il JAR risultante funziona offline.

```bash
mvn package
JAR=target/f24q-1.0.0-rc.5.jar
java -jar "$JAR" formats
java -jar "$JAR" convert json examples/f24a0-contribuente.json qr-text prova-qr.txt
java -jar "$JAR" convert qr-text prova-qr.txt f24a0-contribuente-2015 prova.f24
java -jar "$JAR" convert f24a0-contribuente-2015 prova.f24 qr-png ritorno.png
```

Avvia il dimostratore HTTPS con Python 3.14. Per impostazione predefinita
ascolta su `127.0.0.1:8443` e usa la coppia TLS già disponibile in
`${XDG_CONFIG_HOME:-$HOME/.config}/f24q/tls/`.

```bash
python3 scripts/serve-web.py
```

Per il telefono, indica esplicitamente l'IP LAN del computer e apri dal
telefono l'indirizzo HTTPS corrispondente. Il certificato deve essere già
attendibile sul telefono e includere quell'IP nel SAN. Puoi impostare i
percorsi esterni con `--cert` e `--key`.

```bash
python3 scripts/serve-web.py --bind 192.168.1.10 --port 8443
```

Se la coppia è ancora nella cartella del progetto, trasferiscila
senza sovrascrivere i file già presenti. Su Linux, dalla radice del repo:

```bash
tls="${XDG_CONFIG_HOME:-$HOME/.config}/f24q/tls"
install -d -m 700 -- "$tls"
chmod 700 -- "$tls"
chmod 600 -- key.pem
mv -n -- cert.pem key.pem "$tls/"
```

## Documentazione

- [rc.3, API e schemi](docs/rc3.md)
- [Collaudo, lettura da telefono e kit rc.5](docs/rc5.md)
- [Ispezione CBI e lettura Accise](docs/cbi-ispezione.md)
- [Guida con esempi, forniture multiple e PDF](docs/user-guide.md)
- [Specifica candidata F24Q v1](docs/protocol.md)
- [Matrice di interoperabilità](docs/interoperability-matrix.md)
- [Corpus esterno e riproduzione del collaudo](docs/external-corpus.md)
- [Registro delle specifiche](docs/format-specifications.md)
- [Corrispondenza dei campi e limiti](docs/field-mapping.md)
- [Procedura di convalida ufficiale](docs/official-validation.md)
- [Verifiche e prove di stampa](docs/validation.md)
