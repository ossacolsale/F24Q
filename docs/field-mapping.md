# Mappatura dei campi

Le posizioni sono a base 1. I campi numerici di importo sono in centesimi,
a destra con zeri. Gli alfanumerici sono a sinistra con spazi. Il profilo
ASCII rifiuta caratteri non rappresentabili e spazi marginali ambigui.
Il confronto fiscale mantiene l'ordine dei righi.

| F24Q | F24A0 2015 | CBI F4 6.15 |
|---|---|---|
| Codice fiscale e anagrafica | M 2, 438–572. A 23 e anagrafica del fornitore. | 10, 11–106. |
| Data | M 1888, GG-MM-AAAA; V 1808, GGMMAAAA. | 20 a 73 e 50-01 a 71, AAAAMMGG. |
| Domicilio fiscale | M 288–369, comune, provincia, via e CAP. | 20 11–72, comune, provincia e via. |
| Coobbligato | M 573/575 oppure versante 94–252 per 02, 03, 07; anagrafica del versante nel contesto. | 20 82/98; flag 50-01 coerente con il ruolo storico. |
| Ufficio, atto | V 91/94, sezione ER. | 40-01 57/60; indici di rigo nel contesto se applicabilità multipla. |
| Operazione | V 1035, 18 caratteri, sezione EL. | 40-07 83, 18 caratteri; indici di rigo nel contesto. |
| Righi ER, RG, EL | V ER 105 con passo 58 (6 slot), RG 813 con passo 44 (4), EL 1053 con passo 68 (4). QR fino a 10 righi complessivi, in ordine ER/RG/EL. | 40-01/05/07 e saldi 40-02/06/08. Valori globali per sezione devono coincidere se ripetuti. |
| Saldo | V 1793, 15 cifre; M 1873 aggregato con virgola e due decimali, massimo 15 caratteri. | 50-01 36; EF 53 per l'insieme delle deleghe. |
| Addebito | M 1741 IBAN. Intermediario M 1768–1808 anche titolare o BBAN, secondo origine. | 50-01 coordinate e titolare, contesto locale. |
| Campi di fornitura | Testata A, gruppi M, riferimenti opzionali M/V, record Z. | SIA/ABI, supporto, qualificatore, protocollo e attestazione. |

Il tracciato F24A0 impiega 1.898 byte di record più CRLF. Il lettore verifica
riempimenti, progressivi, coerenza delle date e dei soggetti, totali di
sezione e contatori. Valori popolati nelle sezioni INPS, INAIL, altri enti,
numero certificazione o modelli diversi da A comportano un rifiuto. Il
tracciato contribuente contiene un solo M. L'intermediario consente gruppi
di deleghe con stessi dati M. L'ordine delle deleghe e dei gruppi è preservato.

CBI usa 120 byte a record nel sottoinsieme ASCII, con CRLF opzionale come
contenitore locale coerente per tutta la fornitura. Il profilo è limitato a
F4/EF saldo positivo e attestazione tipo 1. Controlla i totali, la
sequenza e le coordinate compatibili con il profilo storico. I riferimenti
tributo accettati e i relativi limiti sono documentati nella [guida](user-guide.md).
L'anagrafica e le regole di qualifica di un istituto richiedono una verifica
esterna. Le varianti 50-03, sezioni aggiuntive, invii di esiti e revoche
restano fuori dal profilo.

## Conservazione dei dati

- **Dati fiscali.** L'export rilegge il proprio risultato e confronta campi,
  centesimi, zeri iniziali, ordine dei righi e delle deleghe. Le sole
  equivalenze del confronto fiscale sono flag falso ↔ flag assente e
  numero immobili/detrazione zero ↔ assente, poiché il record non distingue
  tali stati. JSON e QR v1 preservano la distinzione originale. Un rigo a
  importo zero viene rifiutato dai tracciati storici.
- **Contesto.** `context` estrae fornitore, progressivi e altri dati del
  canale in un file locale. La conversione da un tracciato a QR trasferisce
  i dati fiscali. Conservare l'originale o il contesto per rigenerare la
  fornitura. Un solo QR rappresenta una sola delega.
- **Informazioni aggiuntive.** `--context` è richiesto quando il canale
  necessita di dati che il QR non può contenere. Il comando segnala campo
  e motivo del rifiuto. Le coordinate e il titolare dell'addebito
  rimangono fuori dal QR, dai diagnostici e dalle fixture registrate.
- **Perdita.** Il programma blocca valori fiscali non riconducibili al
  formato, importi fuori scala, scambio di ordine e identificativi troppo
  lunghi. L'export telematico indica che il metadato `provenienza` resta
  nei dati F24Q. Il PDF demo indica sul retro i dati che non entrano sul
  fronte, distinguendo informazioni fiscali da contatti e metadati.
