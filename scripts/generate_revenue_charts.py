"""Generate the Elekeza 2027 revenue charts as a standalone SVG.

Numbers come from docs/archive/previous-sets/commercial/financial-model.html (preset scenarios).
Run: python scripts/generate_revenue_charts.py
Output: docs/archive/previous-sets/commercial/revenue-charts.svg
"""
from pathlib import Path

SCENARIOS = [
    # name, colour, quarterly revenue (KSh), exit MRR, year-one revenue, net cash
    ("Worst", "#a33b1f", [0, 16_000, 56_000, 92_000], 30_000, 164_000, -2_396_500),
    ("Baseline", "#0f6b5c", [120_000, 285_000, 480_000, 615_000], 200_000, 1_500_000, -1_984_000),
    ("Best", "#c9a227", [830_000, 1_400_000, 1_802_000, 1_994_000], 630_000, 6_026_000, 938_260),
]

W, H = 980, 520
PAD = 56


def esc(s: str) -> str:
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def money(v: float) -> str:
    if abs(v) >= 1_000_000:
        return f"{v/1_000_000:.1f}M"
    if abs(v) >= 1_000:
        return f"{v/1_000:.0f}k"
    return f"{v:.0f}"


def main() -> None:
    parts = [
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}" '
        f'font-family="Georgia, serif" role="img" aria-label="Elekeza 2027 revenue scenarios">',
        f'<rect width="{W}" height="{H}" fill="#fbf9f6"/>',
        f'<text x="{PAD}" y="42" font-size="24" fill="#1c1b1a">Elekeza 2027 — modelled revenue</text>',
        f'<text x="{PAD}" y="66" font-size="13" fill="#6b6560">Assumptions, not validated sales. '
        f'Amounts in KSh. Source: financial-model.html</text>',
    ]

    # Panel 1: quarterly revenue, grouped bars
    top, bottom = 100, 300
    left, right = PAD, W - PAD
    max_q = max(max(s[2]) for s in SCENARIOS)
    plot_h = bottom - top
    group_w = (right - left) / 4
    bar_w = group_w / 4.2
    parts.append(f'<line x1="{left}" y1="{bottom}" x2="{right}" y2="{bottom}" stroke="#dcd6cf"/>')
    parts.append(f'<text x="{left}" y="{top-12}" font-size="13" fill="#6b6560">Quarterly revenue</text>')
    for qi in range(4):
        gx = left + qi * group_w
        parts.append(f'<text x="{gx + group_w/2}" y="{bottom+20}" font-size="12" text-anchor="middle" '
                     f'fill="#6b6560">Q{qi+1}</text>')
        for si, (name, colour, q, *_rest) in enumerate(SCENARIOS):
            v = q[qi]
            h = 0 if max_q == 0 else v / max_q * plot_h
            x = gx + group_w * 0.18 + si * bar_w
            y = bottom - h
            parts.append(f'<rect x="{x:.1f}" y="{y:.1f}" width="{bar_w*0.86:.1f}" height="{h:.1f}" '
                         f'fill="{colour}" opacity="0.9"/>')
            if v:
                parts.append(f'<text x="{x + bar_w*0.43:.1f}" y="{y-4:.1f}" font-size="10" '
                             f'text-anchor="middle" fill="#6b6560">{money(v)}</text>')

    # Legend
    lx = left
    for name, colour, *_ in SCENARIOS:
        parts.append(f'<rect x="{lx}" y="318" width="11" height="11" fill="{colour}"/>')
        parts.append(f'<text x="{lx+17}" y="328" font-size="12" fill="#1c1b1a">{esc(name)}</text>')
        lx += 110

    # Panel 2: year-one revenue vs net cash, dots on a zero line
    top2, bottom2 = 380, 470
    parts.append(f'<text x="{left}" y="{top2-14}" font-size="13" fill="#6b6560">'
                 f'Year-one revenue and net operating cash</text>')
    span = 6_026_000
    scale = (right - left) / span
    zero_x = left + (span * 0.5) * 0  # zero at left; all values share the same axis
    parts.append(f'<line x1="{left}" y1="{bottom2+6}" x2="{right}" y2="{bottom2+6}" stroke="#dcd6cf"/>')
    for i, (name, colour, _q, mrr, rev, net) in enumerate(SCENARIOS):
        y = top2 + i * 30
        parts.append(f'<text x="{left}" y="{y+4}" font-size="12" fill="#1c1b1a">{name}</text>')
        parts.append(f'<rect x="{left+80}" y="{y-9}" width="{rev*scale:.1f}" height="11" '
                     f'fill="{colour}" opacity="0.85"/>')
        parts.append(f'<text x="{left+86+rev*scale:.1f}" y="{y+2}" font-size="11" fill="#6b6560">'
                     f'revenue {money(rev)}</text>')
        nx = left + 80
        ny = y + 14
        parts.append(f'<text x="{left+80}" y="{ny+9}" font-size="11" '
                     f'fill="{"#0f6b5c" if net >= 0 else "#a33b1f"}">'
                     f'net cash {money(net)} · exit MRR {money(mrr)}</text>')

    parts.append(f'<text x="{left}" y="{H-18}" font-size="11" fill="#6b6560">'
                 f'Charts are plans. Replace assumptions with measured values after the first five '
                 f'sales conversations.</text>')
    parts.append("</svg>")

    out = Path(__file__).resolve().parent.parent / "docs" / "commercial" / "revenue-charts.svg"
    out.write_text("\n".join(parts), encoding="utf-8")
    print(f"wrote {out}")


if __name__ == "__main__":
    main()
