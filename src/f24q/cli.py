import argparse
import json
import subprocess
import sys
from pathlib import Path

from pypdf.errors import PyPdfError

from f24q.benchmark import measure, scan
from f24q.pdf_geometry import analyze
from f24q.synthetic import cases


def main() -> int:
    parser = argparse.ArgumentParser(description="F24Q PoC offline - fasi 0 e 1")
    commands = parser.add_subparsers(dest="command", required=True)
    fixtures = commands.add_parser("fixtures", help="Genera 108 campioni sintetici")
    fixtures.add_argument("--output", type=Path, required=True)
    benchmark = commands.add_parser("benchmark", help="Misura due serializzazioni P0, non F24Q1")
    benchmark.add_argument("--fixtures", type=Path, required=True)
    benchmark.add_argument("--output", type=Path, required=True)
    benchmark.add_argument("--scan-output", type=Path, help="Prove software: richiede extra dev")
    geometry = commands.add_parser(
        "analyze-pdf", help="Collisioni raster e heatmap, overlay escluso"
    )
    geometry.add_argument("template", type=Path)
    geometry.add_argument("--page", type=int, default=1)
    geometry.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    try:
        if args.command == "fixtures":
            args.output.parent.mkdir(parents=True, exist_ok=True)
            args.output.write_text(
                json.dumps(cases(), ensure_ascii=False, indent=2) + "\n",
                encoding="utf-8",
            )
            print(f"108 campioni sintetici: {args.output}")
        elif args.command == "benchmark":
            corpus = json.loads(args.fixtures.read_text(encoding="utf-8"))
            if args.scan_output and args.scan_output.resolve() == args.output.resolve():
                raise ValueError("Output benchmark e scansioni devono essere distinti")
            if args.fixtures.resolve() in {
                args.output.resolve(),
                args.scan_output.resolve() if args.scan_output else None,
            }:
                raise ValueError("Non sovrascrivere il corpus con i risultati")
            result = measure(corpus, args.output)
            print(
                f"Misurazioni: {len(result)}; overflow: {sum(r['status'] != 'ok' for r in result)}"
            )
            if args.scan_output:
                result = scan(corpus, args.scan_output)
                print(f"Letture software esatte: {sum(r['success'] for r in result)}/{len(result)}")
        else:
            result = analyze(args.template, args.output, args.page)
            print(f"Decisione: {result['decision']}; overlay non autorizzato")
    except (
        OSError,
        ValueError,
        KeyError,
        TypeError,
        ImportError,
        PyPdfError,
        subprocess.SubprocessError,
    ) as exc:
        print(f"Errore: {exc}", file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
