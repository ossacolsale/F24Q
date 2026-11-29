"""Genera scene equivalenti per jsQR/ZXing e un foglio stampabile per caso."""
import argparse
from html import escape
from io import BytesIO
import json
from pathlib import Path
import random

from PIL import Image, ImageEnhance, ImageFilter
import qrcode
from qrcode.util import MODE_ALPHA_NUM, QRData

from study import LEVELS, SEED, qr_layout

SIDE = 600
CASES = ('misto-10', 'stress-storico')
CONDITIONS = {
    'integro': 410, 'ridotto': 310, 'molto-ridotto': 220, 'sfocatura': 360,
    'rotazione': 335, 'prospettiva': 345, 'contrasto': 350,
    'jpeg': 310, 'decentrato': 335, 'rumore': 330,
}


def symbol(text, level):
    qr = qrcode.QRCode(error_correction=LEVELS[level], box_size=8, border=4)
    qr.add_data(QRData(text, mode=MODE_ALPHA_NUM), optimize=0)
    qr.make()
    assert qr.version == qr_layout(len(text), level)[0]
    return qr.make_image().convert('L'), qr.version


def transform(image, condition, scale):
    canvas = Image.new('L', (SIDE, SIDE), 255)
    scaled = image.resize((scale, scale), Image.Resampling.BICUBIC)
    left = (SIDE - scale) // 2 + (115 if condition == 'decentrato' else 0)
    canvas.paste(scaled, (left, (SIDE - scale) // 2))
    if condition == 'sfocatura':
        return canvas.filter(ImageFilter.GaussianBlur(1.25))
    if condition == 'rotazione':
        return canvas.rotate(14, resample=Image.Resampling.BICUBIC, fillcolor=255)
    if condition == 'prospettiva':
        return canvas.transform(canvas.size, Image.Transform.PERSPECTIVE, (1.1,.10,-45,.04,1.03,-20,.00025,.00010),
                                Image.Resampling.BICUBIC, fillcolor=255)
    if condition == 'contrasto':
        return ImageEnhance.Contrast(canvas).enhance(.23)
    if condition == 'jpeg':
        temp = BytesIO()
        canvas.save(temp, 'JPEG', quality=18)
        temp.seek(0)
        return Image.open(temp).convert('L')
    if condition == 'rumore':
        rng = random.Random(SEED)
        pixels = list(canvas.tobytes())
        for index in rng.sample(range(len(pixels)), len(pixels) // 35):
            pixels[index] = rng.randrange(256)
        return Image.frombytes('L', canvas.size, bytes(pixels))
    return canvas


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('results', type=Path)
    args = parser.parse_args()
    root = args.results
    scenes = root / 'scenes'
    kit = root / 'kit-stampa'
    scenes.mkdir()
    kit.mkdir()
    data = json.loads((root / 'finalists.json').read_text())
    entries = []
    for name in CASES:
        labels = []
        candidates = [(candidate, 'M', text) for candidate, text in data[name].items()]
        candidates.extend(('json+zlib-9', level, data[name]['json+zlib-9']) for level in ('L','Q','H'))
        for candidate, level, text in candidates:
            layout = qr_layout(len(text), level)
            if not layout[0]:
                continue
            image, ver = symbol(text, level)
            key = f'{name}-{candidate}-{level}'
            for condition, scale in CONDITIONS.items():
                path = f'scenes/{key}-{condition}.gray'
                (root / path).write_bytes(transform(image, condition, scale).tobytes())
                entries.append(dict(case=name, candidate=candidate, level=level, version=ver,
                                    condition=condition, side=SIDE, file=path, text=text))
            if level == 'M':
                image.save(kit / f'{key}.png')
                width = (25 + 4*ver) * .40
                labels.append(f'<figure><img src="{key}.png" style="width:{width:.1f}mm" alt="QR sintetico">'
                              f'<figcaption>{escape(candidate)} · v{ver}-M · {width:.1f} mm</figcaption></figure>')
        (kit / (name+'.html')).write_text(
            '<!doctype html><html lang="it"><meta charset="utf-8"><title>Confronto F24Q</title>'
            '<style>@page{size:A4;margin:16mm}body{font:11pt sans-serif}main{display:grid;grid-template-columns:1fr 1fr;gap:5mm}'
            'figure{margin:0;break-inside:avoid}img{image-rendering:pixelated}hr{width:100mm;margin-left:0}</style>'
            f'<h1>Confronto F24Q · {name}</h1><p>QR sintetici. Stampa al 100% e misura la linea da 100 mm.</p>'
            '<hr><main>' + ''.join(labels) + '</main></html>')
    (root / 'scenes.json').write_text(json.dumps(entries, indent=2) + '\n')


if __name__ == '__main__':
    main()
