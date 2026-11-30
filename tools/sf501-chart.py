#!/usr/bin/env python3
"""SF-501: render PSS / temperature charts as PNG (needs Pillow).

Usage: python tools/sf501-chart.py [evidence_dir]
Reads raw/*-samples.csv and writes <evidence_dir>/<name>-chart.png.
"""
import csv
import os
import sys

from PIL import Image, ImageDraw, ImageFont

SCALE = 2
WIDTH = 960
HEIGHT = 420
LEFT = 82
RIGHT = 74
TOP = 68
BOTTOM = 78

BG = (255, 255, 255)
GRID = (232, 235, 240)
AXIS = (154, 165, 177)
TEXT = (62, 76, 89)
TITLE = (31, 41, 51)
PSS_COLOR = (37, 99, 235)
CPU_COLOR = (180, 83, 9)
SOC_COLOR = (217, 119, 6)
BATT_COLOR = (5, 150, 105)


def font(size, bold=False):
    candidates = [
        r'C:\Windows\Fonts\segoeuib.ttf' if bold else r'C:\Windows\Fonts\segoeui.ttf',
        r'C:\Windows\Fonts\msyhbd.ttc' if bold else r'C:\Windows\Fonts\msyh.ttc',
    ]
    for path in candidates:
        if os.path.exists(path):
            try:
                return ImageFont.truetype(path, size)
            except OSError:
                pass
    return ImageFont.load_default()


def load(path):
    rows = []
    with open(path, newline='', encoding='utf-8-sig') as handle:
        for row in csv.DictReader(handle):
            try:
                rows.append({
                    't': float(row['t_sec']),
                    'pss': float(row['pss_kb']) / 1024.0 if row['pss_kb'] else None,
                    'cpu': float(row['cpu_temp_c']) if row['cpu_temp_c'] else None,
                    'soc': float(row['soc_temp_c']) if row['soc_temp_c'] else None,
                    'batt': float(row['battery_temp_c']) if row['battery_temp_c'] else None,
                })
            except (ValueError, KeyError):
                continue
    return rows


def nice_max(value, step):
    if value <= 0:
        return step
    return ((int(value) // int(step)) + 1) * step


def draw_series(draw, points, color, width):
    if len(points) > 1:
        draw.line(points, fill=color, width=width, joint='curve')


def render(rows, title, out_path):
    width, height = WIDTH * SCALE, HEIGHT * SCALE
    left, right, top, bottom = LEFT * SCALE, RIGHT * SCALE, TOP * SCALE, BOTTOM * SCALE
    plot_w = width - left - right
    plot_h = height - top - bottom
    t_max = max(r['t'] for r in rows) or 1.0
    pss_max = nice_max(max((r['pss'] or 0) for r in rows), 100)
    temps = [r[k] for r in rows for k in ('cpu', 'soc', 'batt') if r[k] is not None]
    temp_min = int(min(temps) - 1)
    temp_max = int(max(temps) + 2)

    image = Image.new('RGB', (width, height), BG)
    draw = ImageDraw.Draw(image)
    title_font = font(17 * SCALE, bold=True)
    tick_font = font(11 * SCALE)
    axis_font = font(11 * SCALE)
    legend_font = font(11 * SCALE)

    draw.text((left, 20 * SCALE), title, fill=TITLE, font=title_font)

    for i in range(5):
        value = pss_max * i / 4.0
        yy = top + plot_h - plot_h * i / 4.0
        draw.line([(left, yy), (width - right, yy)], fill=GRID, width=SCALE)
        label = '%d' % int(value)
        draw.text((left - 10 * SCALE, yy), label, fill=TEXT, font=tick_font, anchor='rm')
        right_label = '%d' % int(temp_min + (temp_max - temp_min) * i / 4.0)
        draw.text((width - right + 10 * SCALE, yy), right_label, fill=TEXT, font=tick_font, anchor='lm')

    for i in range(6):
        xx = left + plot_w * i / 5.0
        draw.line([(xx, top), (xx, top + plot_h)], fill=(244, 246, 249), width=SCALE)
        draw.text((xx, top + plot_h + 10 * SCALE), '%d' % int(t_max * i / 5.0), fill=TEXT, font=tick_font, anchor='ma')

    draw.line([(left, top + plot_h), (width - right, top + plot_h)], fill=AXIS, width=SCALE)
    draw.text((left, top - 16 * SCALE), 'PSS (MB)', fill=PSS_COLOR, font=axis_font, anchor='lm')
    draw.text((width - right, top - 16 * SCALE), 'temperature (C)', fill=CPU_COLOR, font=axis_font, anchor='rm')
    draw.text((left + plot_w // 2, top + plot_h + 34 * SCALE), 'seconds', fill=TEXT, font=axis_font, anchor='mm')

    def x(t):
        return left + plot_w * t / t_max

    def y_pss(v):
        return top + plot_h - plot_h * v / pss_max

    def y_temp(v):
        return top + plot_h - plot_h * (v - temp_min) / (temp_max - temp_min)

    draw_series(draw, [(x(r['t']), y_pss(r['pss'])) for r in rows if r['pss'] is not None], PSS_COLOR, 2 * SCALE)
    draw_series(draw, [(x(r['t']), y_temp(r['cpu'])) for r in rows if r['cpu'] is not None], CPU_COLOR, 2 * SCALE)
    draw_series(draw, [(x(r['t']), y_temp(r['soc'])) for r in rows if r['soc'] is not None], SOC_COLOR, SCALE)
    draw_series(draw, [(x(r['t']), y_temp(r['batt'])) for r in rows if r['batt'] is not None], BATT_COLOR, SCALE)

    legend = [(PSS_COLOR, 'PSS'), (CPU_COLOR, 'CPU temp'), (SOC_COLOR, 'SOC temp'), (BATT_COLOR, 'battery temp')]
    lx = left
    for color, label in legend:
        draw.line([(lx, height - 22 * SCALE), (lx + 20 * SCALE, height - 22 * SCALE)], fill=color, width=3 * SCALE)
        draw.text((lx + 26 * SCALE, height - 22 * SCALE), label, fill=TEXT, font=legend_font, anchor='lm')
        lx += 140 * SCALE

    image = image.resize((WIDTH, HEIGHT), Image.LANCZOS)
    image.save(out_path)


def main():
    evidence = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'docs', 'evidence', 'sf501')
    raw = os.path.join(evidence, 'raw')
    titles = {
        'long30': 'SF-501 | 30-minute video: PSS and temperature',
        'realtime-ml': 'SF-501 | 10-minute live captions (multilingual 340 MB)',
        'realtime-zh': 'SF-501 | 10-minute live captions (Chinese 25 MB)',
    }
    for name in sorted(titles):
        csv_path = os.path.join(raw, name + '-samples.csv')
        if not os.path.exists(csv_path):
            print('skip (no csv):', name)
            continue
        rows = load(csv_path)
        if not rows:
            print('skip (empty):', name)
            continue
        out = os.path.join(evidence, name + '-chart.png')
        render(rows, titles[name], out)
        print('wrote', os.path.basename(out))


if __name__ == '__main__':
    main()
