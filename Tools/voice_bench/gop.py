"""So khớp theo âm tiết kiểu Elsa Speak: với một câu đích biết trước (từ đánh thức), tính xác suất mô hình tiếng Việt
cho câu đó trên từng cửa sổ âm thanh, chia cho xác suất đường nghe ra tốt nhất (greedy). Điểm cao = giống câu đích.
Dùng: gop.py check <models>            kiểm fbank + greedy khớp sherpa
      gop.py round1 <models> <wav>     chấm bản thu vòng 1 (Trợ lý, Robot) + tiếng Việt trong Assets làm mẫu âm
"""
import glob, json, math, os, sys
import numpy as np, onnxruntime as ort, soundfile as sf

sys.stdout.reconfigure(encoding="utf-8")
HERE = os.path.dirname(os.path.abspath(__file__))
FPS = 25.0   # khung sau giảm tần số: 40 ms


def fbank(x):
    """Kaldi fbank 80 chiều như sherpa-onnx (snip_edges=false, 20..7600 Hz, không dither)."""
    x = x.astype(np.float64)   # sherpa giữ mẫu trong [-1, 1]
    n = len(x)
    frames = (n + 80) // 160
    idx = np.arange(frames)[:, None] * 160 + 80 - 200 + np.arange(400)[None, :]
    idx = np.where(idx < 0, -idx - 1, idx)
    idx = np.where(idx >= n, 2 * n - idx - 1, idx)
    f = x[idx]
    f = f - f.mean(1, keepdims=True)
    g = f.copy()
    g[:, 1:] = f[:, 1:] - 0.97 * f[:, :-1]
    g[:, 0] = f[:, 0] * (1 - 0.97)
    g *= np.power(0.5 - 0.5 * np.cos(2 * np.pi * np.arange(400) / 399), 0.85)
    p = np.abs(np.fft.rfft(g, 512)[:, :256]) ** 2
    mel = lambda hz: 1127.0 * np.log(1 + hz / 700.0)
    lo, hi = mel(20.0), mel(8000.0 - 400.0)
    d = (hi - lo) / 81
    m = mel(np.arange(256) * 16000 / 512)
    b = np.arange(80)[:, None]
    left, center, right = lo + b * d, lo + (b + 1) * d, lo + (b + 2) * d
    w = np.where((m > left) & (m <= center), (m - left) / (center - left),
                 np.where((m > center) & (m < right), (right - m) / (right - center), 0.0))
    return np.log(np.maximum(p @ w.T, 1.1920929e-07)).astype(np.float32)


class Zip:
    def __init__(self, models):
        d = os.path.join(models, "sherpa-onnx-zipformer-vi-int8-2025-04-20")
        o = ort.SessionOptions()
        o.intra_op_num_threads = 4
        load = lambda f: ort.InferenceSession(os.path.join(d, f), o, providers=["CPUExecutionProvider"])
        self.enc, self.dec, self.join = (load("encoder-epoch-12-avg-8.int8.onnx"), load("decoder-epoch-12-avg-8.onnx"),
                                         load("joiner-epoch-12-avg-8.int8.onnx"))
        self.tokens = [l.rsplit(" ", 1)[0] for l in open(os.path.join(d, "tokens.txt"), encoding="utf-8").read().splitlines()]
        self.index = {t: i for i, t in enumerate(self.tokens)}
        self.cache = {}

    def encode(self, x):
        f = fbank(x)[None]
        return self.enc.run(None, {"x": f, "x_lens": np.array([f.shape[1]], np.int64)})[0][0]

    def decoder_out(self, ctx):
        if ctx not in self.cache:
            self.cache[ctx] = self.dec.run(None, {"y": np.array([ctx], np.int64)})[0][0]
        return self.cache[ctx]

    def logp(self, e, dvecs):
        z = self.join.run(None, {"encoder_out": e, "decoder_out": dvecs})[0]
        z = z - z.max(1, keepdims=True)
        return z - np.log(np.exp(z).sum(1, keepdims=True))

    def tokenize(self, text):
        """Chữ -> id mảnh: cả âm tiết nếu có trong bảng, không thì cắt dài nhất từ đầu."""
        out = []
        for w in text.upper().split():
            first, rest = True, w
            while rest:
                for k in range(len(rest), 0, -1):
                    t = ("▁" if first else "") + rest[:k]
                    if t in self.index:
                        out.append(self.index[t])
                        rest, first = rest[k:], False
                        break
                else:
                    if first and "▁" in self.index:   # âm tiết không có dạng "▁X": dấu ▁ riêng rồi các mảnh
                        out.append(self.index["▁"])
                        first = False
                        continue
                    raise ValueError(f"không tách được {w!r}")
        return out

    def greedy_text(self, enc):
        ctx, out = (0, 0), []
        for t in range(len(enc)):
            k = int(self.logp(enc[t:t + 1], self.decoder_out(ctx)[None])[0].argmax())
            if k:
                out.append(k)
                ctx = (ctx[1], k)
        return " ".join(self.tokens[k] for k in out).replace("▁", "").strip()

    def greedy_cum(self, enc, a, length):
        """Log xác suất đường greedy bắt đầu ở khung a, cộng dồn sau từng khung (có cả blank sau khi phát chữ)."""
        ctx, total, cum = (0, 0), 0.0, []
        for t in range(a, min(a + length, len(enc))):
            lp = self.logp(enc[t:t + 1], self.decoder_out(ctx)[None])[0]
            k = int(lp.argmax())
            total += lp[k]
            if k:
                ctx = (ctx[1], k)
                total += self.logp(enc[t:t + 1], self.decoder_out(ctx)[None])[0][0]
            cum.append(total)
        return cum

    def lattice(self, enc, target):
        """blank[t][u], emit[t][u] của câu đích trên mọi khung t của enc."""
        u_n = len(target)
        ctx, dv = (0, 0), []
        for u in range(u_n + 1):
            dv.append(self.decoder_out(ctx))
            if u < u_n:
                ctx = (ctx[1], target[u])
        t_n = len(enc)
        lp = self.logp(np.repeat(enc, u_n + 1, 0), np.tile(np.stack(dv), (t_n, 1))).reshape(t_n, u_n + 1, -1)
        emit = np.stack([lp[:, u, target[u]] for u in range(u_n)], 1) if u_n else np.zeros((t_n, 0))
        return lp[:, :, 0], emit

    @staticmethod
    def forward(blank, emit, a, b):
        """log P(đích | khung a..b-1) theo thuật toán tiến của transducer (cho phép phát nhiều chữ trên 1 khung)."""
        u_n = emit.shape[1]
        alpha = [-1e30] * (u_n + 1)
        alpha[0] = 0.0
        for t in range(a, b):
            for u in range(1, u_n + 1):   # phát chữ u-1 tại khung t
                x, y = alpha[u], alpha[u - 1] + emit[t][u - 1]
                alpha[u] = max(x, y) + math.log1p(math.exp(-abs(x - y)))
            alpha = [alpha[u] + blank[t][u] for u in range(u_n + 1)]   # qua khung t bằng blank
        return alpha[u_n]

    def scan(self, enc, target, lengths=range(8, 38, 2), hop=2):
        """[(khung đầu, khung cuối, điểm)] cho mọi cửa sổ; điểm = log P(đích) - log P(greedy)."""
        blank, emit = self.lattice(enc, target)
        out = []
        for a in range(0, max(1, len(enc) - lengths[0] + 1), hop):
            cum = self.greedy_cum(enc, a, lengths[-1])
            for L in lengths:
                b = a + L
                if b > len(enc) or b - a > len(cum):
                    break
                out.append((a, b, self.forward(blank, emit, a, b) - cum[L - 1]))
        return out


def best_scores(z, x, names, lengths=range(8, 38, 2), suffix=" ơi", return_win=False):
    """Điểm cao nhất của từng câu đích "<tên><suffix>" trên mọi cửa sổ của đoạn x. Điểm > 0 gần như chắc chắn là đúng câu.
    return_win=True: trả thêm (enc, {tên: (a, L) của cửa sổ tốt nhất}) để chấm câu khác quanh đúng cửa sổ đó (near_scores)."""
    enc = z.encode(x)
    targets = {n: z.tokenize(n + suffix) for n in names}
    lat = {n: z.lattice(enc, t) for n, t in targets.items()}
    best = {n: -1e9 for n in names}
    win = {n: (0, lengths[0]) for n in names}
    for a in range(0, max(1, len(enc) - lengths[0] + 1), 2):
        cum = z.greedy_cum(enc, a, lengths[-1])
        for L in lengths:
            if a + L > len(enc) or L > len(cum):
                break
            for n in names:
                s = z.forward(*lat[n], a, a + L) - cum[L - 1]
                if s > best[n]:
                    best[n], win[n] = s, (a, L)
    return (best, enc, win) if return_win else best


def near_scores(z, enc, names, around, da=6, dL=6, lengths=range(8, 42, 3)):
    """Chấm các câu `names` chỉ trên các cửa sổ QUANH cửa sổ `around`=(a, L) (lệch đầu ±da khung, dài ±dL): nhanh hơn quét cả đoạn
    cỡ 10 lần, và so đúng chỗ tên được nói. Dùng cho danh sách đen."""
    a0, L0 = around
    lat = {n: z.lattice(enc, z.tokenize(n)) for n in names}
    best = {n: -1e9 for n in names}
    for a in range(max(0, a0 - da), a0 + da + 1, 2):
        cum = z.greedy_cum(enc, a, lengths[-1] + dL)
        for L in range(max(lengths[0], L0 - dL), L0 + dL + 1, 3):
            if a + L > len(enc) or L > len(cum):
                break
            for n in names:
                best[n] = max(best[n], z.forward(*lat[n], a, a + L) - cum[L - 1])
    return best


def contrast(z, x, target, others, lengths=range(8, 42, 3)):
    """So CÙNG MỘT CỬA SỔ: tìm cửa sổ khớp câu đích nhất, rồi chấm các câu `others` (kể cả câu con của đích như "Mi ô ơi")
    đúng trên cửa sổ đó. Câu con không thể chọn cửa sổ hẹp bỏ sót âm đầu nên không thắng khi cô gọi đủ tên.
    Trả về (điểm đích, {câu: điểm trên cùng cửa sổ}, (a, L))."""
    enc = z.encode(x)
    lat_t = z.lattice(enc, z.tokenize(target))
    lat_o = {o: z.lattice(enc, z.tokenize(o)) for o in others}
    best, win = -1e9, (0, lengths[0])
    for a in range(0, max(1, len(enc) - lengths[0] + 1), 2):
        cum = z.greedy_cum(enc, a, lengths[-1])
        for L in lengths:
            if a + L > len(enc) or L > len(cum):
                break
            s = z.forward(*lat_t, a, a + L) - cum[L - 1]
            if s > best:
                best, win = s, (a, L)
    a, L = win
    cum = z.greedy_cum(enc, a, L)
    return best, {o: z.forward(*lat_o[o], a, a + L) - cum[L - 1] for o in others}, win


def read16k(path):
    x, sr = sf.read(path, dtype="float32", always_2d=True)
    x = x.mean(1)
    if sr != 16000:
        n = int(round(len(x) * 16000 / sr))
        x = (np.fft.irfft(np.fft.rfft(x)[: n // 2 + 1], n) * n / len(x)).astype(np.float32)
    return x


def vad_segments(models, x):
    import sherpa_onnx
    vc = sherpa_onnx.VadModelConfig()
    vc.silero_vad.model = os.path.join(models, "silero_vad.onnx")
    vc.silero_vad.min_silence_duration = 0.3
    vc.silero_vad.min_speech_duration = 0.15
    vc.silero_vad.max_speech_duration = 8.0
    vc.sample_rate = 16000
    v = sherpa_onnx.VoiceActivityDetector(vc, buffer_size_in_seconds=30)
    segs = []
    for i in range(0, len(x) - 511, 512):
        v.accept_waveform(x[i:i + 512])
        while not v.empty():
            s = v.front
            segs.append((s.start / 16000, np.array(s.samples, np.float32)))
            v.pop()
    v.flush()
    while not v.empty():
        s = v.front
        segs.append((s.start / 16000, np.array(s.samples, np.float32)))
        v.pop()
    return segs


if __name__ == "__main__":
    mode, models = sys.argv[1], sys.argv[2]
    z = Zip(models)
    if mode == "check":
        import sherpa_onnx
        d = os.path.join(models, "sherpa-onnx-zipformer-vi-int8-2025-04-20")
        rec = sherpa_onnx.OfflineRecognizer.from_transducer(
            encoder=os.path.join(d, "encoder-epoch-12-avg-8.int8.onnx"), decoder=os.path.join(d, "decoder-epoch-12-avg-8.onnx"),
            joiner=os.path.join(d, "joiner-epoch-12-avg-8.int8.onnx"), tokens=os.path.join(d, "tokens.txt"), num_threads=2)
        for wav in sorted(glob.glob(os.path.join(d, "test_wavs", "*.wav"))):
            x = read16k(wav)
            s = rec.create_stream()
            s.accept_waveform(16000, x)
            rec.decode_stream(s)
            mine = z.greedy_text(z.encode(x))
            print("sherpa :", s.result.text.upper()[:100], "\nmình   :", mine[:100], "\n   khớp:", s.result.text.upper() == mine)
        tg = z.tokenize("trợ lý ơi")
        print("tách 'trợ lý ơi':", [z.tokens[k] for k in tg])
