"""Nghe liên tục trên laptop, CHẠY OFFLINE: mic -> VAD -> so âm tiết (gop.py) tìm "Xu mi ô ơi" / "Xu mi ô".
  chỉ gọi tên            -> phát "Dạ em nghe" rồi chờ lệnh trong --arm giây
  gọi tên kèm lệnh       -> phát "Dạ, đã <lệnh>" (lệnh là cụm cuối của câu: nhận chữ rồi khớp mờ)
Câu trả lời là file wav đã tải sẵn từ Google Translate bằng `--fetch` (cần mạng, chạy 1 lần); lúc nghe KHÔNG dùng mạng.
Mỗi đoạn nghe được lưu vào data/<ngày>/ (wav + log.jsonl kèm chữ nhận ra) để làm dữ liệu huấn luyện và đo độ chính xác (report.py).
Dùng: listen.py [models] [--fetch] [--wav file.wav] [--no-play] [--bare-margin 3.0] [--arm 6] [--no-save]"""
import argparse, ctypes, json, os, queue, sys, threading, time, urllib.parse, urllib.request
import numpy as np, soundfile as sf, sherpa_onnx
import gop, voice_cmd

sys.stdout.reconfigure(encoding="utf-8")
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = HERE if os.path.isdir(os.path.join(HERE, "models")) else os.path.join(HERE, ".local")   # bản đóng gói: models/ ngay cạnh
ap = argparse.ArgumentParser()
ap.add_argument("models", nargs="?", default=os.path.join(ROOT, "models"))
ap.add_argument("--fetch", action="store_true", help="tải 5 câu trả lời từ Google Translate (cần mạng, 1 lần)")
ap.add_argument("--wav", help="chạy thử trên file wav 16 kHz thay cho mic, không phát âm thanh")
ap.add_argument("--no-play", action="store_true")
ap.add_argument("--bare-margin", type=float, default=3.0, help="gọi không 'ơi' phải vượt trần ít nhất bấy nhiêu")
ap.add_argument("--arm", type=float, default=6.0, help="giây chờ lệnh sau 'Dạ em nghe'")
ap.add_argument("--black-delta", type=float, default=-10.0, help="đích phải hơn câu đen cao nhất ít nhất bấy nhiêu (âm = cho phép kém chút)")
ap.add_argument("--data", default=os.path.join(ROOT, "data"), help="thư mục lưu dữ liệu theo ngày")
ap.add_argument("--no-save", action="store_true", help="không lưu wav/log")
ap.add_argument("--mute",action="store_true", help="tắt mic lúc bot nói (chỉ khi loa kêu to dội vào mic; mất lệnh nói chồng lên bot)")
args = ap.parse_args()

REPLY_DIR = os.path.join(ROOT, "replies")
REPLIES = {"WAKE": ("wake", "Dạ em nghe."), "PAUSE": ("pause", "Dạ, đã tạm dừng."), "RESUME": ("resume", "Dạ, đã chạy tiếp."),
           "STOP": ("stop", "Dạ, đã kết thúc game."), "START": ("start", "Dạ, đã bắt đầu.")}
P_OI, P_BARE = "Xu mi ô ơi", "Xu mi ô"
# Danh sách đen = câu hay bị nhầm với tên (blacklist.py chọn --black-delta). KHÔNG đưa câu con của tên ("Mi ô ơi", "Xu mi").
BLACK = ["Xu mi ơi", "Xu ơi", "Xua ơi", "Xui ơi", "Xô mi ơi", "Xu ni ơi", "Xu ô ơi", "Xô mi", "Xu mi ô ô ơi"]
# thay âm giữa bằng âm tiết khác ("Xu đi ô", "Xu li ô"...). KHÔNG đưa "ni": nghe không tách được với "mi" (đã đo).
BLACK += [f"Xu {s} ô{suf}" for s in ("đi", "li", "ti", "bi", "vi", "si", "ki", "hi", "gi", "chi", "thi", "pi", "ri") for suf in (" ơi", "")]
SHOW = ["Mi", "Mi ơi", "Xu mi", "Xu"]   # chỉ để hiển thị "giống nhất", KHÔNG dùng để chặn (là câu con của tên)
CEIL = {P_OI: -25.3, P_BARE: -18.3}   # điểm cao nhất trên 557 file tiếng Việt Assets (stage1.py)


def reply_path(key):
    return os.path.join(REPLY_DIR, REPLIES[key][0] + ".wav")


if args.fetch:
    os.makedirs(REPLY_DIR, exist_ok=True)
    for key, (name, text) in REPLIES.items():
        url = "https://translate.googleapis.com/translate_tts?ie=UTF-8&q=" + urllib.parse.quote(text) + "&tl=vi&client=tw-ob"
        mp3 = os.path.join(REPLY_DIR, name + ".mp3")
        open(mp3, "wb").write(urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"}), timeout=20).read())
        x, sr = sf.read(mp3, dtype="float32")
        sf.write(reply_path(key), x, sr, subtype="PCM_16")
        print(f"đã tải {name}.wav ({len(x) / sr:.1f}s): {text}")
    sys.exit(0)

missing = [k for k in REPLIES if not os.path.exists(reply_path(k))]
if missing and not (args.wav or args.no_play):
    sys.exit(f"Thiếu file trả lời {missing}. Chạy 1 lần có mạng: listen.py <models> --fetch")

# ---- mô hình (tất cả offline)
M = args.models
print("Đang nạp mô hình...", flush=True)
z = gop.Zip(M)
STT = os.path.join(M, "sherpa-onnx-zipformer-vi-int8-2025-04-20")
rec = sherpa_onnx.OfflineRecognizer.from_transducer(
    encoder=os.path.join(STT, "encoder-epoch-12-avg-8.int8.onnx"), decoder=os.path.join(STT, "decoder-epoch-12-avg-8.onnx"),
    joiner=os.path.join(STT, "joiner-epoch-12-avg-8.int8.onnx"), tokens=os.path.join(STT, "tokens.txt"), num_threads=4)
vc = sherpa_onnx.VadModelConfig()
vc.silero_vad.model = os.path.join(M, "silero_vad.onnx")
vc.silero_vad.min_silence_duration = 0.35
vc.silero_vad.min_speech_duration = 0.2
vc.silero_vad.max_speech_duration = 8.0
vc.sample_rate = 16000
vad = sherpa_onnx.VoiceActivityDetector(vc, buffer_size_in_seconds=30)


def transcribe(x):
    s = rec.create_stream()
    s.accept_waveform(16000, x)
    rec.decode_stream(s)
    return s.result.text


def tail_command(text):
    """Lệnh nằm ở cuối câu: thử 1..4 chữ cuối, khớp mờ không dấu với rổ lệnh; trùng điểm thì lấy cụm dài hơn."""
    tokens = voice_cmd.norm(text)
    best, score, length = None, 0.0, 0
    for k in range(1, 5):
        if len(tokens) < k:
            break
        tail = " ".join(tokens[-k:])
        for intent, phrases in voice_cmd.CMDS.items():
            for ph in phrases:
                r = voice_cmd.ratio(tail, ph)
                if r >= 0.84 and (r > score + 1e-9 or (abs(r - score) < 1e-9 and len(ph) > length)):
                    best, score, length = intent, r, len(ph)
    return best


# ---- mic Windows (WinMM, không cần cài thêm)
class WaveFormat(ctypes.Structure):
    _fields_ = [("tag", ctypes.c_ushort), ("channels", ctypes.c_ushort), ("rate", ctypes.c_uint), ("bytes_per_sec", ctypes.c_uint),
                ("align", ctypes.c_ushort), ("bits", ctypes.c_ushort), ("size", ctypes.c_ushort)]


class WaveHeader(ctypes.Structure):
    _fields_ = [("data", ctypes.c_void_p), ("length", ctypes.c_uint), ("recorded", ctypes.c_uint), ("user", ctypes.c_size_t),
                ("flags", ctypes.c_uint), ("loops", ctypes.c_uint), ("next", ctypes.c_void_p), ("reserved", ctypes.c_size_t)]


def start_mic(chunks):
    w = ctypes.WinDLL("winmm")
    handle = ctypes.c_void_p()
    fmt = WaveFormat(1, 1, 16000, 32000, 2, 16, 0)
    w.waveInOpen.argtypes = [ctypes.POINTER(ctypes.c_void_p), ctypes.c_uint, ctypes.POINTER(WaveFormat), ctypes.c_size_t, ctypes.c_size_t, ctypes.c_uint]
    for f in (w.waveInPrepareHeader, w.waveInAddBuffer, w.waveInUnprepareHeader):
        f.argtypes = [ctypes.c_void_p, ctypes.POINTER(WaveHeader), ctypes.c_uint]
    for f in (w.waveInStart, w.waveInStop, w.waveInReset, w.waveInClose):
        f.argtypes = [ctypes.c_void_p]
    if w.waveInOpen(ctypes.byref(handle), 0xFFFFFFFF, ctypes.byref(fmt), 0, 0, 0) != 0:
        sys.exit("Không mở được mic mặc định của Windows.")
    n, size = 12, 3200   # 12 bộ đệm x 100 ms
    bufs = [ctypes.create_string_buffer(size) for _ in range(n)]
    heads = [WaveHeader(ctypes.cast(b, ctypes.c_void_p), size, 0, 0, 0, 0, None, 0) for b in bufs]
    for h in heads:
        w.waveInPrepareHeader(handle, ctypes.byref(h), ctypes.sizeof(h))
        w.waveInAddBuffer(handle, ctypes.byref(h), ctypes.sizeof(h))
    w.waveInStart(handle)
    stop = threading.Event()

    def pump():
        while not stop.is_set():
            for h in heads:
                if h.flags & 1:   # WHDR_DONE
                    chunks.put(np.frombuffer(ctypes.string_at(h.data, h.recorded), np.int16).astype(np.float32) / 32768)
                    h.recorded, h.flags = 0, 2
                    w.waveInAddBuffer(handle, ctypes.byref(h), ctypes.sizeof(h))
            time.sleep(0.01)

    threading.Thread(target=pump, daemon=True).start()

    def close():
        stop.set()
        w.waveInStop(handle)
        w.waveInReset(handle)
        for h in heads:
            w.waveInUnprepareHeader(handle, ctypes.byref(h), ctypes.sizeof(h))
        w.waveInClose(handle)
    return close


def play(key):
    if args.wav or args.no_play:
        return
    import winsound
    winsound.PlaySound(reply_path(key), winsound.SND_FILENAME)


# ---- vòng nghe
chunks = queue.Queue()
close = None
clock = 0.0                    # giây đã nhận từ mic, kể cả đoạn bị bỏ khi bot đang nói
armed_until = -1.0
mute_until = 0.0               # đồng hồ treo: bỏ tiếng của chính bot
stats = {"wake": 0, "cmd": 0, "segments": 0}


ring = np.zeros(0, np.float32)   # 16 giây gần nhất, để đệm thêm đầu/cuối cho đoạn VAD cắt
ring_start = 0                   # chỉ số mẫu của ring[0]


def feed(chunk, silent=False):
    global clock, ring, ring_start
    clock += len(chunk) / 16000
    chunk = np.zeros_like(chunk) if silent else chunk
    vad.accept_waveform(chunk)
    ring = np.concatenate([ring, chunk])
    if len(ring) > 16 * 16000:
        cut = len(ring) - 16 * 16000
        ring, ring_start = ring[cut:], ring_start + cut


def handle(start, x):
    global armed_until, mute_until
    t0 = time.time()
    dur = len(x) / 16000
    end = start + dur
    sc, enc, win = gop.best_scores(z, x, [P_OI, P_BARE], lengths=range(8, 42, 3), suffix="", return_win=True)
    m_oi, m_b = sc[P_OI] - CEIL[P_OI], sc[P_BARE] - CEIL[P_BARE]
    wake = m_oi > 0 or m_b > args.bare_margin
    black_note, gap, nearest = "", 0.0, ""
    if wake or max(m_oi, m_b - args.bare_margin) > -15:       # gần tên (hoặc đã vượt trần): chấm thêm các câu giống để biết nó giống cái gì
        # danh sách đen: câu nghe gần giống tên ("Xu mi ơi", "Xu ơi"...). Phải hơn câu đen cao nhất ít nhất --black-delta.
        best_t = P_OI if m_oi > m_b - args.bare_margin else P_BARE
        bs = gop.near_scores(z, enc, BLACK + SHOW, win[best_t])   # chỉ chấm quanh chỗ tên được nói: nhanh ~10 lần, cùng kết quả (đã đo)
        worst = max(BLACK, key=lambda b: bs[b])
        best_raw = sc[best_t]
        gap = best_raw - bs[worst]
        allsc = {**{P_OI: sc[P_OI], P_BARE: sc[P_BARE]}, **bs}
        top = max(allsc, key=allsc.get)
        nearest = f"   giống nhất: \"{top}\" ({allsc[top]:+.1f})"
        if wake and gap < args.black_delta:
            wake = False
            black_note = f"   [ĐEN: giống \"{worst}\" hơn, hiệu {gap:+.1f} < {args.black_delta:+.1f}]"
        elif wake:
            black_note = f"   (hiệu so câu đen {gap:+.1f})"
    armed = end <= armed_until
    stats["segments"] += 1
    line = f"[{end:7.1f}s] đoạn {dur:4.1f}s  chênh trần: ơi {m_oi:+6.1f}  trơn {m_b:+6.1f}{black_note}{nearest}"
    text = transcribe(x)       # nhận chữ MỌI đoạn: để đo độ chính xác STT và gán nhãn về sau
    cmd = tail_command(text) if (wake or armed) else None
    outcome = "wake+cmd" if wake and cmd else "wake" if wake else "cmd" if (armed and cmd) else "black" if black_note.startswith("   [ĐEN") else "ignored"
    if not args.no_save:
        day = os.path.join(args.data, time.strftime("%Y-%m-%d"))
        os.makedirs(day, exist_ok=True)
        stats["saved"] = stats.get("saved", 0) + 1
        name = f"{time.strftime('%H%M%S')}_{stats['saved']:04d}.wav"
        sf.write(os.path.join(day, name), x, 16000, subtype="PCM_16")
        with open(os.path.join(day, "log.jsonl"), "a", encoding="utf-8") as f:
            f.write(json.dumps({"file": name, "time": time.strftime("%H:%M:%S"), "dur": round(dur, 2), "m_oi": round(float(m_oi), 1), "m_bare": round(float(m_b), 1),
                                "gap_black": round(float(gap), 1) if nearest else None, "nearest": nearest.strip().removeprefix("giống nhất: "), "stt": text, "cmd": cmd, "outcome": outcome}, ensure_ascii=False) + "\n")
    # 1) chữ STT nhận được  2) có nhận tên gọi / lệnh không  3) phản hồi nếu có
    reply = cmd if (wake and cmd) else "WAKE" if wake else cmd if (armed and cmd) else None
    state = "CÓ" if wake else "đang chờ lệnh" if armed else "KHÔNG"
    answer = '"' + REPLIES[reply][1] + '"' if reply else "không"
    why = (black_note + nearest).strip()
    shown = text.lower() if text else "(không nhận ra chữ)"
    print(f"[{time.strftime('%H:%M:%S')}] chữ: \"{shown}\"\n"
          f"           tên gọi: {state} | lệnh: {cmd or '-'} | phản hồi: {answer}\n"
          f"           ({dur:.1f}s; chênh trần ơi {m_oi:+.1f}, trơn {m_b:+.1f}; xử lý {time.time() - t0:.1f}s{'; ' + why if why else ''})", flush=True)
    if reply is None:
        return
    stats["wake" if reply == "WAKE" else "cmd"] += 1
    play(reply)
    armed_until = None if reply == "WAKE" else -1.0   # sau "Dạ em nghe" mới bắt đầu tính cửa sổ chờ lệnh
    # Không tắt mic lúc bot nói: tiếng người nói trong lúc đó vẫn nằm trong hàng đợi và được xử lý sau.
    # Câu trả lời không chứa tên gọi nên bot nghe lại chính nó cũng không kích hoạt gì (chỉ in 1 dòng log).
    if args.mute and not (args.wav or args.no_play):
        time.sleep(0.3)
        while not chunks.empty():
            feed(chunks.get(), silent=True)
        mute_until = clock + 0.3
    if armed_until is None:
        armed_until = end + args.arm


def drain_segments():
    while not vad.empty():
        s = vad.front
        first, n = s.start, len(s.samples)
        vad.pop()
        lo, hi = max(first - 4000, ring_start), first + n + 4000     # đệm 0,25 s hai đầu: VAD hay cắt mất âm đầu
        x = ring[lo - ring_start: hi - ring_start].copy()
        handle(lo / 16000, x)


print(f"\nSẵn sàng (offline). Gọi \"{P_OI}\" hoặc \"{P_BARE}\", kèm lệnh: tạm dừng / chạy tiếp đi / kết thúc game / bắt đầu."
      f"\nTrần: ơi {CEIL[P_OI]}, trơn {CEIL[P_BARE]} (+{args.bare_margin}). Ctrl-C để thoát.\n", flush=True)
try:
    if args.wav:
        a, sr = sf.read(args.wav, dtype="float32", always_2d=True)
        assert sr == 16000, sr
        a = a[:, 0]
        for i in range(0, len(a), 1600):
            feed(a[i:i + 1600])
            drain_segments()
        vad.flush()
        drain_segments()
    else:
        close = start_mic(chunks)
        while True:
            try:
                c = chunks.get(timeout=0.5)
            except queue.Empty:
                continue
            feed(c, silent=clock < mute_until)
            drain_segments()
except KeyboardInterrupt:
    pass
finally:
    if close:
        close()
print(f"\nTổng: {stats['segments']} đoạn, {stats['wake']} lần chỉ gọi tên, {stats['cmd']} lần tên kèm lệnh hoặc lệnh sau khi gọi.")
