import csv

from f24q.benchmark import measure
from f24q.cli import main
from f24q.synthetic import cases


def test_measurement_modes_quiet_zone_and_physical_size(tmp_path):
    output = tmp_path / "benchmark.csv"
    rows = measure(cases()[:1], output)
    assert len(rows) == 24
    assert {r["error"] for r in rows} == {"L", "M", "Q", "H"}
    assert {r["encoding"] for r in rows} == {"array", "json"}
    for row in rows:
        assert row["status"] == "ok"
        assert row["side_mm"] == round((row["modules"] + 8) * row["module_mm"], 3)
    with output.open() as stream:
        assert len(list(csv.DictReader(stream))) == 24


def test_cli_missing_input_fails_cleanly(monkeypatch, tmp_path, capsys):
    monkeypatch.setattr(
        "sys.argv",
        [
            "f24q",
            "benchmark",
            "--fixtures",
            str(tmp_path / "missing"),
            "--output",
            str(tmp_path / "out.csv"),
        ],
    )
    assert main() == 2
    assert "Errore:" in capsys.readouterr().err
