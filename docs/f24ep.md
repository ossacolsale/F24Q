# F24EP a saldo zero · profilo di integrazione

`f24ep-zero-2016` converte offline le forniture del modello D v. 2016 di un ente che versa in proprio. Ogni delega ha saldo zero, due o più righi e al massimo dieci. La fornitura può contenere più gruppi M/V dello stesso ente. Ogni gruppo condivide data e recapito. Il profilo richiede la conferma esplicita `accettaSpecifiche` nel contesto di export. Le coordinate di addebito non fanno parte del profilo. [Specifica F24EP, allegato 2](https://def.finanze.it/DocTribFrontend/getContent.do?id=%7BD0746941-F9E3-48EB-A6E7-FF7F28CAAB50%7D)

| Tipo e tributi | Mappatura in F24Q |
|---|---|
| G, IMU, debiti `350E`–`359E` | Sezione `EL`, codice catastale e anno. Riferimento A codifica acconto/saldo, ravvedimento, variazione e 1–999 immobili. I quattro flag sono espliciti anche quando valgono `false`. |
| 5, TARI o tariffa, debiti `365E`, `368E` | Sezione `EL`, codice catastale, anno e ravvedimento esplicito. Riferimento B contiene rata e numero di rate come due coppie di cifre, più 1–99 immobili. |
| F, crediti `150E`–`152E`, `155E`–`159E`, `166E`–`168E` | Sezione `ER`, anno nel riferimento B. |
| R, crediti `153E`, `160E` | Sezione `RG`, anno nel riferimento B e codice regione testuale di due cifre. |
| S, crediti `154E`, `161E` | Sezione `EL`, anno nel riferimento B e codice catastale. |

I significati dei codici e dei riferimenti dipendono dalle fonti di ciascun tributo. [Risoluzione 53/E · IMU](https://def.finanze.it/DocTribFrontend/getPrassiDetail.do?id=%7BE5734F82-BEB7-4294-B787-9E85738F44EF%7D) · [Risoluzione 33/E · IMU categoria D](https://def.finanze.it/DocTribFrontend/getPrassiDetail.do?id=%7BE3A42B1A-7D6B-49DD-A398-D1F101A1D291%7D) · [Risoluzione 47/E · TARI](https://def.finanze.it/DocTribFrontend/getPrassiDetail.do?id=%7B3187BA53-DA86-4FA0-9284-E060E4513BE6%7D) · [Risoluzione 103/E · crediti](https://def.finanze.it/DocTribFrontend/getPrassiDetail.do?id=%7BEBE0DC24-3A66-4036-B462-27E305812ED1%7D) · [Tabella T0 delle regioni](https://www1.agenziaentrate.gov.it/servizi/codici/ricerca/VisualizzaTabella.php?ArcName=00T0)

Il lettore verifica record ASCII da 1.900 byte compreso CRLF, sequenze, contatori, totali e data. L’articolazione dei gruppi, l’eventuale campo utente A e il recapito M rimangono nel contesto. In uscita il convertitore rilegge la fornitura e confronta tutti i campi della delega, inclusi zeri iniziali e flag. Rifiuta campi popolati fuori profilo, per esempio il coobbligato, riferimenti fiscali per rigo ulteriori, dati di addebito o un saldo positivo. Il codice tributo resta quello del tracciato di origine.

## Prova bidirezionale

Da una directory contenente il pacchetto estratto, con Java 17 o successivo:

```sh
JAR=target/f24q-1.0.0.jar
F24EP=src/test/resources/it/f24q/f24ep-2016-golden.f24
java -jar "$JAR" convert auto "$F24EP" qr-text ep-qr.txt
java -jar "$JAR" context auto "$F24EP" ep-contesto.json
java -jar "$JAR" convert qr-text ep-qr.txt f24ep-zero-2016 ep-ricostruito.f24 --context ep-contesto.json
java -jar "$JAR" compare json examples/f24ep-imu-zero.json f24ep-zero-2016 ep-ricostruito.f24
cmp "$F24EP" ep-ricostruito.f24
```

Per partire dai dati del gestionale, usa `examples/f24ep-imu-zero.json` e `examples/f24ep-imu-zero-contesto.json`. Per più deleghe usa `json-batch` e indica l’ordine e la dimensione dei gruppi in `gruppi`. `extract auto fornitura.f24 2 qr-png delega-2.png` genera il QR della seconda delega. Nell’API Java il profilo è disponibile tramite `F24Q.leggi` e `F24Q.scrivi`.

## Riscontri del 29 novembre 2026

Il vettore sintetico `f24ep-2016-golden.f24` è stato composto per posizioni dalle tabelle pubbliche prima di implementare il convertitore. Contiene un debito `355E` e un credito `155E` di 123450 centesimi ciascuno. SHA-256 `581ecc8a8722dcb82467cda0b7ca65b687f9a7703977b0643c8e72474fe29983`.

Il modulo ufficiale autonomo **2.1.4 del 5 ottobre 2026** ha restituito `VALIDAZIONE OK` senza avvertimenti sul vettore e sulle varianti sintetiche che esercitano tutti i codici della tabella. Per TARI sono stati provati `00` e `RA`. I due campi di qualifica e codice fiscale titolare in M sono richiesti dal validatore anche a saldo zero. Gli altri campi di conto rimangono nei valori di inizializzazione. Il collaudo usa OpenJDK 25.0.5.1 e i due soli argomenti del controllo diagnostico. I binari sono acquisiti localmente. [Indice ufficiale](https://jws.agenziaentrate.it/telematicoControlliAssoSoftware/indice.json) · [Punti di ingresso ufficiali](https://jws.agenziaentrate.it/telematicoControlliAssoSoftware/Documentazione/TabellaAssociazioniControlli.json)

È risultato positivo anche un cumulativo con due gruppi M, tre record V e una rata TARI `0103`. SHA-256 `c9e6be37beaf99116733cc46f477af55457d750476158c23c0e0f354e133f008`.

| Binario acquisito | SHA-256 |
|---|---|
| [ControlliF24EP.jar](https://jws.agenziaentrate.it/telematicoControlliAssoSoftware/Versamenti/ControlliF24EP.jar) | `73be5a207a7ed03e22e62b031c39df8e802955071760260d678b0055f23a39e9` |
| [SuppTelem.jar](https://jws.agenziaentrate.it/telematicoControlliAssoSoftware/SupportoTelematico/SuppTelem.jar) | `5d14ddea3542495e67fc1b46fb06d217e2a0870ddac82f55fa9dd9f4a0218559` |

Per ripetere il controllo nella directory privata contenente i due JAR verificati e una copia della fornitura sintetica:

```sh
CP=ControlliF24EP.jar:SuppTelem.jar
java -Djava.awt.headless=true -cp "$CP" finanze.BQJEP100.main.CtrlFile golden.f24 golden.dgn
java -Djava.awt.headless=true -cp "$CP" finanze.BQJEP100.generale.MakeDgn golden.dgn
```

L’esito riguarda il controllo formale offline dei casi collaudati. L’abilitazione dell’ente, la validità dei crediti e l’accettazione del canale richiedono riscontri distinti.
