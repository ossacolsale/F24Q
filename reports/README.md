# Evidenze della fase 1

- `benchmark.csv`: 2.592 misure, nessun troncamento; legenda in `docs/benchmark.md`.
- `scans.csv`: 168 prove software, successo solo se la stringa è identica.
- `environment.json`: ambiente delle misure e hash del corpus e dei CSV.
- Directory PDF: report JSON, heatmap e candidati della prima pagina.
- `geometry-fixture.pdf`: due pannelli sintetici non ufficiali per il test geometrico.

Riprodurre con `.venv/bin/python scripts/reproduce.py --output out/reproduced`.
Le fixture sono generate da `src/f24q/synthetic.py`; copia di riferimento in
`fixtures/synthetic/cases.json`. Le misure non costituiscono una validazione fiscale,
un'approvazione del modello o un collaudo di stampa fisica.
