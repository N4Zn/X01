"""Chấm gop.py trên bản thu vòng 1 (Trợ lý ơi, Robot ơi) với đoạn tiếng Việt trong Assets làm mẫu âm sai.
Dùng: gop_eval.py <models> <voice_round1.wav> <negatives.json>"""
import json, os, sys
import numpy as np
import gop

sys.stdout.reconfigure(encoding="utf-8")
M, WAV, NEG = sys.argv[1:4]
REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OCC = {   # giây (đầu, cuối) các lần gọi trong bản thu vòng 1, lấy từ mốc từ của STT
    "trợ lý ơi": [(5.70, 6.55), (9.30, 10.06), (19.65, 20.22)],
    "robot ơi": [(6.56, 7.50), (11.50, 12.40), (21.76, 22.33)],
}
TARGETS = ["trợ lý ơi", "robot ơi", "pờ lô ơi", "xi bo ơi", "đu lô ơi"]
LENGTHS = list(range(8, 38, 2))
z = gop.Zip(M)
tg = {t: z.tokenize(t) for t in TARGETS}
lat_cache = {}


def scan_segment(x):
    """{đích: [(giây đầu, giây cuối, điểm)]} cho mọi cửa sổ trong đoạn x."""
    enc = z.encode(x)
    lat = {t: z.lattice(enc, tg[t]) for t in TARGETS}
    out = {t: [] for t in TARGETS}
    for a in range(0, max(1, len(enc) - LENGTHS[0] + 1), 2):
        cum = z.greedy_cum(enc, a, LENGTHS[-1])
        for L in LENGTHS:
            if a + L > len(enc) or L > len(cum):
                break
            for t in TARGETS:
                out[t].append((a / gop.FPS, (a + L) / gop.FPS, z.forward(*lat[t], a, a + L) - cum[L - 1]))
    return out


# ---- bản thu vòng 1
x = gop.read16k(WAV)
pos = {t: [] for t in OCC}
neg = {t: [] for t in TARGETS}
for start, seg in gop.vad_segments(M, x):
    res = scan_segment(seg)
    for t in TARGETS:
        wins = [(start + a, start + b, s) for a, b, s in res[t]]
        occ = OCC.get(t, [])
        inside = [s for a, b, s in wins if any(a >= o0 - 0.2 and b <= o1 + 0.2 for o0, o1 in occ)]
        outside = [(s, a) for a, b, s in wins if not any(a < o1 + 0.3 and b > o0 - 0.3 for o0, o1 in occ)]
        for o0, o1 in occ:
            if o0 >= start - 0.1 and o1 <= start + len(seg) / 16000 + 0.1:
                pos[t].append(max(s for a, b, s in wins if a >= o0 - 0.2 and b <= o1 + 0.2))
        if outside:
            neg[t].append(("vòng 1 @%.1fs" % max(outside)[1] if False else f"vòng1 {start:.0f}s", max(s for s, _ in outside)))

# ---- tiếng Việt khác (Assets)
data = json.load(open(NEG, encoding="utf-8"))
files = [f for f, (d, t) in data.items() if t.strip() and 0.5 <= d <= 8]
for i, f in enumerate(files):
    res = scan_segment(gop.read16k(os.path.join(REPO, f)))
    for t in TARGETS:
        if res[t]:
            neg[t].append((os.path.basename(f), max(s for _, _, s in res[t])))

print(f"\nmẫu âm sai: {len(files)} file Assets + các đoạn vòng 1 (điểm cao = giống đích)\n")
for t in TARGETS:
    worst = sorted(neg[t], key=lambda p: -p[1])[:3]
    ceiling = worst[0][1]
    line = f"{t:10s} "
    if t in pos:
        line += f"gọi đúng: {' '.join(f'{p:6.1f}' for p in pos[t])} -> bắt {sum(p > ceiling for p in pos[t])}/{len(pos[t])} khi 0 báo nhầm | "
    print(line + "sai cao nhất: " + ", ".join(f"{s:.1f} ({n})" for n, s in worst))
