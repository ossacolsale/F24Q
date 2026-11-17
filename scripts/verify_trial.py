"""Verifica locale di una stringa C0/Z0 o dei due frammenti D0 copiati dal telefono."""

import argparse
import json
from pathlib import Path

from f24q.print_codec import recover


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("strings", type=Path, help="UTF-8, una stringa acquisita per riga")
    parser.add_argument("--cases", type=Path, default=Path("out/print-trial/cases.json"))
    parser.add_argument("--case", default="piene-diverse")
    args = parser.parse_args()
    try:
        # Non usare strip(): Base45 può terminare con spazi significativi.
        values = [line for line in args.strings.read_text(encoding="utf-8").splitlines() if line]
        result = recover(values)
        expected = next(
            c["data"] for c in json.loads(args.cases.read_text()) if c["caseId"] == args.case
        )
        if result != expected:
            raise ValueError("Documento integro ma diverso dal caso atteso")
        print(json.dumps(result, ensure_ascii=False, indent=2))
        print("VERIFICA RIUSCITA: tutti i dati coincidono con il caso atteso.")
    except (OSError, ValueError, StopIteration) as exc:
        parser.exit(2, f"Verifica fallita: {exc}\n")


if __name__ == "__main__":
    main()
