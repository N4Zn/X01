"""Giọng trợ giảng offline: đọc CẢ CÂU, chỉ tách ở tên bé / tên game.
  python giong.py                     tải phần còn thiếu (cần mạng) rồi dựng trang thử .local/giong/thu.html
  python giong.py --ten "Bông,Na"     thêm tên bé (lưu vào .local/giong/ten.txt), tải phần của tên đó
Nguồn câu: docs/tro-giang-cau-thu.md · nguồn tên game: game_registry.json · âm thanh: Google TTS, tải 1 lần."""
import argparse, base64, hashlib, json, os, re, sys, time, urllib.parse, urllib.request

sys.stdout.reconfigure(encoding="utf-8")
HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
OUT = os.path.join(HERE, ".local", "giong")
MP3 = os.path.join(OUT, "mp3")
SENTENCES = os.path.join(REPO, "docs", "tro-giang-cau-thu.md")
REGISTRY = os.path.join(REPO, "NativePlugins", "ControlUiAndroidLib", "controlui", "src", "main", "assets", "game_registry.json")
FROZEN = os.path.join(REPO, "handoff", "FROZEN.txt")
SAMPLE_NAMES = ["Bông", "Na", "Tí", "Minh Anh", "Gia Bảo"]     # tên mẫu, không phải danh sách lớp
EXPAND = {"cô": ["cô", "thầy"], "bạn": ["bạn", "các bạn"],
          "số": [str(i) for i in range(1, 31)], "tổ": [str(i) for i in range(1, 5)],
          "đội": ["đội xanh", "đội đỏ"], "điểm": [str(i) for i in range(31)]}
STATE = ("cô", "bạn")    # trang thử tự chọn (nút Cô/Thầy, số tên đang chọn), còn lại bấm ‹ ›
SLOTS = ("tên", "tên…", "tên_ơi", "game")


def sentences():
    """[(nhóm, mã, lời)] từ các bảng markdown."""
    group, out = "", []
    for line in open(SENTENCES, encoding="utf-8"):
        if line.startswith("## "):
            group = line[3:].strip()
        m = re.match(r"\|\s*([a-z0-9_]+)\s*\|\s*(.*?)\s*\|", line)
        if m:
            out.append((group, m.group(1), m.group(2)))
    codes = [c for _, c, _ in out]
    dup = {c for c in codes if codes.count(c) > 1}
    assert not dup, f"mã trùng: {dup}"
    return out


def cap(s):
    return s[:1].upper() + s[1:]


def variants(text):
    """Nở các chỗ điền ít giá trị thành cả câu: [({chỗ trong STATE: giá trị}, câu)]."""
    out = [({}, text)]
    for key, values in EXPAND.items():
        tag = "{" + key + "}"
        if tag in text:
            out = [({**pick, key: v} if key in STATE else pick, t.replace(tag, v)) for pick, t in out for v in values]
    return [(pick, cap(t)) for pick, t in out]


def parts(text):
    """Cắt câu ở chỗ tên / game: [("chữ", "Xin mời"), ("slot", "tên…"), ("chữ", "vào vị trí.")]."""
    out = []
    for piece in re.split(r"(\{(?:%s)\})" % "|".join(SLOTS), text):
        if piece.startswith("{"):
            out.append(("slot", piece[1:-1]))
        else:
            piece = piece.strip()
            if re.search(r"\w", piece):
                piece = piece.lstrip(",.!?: ")
                out.append(("chữ", piece if out else cap(piece)))
    return out


def game_speech(name):
    """Tên hiển thị -> tên đọc được."""
    s = " ".join(name.split())
    s = s.replace(">, <, =", "lớn bé bằng").replace("(Khó)", ", mức khó").replace("(Dễ)", ", mức dễ")
    s = re.sub(r"\(\s*(.*?)\s*\)", r", \1", s).replace("–", " ").replace("?", "")
    s = re.sub(r"(?<=[A-Za-z])(?=\d)", " ", s)
    s = re.sub(r"\s*,\s*", ", ", re.sub(r"\s+", " ", s))
    return s.strip(" ,=")


def games():
    """[(tên hiển thị, tên đọc)] — bỏ game đóng băng và game thử."""
    frozen = [re.compile(l.strip()) for l in open(FROZEN, encoding="utf-8") if l.strip() and not l.startswith("#")]
    reg = json.load(open(REGISTRY, encoding="utf-8"))
    out, seen = [], set()
    for g in reg if isinstance(reg, list) else reg["games"]:
        name = g.get("displayName") or g["name"]
        if any(r.search(g.get("sceneName", "") + ".") for r in frozen) or re.search(r"test|thử nghiệm", name, re.I):
            continue
        say = game_speech(name)
        if say.lower() not in seen:
            seen.add(say.lower())
            out.append((" ".join(name.split()), say))
    return out


def names(extra):
    path = os.path.join(OUT, "ten.txt")
    have = [l.strip() for l in open(path, encoding="utf-8-sig")] if os.path.exists(path) else list(SAMPLE_NAMES)
    have += [n.strip() for n in extra.split(",")]
    have = list(dict.fromkeys(n for n in have if n))
    open(path, "w", encoding="utf-8").write("\n".join(have) + "\n")
    return have


def clip(text):
    """Đường dẫn mp3 của `text`; chưa có thì tải (tên file = mã băm nên không cần bảng tra)."""
    path = os.path.join(MP3, hashlib.sha1(text.encode("utf-8")).hexdigest()[:16] + ".mp3")
    if not os.path.exists(path):
        url = "https://translate.googleapis.com/translate_tts?ie=UTF-8&q=" + urllib.parse.quote(text) + "&tl=vi&client=tw-ob"
        for attempt in range(4):
            try:
                data = urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"}), timeout=30).read()
                break
            except Exception as e:
                if attempt == 3:
                    raise
                print("  lỗi tải, thử lại:", e, flush=True)
                time.sleep(5 * (attempt + 1))
        open(path + ".tmp", "wb").write(data)
        os.replace(path + ".tmp", path)
        time.sleep(0.25)
    return path


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--ten", default="", help="thêm tên bé, cách nhau dấu phẩy")
    args = ap.parse_args()
    os.makedirs(MP3, exist_ok=True)
    who, game_list = names(args.ten), games()
    data = {"sentences": [], "names": who, "games": [], "audio": {}}

    def add(text):
        if text not in data["audio"]:
            data["audio"][text] = base64.b64encode(open(clip(text), "rb").read()).decode()
            if len(data["audio"]) % 50 == 0:
                print(f"  {len(data['audio'])} file...", flush=True)
        return text

    for group, code, text in sentences():
        rows = []
        for pick, full in variants(text):
            rows.append({"pick": pick, "parts": [[kind, add(v) if kind == "chữ" else v] for kind, v in parts(full)]})
        data["sentences"].append({"group": group, "code": code, "text": text, "variants": rows})
    for n in who:
        add(n), add(f"{n} ơi")
    for shown, say in game_list:
        data["games"].append([shown, add(f"trò {say}")])

    # một file duy nhất (nhúng cả tiếng): bấm đúp là chạy, không cần máy chủ hay mạng
    page = open(os.path.join(HERE, "giong_thu.html"), encoding="utf-8").read()
    script = "const D=" + json.dumps(data, ensure_ascii=False).replace("</", "<\\/") + ";"
    open(os.path.join(OUT, "thu.html"), "w", encoding="utf-8").write(page.replace("/*DATA*/", script))
    # sửa tên bằng Notepad (gõ tiếng Việt trong cửa sổ lệnh hay lỗi dấu), đóng Notepad thì tải phần còn thiếu
    bat = (f'@echo off\r\necho Them hoac sua ten be, moi ten mot dong, luu lai roi dong Notepad.\r\n'
           f'start /wait notepad "%~dp0ten.txt"\r\n"{sys.executable}" "{os.path.abspath(__file__)}"\r\npause\r\n')
    open(os.path.join(OUT, "Them_Ten.bat"), "w", encoding="utf-8", newline="").write(bat)
    n_var = sum(len(s["variants"]) for s in data["sentences"])
    size = sum(os.path.getsize(clip(t)) for t in data["audio"])
    print(f"{len(data['sentences'])} mẫu câu ({n_var} câu sau khi điền số/tổ/đội/điểm), {len(who)} tên, {len(game_list)} game")
    print(f"{len(data['audio'])} file tiếng, {size / 1e6:.1f} MB")
    print(os.path.join(OUT, "thu.html"))


if __name__ == "__main__":
    main()
