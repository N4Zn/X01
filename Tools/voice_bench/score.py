"""Chấm bản thu giọng thật theo lines.txt (mỗi tên: gọi trơn + 2 lệnh). Hai cách:
  1. so chữ (STT + khớp mờ), có và không mớm tên;
  2. so âm tiết (gop.py): xác suất của "<tên> ơi" so với đường nghe ra tốt nhất.
Dùng: score.py <models> <wav>"""
import os, sys
import numpy as np, soundfile as sf, sherpa_onnx
import gop, voice_cmd

sys.stdout.reconfigure(encoding="utf-8")
M, WAV = sys.argv[1], sys.argv[2]
HERE = os.path.dirname(os.path.abspath(__file__))
STT = os.path.join(M, "sherpa-onnx-zipformer-vi-int8-2025-04-20")
NAMES = ["Trợ lý", "Lu na", "Mi na", "A ri", "Mi a", "Léc xi"]
COMMANDS = ["PAUSE", "RESUME"]
# Điểm cao nhất của "<tên> ơi" trên 557 file tiếng Việt trong Assets (gop_names.py, 2026-12-15): vượt số này = không báo nhầm.
CEILING_ASSETS = {"Trợ lý": -8.3, "Lu na": -7.2, "Mi na": -11.9, "A ri": -7.5, "Mi a": -11.3, "Léc xi": -18.1}


def recognizer(**kw):
    return sherpa_onnx.OfflineRecognizer.from_transducer(
        encoder=os.path.join(STT, "encoder-epoch-12-avg-8.int8.onnx"), decoder=os.path.join(STT, "decoder-epoch-12-avg-8.onnx"),
        joiner=os.path.join(STT, "joiner-epoch-12-avg-8.int8.onnx"), tokens=os.path.join(STT, "tokens.txt"), num_threads=4, **kw)


a, sr = sf.read(WAV, dtype="float32", always_2d=True)
a = a[:, 0]
assert sr == 16000, sr
if np.abs(a).max() < 0.02:
    sys.exit("Bản thu gần như im lặng: kiểm tra mic mặc định của Windows rồi thu lại.")
segs = gop.vad_segments(M, a)
lines = [l.strip() for l in open(os.path.join(HERE, "lines.txt"), encoding="utf-8") if l.strip()]
by_order = len(segs) == len(lines)
print(f"{len(segs)} đoạn tiếng nói / {len(lines)} dòng" + ("" if by_order else "  (LỆCH: ghép theo thứ tự không đáng tin, chỉ xem bảng điểm)"))

vocab = os.path.join(M, "bpe.vocab")
if not os.path.exists(vocab):
    with open(os.path.join(STT, "tokens.txt"), encoding="utf-8") as src, open(vocab, "w", encoding="utf-8") as dst:
        for i, line in enumerate(src):
            dst.write(f"{line.rsplit(' ', 1)[0]}\t{-i}\n")
hot = "/".join((n + " ơi").upper() for n in NAMES)
for label, rec, words in (("SO CHỮ, không mớm", recognizer(), None),
                          ("SO CHỮ, có mớm tên", recognizer(decoding_method="modified_beam_search", hotwords_score=1.5,
                                                          modeling_unit="bpe", bpe_vocab=vocab), hot)):
    texts = []
    for st, x in segs:
        s = rec.create_stream(words) if words else rec.create_stream()
        s.accept_waveform(sr, x)
        rec.decode_stream(s)
        texts.append((st + len(x) / sr, s.result.text))
    print(f"\n== {label}")
    for name in NAMES:
        voice_cmd.WAKE = {name: [" ".join(voice_cmd.norm(name + " ơi"))]}
        listener = voice_cmd.Listener()
        events = [e for t, x in texts for e, _ in listener.feed(t, x)]
        print(f"  {name:8s} nghe tên {len(events)}/6 lần, đúng {sum(c in events for c in COMMANDS)}/2 lệnh")
    print("  chữ máy chép:", " | ".join(t.lower() for _, t in texts))

print("\n== SO ÂM TIẾT (điểm > trần = bắt được, 0 báo nhầm theo tiếng Việt trong Assets)")
z = gop.Zip(M)
scores = [gop.best_scores(z, x, NAMES) for _, x in segs]
print(f"{'dòng đọc':26s}" + "".join(f"{n:>9s}" for n in NAMES))
for i, s in enumerate(scores):
    label = lines[i] if by_order else f"đoạn {i + 1}"
    print(f"{label:26s}" + "".join(f"{s[n]:9.1f}" for n in NAMES))
print(f"{'trần (Assets)':26s}" + "".join(f"{CEILING_ASSETS[n]:9.1f}" for n in NAMES))
if by_order:
    for n in NAMES:
        mine = [s[n] for s, l in zip(scores, lines) if l.lower().startswith(n.lower() + " ơi")]
        others = [s[n] for s, l in zip(scores, lines) if not l.lower().startswith(n.lower() + " ơi")]
        print(f"  {n:8s} bắt {sum(v > CEILING_ASSETS[n] for v in mine)}/{len(mine)} lần gọi; "
              f"điểm cao nhất ở câu của tên khác: {max(others):.1f}")
