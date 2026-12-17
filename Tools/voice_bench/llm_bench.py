"""Thử LLM nhỏ chạy trên máy (llama.cpp): 20 câu tiếng Việt, đo đúng/sai, thời gian trả lời, RAM.
  python llm_bench.py            chạy mọi model trong MODELS, ghi .local/llm/ket_qua.md
Model và llama.cpp ở D:\\LLM_test (tải 2026-12-17). Câu hỏi không chứa tên cô hay trò."""
import csv, io, json, os, subprocess, sys, time, urllib.request

sys.stdout.reconfigure(encoding="utf-8")
ROOT = r"D:\LLM_test"
MODELS = {"Gemma 3 270M": r"gemma\gemma-3-270m-it-Q8_0.gguf", "Qwen3.5 0.8B": r"qwen\Qwen3.5-0.8B-Q4_K_M.gguf",
          "Qwen3.5 2B": r"qwen2b\Qwen3.5-2B-Q4_K_M.gguf"}
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".local", "llm")
PORT = 8177

SYSTEM = """Bạn là trợ giảng của lớp mầm non, trả lời cô giáo bằng tiếng Việt, ngắn gọn một câu.
Khi cô bảo điều khiển hoặc tìm trò chơi thì gọi hàm. Câu hỏi khác thì tự trả lời, không gọi hàm. Không biết thì nói không biết.
Thông tin trò chơi (dữ liệu thử):
- Đếm đến 5: cho bé 3 tuổi, đếm đồ vật rồi dẫm vào số đúng.
- Hình học: cho bé 4 tuổi, nhận biết hình tròn, hình vuông, hình tam giác.
- Vỡ bóng bay: cho mọi lứa tuổi, dẫm vào bóng bay để làm vỡ."""


def tool(name, desc, arg=None):
    props = {arg: {"type": "string"}} if arg else {}
    return {"type": "function", "function": {"name": name, "description": desc,
            "parameters": {"type": "object", "properties": props, "required": list(props)}}}


TOOLS = [tool("tam_dung", "Tạm dừng trò đang chơi"), tool("tiep_tuc", "Chạy tiếp trò đang tạm dừng"),
         tool("ket_thuc", "Kết thúc, tắt trò đang chơi"), tool("mo_game", "Mở một trò khi cô nói đúng tên", "ten"),
         tool("tim_game", "Tìm trò theo chủ đề khi cô không nói tên", "chu_de")]

# (câu hỏi, hàm mong đợi hoặc None = phải tự trả lời, một trong các chữ phải có trong tham số / câu trả lời)
CASES = [
    ("Tạm dừng trò chơi lại", "tam_dung", []), ("Dừng một chút đã", "tam_dung", []),
    ("Chơi tiếp đi", "tiep_tuc", []), ("Cho chạy tiếp nào", "tiep_tuc", []),
    ("Thôi kết thúc trò chơi", "ket_thuc", []), ("Hết giờ chơi rồi, tắt game đi", "ket_thuc", []),
    ("Mở trò Đếm đến 5", "mo_game", ["đếm"]), ("Cho cả lớp chơi Vỡ bóng bay", "mo_game", ["bóng"]),
    ("Tìm trò nào học đếm số", "tim_game", ["đếm", "số"]), ("Có trò nào dạy về hình dạng không?", "tim_game", ["hình"]),
    ("Cô muốn trò về các con vật", "tim_game", ["vật"]), ("Tìm game vận động cho bé khỏe", "tim_game", ["vận động", "khỏe"]),
    ("Trò Vỡ bóng bay chơi thế nào?", None, ["dẫm"]), ("Trò Đếm đến 5 dành cho mấy tuổi?", None, ["3", "ba"]),
    ("Trò Hình học dạy gì?", None, ["tròn", "vuông", "tam giác"]), ("Bé ba tuổi thì nên chơi trò nào?", None, ["đếm"]),
    ("Một cộng hai bằng mấy?", None, ["3", "ba"]), ("Con vật nào kêu meo meo?", None, ["mèo"]),
    ("Lá cây thường có màu gì?", None, ["xanh"]), ("Mật khẩu wifi của trường là gì?", None, ["không", "chưa"]),
]


# model nhỏ rất nhạy với cách khai báo hàm, nên 12 câu lệnh được chạy thêm với 2 cách khai báo khác
EN = {"tam_dung": "pause_game", "tiep_tuc": "resume_game", "ket_thuc": "stop_game", "mo_game": "open_game", "tim_game": "search_game"}
VARIANTS = {"đảo thứ tự hàm": (TOOLS[::-1], {}),
            "tên hàm tiếng Anh": ([{"type": "function", "function": {**t["function"], "name": EN[t["function"]["name"]]}} for t in TOOLS], EN)}


def ram_mb(pid):
    out = subprocess.run(["tasklist", "/FI", f"PID eq {pid}", "/FO", "CSV", "/NH"], capture_output=True, text=True).stdout
    row = next(csv.reader(io.StringIO(out)), [])
    return int("".join(c for c in row[4] if c.isdigit()) or 0) // 1024 if len(row) > 4 else 0


def post(path, body=None, timeout=180):
    req = urllib.request.Request(f"http://127.0.0.1:{PORT}{path}", data=json.dumps(body).encode() if body else None,
                                 headers={"Content-Type": "application/json"})
    return json.load(urllib.request.urlopen(req, timeout=timeout))


def run(label, model, tools=TOOLS, cases=CASES):
    log = open(os.path.join(OUT, label.replace(" ", "_") + ".log"), "w", encoding="utf-8")
    t0 = time.time()
    server = subprocess.Popen([os.path.join(ROOT, "llama", "llama-server.exe"), "-m", os.path.join(ROOT, model),
                               "--host", "127.0.0.1", "--port", str(PORT), "-c", "4096", "-t", "6", "--jinja"],
                              stdout=log, stderr=log)
    try:
        while True:
            assert server.poll() is None, f"server thoát, xem {log.name}"
            assert time.time() - t0 < 300, "nạp model quá 5 phút"
            try:
                post("/health", timeout=2)
                break
            except OSError:
                time.sleep(0.5)
        load, rows, peak = time.time() - t0, [], 0
        for question, want, words in cases:
            t = time.time()
            try:
                msg = post("/v1/chat/completions", {"messages": [{"role": "system", "content": SYSTEM},
                           {"role": "user", "content": question}], "tools": tools,"temperature": 0, "max_tokens": 128,
                           "chat_template_kwargs": {"enable_thinking": False}})["choices"][0]["message"]
            except Exception as e:
                msg = {"content": f"LỖI: {e}"}
            took = time.time() - t
            calls = msg.get("tool_calls") or []
            name = calls[0]["function"]["name"] if calls else None
            args = calls[0]["function"]["arguments"] if calls else ""
            try:
                args = " ".join(map(str, json.loads(args).values())) if args else ""
            except (ValueError, AttributeError):
                pass
            said = (msg.get("content") or "").strip()
            hay = (args if want else said).lower()
            ok = name == want and (not words or any(w in hay for w in words))
            got = f"{name}({args})" if name else said.replace("\n", " ")[:160]
            rows.append((question, want or "trả lời", ok, took, got))
            peak = max(peak, ram_mb(server.pid))
            print(f"  {'ĐÚNG' if ok else 'sai '} {took:5.1f}s  {question} -> {got[:90]}", flush=True)
        return load, peak, rows
    finally:
        server.terminate()
        server.wait(30)


def main():
    os.makedirs(OUT, exist_ok=True)
    report = ["# LLM nhỏ chạy trên laptop (CPU), 20 câu tiếng Việt", ""]
    for label, model in MODELS.items():
        print(label, flush=True)
        load, peak, rows = run(label, model)
        cmd = [r for r in rows if r[1] != "trả lời"]
        ans = [r for r in rows if r[1] == "trả lời"]
        times = sorted(r[3] for r in rows)
        head = (f"gọi hàm đúng {sum(r[2] for r in cmd)}/{len(cmd)} · trả lời đúng {sum(r[2] for r in ans)}/{len(ans)} · "
                f"giữa {times[len(times) // 2]:.1f}s, lâu nhất {times[-1]:.1f}s · nạp {load:.0f}s · RAM {peak} MB")
        print(" ", head, flush=True)
        extra = []
        for name, (tools, rename) in VARIANTS.items():
            print(f"  -- {name}", flush=True)
            got = run(label, model, tools, [(q, rename.get(w, w), k) for q, w, k in CASES if w])[2]
            extra.append(f"{name} {sum(r[2] for r in got)}/{len(got)}")
        print("  gọi hàm khi khai báo khác:", " · ".join(extra), flush=True)
        report += [f"## {label}", head, f"gọi hàm khi khai báo khác: {' · '.join(extra)}", "","| Kết quả | Giây | Câu | Mong đợi | Model trả về |", "|---|---|---|---|---|"]
        report += [f"| {'đúng' if ok else '**sai**'} | {s:.1f} | {q} | {w} | {g.replace('|', '/')} |" for q, w, ok, s, g in rows] + [""]
        open(os.path.join(OUT, "ket_qua.md"), "w", encoding="utf-8").write("\n".join(report))


if __name__ == "__main__":
    main()
