"""Đối chiếu VoiceCommandMatcher.java với voice_cmd.py trên cùng một chuỗi đoạn thoại.
Dùng: parity.py <javac> <thư mục tạm> [negatives.json]"""
import json, os, random, subprocess, sys
import voice_cmd

sys.stdout.reconfigure(encoding="utf-8")
HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
JAVAC, OUT = sys.argv[1], sys.argv[2]
JAVA = os.path.join(os.path.dirname(JAVAC), "java")
SRC = os.path.join(REPO, "NativePlugins/ControlUiAndroidLib/controlui/src/main/java/com/eduxplore/control/voice/VoiceCommandMatcher.java")
WAKES = ["Trợ lý ơi", "Xi bo ơi", "Đu lô ơi"]
voice_cmd.WAKE = {w: [" ".join(voice_cmd.norm(w))] for w in WAKES}

rng = random.Random(1)
commands = ["tạm dừng", "dừng lại", "dừng", "chạy tiếp đi", "tiếp tục", "kết thúc game", "dừng hẳn", "bắt đầu", "vào chơi"]
filler = ["", "các con ngồi xuống", "cô ơi", "nào", "ừ", "bạn Minh đâu rồi", "ơi"]
texts = []
if len(sys.argv) > 3:
    texts += [v[1] for v in json.load(open(sys.argv[3], encoding="utf-8")).values()]
for _ in range(6000):
    parts = [rng.choice(filler), rng.choice(WAKES + [""]), rng.choice(commands + [""]), rng.choice(filler + commands)]
    t = list(" ".join(p for p in parts if p))
    for _ in range(rng.choice([0, 0, 1, 2, 4])):          # làm méo vài chữ như STT chép sai
        if t:
            i = rng.randrange(len(t))
            t[i] = rng.choice(["", "a", "o", "n", " ", t[i] * 2])
    texts.append("".join(t).upper() if rng.random() < 0.3 else "".join(t))

clock, cases = 0.0, []
for t in texts:
    clock += rng.choice([0.5, 2.0, 5.9, 6.0, 9.0])
    cases.append((clock, t.replace("\t", " ").replace("\n", " ")))

listener = voice_cmd.Listener()
expected = [",".join(e for e, _ in listener.feed(t, x)) for t, x in cases]

os.makedirs(OUT, exist_ok=True)
runner = os.path.join(OUT, "Run.java")
open(runner, "w", encoding="utf-8").write("""import com.eduxplore.control.voice.VoiceCommandMatcher;
import java.io.*;
import java.util.*;
public class Run {
    public static void main(String[] args) throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));
        VoiceCommandMatcher m = new VoiceCommandMatcher(Arrays.asList(in.readLine().split("\\t")));
        for (String line; (line = in.readLine()) != null; ) {
            int tab = line.indexOf('\\t');
            StringJoiner out = new StringJoiner(",");
            for (Object e : m.feed(Double.parseDouble(line.substring(0, tab)), line.substring(tab + 1))) out.add(e.toString());
            System.out.println(out);
        }
    }
}
""")
subprocess.run([JAVAC, "-encoding", "utf-8", "-d", OUT, SRC, runner], check=True)
stdin = "\t".join(WAKES) + "\n" + "".join(f"{t}\t{x}\n" for t, x in cases)
got = subprocess.run([JAVA, "-cp", OUT, "Run"], input=stdin.encode("utf-8"), capture_output=True, check=True).stdout.decode().splitlines()

diff = [(c, e, g) for c, e, g in zip(cases, expected, got) if e != g]
fired = sum(bool(e) for e in expected)
print(f"{len(cases)} đoạn, {fired} đoạn có sự kiện, lệch Java/Python: {len(diff) + abs(len(got) - len(cases))}")
for c, e, g in diff[:5]:
    print(f"  {c[1]!r}: py={e or '-'} java={g or '-'}")
sys.exit(1 if diff or len(got) != len(cases) else 0)
