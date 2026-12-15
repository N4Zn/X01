"""Danh sách đen: câu NGHE GẦN GIỐNG tên gọi nhưng không phải ("Xu mi ơi", "Xu ơi"...). Một đoạn chỉ tính là gọi khi
    điểm(tên đích) - điểm(câu đen cao nhất) >= --delta
(cả hai là log-xác-suất cùng thang, nên hiệu = "đích hơn câu đen bao nhiêu"). Chạy file này để chọn delta.
Dùng: blacklist.py <models> [--wav file.wav ...]   dương = đoạn trong các file wav (mỗi đoạn VAD là 1 mẫu)
       --neg file.wav ...                           âm thật (đã thu "Xu mi ơi", "Xu ơi"...)
Không có --wav/--neg thì chỉ chạy giọng tổng hợp."""
import argparse, os, sys
import numpy as np, sherpa_onnx
import gop

sys.stdout.reconfigure(encoding="utf-8")
ap = argparse.ArgumentParser()
ap.add_argument("models")
ap.add_argument("--wav", nargs="*", default=[])
ap.add_argument("--neg", nargs="*", default=[])
args = ap.parse_args()
M = args.models

TARGETS = {"Xu mi ô ơi": -25.3, "Xu mi ô": -18.3}                      # trần Assets (stage1.py)
# KHÔNG đưa câu con của tên đích vào ("Mi ô ơi", "Xu mi", "Mi ơi"): cửa sổ trượt luôn khớp chúng khi cô gọi đúng.
BLACK = ["Xu mi ơi", "Xu ơi", "Xua ơi", "Xui ơi", "Xô mi ơi", "Xu ni ơi", "Xu ô ơi", "Xô mi", "Xu mi ô ô ơi"]
NEG_SAY = ["Xu mi ơi", "Xu ơi", "Xua ơi", "Xui ơi", "Xô mi ơi", "Mi ô ơi", "Xu ni ơi", "Mi ơi", "Xu ô ơi"]
FOLLOW = ["", ", tạm dừng", ", chạy tiếp đi"]
VOICES = {"vais1000": "vits-piper-vi_VN-vais1000-medium-int8/vi_VN-vais1000-medium.onnx"}
ALL = list(TARGETS) + BLACK
z = gop.Zip(M)
LEN = range(8, 42, 3)


def score(x):
    s = gop.best_scores(z, x, ALL, lengths=LEN, suffix="")
    t = {p: s[p] - TARGETS[p] for p in TARGETS}                         # chênh trần của đích
    p = max(t, key=t.get)
    black = max(BLACK, key=lambda b: s[b])
    return p, t[p], s[p] - s[black], black                              # đích mạnh nhất, chênh trần, hiệu với câu đen cao nhất


def pad(x):
    return np.concatenate([np.zeros(4000, np.float32), x, np.zeros(4000, np.float32)])


def tts_clip(tts, text, speed):
    a = tts.generate(text, sid=0, speed=speed)
    x = np.array(a.samples, np.float32)
    n = int(len(x) * 16000 / a.sample_rate)
    return pad((np.fft.irfft(np.fft.rfft(x)[: n // 2 + 1], n) * n / len(x)).astype(np.float32))


def file_segments(path):
    return [pad(s) for _, s in gop.vad_segments(M, gop.read16k(path))]


def rows(label, clips):
    out = []
    for text, x in clips:
        p, m, d, b = score(x)
        out.append((text, p, m, d, b))
    return label, out


sets = []
pos = [(os.path.basename(f) + f"#{i + 1}", x) for f in args.wav for i, x in enumerate(file_segments(f))]
if pos:
    sets.append(rows("DƯƠNG thật (tên gọi đúng)", pos))
neg = [(os.path.basename(f) + f"#{i + 1}", x) for f in args.neg for i, x in enumerate(file_segments(f))]
if neg:
    sets.append(rows("ÂM thật (câu đen)", neg))
for voice, rel in VOICES.items():
    d = os.path.dirname(os.path.join(M, rel))
    tts = sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
        vits=sherpa_onnx.OfflineTtsVitsModelConfig(model=os.path.join(M, rel), tokens=os.path.join(d, "tokens.txt"),
                                                   data_dir=os.path.join(d, "espeak-ng-data")), num_threads=4)))
    sets.append(rows(f"DƯƠNG tổng hợp ({voice})", [(f"{n}{f}", tts_clip(tts, f"{n}{f}.", sp)) for n in TARGETS for f in FOLLOW for sp in (0.9, 1.1)]))
    sets.append(rows(f"ÂM tổng hợp ({voice})", [(f"{n}{f}", tts_clip(tts, f"{n}{f}.", sp)) for n in NEG_SAY for f in FOLLOW[:2] for sp in (0.9, 1.1)]))

for label, r in sets:
    print(f"\n== {label}: {len(r)} mẫu   (chênh = đích - trần; hiệu = đích - câu đen cao nhất)")
    for text, p, m, d, b in r:
        print(f"  {text:34s} đích {p:11s} chênh {m:+6.1f}  hiệu {d:+6.1f}  (đen cao nhất: {b})")

print("\nTổng kết hiệu (đích - câu đen):")
for label, r in sets:
    ds = sorted(d for _, _, m, d, _ in r)
    print(f"  {label:34s} nhỏ nhất {ds[0]:+6.1f}  trung vị {ds[len(ds) // 2]:+6.1f}  lớn nhất {ds[-1]:+6.1f}")
