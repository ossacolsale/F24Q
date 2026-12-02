# Decisioni tecniche

## Formato QR

F24Q2 usa CBOR deterministico con chiavi numeriche, zlib, CRC-32C, Base45 e correzione M. Il modello dei dati conserva la versione 1 e i lettori di riferimento accettano anche F24Q1. Il campionamento delle immagini è una scelta del dimostratore. [Specifica](wire-v2.md) · [Studio della codifica](wire-optimization-study.md) · [Prove ottiche](acquisizione-ottica.md)

## Conversioni

Gli adattatori lavorano offline e dichiarano versione, direzioni e stato di convalida. Una conversione rifiuta i dati fiscali che il formato di destinazione non può rappresentare. I profili telematici mantengono il contesto di fornitura locale e separato dal QR. La verifica di un tracciato si riferisce alla specifica e ai campioni della revisione effettivamente collaudata. [Matrice](interoperability-matrix.md) · [Registro delle fonti](format-specifications.md) · [Mappatura](field-mapping.md)

## Allegati e modulistica

La soluzione adottata affianca il QR al modello con un allegato originale. L'area bianca di un PDF fiscale può contenere campi compilabili. L'inserimento del QR sul modello richiede una verifica geometrica di entrambe le copie, quiet zone inclusa. L'idea storica di un modello «ultrasemplificato» è rimasta una proposta. [Identità e stampa](brand/README.md) · [Provenienza dei materiali](dependencies.md)
