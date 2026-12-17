"""Thử giọng đọc bằng GHÉP: thư viện từ đơn / cụm từ lấy từ Google Translate TTS -> ghép -> chỉnh ngữ điệu.
  python ghep.py            tải phần còn thiếu (cần mạng), ghép, cho STT nghe lại, xuất .local/ghep/nghe_thu.html
Năm bản cho mỗi câu:
  goc    Google đọc cả câu (mốc so sánh)
  tho    ghép từng từ đơn, chỉ cắt khoảng lặng rồi nối
  sat    như tho nhưng cắt sát, khoảng nghỉ ngắn, hai từ chồng nhẹ
  chinh  ghép từng từ đơn + chỉnh nhịp, cao độ, âm lượng theo loại câu
  cum    ghép theo CỤM từ (tách bằng dấu | trong CAU) + chỉnh như trên
Chỉnh cao độ chỉ là đường dốc nhỏ cộng thêm lên đường thanh điệu có sẵn, nên không làm mất dấu."""
import base64, io, json, os, re, sys, time, unicodedata, urllib.parse, urllib.request
import numpy as np, soundfile as sf

sys.stdout.reconfigure(encoding="utf-8")
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, ".local")
OUT = os.path.join(ROOT, "ghep")
LIB = os.path.join(OUT, "lib")
SR = 24000

# (loại câu, câu; dấu | tách cụm cho bản "cum")
CAU = [
    ("ke", "Dạ | em nghe."),
    ("ke", "Dạ, | đã | tạm dừng."),
    ("ke", "Dạ, | đã | chạy tiếp."),
    ("ke", "Dạ, | đã | kết thúc | trò chơi."),
    ("goi", "Các con ơi, | chúng mình | bắt đầu | nhé!"),
    ("lenh", "Đội xanh | và | đội đỏ | vào vị trí."),
    ("hoi", "Các con | đã | sẵn sàng | chưa?"),
    ("lenh", "Ba, | hai, | một, | bắt đầu!"),
    ("cam", "Giỏi lắm, | các con | làm đúng rồi!"),
    ("ke", "Chưa đúng rồi, | con | thử lại | nhé."),
    ("lenh", "Các con | giữ trật tự | nào."),
    ("hoidau", "Bạn nào | trả lời được | câu này?"),
    ("ke", "Hết giờ rồi, | các con | dừng lại | nhé."),
    ("cam", "Đội đỏ | chiến thắng, | cả lớp | vỗ tay | nào!"),
    ("ke", "Có | ba | trò chơi | về con số."),
    ("hoidau", "Cô | muốn chơi | trò nào | ạ?"),
    ("hoi", "Cô có muốn | chơi lại | không ạ?"),
    ("lenh", "Mời | bạn Bông | vào vị trí."),
    ("ke", "Chúng ta | cùng đếm nào: | một, | hai, | ba, | bốn, | năm."),
    ("goi", "Hẹn gặp lại | các con | nhé!"),
]


def words(s):
    return re.sub(r"[^\w\s]", " ", unicodedata.normalize("NFC", s.lower())).split()


def fetch(text):
    """mp3 của Google cho `text`, lưu một lần trong lib/ rồi dùng lại."""
    os.makedirs(LIB, exist_ok=True)
    idx_path = os.path.join(LIB, "index.json")
    idx = json.load(open(idx_path, encoding="utf-8")) if os.path.exists(idx_path) else {}
    if text not in idx:
        url = "https://translate.googleapis.com/translate_tts?ie=UTF-8&q=" + urllib.parse.quote(text) + "&tl=vi&client=tw-ob"
        data = urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"}), timeout=30).read()
        name = f"{len(idx):04d}.mp3"
        open(os.path.join(LIB, name), "wb").write(data)
        idx[text] = name
        json.dump(idx, open(idx_path, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
        time.sleep(0.35)
    x, sr = sf.read(os.path.join(LIB, idx[text]), dtype="float32", always_2d=True)
    assert sr == SR, (text, sr)
    return x[:, 0].astype(np.float64)


def trim(x, db=-34, keep=0.012):
    """Cắt khoảng lặng hai đầu (khung 5 ms, ngưỡng so với đỉnh RMS), chừa `keep` giây để không cụt phụ âm."""
    n = int(SR * 0.005)
    rms = np.array([np.sqrt(np.mean(x[i:i + n] ** 2)) for i in range(0, max(1, len(x) - n), n)])
    on = np.where(rms > rms.max() * 10 ** (db / 20))[0]
    a = max(0, on[0] * n - int(SR * keep))
    b = min(len(x), (on[-1] + 1) * n + int(SR * keep * 2))
    return x[a:b].copy()


def wsola(x, length):
    """Co/giãn thời gian về `length` mẫu, giữ nguyên cao độ."""
    frame, search = int(SR * 0.030), int(SR * 0.008)
    hop = frame // 2
    if len(x) < frame * 2 or length < frame:
        return np.interp(np.linspace(0, len(x) - 1, length), np.arange(len(x)), x)
    win = np.hanning(frame)
    y, wsum = np.zeros(length + frame), np.zeros(length + frame)
    rate = len(x) / length
    prev = None
    for out in range(0, length, hop):
        ideal = int(out * rate)
        if prev is None:
            pos = 0
        else:
            target = x[prev + hop: prev + hop + frame]
            lo, hi = max(0, ideal - search), min(len(x) - frame, ideal + search)
            if hi <= lo or len(target) < frame:
                pos = max(0, min(ideal, len(x) - frame))
            else:
                region = x[lo: hi + frame]
                pos = lo + int(np.argmax(np.correlate(region, target, "valid")))
        y[out: out + frame] += x[pos: pos + frame] * win
        wsum[out: out + frame] += win
        prev = pos
    return (y / np.maximum(wsum, 1e-3))[:length]


def shape(x, st0, st1, dur, gain):
    """Đổi cao độ theo đường thẳng từ st0 đến st1 (nửa cung) và đưa độ dài về `dur` mẫu."""
    n = len(x)
    pos, p = [], 0.0
    while p < n - 1:
        pos.append(p)
        p += 2 ** ((st0 + (st1 - st0) * p / n) / 12)
    y = np.interp(pos, np.arange(n), x)
    return wsola(y, dur) * gain


def level(x, target=0.11):
    core = x[np.abs(x) > 0.02 * np.abs(x).max()]
    return x * (target / max(1e-4, np.sqrt(np.mean(core ** 2))))


def join(parts):
    """parts = [(tín hiệu, khoảng cách tới phần sau tính bằng giây; âm = chồng lấn)]."""
    out = np.zeros(int(SR * 0.05))
    gap = 0.0
    for x, g in parts:
        f = min(int(SR * 0.008), len(x) // 4)
        x = x.copy()
        x[:f] *= np.linspace(0, 1, f)
        x[-f:] *= np.linspace(1, 0, f)
        n = int(SR * gap)
        if n >= 0:
            out = np.concatenate([out, np.zeros(n), x])
        else:
            n = min(-n, len(out), len(x))
            out[-n:] += x[:n]
            out = np.concatenate([out, x[n:]])
        gap = g
    return np.concatenate([out, np.zeros(int(SR * 0.15))])


def tokens(sentence, by_phrase):
    """[(đơn vị, dấu câu đi sau)] theo từ đơn hoặc theo cụm."""
    if by_phrase:
        out = []
        for chunk in sentence.split("|"):
            chunk = chunk.strip()
            m = re.search(r"[,.!?:]+$", chunk)
            out.append((chunk[: m.start()] if m else chunk, m.group() if m else ""))
        return out
    return [(re.sub(r"[,.!?:]+$", "", t), (re.search(r"[,.!?:]+$", t) or [""])[0]) for t in sentence.replace("|", " ").split()]


def pause_kind(punct):
    """Loại khoảng nghỉ sau một đơn vị. Không có dấu câu phải ra "word" ("" in ".!?:" là True, đừng viết kiểu đó)."""
    if not punct:
        return "word"
    return "comma" if punct[0] == "," else "stop"


def build_raw(sentence):
    parts = []
    for unit, punct in tokens(sentence, False):
        x = trim(fetch(unit.lower()))
        parts.append((x, {"stop": 0.28, "comma": 0.18, "word": 0.0}[pause_kind(punct)]))
    return join(parts)


# khoảng nghỉ mặc định của bản "sat" (mili giây; số âm = hai từ chồng lên nhau). Thanh chỉnh trên trang dùng cùng số này.
SAT = {"word": 0, "comma": 70, "stop": 160, "len": 100}  # chồng -45 ms thì mất phụ âm: STT sai 12/130, ở 0 ms sai 7/130
LENGTHS = (60, 70, 80, 90, 100)                           # % độ dài mỗi từ; co đều cả từ nên giữ hình thanh điệu


def tight_clip(word, length=None):
    x = trim(fetch(word.lower()), db=-28, keep=0.0)
    length = length or SAT["len"]
    return x if length == 100 else wsola(x, int(len(x) * length / 100))


def build_tight(sentence):
    """Như bản thô (không đổi cao độ, nhịp, âm lượng) nhưng cắt sát khoảng lặng và cho hai từ chồng nhẹ lên nhau."""
    parts = []
    for unit, punct in tokens(sentence, False):
        parts.append((tight_clip(unit), SAT[pause_kind(punct)] / 1000))
    return join(parts)


def calib_panel():
    """Khối HTML + JS: nhúng từng từ (WAV) rồi ghép ngay trong trình duyệt theo các thanh trượt."""
    clips, sentences = {}, []
    for _, s in CAU:
        toks = []
        for unit, punct in tokens(s, False):
            word = unit.lower()
            if word not in clips:
                clips[word] = {n: base64.b64encode((np.clip(tight_clip(word, n), -1, 1) * 32767).astype("<i2").tobytes()).decode()
                               for n in LENGTHS}
            toks.append([word, pause_kind(punct)])
        sentences.append({"text": s.replace("| ", ""), "toks": toks})
    data = json.dumps({"sr": SR, "def": SAT, "clips": clips, "sentences": sentences}, ensure_ascii=False)
    return CALIB_HTML.replace("__DATA__", data)


CALIB_HTML = """
<div id=calib>
 <b>Tự chỉnh</b> (ghép từ đơn, không chỉnh ngữ điệu)
 <label>độ dài mỗi từ <input type=range data-k=len data-u="%" min=60 max=100 step=10><output></output></label>
 <label>giữa hai từ <input type=range data-k=word min=-150 max=250 step=5><output></output></label>
 <label>ở dấu phẩy <input type=range data-k=comma min=-50 max=500 step=10><output></output></label>
 <label>ở dấu chấm, hỏi <input type=range data-k=stop min=0 max=800 step=10><output></output></label>
 <button id=reset>Mặc định</button> <button id=all>▶ Phát cả 20 câu</button> <button id=stop>■ Dừng</button>
 <span id=sum></span>
</div>
<ol id=list></ol>
<script>
(() => {
 const D = __DATA__, sr = D.sr, clips = {};
 function decode(b) {
   const raw = atob(b), x = new Float32Array(raw.length / 2);
   for (let i = 0; i < x.length; i++) {
     let v = raw.charCodeAt(2 * i) | raw.charCodeAt(2 * i + 1) << 8;
     x[i] = (v > 32767 ? v - 65536 : v) / 32767;
   }
   const f = Math.min(Math.round(sr * 0.008), x.length >> 2);
   for (let i = 0; i < f; i++) { const g = i / (f - 1); x[i] *= g; x[x.length - 1 - i] *= g; }
   return x;
 }
 for (const [w, byLen] of Object.entries(D.clips))
   clips[w] = Object.fromEntries(Object.entries(byLen).map(([n, b]) => [n, decode(b)]));
 let gap = {...D.def};
 try { Object.assign(gap, JSON.parse(localStorage.getItem('gapCalib') || '{}')); } catch (e) {}
 function build(s) {                       // cùng cách nối với hàm join() trong ghep.py
   let len = Math.round(sr * 0.05), prev = 0;
   const at = s.toks.map(([w, kind]) => {
     const x = clips[w][gap.len];
     let n = Math.round(sr * prev / 1000);
     if (n < 0) n = -Math.min(-n, len, x.length);
     const pos = len + n;
     len = Math.max(len, pos + x.length);
     prev = gap[kind];
     return [pos, x];
   });
   const out = new Float32Array(len + Math.round(sr * 0.15));
   for (const [pos, x] of at) for (let i = 0; i < x.length; i++) out[pos + i] += x[i];
   return out;
 }
 let ctx = null, src = null, run = 0;
 function stop() { run++; if (src) { src.onended = null; src.stop(); src = null; } mark(-1); }
 function mark(i) { [...list.children].forEach((li, j) => li.classList.toggle('on', i === j)); }
 function play(i, then) {
   ctx = ctx || new AudioContext(); ctx.resume();
   const x = build(D.sentences[i]), buf = ctx.createBuffer(1, x.length, sr);
   buf.copyToChannel(x, 0);
   src = ctx.createBufferSource(); src.buffer = buf; src.connect(ctx.destination); mark(i);
   const mine = run;
   src.onended = () => { if (mine !== run) return; src = null; mark(-1); if (then) then(); };
   src.start();
 }
 const calib = document.getElementById('calib'), list = document.getElementById('list');
 const sliders = [...calib.querySelectorAll('input')];
 function show() {
   for (const el of sliders) { el.value = gap[el.dataset.k]; el.nextElementSibling.textContent = gap[el.dataset.k] + ' ' + (el.dataset.u || 'ms'); }
   const t = D.sentences.reduce((a, s) => a + build(s).length, 0) / sr;
   document.getElementById('sum').textContent =
     `Tổng 20 câu: ${t.toFixed(1)} giây · số để báo lại: dài ${gap.len}%, từ ${gap.word}, phẩy ${gap.comma}, chấm ${gap.stop}`;
   localStorage.setItem('gapCalib', JSON.stringify(gap));
 }
 sliders.forEach(el => el.oninput = () => { gap[el.dataset.k] = +el.value; show(); });
 document.getElementById('reset').onclick = () => { gap = {...D.def}; show(); };
 document.getElementById('stop').onclick = stop;
 document.getElementById('all').onclick = () => { stop(); const next = i => i < D.sentences.length && play(i, () => next(i + 1)); next(0); };
 D.sentences.forEach((s, i) => {
   const li = document.createElement('li'), b = document.createElement('button');
   b.textContent = '▶'; b.onclick = () => { stop(); play(i); };
   li.append(b, ' ' + s.text); list.append(li);
 });
 show();
})();
</script>
"""


def build_tuned(kind, sentence, by_phrase):
    toks = tokens(sentence, by_phrase)
    n = len(toks)
    register = {"ke": 0.0, "goi": 1.2, "cam": 1.5, "lenh": 0.6, "hoi": 0.3, "hoidau": 0.5}[kind]
    speed = {"ke": 1.0, "goi": 0.98, "cam": 1.06, "lenh": 1.04, "hoi": 1.0, "hoidau": 1.0}[kind]
    parts = []
    start = 0                                    # đầu nhịp hiện tại (nhịp kết thúc ở dấu câu)
    for i, (unit, punct) in enumerate(toks):
        x = trim(fetch(unit.lower()), db=-30 if len(unit.split()) == 1 else -34)
        nsyl = len(unit.split())
        end_i = next((j for j in range(i, n) if toks[j][1]), n - 1)
        frac = (i - start) / max(1, end_i - start)
        st = register + 0.8 - 1.8 * frac         # hạ giọng dần trong nhịp
        st0, st1 = st + 0.2, st - 0.2
        last = i == n - 1
        word = unit.split()[-1].lower()
        if nsyl == 1:
            # từ đơn đọc rời dài gấp ~2 lần khi nói liền: ép về độ dài âm tiết theo vị trí
            want = (0.36 if last else 0.31 if punct else 0.22) / speed
            # sàn 0.62: nén mạnh hơn thì STT bắt đầu mất từ (đã thử 0.55)
            k = float(np.clip(want * SR / len(x), 0.62, 1.0))
        else:                                    # cụm đã liền mạch nên chỉ co nhẹ
            k = (0.97 if punct else 0.90) / speed
        if punct == "," and not last:
            st1 += 0.7                           # còn nói tiếp: nhấc nhẹ
        if word == "ơi":
            k = min(1.0, k * 1.25)
            st0, st1 = st0 + 0.3, st1 + 1.6
        if last:
            if kind == "hoi":
                st0, st1 = register + 0.8, register + 3.5       # câu hỏi có/không: cao và lên ở cuối
            elif kind == "hoidau":
                st0, st1 = register + 0.5, register + 2.0
            elif kind == "cam":
                st0, st1 = st0 + 1.2, st1 - 0.5
            elif kind == "goi":
                st0, st1 = st0 + 0.6, st1 + 0.8
            else:
                st0, st1 = st0, st1 - 1.2                        # câu kể: hạ xuống
        gain = 1.0 + (0.12 if i == start else 0.0) - (0.12 if last and kind == "ke" else 0.0) + (0.15 if kind == "cam" else 0.0)
        if unit.lower() in ("và", "đã", "thì", "là", "được"):    # từ chức năng: lướt
            k *= 0.85
            gain *= 0.85
        y = shape(level(x), st0, st1, int(len(x) * k), gain)
        gap = {"stop": 0.28, "comma": 0.14, "word": -0.030 if not by_phrase else -0.010}[pause_kind(punct)]
        parts.append((y, gap))
        if punct:
            start = i + 1
    return join(parts)


def wer(ref, hyp):
    d = list(range(len(hyp) + 1))
    for i, r in enumerate(ref, 1):
        prev, d[0] = d[0], i
        for j, h in enumerate(hyp, 1):
            prev, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, prev + (r != h))
    return d[-1]


def stt():
    import sherpa_onnx
    s = os.path.join(ROOT, "models", "sherpa-onnx-zipformer-vi-int8-2025-04-20")
    rec = sherpa_onnx.OfflineRecognizer.from_transducer(
        encoder=s + "/encoder-epoch-12-avg-8.int8.onnx", decoder=s + "/decoder-epoch-12-avg-8.onnx",
        joiner=s + "/joiner-epoch-12-avg-8.int8.onnx", tokens=s + "/tokens.txt", num_threads=4)

    def run(x):
        y = np.interp(np.arange(0, len(x), SR / 16000), np.arange(len(x)), x).astype(np.float32)
        st = rec.create_stream()
        st.accept_waveform(16000, y)
        rec.decode_stream(st)
        return st.result.text.lower()
    return run


def mp3(x):
    buf = io.BytesIO()
    sf.write(buf, (x / max(1.0, np.abs(x).max() / 0.95)).astype(np.float32), SR, format="MP3")
    return buf.getvalue()


KINDS = {"ke": "câu kể", "goi": "gọi", "cam": "khen/reo", "lenh": "hiệu lệnh", "hoi": "hỏi có/không", "hoidau": "hỏi nào/gì"}
NAMES = [("goc", "Google đọc cả câu"), ("tho", "Ghép từ đơn, để nguyên"), ("sat", "Ghép từ đơn, nghỉ ngắn, không chỉnh"), ("chinh","Ghép từ đơn, chỉnh ngữ điệu"), ("cum", "Ghép cụm, chỉnh ngữ điệu")]


def main():
    hear = stt()
    total = {k: [0, 0] for k, _ in NAMES}
    rows = []
    for no, (kind, s) in enumerate(CAU, 1):
        plain = s.replace("| ", "")
        clips = {"goc": trim(fetch(plain), keep=0.05), "tho": build_raw(s), "sat": build_tight(s),
"chinh": build_tuned(kind, s, False), "cum": build_tuned(kind, s, True)}
        cells = []
        for key, _ in NAMES:
            x = clips[key]
            os.makedirs(os.path.join(OUT, key), exist_ok=True)
            data = mp3(x)
            open(os.path.join(OUT, key, f"{no:02d}.mp3"), "wb").write(data)
            heard = hear(x)
            err = wer(words(plain), words(heard))
            total[key][0] += err
            total[key][1] += len(words(plain))
            note = "STT nghe đúng" if not err else f"STT nghe: {heard}"
            cells.append(f"<td><audio controls preload=none src='data:audio/mpeg;base64,{base64.b64encode(data).decode()}'></audio>"
                         f"<div class=n>{note}</div></td>")
        rows.append(f"<tr><td class=s><b>{no}. {plain}</b><div class=n>{KINDS[kind]}</div></td>{''.join(cells)}</tr>")
        print(f"{no:2d} xong: {plain}", flush=True)
    summary = {k: f"{e}/{t} từ sai" for k, (e, t) in total.items()}
    head = "".join(f"<th>{n}<div class=n>{summary[k]}</div></th>" for k, n in NAMES)
    html = ("<!doctype html><meta charset=utf-8><title>Nghe thử ghép giọng</title><style>body{font:14px sans-serif;margin:12px}"
            "table{border-collapse:collapse}td,th{border:1px solid #bbb;padding:6px;vertical-align:top}audio{width:210px}"
            ".n{font-size:12px;color:#666;max-width:220px}.s{min-width:180px}"
            "#calib{position:sticky;top:0;background:#fffbe6;color:#222;border:1px solid #bbb;padding:8px;z-index:1}"
            "#calib label{display:block;margin:4px 0}#calib input{width:320px;vertical-align:middle}#sum{display:block;margin-top:6px}"
            "#list li{margin:3px 0}#list li.on{font-weight:bold}</style>"
            f"{calib_panel()}"
            "<h3>Nghe thử: Google cả câu / ghép từ đơn / chỉnh ngữ điệu / ghép cụm</h3>"
            f"<table><tr><th>Câu</th>{head}</tr>{''.join(rows)}</table>")
    path = os.path.join(OUT, "nghe_thu.html")
    open(path, "w", encoding="utf-8").write(html)
    lib = json.load(open(os.path.join(LIB, "index.json"), encoding="utf-8"))
    print("\nTổng lỗi từ khi STT nghe lại:", summary)
    print(f"Thư viện: {len(lib)} mục, trong đó từ đơn {sum(len(t.split()) == 1 for t in lib)}")
    print(path, os.path.getsize(path) // 1000, "KB")


if __name__ == "__main__":
    main()
