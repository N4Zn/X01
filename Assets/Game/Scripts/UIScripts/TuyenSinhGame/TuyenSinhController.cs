using System;
using System.Collections;
using System.Collections.Generic;
using System.Linq;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.SceneManagement;
using UnityEngine.UI;

/// <summary>
/// Game kiểm tra tuyển sinh lớp 1: 2 bé, mỗi bé 1 nửa sàn, chơi thử (tương tác, không tính điểm) → cô bấm "VÀO CHƠI" → bài thi.
///
/// Cố ý KHÔNG dùng MiniGameControllerBase: đây là bài kiểm tra — lúc chơi không hiện điểm, không báo đúng/sai
/// (pháo hoa nổ cho MỌI lựa chọn); hết đề mới sang ScoreScene. Câu kết thúc khi hết giờ hoặc cả 2 bé đã chọn.
/// Pause/Stop vẫn hoạt động nhờ timeScale = 0 + AudioListener.pause của GameControlBridge.
/// Thời gian mỗi câu = GameSettings.TestRoundSeconds × "mult" của câu.
///
/// Dữ liệu: Resources/TuyenSinh/questions.json (nguồn DUY NHẤT), ảnh Resources/TuyenSinh/images,
/// giọng đọc Resources/TuyenSinh/audio/&lt;key&gt; — thiếu file thì hiện chữ để cô đọc hộ. Toạ độ theo khung 1024×600, gốc trên-trái.
/// </summary>
public class TuyenSinhController : MonoBehaviour
{
    [Serializable] public class Opt { public string img; public string text; public float size; }
    [Serializable] public class Deco { public string img; public float x, y, w, h; }
    [Serializable] public class Question
    {
        public string id, group, say, audio, layout, shuffle;
        public string other;               // id câu mà bé bên đỏ làm cùng lúc (khác đề, không nhìn theo được)
        public float mult, disc;           // mult = hệ số nhân thời gian cơ bản
        public int correct;
        public Opt[] options;
        public Deco[] prompt;
    }
    [Serializable] public class LetterSet
    {
        public int count_each;
        public float mult;
        public string[] vowels, consonants, chars, audio, similar, never_together;
    }
    [Serializable] public class Data { public Question[] questions; public Question[] tutorial; public LetterSet letters; }

    class Side
    {
        public int slot;
        public float cx;
        public bool active = true;
        public RectTransform layer;          // nội dung của câu hiện tại
        public readonly List<TuyenSinhTile> tiles = new List<TuyenSinhTile>();
        public Image startZone;
        public float lastAnswerAreaTap = -99f, lastStartTap = -99f;
        public bool done;
        public int chosen = -1;              // chỉ số đáp án GỐC (trước khi xáo)
        public float answerTime;
        public int score;
        public readonly List<int> correctSlots = new List<int>();
    }

    const float ReplayAfter = 2f;            // đọc đề xong 2s thì đọc lại 1 lần (đang đọc thì đồng hồ đứng)

    const string Root = "TuyenSinh/";
    static readonly Color Navy = new Color32(30, 40, 60, 255);
    static readonly Color Orange = new Color32(255, 140, 0, 255);

    static readonly Dictionary<string, Vector2[]> Layouts = new Dictionary<string, Vector2[]>
    {
        { "arc3",    new[] { new Vector2(-170, 415), new Vector2(0, 345), new Vector2(170, 415) } },
        { "arc2",    new[] { new Vector2(-170, 415), new Vector2(170, 415) } },
        { "arc2low", new[] { new Vector2(-170, 425), new Vector2(170, 425) } },
        { "u6",      new[] { new Vector2(-185, 515), new Vector2(-155, 405), new Vector2(-68, 320),
                             new Vector2(68, 320), new Vector2(155, 405), new Vector2(185, 515) } },
    };

    public static TuyenSinhController Current { get; private set; }

    /// <summary>Cô bấm "VÀO CHƠI" trên ControlActivity (GameControlBridge.OnStartPlayRequested).</summary>
    public static void RequestStart() { if (Current != null) Current._startRequested = true; }

    [SerializeField] RectTransform canvasRoot;
    [SerializeField] GameHUD hud;
    public void Bind(RectTransform root, GameHUD gameHud) { canvasRoot = root; hud = gameHud; }

    Data _data;
    float _replayWait, _replaying;
    bool _canReplay;
    Question _question;
    readonly Side[] _sides = { new Side { slot = 0, cx = 256 }, new Side { slot = 1, cx = 768 } };
    IEnumerable<Side> Active => _sides.Where(s => s.active);
    AudioSource _voice, _sfx;   // tách riêng: ngắt giọng đọc không cắt tiếng bấm
    AudioClip _click;
    Font _font;
    bool _startRequested, _inTutorial;

    void Start()
    {
        Current = this;
        Setup();
        _voice = gameObject.AddComponent<AudioSource>();
        _voice.playOnAwake = false;
        _sfx = gameObject.AddComponent<AudioSource>();
        _sfx.playOnAwake = false;
        _click = MakeClick();

        PlayerRecognitionService.Instance.BeginGameSession(GameSessionManager.ResolveActiveGameName("TuyenSinhLop1"));
        int solo = PlayerRecognitionService.SoloSide;
        foreach (var s in _sides)
        {
            s.active = solo < 0 || solo == s.slot;
            if (s.active) PlayerRecognitionService.Instance.RecognizeSlot(s.slot);
        }
        MusicManager.Instance?.SetMusicVolumeMultiplier(0.15f);

        var session = GameSessionManager.Instance;
        hud.Initialize(null, session.GetDisplayName1(), session.GetDisplayName2());
        hud.HideScores();
        if (!_sides[0].active) hud.HideSide(Team.Left);
        if (!_sides[1].active) hud.HideSide(Team.Right);
        StartCoroutine(Run());
    }

    // Tên có thể đổi sau khi nhận diện xong
    void RefreshNames() => hud.UpdatePlayerNames(GameSessionManager.Instance.GetDisplayName1(),
                                                 GameSessionManager.Instance.GetDisplayName2());

    static float RoundSeconds => Application.isPlaying && GameSettings.Instance != null ? GameSettings.Instance.TestRoundSeconds : 5f;
    static float Duration(Question q) => RoundSeconds * (q.mult > 0f ? q.mult : 1f);

    void OnDestroy()
    {
        if (Current == this) Current = null;
        if (!Application.isPlaying) return;
        MusicManager.Instance?.SetMusicVolumeMultiplier(1f);
        if (_inTutorial) GameControlBridge.PushTutorialRunning(false);
    }

#if UNITY_EDITOR
    void Update()
    {
        if (Input.GetKeyDown(KeyCode.Space) || Input.GetKeyDown(KeyCode.Return)) _startRequested = true;
    }
#endif

    // ── Luồng chính ──────────────────────────────────────────────────────────

    IEnumerator Run()
    {
        yield return null;
        if (GameSettings.Instance == null || GameSettings.Instance.ShowTutorial) yield return Tutorial();

        ClearQuestion();
        for (int n = 3; n >= 1; n--)
        {
            foreach (var s in Active) Label(s.layer, n.ToString(), s.cx, 300, 140, Color.white, true);
            yield return new WaitForSeconds(1f);
            ClearQuestion();
        }

        var exam = BuildExam();
        for (int i = 0; i < exam.Count; i++)
        {
            if (i > 0) yield return BetweenRounds();
            yield return Ask(exam[i], i + 1);
        }
        yield return new WaitForSeconds(0.5f);
        Finish();
    }

    IEnumerator Ask(Question q, int number)
    {
        Show(q);
        RefreshNames();
        float seconds = Duration(q);
        hud.UpdateTimer(seconds);
        float audio = PlayVoice(q);
        yield return new WaitForSeconds(audio + 0.15f);

        Open(q, (side, tile) => Choose(side, tile));
        yield return Countdown(seconds, false);

        foreach (var s in Active)
        {
            var own = QuestionFor(q, s);
            bool answered = s.done;
            bool correct = answered && s.chosen == own.correct;
            if (correct) s.score++;
            PlayerRecognitionService.Instance.LogRound(s.slot, number, own.say,
                answered ? Describe(own, s.chosen) : "(không trả lời)",
                correct,
                answered ? s.answerTime : seconds,
                Describe(own, own.correct), own.id, true, own.group);
        }
    }

    void Choose(Side side, TuyenSinhTile tile)
    {
        if (side.done) return;                 // chạm đầu là chốt
        side.done = true;
        side.chosen = tile.option;
        foreach (var t in side.tiles)
        {
            t.StopBreathing();
            if (t != tile) t.Dim(0.5f);
        }
        tile.Mark(Orange);                     // trung tính: không báo đúng/sai
        _sfx.PlayOneShot(_click);
        Firework(tile);
    }

    /// <summary>Pháo hoa quanh ô vừa chọn (khung riêng để không lan sang bên bạn).</summary>
    void Firework(TuyenSinhTile tile)
    {
        var host = new GameObject("Firework", typeof(RectTransform)).GetComponent<RectTransform>();
        host.SetParent(canvasRoot, false);
        host.position = tile.transform.position;
        host.sizeDelta = new Vector2(220, 220);
        var target = new GameObject("target", typeof(RectTransform)).GetComponent<RectTransform>();
        target.SetParent(host, false);
        var p = new EffectParams { duration = 1.2f, loops = 4, pieces = 18, spread = 0.32f };
        StartCoroutine(new FireworksEffect().Play(target, p, this));
        Destroy(host.gameObject, 2f);
    }

    /// <summary>Đếm ngược trên HUD. Đọc đề xong ReplayAfter giây thì đọc lại 1 lần, đang đọc lại thì đồng hồ đứng.
    /// Kết thúc sớm khi mọi bé đã chọn.</summary>
    IEnumerator Countdown(float seconds, bool skippable)
    {
        float left = seconds;
        _replayWait = 0f;
        _replaying = 0f;
        while (left > 0f && Active.Any(s => !s.done) && !(skippable && _startRequested))
        {
            hud.UpdateTimer(left);
            yield return null;
            if (_replaying > 0f) { _replaying -= Time.deltaTime; continue; }
            left -= Time.deltaTime;
            foreach (var s in Active) if (!s.done) s.answerTime = seconds - left;
            if (_canReplay && left > 0f && (_replayWait += Time.deltaTime) >= ReplayAfter)
            {
                _replayWait = 0f;   // lặp: đếm 2s → dừng đọc lại → đếm tiếp 2s → …
                _replaying = PlayClip(_question.audio);
            }
        }
        hud.UpdateTimer(Mathf.Max(0f, left));
        _voice.Stop();
    }

    /// <summary>Giữ hình để xem pháo hoa → dọn câu → "Chờ chuyển round" (Cài đặt) → chờ bé rời vùng đáp án.</summary>
    IEnumerator BetweenRounds()
    {
        if (Active.Any(s => s.done)) yield return new WaitForSeconds(1.2f);
        ClearQuestion();
        float delay = GameSettings.Instance != null ? GameSettings.Instance.RoundEndDelay : 2f;
        yield return new WaitForSeconds(delay);
        yield return WaitAnswerAreaClear();
    }

    IEnumerator WaitAnswerAreaClear()
    {
        if (GameSettings.Instance != null && !GameSettings.Instance.WaitForClear) yield break;
        float waited = 0f;
        while (waited < 3f && Active.Any(s => Time.time - s.lastAnswerAreaTap < 0.7f))
        {
            waited += Time.deltaTime;
            yield return null;
        }
    }

    /// <summary>Hết đề: ghi điểm (số câu đúng mỗi bên) → ScoreScene.</summary>
    void Finish()
    {
        var session = GameSessionManager.Instance;
        int left = _sides[0].score, right = _sides[1].score;
        session.RecordScores(left, right);
        session.LastPlayedGame = SceneManager.GetActiveScene().name;
        MusicManager.Instance?.PlayMainMusic();
        GameControlBridge.Instance?.PushReport(0, session.GetDisplayName1(), left, session.GetDisplayName2(), right);
        SceneManager.LoadScene("ScoreScene");
        GameControlBridge.Instance?.PushGameEnded();
    }

    // ── Chơi thử ─────────────────────────────────────────────────────────────

    IEnumerator Tutorial()
    {
        _inTutorial = true;
        GameControlBridge.PushTutorialRunning(true);

        // Bước 1: đứng vào ô bàn chân
        ClearQuestion();
        float since = Time.time;
        float len = PlayClip("tap_dung");
        foreach (var s in Active) Label(s.layer, "Con đứng vào ô bàn chân", s.cx, 280, 28, Color.white, true);
        float next = len > 0f ? len + ReplayAfter : float.MaxValue;
        for (float t = 0f; !_startRequested && (t < len || (t < 20f && Active.Any(s => s.lastStartTap < since))); t += Time.deltaTime)
        {
            if (t >= next) { PlayClip("tap_dung"); next += len + ReplayAfter; }
            foreach (var s in Active)
                s.startZone.color = s.lastStartTap >= since ? new Color(1f, 0.95f, 0.4f, 0.55f)
                                  : new Color(0.1f, 0.2f, 0.1f, 0.25f + 0.2f * Mathf.PingPong(Time.time * 2f, 1f));
            yield return null;
        }
        foreach (var s in _sides) s.startZone.color = StartShade;

        for (int i = 0; !_startRequested; i++)
        {
            yield return WaitAnswerAreaClear();
            if (_startRequested) break;
            var q = _data.tutorial[i % _data.tutorial.Length];
            yield return Practice(q, hint: i == 0, timed: i == 2);
        }

        _inTutorial = false;
        _voice.Stop();
        GameControlBridge.PushTutorialRunning(false);
    }

    /// <param name="timed">true = tập đúng như lúc thi: đồng hồ, chạm đầu là chốt, chỉ kêu "tách".</param>
    IEnumerator Practice(Question q, bool hint, bool timed)
    {
        Show(q);
        RefreshNames();
        float seconds = Duration(q) * 2f;   // câu tập trong hướng dẫn: gấp đôi thời gian lúc thi
        hud.UpdateTimer(seconds);
        float len = PlayVoice(q);
        for (float t = 0f; t < len && !_startRequested; t += Time.deltaTime) yield return null;
        if (_startRequested) yield break;

        Open(q, (side, tile) =>
        {
            if (side.done) return;
            if (timed) { Choose(side, tile); return; }
            if (tile.option == q.correct)
            {
                side.done = true;
                tile.StopBreathing();
                tile.Mark(new Color32(255, 200, 0, 255));
                MusicManager.Instance?.PlayCorrectSfx();
                Firework(tile);
            }
            else tile.StartCoroutine(tile.Shake());
        });

        if (hint)
            foreach (var s in Active)
            {
                var good = s.tiles.First(t => t.option == q.correct);
                good.Mark(new Color32(255, 200, 0, 255));
                good.StopBreathing();
                good.StartCoroutine(good.Pulse());
            }

        yield return Countdown(seconds, true);
        for (float t = 0f; t < 1.2f && !_startRequested; t += Time.deltaTime) yield return null;
        ClearQuestion();
    }

    // ── Đề thi ───────────────────────────────────────────────────────────────

    List<Question> BuildExam()
    {
        var list = new List<Question>();
        foreach (var q in _data.questions)
        {
            if (q.id == "chu") list.AddRange(BuildLetters());
            else list.Add(q);
        }
        return list;
    }

    List<Question> BuildLetters()
    {
        var set = _data.letters;
        string AudioOf(string c) => set.audio[Array.IndexOf(set.chars, c)];
        List<string> Pick(string[] pool)
        {
            // Ưu tiên chữ đã có giọng đọc; thiếu (vd "ă" chưa thu) thì chữ đó không bị hỏi.
            var have = pool.Where(c => LoadClip(AudioOf(c)) != null).ToList();
            Shuffle(have);
            return have.Take(set.count_each).ToList();
        }

        var targets = Pick(set.vowels).Concat(Pick(set.consonants)).ToList();
        Shuffle(targets);

        var all = set.vowels.Concat(set.consonants).ToList();
        return targets.Select((target, i) =>
        {
            var similar = set.similar.Select(g => g.Split(' ')).FirstOrDefault(g => g.Contains(target)) ?? new string[0];
            var options = new List<string> { target };
            bool Allowed(string c) => !options.Contains(c) &&
                !set.never_together.Select(p => p.Split(' ')).Any(p => p.Contains(c) && p.Any(o => o != c && options.Contains(o)));
            var close = similar.Where(Allowed).ToList();
            if (close.Count > 0 && UnityEngine.Random.value < 0.6f) options.Add(close[UnityEngine.Random.Range(0, close.Count)]);
            while (options.Count < 3)
            {
                var far = all.Where(c => Allowed(c) && !similar.Contains(c)).ToList();
                options.Add(far[UnityEngine.Random.Range(0, far.Count)]);
            }
            return new Question
            {
                id = "chu_" + (i + 1), group = "Chữ cái", say = "Chữ " + target, audio = AudioOf(target),
                mult = set.mult, layout = "arc3", shuffle = "all", disc = 135, correct = 0,
                options = options.Select(c => new Opt { text = c }).ToArray(), prompt = new Deco[0],
            };
        }).ToList();
    }

    static string Describe(Question q, int index)
    {
        var o = q.options[index];
        if (!string.IsNullOrEmpty(o.text)) return o.text;
        string small = q.layout == "u6" && o.size < 40 ? "_nho" : "";
        string where = q.layout == "u6" ? (index < 3 ? " (trái)" : " (phải)") : "";
        return o.img + small + where;
    }

    // ── Dựng hình ────────────────────────────────────────────────────────────

    static readonly Color StartShade = new Color(0.16f, 0.22f, 0.16f, 0.28f);

    void Setup()
    {
        _data = JsonUtility.FromJson<Data>(Resources.Load<TextAsset>(Root + "questions").text);
        _font = Resources.GetBuiltinResource<Font>("LegacyRuntime.ttf");

        var bg = NewImage(canvasRoot, "nen", 512, 300, 0, 0);
        bg.rectTransform.anchorMin = Vector2.zero;
        bg.rectTransform.anchorMax = Vector2.one;
        bg.rectTransform.offsetMin = bg.rectTransform.offsetMax = Vector2.zero;

        NewImage(canvasRoot, null, 512, 300, 5, 600);

        foreach (var s in _sides)
        {
            // Bắt chạm "đất trống" trong nửa sàn → biết bé còn đứng trong vùng đáp án
            var floor = NewImage(canvasRoot, null, s.cx, 410, 506, 380);
            floor.color = Color.clear;
            floor.raycastTarget = true;
            var side = s;
            floor.gameObject.AddComponent<TuyenSinhTile>().onTap = _ => side.lastAnswerAreaTap = Time.time;

            s.startZone = NewImage(canvasRoot, "start", s.cx, 544, 224, 112);
            s.startZone.color = StartShade;
            s.startZone.raycastTarget = true;
            s.startZone.gameObject.AddComponent<TuyenSinhTile>().onTap = _ => side.lastStartTap = Time.time;
            NewImage(canvasRoot, s.slot == 0 ? "chan_xanh" : "chan_do", s.cx, 553, 130, 78);
        }
        foreach (var s in _sides)
        {
            var go = new GameObject("Side" + s.slot, typeof(RectTransform));
            s.layer = (RectTransform)go.transform;
            s.layer.SetParent(canvasRoot, false);
            s.layer.anchorMin = Vector2.zero;
            s.layer.anchorMax = Vector2.one;
            s.layer.offsetMin = s.layer.offsetMax = Vector2.zero;
        }
    }

    void ClearQuestion()
    {
        foreach (var s in _sides)
        {
            s.tiles.Clear();
            for (int i = s.layer.childCount - 1; i >= 0; i--)
            {
                var child = s.layer.GetChild(i).gameObject;
                child.SetActive(false);           // tắt ngay để không còn nhận chạm trong frame này
                Destroy(child);
            }
        }
    }

    Question QuestionFor(Question q, Side s) =>
        s.slot == 1 && !string.IsNullOrEmpty(q.other) ? _data.questions.First(x => x.id == q.other) : q;

    /// <summary>Hiện đề + đáp án ở trạng thái MỜ (chưa nhận chạm) — mở bằng Open() sau khi đọc xong.</summary>
    void Show(Question shared)
    {
        ClearQuestion();
        var pos = Layouts[shared.layout];
        int[] first = null;

        foreach (var s in Active)
        {
            var q = QuestionFor(shared, s);
            s.done = false;
            s.chosen = -1;
            s.answerTime = 0f;

            if (q.prompt == null || q.prompt.Length == 0) NewImage(s.layer, "speaker", s.cx, 160, 104, 104);
            else
                foreach (var d in q.prompt)
                {
                    if (d.img == "panel") NewImage(s.layer, null, s.cx + d.x, d.y, d.w, d.h).color = new Color(1, 1, 1, 0.92f);
                    else if (d.img == "?") Label(s.layer, "?", s.cx + d.x, d.y, 44, new Color32(230, 110, 0, 255), false);
                    else NewImage(s.layer, d.img, s.cx + d.x, d.y, d.w, d.h);
                }

            if (q.layout == "u6")
                for (int y = 285; y < 485; y += 22)
                    NewImage(s.layer, null, s.cx, y, 3, 11);

            var order = Order(q, s, first);
            first = first ?? order;

            for (int slot = 0; slot < order.Length; slot++)
            {
                var o = q.options[order[slot]];
                float x = s.cx + pos[slot].x, y = pos[slot].y;
                var disc = NewImage(s.layer, "disc", x, y, q.disc, q.disc);
                disc.raycastTarget = true;
                var tile = disc.gameObject.AddComponent<TuyenSinhTile>();
                tile.option = order[slot];
                tile.group = disc.gameObject.AddComponent<CanvasGroup>();
                tile.group.alpha = 0.45f;

                if (!string.IsNullOrEmpty(o.text)) Label(disc.rectTransform, o.text, 0, 0, 82, Navy, false, true);
                else
                {
                    var pic = NewImage(disc.rectTransform, o.img, 0, 0, o.size, o.size, true);
                    pic.preserveAspect = true;
                }
                tile.ring = NewImage(disc.rectTransform, "ring", 0, 0, q.disc, q.disc, true);
                tile.ring.enabled = false;
                tile.StartBreathing();
                s.tiles.Add(tile);
            }
        }
    }

    /// <summary>Thứ tự đáp án của 1 bên: 2 bé khác nhau (không nhìn theo được), đáp án đúng không nằm 1 chỗ quá 2 câu liền.</summary>
    int[] Order(Question q, Side side, int[] other)
    {
        var order = Enumerable.Range(0, q.options.Length).ToArray();
        if (q.shuffle == "none") return order;

        for (int attempt = 0; attempt < 20; attempt++)
        {
            if (q.shuffle == "halves")
            {
                int half = order.Length / 2;
                var a = order.Take(half).ToList(); var b = order.Skip(half).ToList();
                Shuffle(a); Shuffle(b);
                order = a.Concat(b).ToArray();
            }
            else
            {
                var l = order.ToList(); Shuffle(l); order = l.ToArray();
            }
            int at = Array.IndexOf(order, q.correct);
            var h = side.correctSlots;
            bool repeated = h.Count >= 2 && h[h.Count - 1] == at && h[h.Count - 2] == at;
            bool sameAsOther = other != null && order.SequenceEqual(other);
            if (!repeated && !sameAsOther) break;
        }
        side.correctSlots.Add(Array.IndexOf(order, q.correct));
        return order;
    }

    void Open(Question q, Action<Side, TuyenSinhTile> onTap)
    {
        foreach (var s in Active)
        {
            var side = s;
            foreach (var t in s.tiles)
            {
                t.group.alpha = 1f;
                t.onTap = tile => { side.lastAnswerAreaTap = Time.time; onTap(side, tile); };
            }
        }
    }

    /// <summary>Đọc đề. Chưa có file giọng đọc → hiện chữ để cô đọc hộ (3 giây trước khi mở đáp án).</summary>
    float PlayVoice(Question q)
    {
        _question = q;
        float len = PlayClip(q.audio);
        _canReplay = len > 0f;
        if (len > 0f) return len;
        foreach (var s in Active) Label(s.layer, q.say, s.cx, 248, 24, Color.white, true);
        return 3f;
    }

    float PlayClip(string key)
    {
        var clip = LoadClip(key);
        if (clip == null || _voice == null) return 0f;
        _voice.Stop();
        _voice.clip = clip;
        _voice.Play();
        return clip.length;
    }

    static AudioClip LoadClip(string key) => Resources.Load<AudioClip>(Root + "audio/" + key);

    static AudioClip MakeClick()
    {
        const int rate = 44100;
        var data = new float[rate / 10];
        for (int i = 0; i < data.Length; i++)
            data[i] = Mathf.Sin(2f * Mathf.PI * 880f * i / rate) * Mathf.Exp(-40f * i / rate) * 0.8f;
        var clip = AudioClip.Create("tach", data.Length, 1, rate, false);
        clip.SetData(data, 0);
        return clip;
    }

    static void Shuffle<T>(IList<T> list)
    {
        for (int i = list.Count - 1; i > 0; i--)
        {
            int j = UnityEngine.Random.Range(0, i + 1);
            (list[i], list[j]) = (list[j], list[i]);
        }
    }

    // x,y theo khung 1024×600 gốc trên-trái; local = true thì tính từ tâm phần tử cha.
    static void Place(RectTransform rt, float x, float y, float w, float h, bool local)
    {
        var anchor = local ? new Vector2(0.5f, 0.5f) : new Vector2(x / 1024f, 1f - y / 600f);
        rt.anchorMin = rt.anchorMax = anchor;
        rt.anchoredPosition = local ? new Vector2(x, -y) : Vector2.zero;
        rt.sizeDelta = new Vector2(w, h);
    }

    static Image NewImage(Transform parent, string sprite, float x, float y, float w, float h, bool local = false)
    {
        var go = new GameObject(sprite ?? "box", typeof(RectTransform), typeof(Image));
        go.transform.SetParent(parent, false);
        Place((RectTransform)go.transform, x, y, w, h, local);
        var img = go.GetComponent<Image>();
        img.raycastTarget = false;
        if (sprite != null)
        {
            img.sprite = Resources.Load<Sprite>(Root + "images/" + sprite);
            if (img.sprite == null) Debug.LogError("[TuyenSinh] Thiếu ảnh " + sprite);
        }
        return img;
    }

    Text Label(Transform parent, string content, float x, float y, int size, Color color, bool outline, bool local = false)
    {
        var go = new GameObject("text", typeof(RectTransform), typeof(Text));
        go.transform.SetParent(parent, false);
        Place((RectTransform)go.transform, x, y, 480, size * 1.5f, local);
        var t = go.GetComponent<Text>();
        t.font = _font;
        t.text = content;
        t.fontSize = size;
        t.fontStyle = FontStyle.Bold;
        t.alignment = TextAnchor.MiddleCenter;
        t.color = color;
        t.horizontalOverflow = HorizontalWrapMode.Overflow;
        t.verticalOverflow = VerticalWrapMode.Overflow;
        t.raycastTarget = false;
        if (outline) go.AddComponent<Outline>().effectDistance = new Vector2(2, -2);
        return t;
    }

#if UNITY_EDITOR
    /// <summary>Dựng 1 câu ngay trong Editor (không Play) để chụp kiểm tra bố cục — dùng bởi TuyenSinhSceneBuilder.</summary>
    public void EditorPreview(string id)
    {
        Setup();
        Question q = id == "chu" ? BuildLetters()[0]
                   : _data.questions.Concat(_data.tutorial).First(x => x.id == id);
        Show(q);
        foreach (var s in _sides)
            foreach (var t in s.tiles) t.group.alpha = 1f;
        // Không Play nên HUD chưa chạy Awake: tự đưa lên trên và tắt nền riêng của prefab
        hud.transform.SetAsLastSibling();
        var bg = hud.transform.Find("Background");
        if (bg != null) bg.gameObject.SetActive(false);
        hud.Initialize(null, "Blue_1", "Red_1");
        hud.HideScores();
        hud.UpdateTimer(Duration(q));
    }
#endif
}

/// <summary>Ô tròn nhận chạm (đáp án / ô đứng / mặt sàn). Vùng chạm của ô tròn thu vào 8% mỗi phía để tránh dẫm mép.</summary>
public class TuyenSinhTile : MonoBehaviour, IPointerDownHandler, ICanvasRaycastFilter
{
    public int option;
    public CanvasGroup group;
    public Image ring;
    public Action<TuyenSinhTile> onTap;

    public void OnPointerDown(PointerEventData e) => onTap?.Invoke(this);

    public bool IsRaycastLocationValid(Vector2 screenPoint, Camera eventCamera)
    {
        var name = GetComponent<Image>().sprite != null ? GetComponent<Image>().sprite.name : null;
        if (name != "disc") return true;
        var rt = (RectTransform)transform;
        if (!RectTransformUtility.ScreenPointToLocalPointInRectangle(rt, screenPoint, eventCamera, out var local)) return false;
        return (local - rt.rect.center).magnitude <= rt.rect.width * 0.46f;
    }

    public void Mark(Color color)
    {
        ring.color = color;
        ring.enabled = true;
    }

    public void Dim(float alpha) => group.alpha = alpha;

    Coroutine _breathing;

    /// <summary>Phập phồng chậm mời bé chọn.</summary>
    public void StartBreathing()
    {
        if (!Application.isPlaying) return;
        var p = new EffectParams { scale = 1.07f, duration = 2.4f, loops = -1 };
        _breathing = StartCoroutine(new BreathingEffect().Play((RectTransform)transform, p, this));
    }

    public void StopBreathing()
    {
        if (_breathing == null) return;
        StopCoroutine(_breathing);
        _breathing = null;
        transform.localScale = Vector3.one;
    }

    public IEnumerator Shake()
    {
        var rt = (RectTransform)transform;
        for (float t = 0f; t < 0.4f; t += Time.deltaTime)
        {
            rt.anchoredPosition = new Vector2(Mathf.Sin(t * 50f) * 8f, 0f);
            yield return null;
        }
        rt.anchoredPosition = Vector2.zero;
    }

    public IEnumerator Pulse()
    {
        while (true)
        {
            transform.localScale = Vector3.one * (1f + 0.08f * Mathf.PingPong(Time.time * 2f, 1f));
            yield return null;
        }
    }
}
