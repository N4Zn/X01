"""Đo từ đánh thức + lệnh giọng nói trên laptop (xem README.md cùng thư mục).

  bench.py <models> <silero_vad.onnx> <out> names        # giọng tổng hợp đọc "<tên> ơi, <lệnh>"
  bench.py <models> <silero_vad.onnx> <out> falsealarm   # đếm báo nhầm trên tiếng Việt trong Assets
  bench.py <models> <silero_vad.onnx> <out> noise        # lệnh trộn nhạc nền / tiếng người
  bench.py <models> <silero_vad.onnx> <out> hotwords     # như names, STT được mớm sẵn tên
"""
import collections, glob, json, os, subprocess, sys
import numpy as np, soundfile as sf, sherpa_onnx
import voice_cmd

sys.stdout.reconfigure(encoding="utf-8")
HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
M, VAD, OUT, MODE = sys.argv[1:5]
os.makedirs(OUT, exist_ok=True)
STT_DIR = os.path.join(M, "sherpa-onnx-zipformer-vi-int8-2025-04-20")

# Tên ứng viên: viết đúng chính tả để giọng tổng hợp đọc. Khớp chặt: chỉ nhận đúng "<tên> oi".
NAMES = ["Trợ lý", "Robot", "Pờ lô", "Đu pi", "Đu lô", "Lo ra", "Ê đi", "Xi bo", "Bi bô", "Tô mô", "Lô pi", "Mi đu"]
if os.environ.get("VOICE_NAMES"):   # ví dụ VOICE_NAMES="Eli,Luna" để sàng tên khác
    NAMES = os.environ["VOICE_NAMES"].split(",")
COMMANDS = [("tạm dừng", "PAUSE"), ("chạy tiếp đi", "RESUME"), ("kết thúc game", "STOP"), ("bắt đầu", "START")]
VOICES = {"vais1000": "vits-piper-vi_VN-vais1000-medium-int8/vi_VN-vais1000-medium.onnx",
          "25hours": "vits-piper-vi_VN-25hours_single-low-int8/vi_VN-25hours_single-low.onnx",
          "vivos": "vits-piper-vi_VN-vivos-x_low-int8/vi_VN-vivos-x_low.onnx"}
SPEEDS = [0.85, 1.0, 1.25]


def key(name):
    return " ".join(voice_cmd.norm(name + " ơi"))


def use_wake(name):
    voice_cmd.WAKE = {name: [key(name)]}


def recognizer(**kw):
    return sherpa_onnx.OfflineRecognizer.from_transducer(
        encoder=os.path.join(STT_DIR, "encoder-epoch-12-avg-8.int8.onnx"),
        decoder=os.path.join(STT_DIR, "decoder-epoch-12-avg-8.onnx"),
        joiner=os.path.join(STT_DIR, "joiner-epoch-12-avg-8.int8.onnx"),
        tokens=os.path.join(STT_DIR, "tokens.txt"), num_threads=4, **kw)


def stt(rec, x, sr, hotwords=None):
    s = rec.create_stream(hotwords) if hotwords else rec.create_stream()
    s.accept_waveform(sr, x)
    rec.decode_stream(s)
    return s.result.text


def resample(x, sr, to=16000):
    if sr == to:
        return x
    n = int(round(len(x) * to / sr))
    return (np.fft.irfft(np.fft.rfft(x)[: n // 2 + 1], n) * n / len(x)).astype(np.float32)


def read16k(path):
    x, sr = sf.read(path, dtype="float32", always_2d=True)
    return resample(x.mean(1), sr)


def synth(names):
    """{(tên, lệnh, giọng, tốc độ): mẫu 16 kHz}; lưu cache để chạy lại nhanh."""
    out = {}
    for voice, rel in VOICES.items():
        tts = None
        for name in names:
            for cmd, _ in COMMANDS:
                for sp in SPEEDS:
                    path = os.path.join(OUT, f"tts_{voice}_{key(name).replace(' ', '')}_{cmd.replace(' ', '_')}_{sp}.wav")
                    if not os.path.exists(path):
                        if tts is None:
                            onnx = os.path.join(M, rel)
                            d = os.path.dirname(onnx)
                            tts = sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(
                                vits=sherpa_onnx.OfflineTtsVitsModelConfig(model=onnx, tokens=os.path.join(d, "tokens.txt"),
                                                                           data_dir=os.path.join(d, "espeak-ng-data")),
                                num_threads=4)))
                        a = tts.generate(f"{name} ơi, {cmd}.", sid=0, speed=sp)
                        x = resample(np.array(a.samples, np.float32), a.sample_rate)
                        pad = np.zeros(4000, np.float32)
                        sf.write(path, np.concatenate([pad, x, pad]), 16000)
                    out[(name, cmd, voice, sp)] = read16k(path)
    return out


def judge(text, name, intent):
    """(nghe được tên, ra đúng lệnh)."""
    use_wake(name)
    events = [e for e, _ in voice_cmd.Listener().feed(0.0, text)]
    return bool(events), intent in events


def table(rows, total):
    print(f"{'tên':8s} {'nghe tên':>9s} {'đúng lệnh':>10s}   máy hay chép tên thành")
    for name, heard, right, seen, by_voice in sorted(rows, key=lambda r: (-r[2], -r[1])):
        top = ", ".join(f"{t}×{c}" for t, c in seen.most_common(3))
        print(f"{name:8s} {heard:>5d}/{total:<3d} {right:>6d}/{total:<3d}   [{' '.join(f'{v}:{by_voice[v]}' for v in VOICES)}]  {top}")


def run_names(rec, hot=False):
    clips = synth(NAMES)
    rows = []
    for name in NAMES:
        heard = right = 0
        seen = collections.Counter()
        by_voice = collections.Counter()
        for (n, cmd, voice, sp), x in clips.items():
            if n != name:
                continue
            text = stt(rec, x, 16000, (name + " ơi").upper() if hot else None)
            words = voice_cmd.norm(text)
            seen[" ".join(words[: len(key(name).split())])] += 1
            h, r = judge(text, name, dict(COMMANDS)[cmd])
            heard += h
            right += r
            by_voice[voice] += r
        rows.append((name, heard, right, seen, by_voice))
    table(rows, len(COMMANDS) * len(VOICES) * len(SPEEDS))


def run_falsealarm(rec):
    cache = os.path.join(OUT, "negatives.json")
    if os.path.exists(cache):
        data = json.load(open(cache, encoding="utf-8"))
    else:
        files = subprocess.run(["git", "-C", REPO, "-c", "core.quotepath=off", "ls-files", "Assets/*.wav", "Assets/*.mp3", "Assets/*.ogg"],
                               capture_output=True, text=True, encoding="utf-8").stdout.splitlines()
        data, bad = {}, 0
        for f in files:
            try:
                x = read16k(os.path.join(REPO, f))
            except Exception:
                bad += 1
                continue
            if not 0.3 <= len(x) / 16000 <= 30:
                continue
            data[f] = [len(x) / 16000, stt(rec, x, 16000)]
        print(f"bỏ qua {bad} file không đọc được")
        json.dump(data, open(cache, "w", encoding="utf-8"), ensure_ascii=False)
    data = {f: v for f, v in data.items() if v[1].strip()}
    minutes = sum(v[0] for v in data.values()) / 60
    words = sum(len(v[1].split()) for v in data.values())
    print(f"{len(data)} file có chữ, {minutes:.0f} phút, {words} chữ\n")
    for name in NAMES:
        use_wake(name)
        hits = [(f, t) for f, (_, t) in data.items() if voice_cmd.find_wakes(voice_cmd.norm(t))]
        use_wake(name)
        loose = sum(1 for _, t in data.values()
                    if any(voice_cmd.ratio(" ".join(w[i:i + 2]), " ".join(key(name).split()[:-1])) >= 0.99
                           for w in [voice_cmd.norm(t)] for i in range(len(w))))
        print(f"{name:8s} báo nhầm: {len(hits):3d}   (nếu bỏ chữ 'ơi' thì trùng {loose} file)")
        for f, t in hits[:2]:
            print(f"           vd: {t[:90]}  [{os.path.basename(f)}]")


def mix(x, noise, snr_db, rng):
    """Trộn nhiễu vào lời nói theo tỉ số tiếng/nhiễu (dB) tính trên công suất trung bình."""
    start = rng.integers(0, max(1, len(noise) - len(x)))
    n = noise[start:start + len(x)]
    n = np.pad(n, (0, len(x) - len(n)))
    speech = x[np.abs(x) > 0.01]
    gain = np.sqrt(np.mean(speech ** 2) / (np.mean(n ** 2) + 1e-12) / 10 ** (snr_db / 10))
    y = x + gain * n
    return (y / max(1.0, np.abs(y).max())).astype(np.float32)


def run_noise(rec):
    names = ["Trợ lý", "Robot", "Pờ lô", "Đu pi"]
    clips = synth(names)
    music = np.concatenate([read16k(os.path.join(REPO, "Assets/Resources/audio", p))
                            for p in ("Music/main.mp3", "Music/gameplay.wav", "background_loop.mp3")])
    talk_files = sorted(glob.glob(os.path.join(REPO, "Assets/Game/Resources/TuyenSinh/audio/*.*")))
    talk = np.concatenate([read16k(f) for f in talk_files if not f.endswith(".meta")])
    for label, noise in (("nhạc game", music), ("người khác nói", talk)):
        print(f"\nNhiễu: {label}")
        print("tên      " + "".join(f"{s:>9s}" for s in ("sạch", "20 dB", "10 dB", "5 dB", "0 dB")))
        for name in names:
            cells = []
            for snr in (None, 20, 10, 5, 0):
                rng = np.random.default_rng(1)
                right = total = 0
                for (n, cmd, voice, sp), x in clips.items():
                    if n != name:
                        continue
                    y = x if snr is None else mix(x, noise, snr, rng)
                    right += judge(stt(rec, y, 16000), name, dict(COMMANDS)[cmd])[1]
                    total += 1
                cells.append(f"{100 * right / total:8.0f}%")
            print(f"{name:8s} " + "".join(cells))


if MODE == "names":
    run_names(recognizer())
elif MODE == "falsealarm":
    run_falsealarm(recognizer())
elif MODE == "noise":
    run_noise(recognizer())
elif MODE == "hotwords":
    vocab = os.path.join(OUT, "bpe.vocab")
    if not os.path.exists(vocab):
        # sherpa cần bảng "mảnh chữ <tab> điểm"; điểm lấy theo thứ tự trong tokens.txt khi không có file gốc
        with open(os.path.join(STT_DIR, "tokens.txt"), encoding="utf-8") as src, open(vocab, "w", encoding="utf-8") as dst:
            for i, line in enumerate(src):
                dst.write(f"{line.rsplit(' ', 1)[0]}\t{-i}\n")
    for score in (1.5, 3.0):
        print(f"\nMớm tên, điểm thưởng {score}")
        run_names(recognizer(decoding_method="modified_beam_search", hotwords_score=score,
                             modeling_unit="bpe", bpe_vocab=vocab), hot=True)
