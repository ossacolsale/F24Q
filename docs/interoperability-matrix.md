# Matrice di interoperabilità

| ID CLI | Direzione | Versione / stato | Campi e dati aggiuntivi |
|---|---|---|---|
| `json`, `json-batch` | Entrambe | F24Q v1, testato localmente | Modello completo v1. L'array è un contenitore locale di deleghe. |
| `qr-text`, `qr-png` | Entrambe | F24Q v1, testato localmente | Una delega per simbolo, nessun dato di addebito. Limiti di capienza v1. |
| `pdf-demo` | Entrambe | F24Q demo v1, testato localmente | Il QR conserva il documento v1. Il fronte è confrontato con la ricostruzione dal QR. |
| `pdf-acroform` | Import | Profilo mappa F24Q, testato localmente | Richiede una mappa dei campi e valori visuali verificabili. Risultato e avvisi disponibili in JSON. |
| `f24a0-contribuente-2015` | Entrambe | 2015 allegato 1, storico | Modello A, ER/RG/EL, un M con uno o più V, data e anagrafica. Contesto per versante o addebito, se previsto. |
| `f24a0-intermediario-2015` | Entrambe | 2015 allegato 2, storico | Modello A, ER/RG/EL, gruppi M/V. Fornitore, origine e coordinate quando richieste. |
| `cbi-f24-f4-2015` | Entrambe | CBI-F24-001 6.15, storico | F4/EF, ER/RG/EL, saldo positivo, progressivi e coordinate separati. |
| `f24a0-contribuente`, `f24a0-intermediario`, `cbi-f24` | Nessuna | Bloccati per il canale corrente | Specifiche/controlli correnti da verificare. |
| `sister-xml`, `f24-accise`, `f24-elide`, `f24ep`, `f24-web`, `pdf-f24` | Nessuna | Bloccati | Requisiti mancanti nel [registro](format-specifications.md). |

Nessun formato telematico è marcato `externally-validated`. La variante
storica è selezionabile esplicitamente per collaudi offline. Per i campi
coperti e le esclusioni consultare la [mappatura](field-mapping.md).
