# Matrice di interoperabilità

| ID CLI | Direzione | Versione / stato | Campi e dati aggiuntivi |
|---|---|---|---|
| `json`, `json-batch` | Entrambe | F24Q v1, testato localmente | Modello completo v1. L'array è un contenitore locale di deleghe. |
| `xml` | Entrambe | F24Q v1, XSD e validatore applicativo | Stesso modello del JSON, namespace dedicato. |
| `qr-text`, `qr-png` | Entrambe | F24Q v1, testato localmente | Una delega per simbolo, nessun dato di addebito. Limiti di capienza v1. |
| `pdf-demo` | Entrambe | F24Q demo v1, testato localmente | Il QR conserva il documento v1. Il fronte è confrontato con la ricostruzione dal QR. |
| `pdf-acroform` | Import | Profilo mappa F24Q, testato localmente | Mappatura predefinita del semplificato Genzano. Gli altri layout richiedono una mappa esplicita e valori visuali verificabili. Risultato e avvisi disponibili in JSON. |
| `pdf-f24` | Import | Tax Automation Lab F24 1.0.1, quattro PDF importabili | F24 ordinario digitale con tre copie concordanti, ER/RG/EL, anagrafica, domicilio, data, righi e totali. Limiti nel [corpus](external-corpus.md). |
| `f24a0-contribuente-2015` | Entrambe | 2015 allegato 1, storico. Un campione sintetico passato in AdE 7.4.6 | Modello A, ER/RG/EL, un M con uno o più V, data e anagrafica. Export Tax Automation Lab rifiutato per campi numerici a spazi. |
| `f24a0-intermediario-2015` | Entrambe | 2015 allegato 2, storico. Un campione sintetico Y passato in AdE 7.4.6 | Modello A, ER/RG/EL, gruppi M/V. Export cumulativo E di Tax Automation Lab rifiutato per campi numerici a spazi. |
| `cbi-f24-f4-2015` | Entrambe | CBI-F24-001 6.15, storico. Test locali | F4/EF, ER/RG/EL, saldo positivo, progressivi e coordinate separati. Campione F4 indipendente assente. |
| `f24a0-contribuente`, `f24a0-intermediario`, `cbi-f24` | Nessuna | Bloccati per il canale corrente | Specifiche/controlli correnti da verificare. |
| `sister-xml`, `f24-accise`, `f24-elide`, `f24ep`, `f24-web` | Nessuna | Bloccati | Requisiti mancanti nel [registro](format-specifications.md). |
| Mida4 2.03, barcode Iren e SEI Toscana | Nessuna | Documentati | Formato proprietario dipendente dal gestionale e riferimenti al barcode in guide TARI. [Analisi](external-corpus.md) |

I profili telematici sono sperimentali. La prova su un singolo campione
indica l'esito di quel file nel modulo usato. Per campi e limiti consultare
la [mappatura](field-mapping.md) e gli [esiti AdE](official-validation.md).

[Collaudo ministeriale rc.3 e copertura](rc3.md#batteria-eseguita).
