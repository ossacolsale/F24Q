"""Ricerca esaustiva su griglia conservativa della prima metà del modello calibrato."""

import csv
import gzip
import hashlib
import json
import math
import subprocess
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

SOURCE_HASH = "ff6548cec0dff819cd4b8c9dbf50eacf171d7f46b7243ae1c5bf1239f2506cb1"
STEP = 0.5
WIDTH = 595 * 25.4 / 72
HEIGHT = 842 * 25.4 / 72 / 2
# Annotazioni conservative, specifiche di questo esemplare. Coordinate mm, origine alto-sx.
RESERVED = [
    {"box": [86, 12.5, 204, 29.2], "reason": "delega, agenzia, provincia, campi destinatario"},
    {"box": [6.5, 29.2, 204, 65], "reason": "contribuente, anagrafica, coobbligato, operazione"},
    {"box": [6.5, 65, 204, 123], "reason": "dieci righe tributi, totali e spazi di compilazione"},
    {
        "box": [6.5, 123, 204, 145.5],
        "reason": "estremi versamento, banca, timbri e riserve operative",
    },
]


class Search:
    def __init__(self, occupied: list[list[bool]], margin: float, step: float = STEP):
        self.step, self.margin = step, margin
        self.rows, self.cols = len(occupied), len(occupied[0])
        self.occupied = occupied
        self.rect_cache = {}
        self.integral = [[0] * (self.cols + 1) for _ in range(self.rows + 1)]
        for y in range(self.rows):
            run = 0
            for x in range(self.cols):
                run += int(occupied[y][x])
                self.integral[y + 1][x + 1] = self.integral[y][x + 1] + run
        self.dp = [[0] * (self.cols + 1) for _ in range(self.rows + 1)]
        self.extrema = {}
        for y in range(self.rows - 1, -1, -1):
            for x in range(self.cols - 1, -1, -1):
                if occupied[y][x] or x * step < margin or y * step < margin:
                    continue
                if (x + 1) * step > self.cols * step - margin:
                    continue
                # Il bordo inferiore è il taglio della copia, non un bordo fisico di stampa.
                n = 1 + min(self.dp[y + 1][x], self.dp[y][x + 1], self.dp[y + 1][x + 1])
                self.dp[y][x] = n
                for size in range(1, n + 1):
                    p = (x, y)
                    if size not in self.extrema:
                        self.extrema[size] = [p] * 4
                    e = self.extrema[size]
                    if x < e[0][0]:
                        e[0] = p
                    if x > e[1][0]:
                        e[1] = p
                    if y < e[2][1]:
                        e[2] = p
                    if y > e[3][1]:
                        e[3] = p

    def place(self, sides: list[float]) -> list[list[float]] | None:
        sizes = [math.ceil((s - 1e-9) / self.step) for s in sides]
        if any(s not in self.extrema for s in sizes):
            return None
        first = self.extrema[sizes[0]]
        if len(sides) == 1:
            x, y = first[2]
            return [[x * self.step, y * self.step, sides[0], sides[0]]]
        if len(sides) != 2:
            raise ValueError("Ricerca limitata a uno o due simboli")
        gap = 1  # cella di distacco oltre le quiet zone già comprese nei lati.
        for a in first:
            for b in self.extrema[sizes[1]]:
                if (
                    a[0] + sizes[0] + gap <= b[0]
                    or b[0] + sizes[1] + gap <= a[0]
                    or a[1] + sizes[0] + gap <= b[1]
                    or b[1] + sizes[1] + gap <= a[1]
                ):
                    return [
                        [p[0] * self.step, p[1] * self.step, side, side]
                        for p, side in zip((a, b), sides, strict=True)
                    ]
        return None

    def place_rectangles(self, dimensions: list[tuple]) -> list | None:
        """Tutti gli ancoraggi per le dimensioni effettive, nessuna rotazione implicita."""
        groups = []
        for width, height in dimensions:
            w, h = (math.ceil((n - 1e-9) / self.step) for n in (width, height))
            key = (w, h)
            if key not in self.rect_cache:
                points = []
                for y in range(math.ceil(self.margin / self.step), self.rows - h + 1):
                    for x in range(math.ceil(self.margin / self.step), self.cols - w + 1):
                        if (x + w) * self.step > self.cols * self.step - self.margin:
                            continue
                        a = self.integral
                        if a[y + h][x + w] - a[y][x + w] - a[y + h][x] + a[y][x] == 0:
                            points.append((x, y))
                self.rect_cache[key] = (
                    []
                    if not points
                    else [
                        min(points, key=lambda p: p[0]),
                        max(points, key=lambda p: p[0]),
                        min(points, key=lambda p: p[1]),
                        max(points, key=lambda p: p[1]),
                    ]
                )
            groups.append(self.rect_cache[key])
        if any(not p for p in groups):
            return None
        if len(groups) == 1:
            x, y = groups[0][2]
            return [[x * self.step, y * self.step, *dimensions[0]]]
        for a in groups[0]:
            for b in groups[1]:
                w1, h1 = dimensions[0]
                w2, h2 = dimensions[1]
                x1, y1 = a[0] * self.step, a[1] * self.step
                x2, y2 = b[0] * self.step, b[1] * self.step
                if (
                    x1 + w1 + self.step <= x2
                    or x2 + w2 + self.step <= x1
                    or y1 + h1 + self.step <= y2
                    or y2 + h2 + self.step <= y1
                ):
                    return [[x1, y1, w1, h1], [x2, y2, w2, h2]]
        return None


def analyze_all(source: Path, output: Path, margins=(5, 7, 10)) -> dict[int, Search]:
    if not margins or any(not math.isfinite(m) or not 0 < m < WIDTH / 2 for m in margins):
        raise ValueError("Margini di stampa non validi")
    if hashlib.sha256(source.read_bytes()).hexdigest() != SOURCE_HASH:
        raise ValueError("Mappa semantica non valida per questo PDF")
    output.mkdir(parents=True, exist_ok=True)
    prefix = output / "template"
    subprocess.run(
        ["pdftoppm", "-r", "144", "-png", "-singlefile", str(source), str(prefix)],
        check=True,
        timeout=60,
    )
    with Image.open(str(prefix) + ".png") as opened:
        image = opened.convert("RGB").crop((0, 0, 1190, 842))
    scale = 144 / 25.4
    ink = image.convert("L").point(lambda p: 255 if p < 250 else 0)
    ink = ink.filter(ImageFilter.MaxFilter(5))  # guardia minima ~0,35 mm.
    semantic = ink.copy()
    draw = ImageDraw.Draw(semantic)
    for item in RESERVED:
        draw.rectangle(tuple(v * scale for v in item["box"]), fill=255)
    rows, cols = math.floor(HEIGHT / STEP), math.floor(WIDTH / STEP)
    occupied, reasons = [], []
    for y in range(rows):
        line, why = [], []
        for x in range(cols):
            rect = (
                math.floor(x * STEP * scale),
                math.floor(y * STEP * scale),
                math.ceil((x + 1) * STEP * scale),
                math.ceil((y + 1) * STEP * scale),
            )
            blocked = semantic.crop(rect).getbbox() is not None
            line.append(blocked)
            why.append(
                "printed_ink_or_guard"
                if ink.crop(rect).getbbox()
                else "reserved_field"
                if blocked
                else "free"
            )
        occupied.append(line)
        reasons.append(why)
    searches, summaries = {}, []
    overlay = image.copy()
    drawing = ImageDraw.Draw(overlay, "RGBA")
    for item in RESERVED:
        drawing.rectangle(tuple(v * scale for v in item["box"]), fill=(40, 70, 200, 60))
    for margin in margins:
        search = searches[margin] = Search(occupied, margin)
        size = max(search.extrema, default=0)
        pair = next((s for s in range(size, 0, -1) if search.place([s * STEP] * 2)), 0)
        best = search.place([size * STEP]) if size else None
        # Rettangoli lunghi: ogni altezza campionata, ogni colonna, ogni riga.
        rectangles = []
        for h in (4, 6, 8, 10, 12, 15, 20):
            cells = math.ceil(h / STEP)
            winner = None
            for y in range(math.ceil(margin / STEP), rows - cells + 1):
                run = 0
                for x in range(cols):
                    free = (
                        x * STEP >= margin
                        and (x + 1) * STEP <= WIDTH - margin
                        and all(not occupied[yy][x] for yy in range(y, y + cells))
                    )
                    run = run + 1 if free else 0
                    if run and (winner is None or run * STEP > winner[2]):
                        winner = [(x - run + 1) * STEP, y * STEP, run * STEP, h]
            if winner:
                rectangles.append(winner)
        summaries.append(
            {
                "margin_mm": margin,
                "largest_square_mm": size * STEP,
                "single": best,
                "best_equal_pair_mm": pair * STEP,
                "pair": search.place([pair * STEP] * 2) if pair else None,
                "rectangles": rectangles,
            }
        )
        if best:
            x, y, w, h = best[0]
            drawing.rectangle(
                (x * scale, y * scale, (x + w) * scale, (y + h) * scale),
                outline=(0, 150, 40, 255),
                width=2,
            )
        with gzip.open(output / f"candidates-margin-{margin}.csv.gz", "wt", newline="") as stream:
            writer = csv.writer(stream)
            writer.writerow(["x_mm", "y_mm", "max_clear_square_mm", "reason"])
            for y in range(rows):
                for x in range(cols):
                    reason = reasons[y][x]
                    if x * STEP < margin or y * STEP < margin or (x + 1) * STEP > WIDTH - margin:
                        reason = "printer_margin"
                    writer.writerow([x * STEP, y * STEP, search.dp[y][x] * STEP, reason])
    overlay.save(output / "semantic-zones.png")
    (output / "geometry.json").write_text(
        json.dumps(
            {
                "source_sha256": SOURCE_HASH,
                "step_mm": STEP,
                "guard_mm_min": 0.35,
                "first_half_mm": [WIDTH, HEIGHT],
                "reserved": RESERVED,
                "results": summaries,
                "scope": "square anchors on 0.5 mm grid; pair maximizes smaller equal side",
            },
            indent=2,
        )
        + "\n"
    )
    return searches
