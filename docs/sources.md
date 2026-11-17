# Fonti — ricognizione del 17 novembre 2026

Accessibilità e lettura non equivalgono a verifica della vigenza. I riferimenti del
piano sono stati classificati senza adottarne automaticamente le versioni.

## Fonti consultate

| Fonte | Esito | Uso ammesso nel PoC |
|---|---|---|
| [AgentForge AGENTS.md](https://github.com/ossacolsale/AgentForge-Universal-AGENTS.md/blob/main/AGENTS.md) | Letto tramite GitHub; baseline MIT | Istruzioni operative ridotte e adattate in `AGENTS.md` |
| [CCIAA Firenze: F24 semplificato](https://www.fi.camcom.gov.it/sites/default/files/uploads/F24%20SEMPLIFICATO.pdf) | Scaricato; 2 pagine; esemplare storico con tracce di elaborazione e campi preimpostati, senza identificativo operazione | Misure di un esemplare; non modello corrente certificato |
| [Comune di Castelfranco Veneto: modello pubblicato nel 2024](https://www.comune.castelfrancoveneto.tv.it/wp-content/uploads/2024/12/Modello-F24-semplificato.pdf) | Scaricato; 306 pagine; estratta soltanto la prima pagina vuota con due copie e identificativo operazione | Confronto geometrico; vigenza e coincidenza con originale AdE non certificate |
| [AdE: versamenti F24](https://telematici.agenziaentrate.gov.it/Main/Versamenti.jsp) | Consultato; descrive software, controllo e trasmissione | Conferma che la generazione dati non sostituisce il controllo del canale |
| [AdE: avviso 23 settembre 2026](https://telematici.agenziaentrate.gov.it/Main/Avviso?id=20260923135548) | Consultato: F24A0 7.4.0 a quella data | Versione storica osservata; NON prova dell'ultima versione |
| [ABI: pagamenti, servizio F24/I24](https://www.abi.it/i-macro-trend/regolamentazione/pagamenti-page/) | Consultato | Servizio e convenzione distinti da un payload QR; non contiene il tracciato corrente CBI |
| [CBI: sito ufficiale](https://www.cbi-org.eu/) | Consultato l'indice servizi/standard | Nessuna specifica F24 vigente acquisita |
| [DENSO: capacità e versioni](https://www.qrcode.com/en/about/version.html) | Consultato | Dimensione legata a modo, versione e correzione |
| [DENSO: quiet zone](https://www.qrcode.com/en/howto/code.html) | Consultato | Quattro moduli liberi su ciascun lato |
| [DENSO: correzione errori](https://www.qrcode.com/en/about/error_correction.html) | Consultato | Correzione dei codeword, non autenticità |
| [Segno: API](https://segno.readthedocs.io/en/stable/api.html) | Consultato | QR Model 2, modo alfanumerico esplicito, errore e versione effettivi |

## Fonti del piano non acquisite o non verificabili

| Riferimento | Stato preciso |
|---|---|
| [Avviso AdE 12 novembre 2026, dichiarato 7.4.6](https://telematici.agenziaentrate.gov.it/Main/Avviso?id=20261112135937) | Apertura non riuscita; numero e vigenza non verificati. Non sostituiti con 7.4.0 come se fosse corrente |
| [Provvedimento 33665/2015, copia CGIA](https://www.cgiamestre.com/wp-content/uploads/2015/03/Agenzia-delle-Entrate-Provvedimento-9-marzo-2015-n.-33665.pdf) | Individuato come riferimento storico; allegati tecnici e aggiornamenti non acquisiti né validati localmente |
| [CBI-F24-001, copia storica](https://babons.it/wp-content/uploads/CBI-F24.pdf) | Non acquisita; versione 6.15 e mappatura da verificare su fonte CBI autorizzata |
| [Circolare 16/E, FiscoOggi](https://www.fiscooggi.it/print/pdf/node/103475) | Accesso negato 403; nessuna regola giuridica implementata da questo collegamento |
| [Generatore terzo Accatre](https://servizi.accatre.it/iuc/enego/pdf/pdf_icf24rav.php?idanag=967&imu=1&ravvedimentotmp=1&tasi=1&tipo_stampa=1) | Non acquisito: generatore con parametri anagrafici; sostituito per la sola geometria con pagina vuota da ente pubblico |
| [F24 Web AdE](https://telematici.agenziaentrate.gov.it/Main/F24web.jsp) | Non verificato in questa fase; nessun accesso autenticato |
| [C2 Sistemi](https://www.c2sistemi.it/modelli-f24/) | Riferimento del piano non verificato; nessuna compatibilità gestionale dichiarata |
| [Poste F24](https://www.poste.it/f24/) | Riferimento del piano non verificato; nessun supporto F24Q dichiarato |

## Provenienza dei PDF locali

Hash SHA-256 registrati al download/estrazione:

| File | SHA-256 |
|---|---|
| `fixtures/templates/f24-semplificato-storico.pdf` (download integrale) | `e080ceb7eb7d614b7bb300c6e19f9d748b4eb82c07b2c2937c41997635bda3d2` |
| Download originale Comune (306 pagine, non incluso nel repository) | `b85ba637edc969c9670036549c760a58d3c6273194a81e3297340452c16a854d` |
| `fixtures/templates/f24-semplificato-identificativo-esemplare.pdf` (pagina 1 estratta con pypdf 6.21.4) | `ff6548cec0dff819cd4b8c9dbf50eacf171d7f46b7243ae1c5bf1239f2506cb1` |

Il PDF storico è cifrato ma leggibile con password vuota; il supporto AES di pypdf
è incluso. Poppler ne rende anche le apparenze delle annotazioni. I documenti
conservano diritti e attribuzioni dei rispettivi titolari: disponibilità pubblica
non implica una licenza open source né autorizzazione a modificarne la modulistica.
