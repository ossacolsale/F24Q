# Sicurezza e riservatezza

Per le vulnerabilità delle implementazioni di riferimento, consulta la [procedura di segnalazione riservata](../SECURITY.md).

Un QR F24Q contiene dati fiscali leggibili da chiunque abbia accesso al foglio, alla foto o al file. Base45 e compressione sono reversibili. CRC-32C e correzione degli errori QR rilevano alterazioni accidentali. Un mittente ostile può sostituire l’intera delega e ricalcolare entrambi. Confermare identità del mittente, tributo e importi con l’avviso o attraverso un recapito fidato. Il campo provenienza è dichiarativo.

| Superficie | Protezione e limite |
|---|---|
| QR e JSON | Limiti prima e durante la decompressione, UTF-8 rigoroso, controllo campi e duplicati. Gli importi sono interi e il saldo è ricalcolato. |
| XML | Namespace dedicato e validazione applicativa, limiti di dimensione e profondità, DTD ed entità esterne vietate. |
| PDF e immagini | Profili riconosciuti con controlli su campi, copie o resa grafica. Le immagini web sono limitate a 12 MiB e 16 megapixel. I parser ricevono input non fidati. |
| Dispositivo e file | L’app web elabora in memoria senza account, telemetria o salvataggio applicativo automatico. Fotocamera e download richiedono azioni dell’utente. Galleria, download, appunti, backup, estensioni e screenshot possono conservare copie. Proteggere anche cartelle di lavoro, stampe, file temporanei e diagnostici CLI. |
| Distribuzione | Risorse web locali, CSP restrittiva e server HTTPS con elenco chiuso di risorse. Tenere le chiavi TLS fuori dal repository e usare un certificato attendibile sul telefono. Confrontare lo SHA-256 del pacchetto con una fonte fidata. |

IBAN e autorizzazione all’addebito restano esterni al QR F24Q. I profili sperimentali possono usare separatamente un contesto locale sensibile. F24Q non avvia il versamento e non invia intenzionalmente i dati a servizi remoti. Verificare separatamente provenienza e ammissibilità del canale. Le prove su input malformati e sugli artefatti hanno il perimetro descritto nel [registro di verifica](validation.md). [Dipendenze e avvisi](dependencies.md)
