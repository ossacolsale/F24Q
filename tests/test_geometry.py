import hashlib
import importlib.util
from pathlib import Path

import pytest
from PIL import Image

from f24q.pdf_geometry import analyze, collision


def test_bounds_and_ink_even_at_fractional_edge():
    mask = Image.new("L", (100, 100), 0)
    mask.putpixel((10, 10), 255)
    assert not collision(mask, (-1, 0, 4, 4))["raster_clear"]
    assert collision(mask, (0, 0, 5, 5))["raster_clear"]
    assert not collision(mask, (0, 0, 10.1, 10.1))["raster_clear"]
    assert not collision(mask, (95, 95, 101, 101))["in_bounds"]


def test_two_copies_are_checked_and_blank_is_never_authorization(tmp_path):
    spec = importlib.util.spec_from_file_location(
        "reproduce",
        Path(__file__).resolve().parents[1] / "scripts/reproduce.py",
    )
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    template = tmp_path / "synthetic.pdf"
    module.geometry_fixture(template)
    before = template.read_bytes()
    report = analyze(template, tmp_path / "analysis")
    assert report["input_sha256"] == hashlib.sha256(before).hexdigest()
    assert template.read_bytes() == before
    assert report["page_mm"] == [210.0, 297.0]
    first = next(c for c in report["candidates"] if c["copy"] == "contribuente")
    second = next(c for c in report["candidates"] if c["copy"] == "banca")
    assert first["raster_clear"]
    assert not second["raster_clear"]
    assert not any(c["overlay_allowed"] for c in report["candidates"])
    assert report["decision"] == "annex"
    for name in ("occupancy.png", "candidates.png", "placement_report.json"):
        assert (tmp_path / "analysis" / name).is_file()
    with pytest.raises(ValueError, match="Pagina non disponibile"):
        analyze(template, tmp_path / "bad", 2)
