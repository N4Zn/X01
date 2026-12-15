"""Chấm bản thu giọng thật theo lines.txt bằng so âm tiết (gop.py): mỗi tên 3 dòng (gọi trơn, + tạm dừng, + chạy tiếp đi).
Dùng: score.py <models> <wav>"""
import os, sys
import numpy as np, soundfile as sf
import gop

sys.stdout.reconfigure(encoding="utf-8")
M, WAV = sys.argv[1], sys.argv[2]
HERE = os.path.dirname(os.path.abspath(__file__))
# Trần = điểm cao nhất của từng tên trên 557 file tiếng Việt trong Assets (stage1.py, 2026-12-15). Vượt trần = bắt được, 0 báo nhầm.
PHRASES = ["Xu mi ô ơi", "Xu mi ô"]
CEILING = {"Xu mi ô ơi": -25.3, "Xu mi ô": -18.3}

a, sr = sf.read(WAV, dtype="float32", always_2d=True)
a = a[:, 0]
assert sr == 16000, sr
if np.abs(a).max() < 0.02:
    sys.exit("Bản thu gần như im lặng: kiểm tra mic mặc định của Windows rồi thu lại.")
segs = gop.vad_segments(M, a)
lines = [l.strip() for l in open(os.path.join(HERE, "lines.txt"), encoding="utf-8") if l.strip()]
by_order = len(segs) == len(lines)
print(f"{len(segs)} đoạn tiếng nói / {len(lines)} dòng" + ("" if by_order else "  (LỆCH: không ghép theo thứ tự được, chỉ xem bảng điểm)"))

z = gop.Zip(M)
scores = [gop.best_scores(z, x, PHRASES, lengths=range(8, 42, 2), suffix="") for _, x in segs]
print(f"\n{'dòng đọc':28s}" + "".join(f"{p:>12s}" for p in PHRASES))
for i, s in enumerate(scores):
    label = lines[i] if by_order else f"đoạn {i + 1}"
    print(f"{label:28s}" + "".join(f"{s[p]:11.1f}{'*' if s[p] > CEILING[p] else ' '}" for p in PHRASES))
print(f"{'trần (Assets)':28s}" + "".join(f"{CEILING[p]:12.1f}" for p in PHRASES))
print("(* = vượt trần)")

print("\nTổng kết: số đoạn vượt trần của từng tên (mỗi tên đọc 5 dòng; \"Xu mi ô\" nằm trong \"Xu mi ô ơi\" nên đoạn có ơi cũng vượt trần tên không ơi)")
for p in PHRASES:
    over = sorted(s[p] - CEILING[p] for s in scores if s[p] > CEILING[p])
    print(f"  {p:12s} {len(over):2d} đoạn vượt trần" + (f", chênh {over[0]:+.1f}..{over[-1]:+.1f}" if over else ""))
print("Đoạn nào ngoài lời đọc (nói chuyện, tiếng ồn) mà vượt trần = báo nhầm thật; xem dòng có dấu * ở bảng trên.")

# Phương án nhận cả hai: gọi có ơi hay không ơi đều là gọi bot (đoạn nào vượt trần của MỘT trong hai đích).
margins = [max(s[p] - CEILING[p] for p in PHRASES) for s in scores]
print("\nNHẬN CẢ HAI (có ơi hoặc không ơi): chênh = đích tốt nhất trừ trần của nó")
for i, m in enumerate(margins):
    label = lines[i] if by_order else f"đoạn {i + 1}"
    print(f"  {label:28s}{m:+7.1f} {'BẮT' if m > 0 else 'trượt'}")
if by_order:
    print(f"  => bắt {sum(m > 0 for m in margins)}/{len(margins)} dòng, chênh nhỏ nhất {min(margins):+.1f}")
else:
    print(f"  => {sum(m > 0 for m in margins)}/{len(margins)} đoạn vượt (đoạn nói chuyện mà BẮT = báo nhầm)")
