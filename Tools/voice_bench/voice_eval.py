"""Chấm đường ống lệnh giọng nói: wav (16 kHz) -> silero VAD cắt đoạn -> STT zipformer-vi -> Listener -> so với kịch bản.
Dùng: voice_eval.py <models_dir> <silero_vad.onnx> <wav>"""
import os, sys
import numpy as np, soundfile as sf, sherpa_onnx
sys.stdout.reconfigure(encoding="utf-8")
sys.path.insert(0, os.path.dirname(__file__))
from voice_cmd import Listener

M, VAD, WAV = sys.argv[1], sys.argv[2], sys.argv[3]

SCRIPT = [  # (câu cô đọc, sự kiện mong đợi khi chạy trọn kịch bản)
    ("Xplore ơi", "ARMED"), ("Trợ lý ơi", "ARMED"), ("Robot ơi", "ARMED"),
    ("Xplore ơi, tạm dừng", "PAUSE"), ("Trợ lý ơi, tạm dừng", "PAUSE"), ("Robot ơi, tạm dừng", "PAUSE"),
    ("Xplore ơi, dừng lại", "PAUSE"), ("Xplore ơi, chạy tiếp đi", "RESUME"), ("Trợ lý ơi, chạy tiếp đi", "RESUME"),
    ("Robot ơi, chạy tiếp đi", "RESUME"), ("Xplore ơi, dừng", "PAUSE"), ("Xplore ơi, kết thúc game", "STOP"),
    ("Xplore ơi, bắt đầu", "START"),
    ("Tạm dừng", None), ("Các con ngồi xuống nào", None), ("Cô ơi, bạn Minh đâu rồi", None),
    ("Chạy tiếp đi", None), ("Dừng lại", None),
    ("Xplore ơi", "ARMED"), ("tạm dừng", "PAUSE"),
]

a, sr = sf.read(WAV, dtype="float32", always_2d=True); a = a[:, 0]
assert sr == 16000, sr
d = os.path.join(M, "sherpa-onnx-zipformer-vi-int8-2025-04-20")
rec = sherpa_onnx.OfflineRecognizer.from_transducer(encoder=os.path.join(d, "encoder-epoch-12-avg-8.int8.onnx"),
    decoder=os.path.join(d, "decoder-epoch-12-avg-8.onnx"), joiner=os.path.join(d, "joiner-epoch-12-avg-8.int8.onnx"),
    tokens=os.path.join(d, "tokens.txt"), num_threads=2, decoding_method="greedy_search")
vc = sherpa_onnx.VadModelConfig()
vc.silero_vad.model = VAD; vc.silero_vad.threshold = 0.5; vc.silero_vad.min_silence_duration = 0.3
vc.silero_vad.min_speech_duration = 0.15; vc.silero_vad.max_speech_duration = 8.0; vc.sample_rate = 16000
vad = sherpa_onnx.VoiceActivityDetector(vc, buffer_size_in_seconds=30)

segs = []
def drain():
    while not vad.empty():
        s = vad.front; segs.append((s.start / sr, np.array(s.samples, np.float32))); vad.pop()
for i in range(0, len(a) - 512 + 1, 512):
    vad.accept_waveform(a[i:i + 512]); drain()
vad.flush(); drain()

lis = Listener(); fired = []
print(f"{len(segs)} đoạn tiếng nói\n")
for k, (st, x) in enumerate(segs, 1):
    s = rec.create_stream(); s.accept_waveform(sr, x); rec.decode_stream(s)
    txt = s.result.text
    evs = lis.feed(st + len(x) / sr, txt)
    for ev, _ in evs: fired.append((k, ev))
    print(f"{k:2d} {st:6.1f}s {len(x)/sr:4.1f}s  STT: {txt}")
    for ev, note in evs: print(f"      -> {ev:7s} {note}")

exp = [(i, e) for i, (_, e) in enumerate(SCRIPT, 1) if e]
got = [e for _, e in fired]
print("\nMong đợi :", [e for _, e in exp])
print("Máy bắn  :", got)
ok = sum(1 for x, y in zip([e for _, e in exp], got) if x == y)
print(f"Khớp theo thứ tự: {ok}/{len(exp)}; thừa/thiếu: {len(got) - len(exp):+d}")
