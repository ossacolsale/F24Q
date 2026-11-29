"""Confronta due deleghe JSON con interi esatti e tipi distinti."""
import json
from pathlib import Path
import sys

MAX_BYTES = 128 * 1024


def pairs(items):
    result = {}
    for name, value in items:
        if name in result:
            raise ValueError("Chiave JSON duplicata")
        result[name] = value
    return result


def reject_number(_):
    raise ValueError("Attesi solo interi JSON")


def read(path):
    with Path(path).open("rb") as source:
        raw = source.read(MAX_BYTES + 1)
    if len(raw) > MAX_BYTES:
        raise ValueError("JSON oltre il limite del comparatore")
    return json.loads(raw.decode("utf-8"), object_pairs_hook=pairs,
                      parse_float=reject_number, parse_constant=reject_number)


def differences(expected, actual, path="$"):
    if type(expected) is not type(actual):
        yield path
    elif isinstance(expected, dict):
        for key in sorted(expected.keys() | actual.keys()):
            here = f"{path}.{key}"
            if key not in expected or key not in actual:
                yield here
            else:
                yield from differences(expected[key], actual[key], here)
    elif isinstance(expected, list):
        if len(expected) != len(actual):
            yield path
        else:
            for index, (first, second) in enumerate(zip(expected, actual), 1):
                yield from differences(first, second, f"{path}[{index}]")
    elif expected != actual:
        yield path


def main():
    if len(sys.argv) != 3:
        print("Uso: python3 check.py atteso.json ottenuto.json", file=sys.stderr)
        return 2
    try:
        paths = list(differences(read(sys.argv[1]), read(sys.argv[2])))
    except (OSError, ValueError, RecursionError) as exc:
        print(f"Input non valido: {exc}", file=sys.stderr)
        return 2
    if paths:
        print("Campi differenti: " + ", ".join(paths))
        return 1
    print("Documenti coincidenti, con interi e tipi esatti.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
