"""Chấm gop.py trên giọng tổng hợp của nhiều tên, so với cách so chữ (bench.py names).
Dùng: gop_names.py <models> <negatives.json> <thư mục wav tts> [<thư mục wav tts khác> ...]
Trần báo nhầm của mỗi tên = điểm cao nhất trên tiếng Việt trong Assets và trên câu của các tên khác."""
import json, os, sys
import numpy as np
import gop
from voice_cmd import norm

sys.stdout.reconfigure(encoding="utf-8")
M, NEG, DIRS = sys.argv[1], sys.argv[2], sys.argv[3:]
REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
NAMES = ["Trợ lý", "Robot", "Pờ lô", "Đu lô", "Xi bo", "Đu pi", "Lu na", "Mi na", "Lô la", "A ri", "Mi a", "Ê li", "Léc xi", "Li a"]
if os.environ.get("VOICE_NAMES"):   # ví dụ VOICE_NAMES="Vi ta" để chỉ chấm tên này
    NAMES = os.environ["VOICE_NAMES"].split(",")
LENGTHS = list(range(8, 38, 2))
z = gop.Zip(M)
tg = {n: z.tokenize(n + " ơi") for n in NAMES}


def scan(x):
    enc = z.encode(x)
    lat = {n: z.lattice(enc, tg[n]) for n in NAMES}
    best = {n: -1e9 for n in NAMES}
    for a in range(0, max(1, len(enc) - LENGTHS[0] + 1), 2):
        cum = z.greedy_cum(enc, a, LENGTHS[-1])
        for L in LENGTHS:
            if a + L > len(enc) or L > len(cum):
                break
            for n in NAMES:
                s = z.forward(*lat[n], a, a + L) - cum[L - 1]
                if s > best[n]:
                    best[n] = s
    return best


clips = {}   # tên -> [(giọng, điểm cả clip theo từng đích)]
for d in DIRS:
    for f in sorted(os.listdir(d)):
        if not f.startswith("tts_") or not (("tạm_dừng" in f) or ("bắt_đầu" in f)):
            continue
        voice = f.split("_")[1]
        for n in NAMES:
            if f.split("_")[2] == "".join(norm(n + " ơi")):
                clips.setdefault(n, []).append((voice, scan(gop.read16k(os.path.join(d, f)))))

data = json.load(open(NEG, encoding="utf-8"))
assets = [scan(gop.read16k(os.path.join(REPO, f))) for f, (dur, t) in data.items() if t.strip() and 0.5 <= dur <= 8]

print("Bắt đúng khi 0 báo nhầm, theo giọng. A = trần là tiếng Việt Assets (tình huống thật: chỉ dùng 1 tên);")
print("B = trần thêm cả câu của các tên khác (khắt khe, tên giống âm nhau tự cản nhau).\n")
print(f"{'tên':8s} {'trầnA':>6s} {'trầnB':>6s}  A: " + " ".join(f"{v:>9s}" for v in ("25hours", "vais1000", "vivos")) + "   B: vais1000")
for n in NAMES:
    ceil_a = max(a[n] for a in assets)
    ceil_b = max([ceil_a] + [s[n] for m, cs in clips.items() if m != n for _, s in cs])
    count = lambda ceil, voice: sum(s[n] > ceil for v, s in clips.get(n, []) if v == voice)
    total = lambda voice: sum(1 for v, _ in clips.get(n, []) if v == voice)
    print(f"{n:8s} {ceil_a:6.1f} {ceil_b:6.1f}     " + " ".join(f"{count(ceil_a, v)}/{total(v):<7d}" for v in ("25hours", "vais1000", "vivos"))
          + f"      {count(ceil_b, 'vais1000')}/{total('vais1000')}")
