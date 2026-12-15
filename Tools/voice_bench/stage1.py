"""Bước 1 (chỉ nhận tên, so âm tiết): chấm danh sách tên có/không "ơi" bằng giọng tổng hợp, tiếng Việt Assets và câu dễ nhầm.
Dùng: stage1.py <models> <negatives.json> [tên1,tên2,...]   (tên cách nhau dấu phẩy; mặc định là danh sách bên dưới)
Điểm = log P(tên | cửa sổ) - log P(đường nghe tốt nhất). Bắt được khi điểm > trần (điểm cao nhất trên tiếng Việt Assets)."""
import json, os, sys
import numpy as np, sherpa_onnx
import gop

sys.stdout.reconfigure(encoding="utf-8")
M, NEG = sys.argv[1], sys.argv[2]
PHRASES = (sys.argv[3] if len(sys.argv) > 3 else "Xu mi ô,Xu ni ô,Xu mi ô ơi,Xu ni ô ơi,Vi ta ơi,Xu ta ơi").split(",")
REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
VOICES = {"vais1000": "vits-piper-vi_VN-vais1000-medium-int8/vi_VN-vais1000-medium.onnx",
          "25hours": "vits-piper-vi_VN-25hours_single-low-int8/vi_VN-25hours_single-low.onnx",
          "vivos": "vits-piper-vi_VN-vivos-x_low-int8/vi_VN-vivos-x_low.onnx"}
FOLLOW = ["tạm dừng", "chạy tiếp đi"]            # lệnh đọc liền sau tên, như cô nói thật
SPEEDS = [0.85, 1.0, 1.25]
CONFUSABLE = ["Con tung đồng xu lên nào, xu ơi.", "Bé Mi ơi, con ngồi xuống nào.", "Bé Ni ơi, con vào vị trí.",
              "Bé Xu ơi, con ngồi xuống nào.", "Ô ơi, mở ô ra nào.", "Bạn Xu và bạn Mi ơi, vào vị trí.",
              "Vì ta là bạn của nhau ơi.", "Cô ơi, vì ta chơi nhiều quá.", "Bé khỏe mạnh cần ăn nhiều vitamin ơi.",
              "Hôm nay ăn mì, tạm dừng.", "Các con ngồi xuống nào, cô bắt đầu nhé."]
LEN = range(8, 42, 2)
z = gop.Zip(M)
tok = {p: z.tokenize(p) for p in PHRASES}


def best(x):
    enc = z.encode(x)
    lat = {p: z.lattice(enc, tok[p]) for p in PHRASES}
    out = {p: -1e9 for p in PHRASES}
    for a in range(0, max(1, len(enc) - LEN[0] + 1), 2):
        cum = z.greedy_cum(enc, a, LEN[-1])
        for L in LEN:
            if a + L > len(enc) or L > len(cum):
                break
            for p in PHRASES:
                out[p] = max(out[p], z.forward(*lat[p], a, a + L) - cum[L - 1])
    return out


def speech(tts, text, speed):
    a = tts.generate(text, sid=0, speed=speed)
    x = np.array(a.samples, np.float32)
    n = int(len(x) * 16000 / a.sample_rate)
    x = (np.fft.irfft(np.fft.rfft(x)[: n // 2 + 1], n) * n / len(x)).astype(np.float32)
    return np.concatenate([np.zeros(4000, np.float32), x, np.zeros(4000, np.float32)])


def make_tts(rel):
    d = os.path.dirname(os.path.join(M, rel))
    return sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
        vits=sherpa_onnx.OfflineTtsVitsModelConfig(model=os.path.join(M, rel), tokens=os.path.join(d, "tokens.txt"),
                                                   data_dir=os.path.join(d, "espeak-ng-data")), num_threads=4)))


data = json.load(open(NEG, encoding="utf-8"))
assets = [best(gop.read16k(os.path.join(REPO, f))) for f, (d, t) in data.items() if t.strip() and 0.5 <= d <= 8]
ceil = {p: max(a[p] for a in assets) for p in PHRASES}

hits = {p: {} for p in PHRASES}
own = {p: [] for p in PHRASES}                 # điểm đích p trên clip của chính p
cross = {q: {p: [] for p in PHRASES} for q in PHRASES}   # clip của q, điểm đích p
for voice, rel in VOICES.items():
    tts = make_tts(rel)
    for q in PHRASES:
        for cmd in FOLLOW:
            for sp in SPEEDS:
                sc = best(speech(tts, f"{q}, {cmd}.", sp))
                for p in PHRASES:
                    cross[q][p].append(sc[p])
                h, n = hits[q].get(voice, (0, 0))
                hits[q][voice] = (h + (sc[q] > ceil[q]), n + 1)

print(f"{'tên':14s}{'trần Assets':>12s}   bắt đúng (giọng tổng hợp, 0 báo nhầm trên Assets)")
for p in PHRASES:
    print(f"{p:14s}{ceil[p]:12.1f}   " + "  ".join(f"{v}:{h}/{n}" for v, (h, n) in hits[p].items()))

print("\nNhầm lẫn giữa các tên (trung bình điểm; hàng = câu được đọc, cột = tên đang dò):")
print(f"{'':14s}" + "".join(f"{p:>13s}" for p in PHRASES))
for q in PHRASES:
    print(f"{q:14s}" + "".join(f"{np.mean(cross[q][p]):13.1f}" for p in PHRASES))

print("\nCâu dễ nhầm (giọng vais1000): điểm từng tên; * = vượt trần Assets")
tts = make_tts(VOICES["vais1000"])
print(f"{'':14s}" + "".join(f"{p:>13s}" for p in PHRASES))
for text in CONFUSABLE:
    s = best(speech(tts, text, 1.0))
    print("".join(f"{s[p]:12.1f}{'*' if s[p] > ceil[p] else ' '}" for p in PHRASES) + f"  | {text}")
