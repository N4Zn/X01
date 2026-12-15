"""Bộ hiểu lệnh giọng nói của cô: từ đánh thức + lệnh cố định, khớp mờ không dấu. Thuần Python để thử nhanh; sau cổng sang Kotlin/Java.
Luồng trạng thái giống bản chạy thật: nghe từng đoạn tiếng nói (VAD cắt) -> chữ (STT) -> parse.
  • "Xplore ơi, tạm dừng" trong 1 hơi  -> bắn lệnh ngay.
  • "Xplore ơi" rồi (nghỉ) "tạm dừng" trong ARM_SEC giây -> bắn lệnh.
  • Lệnh KHÔNG có từ đánh thức, ngoài cửa sổ chờ -> bỏ qua.  Bắn xong là đóng cửa sổ."""
import difflib, re, unicodedata

ARM_SEC = 6.0

def norm(s):
    s = s.lower().replace("đ", "d")
    s = unicodedata.normalize("NFD", s)
    s = "".join(c for c in s if unicodedata.category(c) != "Mn")
    return re.sub(r"[^a-z0-9 ]+", " ", s).split()

# Từ đánh thức: các cách viết STT có thể ra (không dấu). Mở rộng sau vòng thử thật.
WAKE = {
    "xplore": ["xplore oi", "explore oi", "ex plo oi", "et plo oi", "xo plo oi", "xplo oi", "ec plo oi", "xo oi", "xpo oi", "splo oi", "spo oi", "spoe"],
    "trolý": ["tro ly oi"],
    "robot": ["robot oi", "rô bốt oi", "ro bot oi", "rop bot oi"],
}
WAKE = {k: [" ".join(norm(v)) for v in vs] for k, vs in WAKE.items()}

CMDS = {  # intent -> các cách nói (không dấu)
    "PAUSE":  ["tam dung", "dung lai", "dung", "tam ngung", "tam nghi"],
    "RESUME": ["chay tiep di", "chay tiep", "tiep tuc", "choi tiep", "tiep di"],
    "STOP":   ["ket thuc", "dung han", "thoat game", "ket thuc game", "dung han game"],
    "START":  ["bat dau", "vao choi", "bat dau di"],
}

def ratio(a, b):
    return difflib.SequenceMatcher(None, a.replace(" ", ""), b.replace(" ", "")).ratio()

def find_wakes(tokens, thr=0.80):
    """Mọi từ đánh thức trong câu (không cần ở đầu: cô có thể nói "các con ngồi xuống, Robot ơi, tạm dừng"). Trả [(vị_trí, số_chữ, tên, điểm)]
    không chồng nhau, từ trái sang phải."""
    cands = []
    for name, variants in WAKE.items():
        for v in variants:
            n = len(v.split())
            for k in (n - 1, n, n + 1):
                if k < 1: continue
                for i in range(0, len(tokens) - k + 1):
                    r = ratio(" ".join(tokens[i:i + k]), v)
                    if r >= thr: cands.append((r, i, k, name))
    cands.sort(key=lambda c: (-c[0], c[1]))
    taken, out = set(), []
    for r, i, k, name in cands:
        span = set(range(i, i + k))
        if span & taken: continue
        taken |= span; out.append((i, k, name, r))
    return sorted(out)

def find_cmd(tokens, thr=0.84):
    """Lệnh = cả phần còn lại (tối đa 5 chữ). Khớp dài nhất/tốt nhất."""
    if not tokens or len(tokens) > 5: return (None, None, 0.0)
    txt = " ".join(tokens)
    best = (None, None, 0.0)
    for intent, phrases in CMDS.items():
        for p in phrases:
            r = ratio(txt, p)
            if r > best[2] + 1e-9 or (abs(r - best[2]) < 1e-9 and len(p) > len(best[1] or "")):
                best = (intent, p, r)
    return best if best[2] >= thr else (None, None, best[2])

class Listener:
    def __init__(self): self.armed_until = -1.0
    def feed(self, t_end, text):
        """t_end = giây lúc đoạn kết thúc. Trả danh sách [(sự kiện, ghi chú)]; sự kiện = intent | 'ARMED'. Rỗng = bỏ qua."""
        toks = norm(text)
        if not toks: return []
        wakes = find_wakes(toks)
        events = []
        if wakes:
            for n, (i, k, name, wsc) in enumerate(wakes):
                end = wakes[n + 1][0] if n + 1 < len(wakes) else len(toks)
                rest = toks[i + k:end]
                if rest:
                    intent, p, sc = find_cmd(rest)
                    if intent:
                        self.armed_until = -1; events.append((intent, f"wake={name}({wsc:.2f}) + '{p}'({sc:.2f})")); continue
                self.armed_until = t_end + ARM_SEC
                events.append(("ARMED", f"wake={name}({wsc:.2f})" + (f", phần sau '{' '.join(rest)}' không phải lệnh" if rest else "")))
            return events
        if t_end <= self.armed_until:
            intent, p, sc = find_cmd(toks)
            if intent:
                self.armed_until = -1; return [(intent, f"(đã đánh thức) '{p}'({sc:.2f})")]
        return []
