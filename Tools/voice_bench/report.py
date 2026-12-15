"""Báo cáo hằng ngày từ dữ liệu listen.py ghi (data/<ngày>/log.jsonl + wav).
 1) Không cần nhãn: số đoạn, số phút nói, số lần gọi/lệnh/bị chặn, STT có nghe ra tên khi bộ so âm tiết nói "có tên" hay không.
 2) Tạo/cập nhật nhan.csv (mở bằng Excel): điền cột `dung` = câu ĐÚNG cô thật sự nói (để trống = bỏ qua đoạn đó; điền "-" = không có tiếng nói/ồn).
 3) Đo độ chính xác STT trên các dòng đã điền: WER, CER, tỉ lệ câu đúng hoàn toàn, lệnh đúng, các lỗi hay gặp.
Dùng: report.py [--day 2026-12-16 | --all] [--data thư_mục]"""
import argparse, csv, difflib, glob, json, os, re, sys, unicodedata
from collections import Counter

sys.stdout.reconfigure(encoding="utf-8")
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = HERE if os.path.isdir(os.path.join(HERE, "models")) else os.path.join(HERE, ".local")
ap = argparse.ArgumentParser()
ap.add_argument("--data", default=os.path.join(ROOT, "data"))
ap.add_argument("--day")
ap.add_argument("--all", action="store_true")
args = ap.parse_args()


def strip(s):
    s = unicodedata.normalize("NFD", s.lower().replace("đ", "d"))
    return "".join(c for c in s if unicodedata.category(c) != "Mn")


def words(s, keep_marks=True):
    s = unicodedata.normalize("NFC", s.lower())
    s = re.sub(r"[^\w\s]", " ", s)
    return (s if keep_marks else strip(s)).split()


def align(ref, hyp):
    """Khoảng cách sửa chữ (từ) và danh sách (ref, hyp) bị thay/thiếu/thừa."""
    n, m = len(ref), len(hyp)
    d = [[0] * (m + 1) for _ in range(n + 1)]
    for i in range(n + 1):
        d[i][0] = i
    for j in range(m + 1):
        d[0][j] = j
    for i in range(1, n + 1):
        for j in range(1, m + 1):
            d[i][j] = min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (ref[i - 1] != hyp[j - 1]))
    i, j, errs = n, m, []
    while i or j:
        if i and j and d[i][j] == d[i - 1][j - 1] + (ref[i - 1] != hyp[j - 1]):
            if ref[i - 1] != hyp[j - 1]:
                errs.append((ref[i - 1], hyp[j - 1]))
            i, j = i - 1, j - 1
        elif i and d[i][j] == d[i - 1][j] + 1:
            errs.append((ref[i - 1], "∅"))
            i -= 1
        else:
            errs.append(("∅", hyp[j - 1]))
            j -= 1
    return d[n][m], errs


def days():
    if args.all:
        return sorted(p for p in glob.glob(os.path.join(args.data, "*")) if os.path.isdir(p))
    day = args.day or __import__("time").strftime("%Y-%m-%d")
    return [os.path.join(args.data, day)]


rows, labeled = [], []
for d in days():
    log = os.path.join(d, "log.jsonl")
    if not os.path.exists(log):
        print(f"(không có dữ liệu: {log})")
        continue
    day_rows = [json.loads(l) for l in open(log, encoding="utf-8") if l.strip()]
    for r in day_rows:
        r["day"] = os.path.basename(d)
    rows += day_rows
    # bảng gán nhãn: giữ nhãn đã điền, thêm đoạn mới
    sheet = os.path.join(d, "nhan.csv")
    old = {}
    if os.path.exists(sheet):
        for r in csv.DictReader(open(sheet, encoding="utf-8-sig")):
            old[r["file"]] = r
    with open(sheet, "w", newline="", encoding="utf-8-sig") as f:
        w = csv.writer(f)
        w.writerow(["file", "stt_nghe", "dung", "ghi_chu"])
        for r in day_rows:
            o = old.get(r["file"], {})
            w.writerow([r["file"], r["stt"], o.get("dung", ""), o.get("ghi_chu", "")])
    for r in day_rows:
        o = old.get(r["file"], {})
        if o.get("dung", "").strip():
            r["dung"] = o["dung"].strip()
            labeled.append(r)

if not rows:
    sys.exit("Chưa có dữ liệu. Chạy Chay_Tro_Ly.bat (listen.py) trước.")

out = Counter(r["outcome"] for r in rows)
speech = sum(r["dur"] for r in rows) / 60
print(f"\n=== {len(rows)} đoạn, {speech:.1f} phút tiếng nói, {len(set(r['day'] for r in rows))} ngày")
print("Kết quả bộ nghe: " + ", ".join(f"{k} {v}" for k, v in sorted(out.items())))
empty = sum(1 for r in rows if not r["stt"].strip())
print(f"STT trả rỗng: {empty}/{len(rows)} đoạn")

# 1) STT có nghe ra tên không, khi bộ so âm tiết nói có tên (không cần nhãn)
named = [r for r in rows if r["outcome"] in ("wake", "wake+cmd")]
if named:
    def has_name(t):
        w = words(t, keep_marks=False)
        joined = "".join(w)
        return any(difflib.SequenceMatcher(None, joined[i:i + 5], "xumio").ratio() >= 0.7 for i in range(max(1, len(joined) - 4)))
    ok = sum(has_name(r["stt"]) for r in named)
    print(f"Đoạn bộ so âm tiết báo CÓ TÊN: {len(named)}; trong đó chữ STT cũng có dạng 'xu mi ô': {ok} ({100 * ok / len(named):.0f}%)"
          f" -> so chữ sẽ bỏ lỡ {len(named) - ok} lần mà so âm tiết bắt được")
    cm = sum(1 for r in named if r["cmd"])
    print(f"Trong đó có lệnh nhận ra được: {cm}  (còn lại chỉ gọi tên hoặc STT nghe sai lệnh)")
blk = [r for r in rows if r["outcome"] == "black"]
if blk:
    print(f"Bị danh sách đen chặn: {len(blk)} đoạn (nghe lại wav để xem chặn đúng hay chặn nhầm tên thật)")

# 2) độ chính xác STT trên nhãn
print("\n=== Độ chính xác STT (chỉ các dòng đã điền cột `dung` trong nhan.csv)")
use = [r for r in labeled if r["dung"] != "-"]
if not use:
    print(f"Chưa có nhãn. Mở nhan.csv trong data\\<ngày>\\, điền cột `dung` cho ~50 đoạn (nghe file wav tương ứng), rồi chạy lại.")
    sys.exit(0)
tw = te = exact = 0
tw2 = te2 = 0
errs = Counter()
cmd_ok = cmd_n = 0
sys.path.insert(0, HERE)
try:
    import voice_cmd
    have_cmd = True
except Exception:
    have_cmd = False
for r in use:
    ref, hyp = words(r["dung"]), words(r["stt"])
    e, er = align(ref, hyp)
    tw += len(ref)
    te += e
    exact += (ref == hyp)
    errs.update(er)
    ref2, hyp2 = words(r["dung"], False), words(r["stt"], False)
    tw2 += len(ref2)
    te2 += align(ref2, hyp2)[0]
    if have_cmd:
        def tail(t):
            tk = voice_cmd.norm(t)
            for k in range(1, 5):
                if len(tk) >= k:
                    for intent, ph in voice_cmd.CMDS.items():
                        if any(voice_cmd.ratio(" ".join(tk[-k:]), p) >= 0.84 for p in ph):
                            return intent
            return None
        want = tail(r["dung"])
        if want:
            cmd_n += 1
            cmd_ok += (tail(r["stt"]) == want)
print(f"Số đoạn có nhãn: {len(use)} ({tw} từ);  bỏ qua {len(labeled) - len(use)} đoạn nhãn '-' (không phải tiếng nói)")
print(f"WER (có dấu):    {100 * te / max(1, tw):.1f}%    WER (bỏ dấu): {100 * te2 / max(1, tw2):.1f}%")
print(f"Câu đúng hoàn toàn: {exact}/{len(use)} ({100 * exact / len(use):.0f}%)")
if have_cmd and cmd_n:
    print(f"Lệnh trong câu thật: {cmd_n}; STT cho ra đúng lệnh: {cmd_ok} ({100 * cmd_ok / cmd_n:.0f}%)")
print("Lỗi hay gặp (đúng -> STT nghe):")
for (a, b), n in errs.most_common(12):
    print(f"  {a} -> {b}   x{n}")
