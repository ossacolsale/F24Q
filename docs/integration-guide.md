# Integrare F24Q v1

F24Q è una proposta di Giancarlo Mangiagli. [Origine del progetto](../AUTHORS.md) · [Citazione del software e della specifica](../README.md#come-citare-f24q)

Per un produttore basta conoscere i dati del semplificato e disporre di un encoder QR alfanumerico. Un lettore può essere integrato in un gestionale o in un’app senza chiamare servizi F24Q. La specifica italiana è il riferimento normativo unico.

1. Mappare i dati usando il dizionario v1. Per ogni riga conservare posizione, codici testuali, importo esatto e presenza dei facoltativi. Se il gestionale contiene un campo fiscale senza corrispondenza, segnalare l’incompatibilità prima di produrre il QR. [Specifica](protocol.md)
2. Implementare prima il trasporto testuale. Caricare il [JSON IMU](../examples/f24-semplificato.json) e decodificare il [testo di riferimento](../src/test/resources/it/f24q/reference-v1.txt). Confrontare i due alberi con interi esatti. Provare il proprio encoder contro un secondo lettore. [JSON Schema](../src/main/resources/it/f24q/schema/f24q-v1.schema.json) · [XSD della conversione XML](../src/main/resources/it/f24q/schema/f24q-v1.xsd)
3. Ripetere con il [documento stressogeno](../src/test/resources/it/f24q/stress.json), il [vettore normale storico](../examples/f24-semplificato-10-qr.txt) e il [vettore di rifiuto](../src/test/resources/it/f24q/invalid-v1.txt). Stampare il simbolo con la quiet zone integra e misurare la scala. [Criteri di collaudo](validation.md)
4. Mostrare i dati recuperati all’utente e richiedere revisione prima dell’export. Eventuali verifiche fiscali o di canale appartengono all’applicazione ricevente.

Per riusare il motore Java, la [facciata pubblica](../src/main/java/it/f24q/F24Q.java) espone le conversioni documentate. Per una verifica indipendente sono già disponibili JavaScript e i vettori precedenti. [API e limiti](rc3.md#xml-e-api) · [Licenze](../LICENSE.md)

Per le conversioni documentali, usa `F24Q.leggi` e `F24Q.scrivi` con gli stessi ID mostrati da `formats --json`. `pdf-semplificato` richiede il modello locale verificato passato come `-Df24q.template` e rifiuta i dati che non può ricostruire integralmente. Per F24A0 conserva il contesto di fornitura separato dalla delega e seleziona il profilo storico contribuente o intermediario. [Esempio PDF](user-guide.md#convertire-il-pdf-semplificato-statico-in-entrambe-le-direzioni) · [Contesto F24A0](profili-storici.md#contesto-f24a0) · [Matrice](interoperability-matrix.md)

Per forniture F24EP nel sottoinsieme IMU/TARI a saldo zero, usa `f24ep-zero-2016`. Il QR rappresenta una delega alla volta. Il contesto locale specifica il recapito e la composizione dei gruppi. [Esempio eseguibile e formati dei righi](f24ep.md)

**English implementation notes.** Read the prefix literally, preserve every Base45 space, bound inflation before parsing, check the big-endian CRC-32C over the original bytes and parse UTF-8 JSON losslessly. Compare documents field by field, retaining row order, absent fields, false and zero. The signed 64-bit upper bound for nonnegative amounts exceeds JavaScript’s safe integer range. The worked example and field tables in the specification apply to every implementation.
