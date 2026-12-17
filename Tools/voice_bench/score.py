"""Chấm bản thu giọng thật bằng so âm tiết (gop.py). lines.txt: "+ câu" = phải bắt, "- câu" = câu dễ nhầm, không được bắt.
record.ps1 ghi mốc thời gian từng dòng vào <wav>.times nên không cần cắt bằng VAD.
Dùng: score.py <models> <wav>"""
import os, sys
import numpy as np, soundfile as sf
import gop

sys.stdout.reconfigure(encoding="utf-8")
M, WAV = sys.argv[1], sys.argv[2]
HERE = os.path.dirname(os.path.abspath(__file__))
# Câu đích viết theo âm tiết Việt ("Santa ơi" viết liền bắt kém hơn).
# Trần = điểm cao nhất trên tiếng Việt trong Assets (stage1.py, 2026-12-17). Vượt trần = bắt được.
TARGET, CEILING = "san ta ơi", -13.4

a, sr = sf.read(WAV, dtype="float32", always_2d=True)
a = a[:, 0]
assert sr == 16000, sr
if np.abs(a).max() < 0.02:
    sys.exit("Bản thu gần như im lặng: kiểm tra mic mặc định của Windows rồi thu lại.")
lines = [l.strip() for l in open(os.path.join(HERE, "lines.txt"), encoding="utf-8") if l.strip()]
ends = [float(t) for t in open(WAV + ".times", encoding="utf-8-sig").read().split()]
assert len(ends) == len(lines), f"{len(ends)} mốc / {len(lines)} dòng: thu lại"

z = gop.Zip(M)
rows, start = [], 0.0
for line, end in zip(lines, ends):
    x = a[int(start * sr):int(end * sr)]
    start = end
    x = np.concatenate([np.zeros(4000, np.float32), x, np.zeros(4000, np.float32)])
    s = gop.best_scores(z, x, [TARGET], lengths=range(8, 42, 2), suffix="")[TARGET]
    rows.append((line[0] == "+", line[2:], s - CEILING))
    print(f"  {'phải bắt' if rows[-1][0] else 'dễ nhầm ':9s} {rows[-1][2]:+7.1f} {'BẮT' if s > CEILING else '---'}  {line[2:]}", flush=True)

pos = [m for p, _, m in rows if p]
neg = [m for p, _, m in rows if not p]
print(f"\nBắt đúng {sum(m > 0 for m in pos)}/{len(pos)}, thấp nhất {min(pos):+.1f}")
print(f"Báo nhầm {sum(m > 0 for m in neg)}/{len(neg)}, cao nhất {max(neg):+.1f}")
print("(số = điểm trừ trần; dương là máy coi như được gọi)")
