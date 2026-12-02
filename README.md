<img src="web/brand/logo.svg" alt="F24Q" width="220">

# Protocollo aperto per gli F24

F24Q è una proposta aperta per scambiare tramite QR i dati di una delega **F24 semplificata**. Un comune può allegare il QR a un avviso IMU. Il cittadino, il suo professionista o un gestionale compatibile possono rileggere tributi, riferimenti e importi senza trascriverli.

Il modello F24Q descrive una delega con un massimo di dieci righi ER, RG ed EL. Un ente può generare il QR e un terzo può leggerlo offline, senza un intermediario F24Q. Il software **1.0.0** genera QR nel formato **F24Q2** a partire dal modello dati v1. I lettori di riferimento accettano anche F24Q1. Il versamento avviene separatamente sui canali ammessi. F24Q è indipendente dall’Agenzia delle Entrate e dai prestatori di pagamento.

## Provalo con una delega sintetica

Dal pacchetto estratto, con Java 17 o successivo, genera un QR e confronta i dati riletti con l’originale. Da un checkout dei sorgenti, esegui prima `mvn package`.

```sh
JAR=target/f24q-1.0.0.jar
java -jar "$JAR" convert json examples/f24-semplificato.json qr-png imu.png
java -jar "$JAR" compare json examples/f24-semplificato.json qr-png imu.png
```

Nel browser puoi acquisire il PNG, compilare il semplificato, verificare i dati ed esportare QR, JSON o XML. Per una prova sul computer, dalla radice del pacchetto avvia il server qui sotto e apri `http://127.0.0.1:8000/`. Per lo smartphone usa il server HTTPS descritto nella guida. [Guida utente](docs/user-guide.md)

```sh
python3 -m http.server 8000 --bind 127.0.0.1 --directory web
```

## Integra F24Q

L’SDK offre una libreria Java, un modulo per browser e Node.js con tipi TypeScript, la CLI di conversione e il Conformance Kit. [Esempi e percorsi di integrazione](docs/integration-guide.md)

## Scegli il percorso

| A chi serve | Dove iniziare |
|---|---|
| Cittadini, imprese e studi | [Acquisire, compilare e verificare una delega](docs/user-guide.md) |
| Comuni, banche e software house | [Proposta per un pilota · PDF di due pagine](docs/presentazione.pdf) |
| Sviluppatori | [Specifica F24Q2](docs/wire-v2.md) · [Integrazione, schemi e vettori](docs/integration-guide.md) |
| Chi valuta un’adozione | [Capacità e profili](docs/interoperability-matrix.md) · [Sicurezza](docs/security.md) · [Collaudi](docs/validation.md) · [Acquisizione ottica e kit](docs/acquisizione-ottica.md) |

La CLI Java e l’applicazione web sono implementazioni di riferimento. La CLI converte in entrambe le direzioni il PDF semplificato statico verificato e i profili storici F24A0. Gli altri import PDF dipendono dal profilo. Il CBI F4 storico resta sperimentale e congelato. L’IBAN è escluso dal QR. Chi riceve il QR può leggerne i dati fiscali e deve verificare la provenienza della delega. [Matrice dei formati](docs/interoperability-matrix.md)

**Per contribuire**, apri una issue o una pull request con un esempio sintetico, versione del lettore, esito atteso ed esito osservato. Sono particolarmente utili confronti con altri encoder, lettori e dispositivi. [Licenze](LICENSE.md) · [Changelog](CHANGELOG.md)

## Sorgenti e manutenzione

Il codice Java è in [src/main/java](src/main/java/it/f24q), il dimostratore in [web](web/index.html) e gli esempi di integrazione in [sdk](sdk/conformance/README.md). [Compilazione, test e distribuzione](docs/validation.md#compilare-e-confezionare)

## Origine e collaborazioni

Giancarlo Mangiagli ha ideato F24Q, ha elaborato la proposta di protocollo e mantiene il progetto. Enti, intermediari e software house interessati a un pilota o a un confronto tecnico possono usare i riferimenti sul suo sito personale. Le segnalazioni di sicurezza hanno un percorso riservato. [Genesi e attribuzioni](AUTHORS.md) · [Sito personale](https://www.giancarlomangiagli.it/f24q.html) · [Segnalazioni di sicurezza](SECURITY.md)

Le implementazioni di riferimento sono disponibili alle condizioni di licenza. Chi integra F24Q cura validazione fiscale, scelta del canale, funzionamento e assistenza della propria integrazione. La manutenzione del progetto segue la disponibilità dei contributori. Se l’adozione crescerà, si potrà valutare una governance condivisa. [Licenze](LICENSE.md) · [Limiti tecnici](docs/security.md)

## Come citare F24Q

- **Software** — Giancarlo Mangiagli, *F24Q: implementazioni di riferimento per le deleghe F24 semplificate*, versione 1.0.0. [Metadati di citazione](CITATION.cff)
- **Protocollo** — Giancarlo Mangiagli, *F24Q v2: codifica del QR*. Indicare, se possibile, il commit consultato. [Specifica F24Q2](docs/wire-v2.md)

**English.** F24Q is an open, offline protocol for exchanging one simplified Italian F24 tax form through a QR code. Public bodies and software vendors can implement both ends independently. The Java and browser tools read and write the same data. Payment, authentication and acceptance by a payment provider are outside the protocol. [Integrator guide](docs/integration-guide.md)
