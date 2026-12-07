using System;
using System.Collections;
using System.Collections.Generic;
using TMPro;
using UnityEngine;
using UnityEngine.UI;
using Random = UnityEngine.Random;

/// <summary>
/// "Tổng hợp Toán 2" — bản clone của <see cref="TongHopToanController"/>, khác 4 điểm:
///   1) Nền bãi cỏ (Resources/Background/TongHopToan2).
///   2) Mỗi LOẠI câu chạy <see cref="SegmentSeconds"/> giây (tính riêng từng đội từ lúc đội đó vào câu đầu), không giới hạn số câu.
///   3) Thêm loại "Hình quanh bé" (Shape): cho 1 đồ vật, chọn hình dạng của nó — dữ liệu đọc từ Resources/StoryData/HinhQuanhBe/game.json
///      (nguồn duy nhất, sửa zip FloorStory rồi sync là đổi theo).
///   4) playMode = Independent: 1 đội (TEST chọn 1 bên) → chỉ bên đó chơi, bên kia chỉ hiện nền; 2 đội → CÙNG NHỊP (SyncIndependentRounds) như bản cũ:
///      cùng loại câu mỗi lượt, nhận biết số/Hình quanh bé cùng 1 âm, xong lượt thì chờ đội kia.
///
/// Thứ tự loại: Nhận biết số → Đếm (dễ) → Đếm → Cộng → Trừ → Điền dấu → Hình quanh bé; hết 7 loại thì random Cộng/Trừ/Điền dấu/Hình quanh bé.
/// Âm câu hỏi: 2 đội cùng nhịp → 1 âm chung do base lặp tới khi cả 2 xong; 1 đội → vòng lặp riêng (khoá âm chung giữ lại cho an toàn).
/// </summary>
public class TongHopToan2Controller : MiniGameControllerBase
{
    [Serializable]
    public class QuestionPanel
    {
        public GameObject[] slots = new GameObject[3];
        public TextMeshProUGUI[] slotTexts = new TextMeshProUGUI[3];
        public GameObject[] hidden = new GameObject[3];
        public TextMeshProUGUI opLabel;
        public TextMeshProUGUI equalsLabel;
        public RectTransform iconGrid;
    }

    enum Kind { Recognize, CountEasy, Count, Add, Sub, Sign, Shape }

    class TeamQ
    {
        public QuestionData q;
        public int value;
        public readonly string[] parts = new string[3];
        public int hiddenSlot = -1;
        public string op = "+";
        public Sprite sprite;        // Count*: con vật · Shape: đồ vật
        public AudioClip clip;       // âm đề (Recognize: đọc số · Shape: "Quả bóng có hình gì?")
    }

    // ── Hình quanh bé: đọc từ StoryData/HinhQuanhBe/game.json (JsonUtility) ──
    const string ShapeDir = "StoryData/HinhQuanhBe/";
    [Serializable] class ShTags { public string kind, ans; }
    [Serializable] class ShItem { public string id, image; public ShTags tags; }
    [Serializable] class ShRound { public string subject, answer, sound; public string[] options; }
    [Serializable] class ShFlow { public ShRound[] rounds; }
    [Serializable] class ShFile { public ShItem[] items; public ShFlow[] flows; }
    static ShFile _shape;
    static readonly Dictionary<string, string> _shapeImg = new Dictionary<string, string>();   // id → tên ảnh không đuôi

    static ShRound[] ShapeRounds
    {
        get
        {
            if (_shape == null)
            {
                _shape = new ShFile();
                var ta = Resources.Load<TextAsset>(ShapeDir + "game");
                if (ta == null) Debug.LogWarning("[TongHopToan2] Không thấy " + ShapeDir + "game.json — bỏ loại Hình quanh bé");
                else
                {
                    try { _shape = JsonUtility.FromJson<ShFile>(ta.text) ?? _shape; }
                    catch (Exception e) { Debug.LogWarning("[TongHopToan2] Đọc HinhQuanhBe lỗi: " + e.Message); }
                    if (_shape.items != null)
                        foreach (var it in _shape.items) if (it != null && !string.IsNullOrEmpty(it.id)) _shapeImg[it.id] = System.IO.Path.GetFileNameWithoutExtension(it.image ?? "");
                }
            }
            return _shape.flows != null && _shape.flows.Length > 0 && _shape.flows[0] != null && _shape.flows[0].rounds != null ? _shape.flows[0].rounds : Array.Empty<ShRound>();
        }
    }

    // Mỗi loại chạy bấy nhiêu giây (đo theo đồng hồ từng đội); sau khi hết 7 loại thì random trong RandomKinds.
    const float SegmentSeconds = 30f;
    static readonly Kind[] Segments = { Kind.Recognize, Kind.CountEasy, Kind.Count, Kind.Add, Kind.Sub, Kind.Sign, Kind.Shape };
    static readonly Kind[] RandomKinds = { Kind.Add, Kind.Sub, Kind.Sign, Kind.Shape };

    const string AudioFolder = "Audio/SoDem/";
    const float AudioRepeatPause = 3f;
    const string CountPromptPath = "TongHop/Counting/Counting";
    const string EquationPromptPath = "Tutorials/AddNumberDigit/say_1";

    const float AnswerW = 0.23f, AnswerGap = 0.02f, AnswerYMin = 0.05f, AnswerYMax = 0.46f;
    const float IconCellPx = 78f, ShapeIconPx = 230f;

    [Header("TongHopToan2 — refs")]
    [SerializeField] ButtonDisplay buttonDisplay;
    [SerializeField] ButtonItem[] leftAnswerButtons;
    [SerializeField] ButtonItem[] rightAnswerButtons;
    [SerializeField] Button backButton;
    [SerializeField] QuestionPanel leftPanel;
    [SerializeField] QuestionPanel rightPanel;
    [SerializeField] AudioSource audioSource;

    // Trạng thái RIÊNG từng đội: [0] trái, [1] phải
    readonly TeamQ[] _tq = { new TeamQ(), new TeamQ() };
    readonly Kind[] _kind = new Kind[2];
    readonly int[] _qn = new int[2];
    readonly float[] _t0 = { -1f, -1f };
    readonly int[] _lastShape = { -1, -1 };
    readonly Coroutine[] _audio = new Coroutine[2];
    int _audioOwner = -1;   // khoá âm chung: mỗi lúc chỉ 1 đội phát tiếng đề (-1 = rảnh)

    // TEST chỉ chọn 1 đội (PlayerRecognitionService.SoloSide): chỉ đội đó chơi, bên kia chỉ hiện nền.
    protected override bool IsTeamActive(Team team) => PlayerRecognitionService.SoloSide < 0 || PlayerRecognitionService.SoloSide == Ti(team);

    IEnumerator HideInactiveSideNextFrame()
    {
        yield return null;
        foreach (var t in new[] { Team.Left, Team.Right })
        {
            if (IsTeamActive(t)) continue;
            ClearPanel(t == Team.Left ? leftPanel : rightPanel);
            if (buttonDisplay != null) buttonDisplay.HidePlayerAnswers(t);
            if (hud != null) hud.HideSide(t);
        }
    }

    protected override void Start()
    {
        playMode = MiniGamePlayMode.Independent;   // mặc định chơi độc lập (kể cả khi scene lỡ để giá trị khác)
        base.Start();
        StartCoroutine(HideInactiveSideNextFrame());
        if (backButton != null) backButton.onClick.AddListener(GoBackToMenu);
        ClearPanel(leftPanel); ClearPanel(rightPanel);
    }

    // Independent: FSM chỉ đỗ ở WaitAnswer, không dùng display chung — trả buttonDisplay cho đủ giao diện.
    protected override IAnswerDisplay GetDisplayForQuestion(QuestionData q) => buttonDisplay;

    protected override Rect[] GetClearZones(Team? team)
    {
        Rect? Row(ButtonItem[] row)
        {
            if (row == null) return null;
            foreach (var b in row)
            {
                var parent = b != null ? b.transform.parent as RectTransform : null;
                if (parent == null) continue;
                return FloorZoneClearer.WorldRectFromPct(parent, 0f, (1f - AnswerYMax) * 100f, 100f, (AnswerYMax - AnswerYMin) * 100f);
            }
            return null;
        }
        var l = Row(leftAnswerButtons); var r = Row(rightAnswerButtons);
        if (team == Team.Left) return l.HasValue ? new[] { l.Value } : null;
        if (team == Team.Right) return r.HasValue ? new[] { r.Value } : null;
        return (l.HasValue && r.HasValue) ? new[] { l.Value, r.Value } : null;
    }

    static int Ti(Team t) => t == Team.Left ? 0 : 1;

    // ── Sinh câu (cho đội PullingTeam) ───────────────────────────────────────

    // 2 đội chơi (không TEST 1 đội): CÙNG NHỊP như bản Tổng hợp Toán cũ — mỗi lượt cả 2 đội cùng loại câu; "nhận biết số" và "Hình quanh bé"
    // cùng số/cùng đồ vật (nên dùng chung 1 âm), đáp án nhiễu mỗi bên khác; xong lượt phải chờ đội kia. 1 đội thì chơi độc lập.
    protected override bool SyncIndependentRounds => PlayerRecognitionService.SoloSide < 0;

    class RoundShare { public Kind kind; public int rec, shapeIdx; }
    readonly Dictionary<int, RoundShare> _share = new Dictionary<int, RoundShare>();
    float _tGlobal = -1f;
    int _lastShareShape = -1;

    Kind KindAt(float elapsed)
    {
        int seg = Mathf.FloorToInt(elapsed / SegmentSeconds);
        var kind = seg < Segments.Length ? Segments[seg] : RandomKinds[Random.Range(0, RandomKinds.Length)];
        return kind == Kind.Shape && ShapeRounds.Length == 0 ? Kind.Add : kind;   // thiếu dữ liệu → rơi về cộng
    }

    protected override QuestionData PullNextQuestion()
    {
        int ti = Ti(PullingTeam);
        RoundShare sh = null;
        Kind kind;
        if (SyncIndependentRounds)
        {
            int roundNo = _qn[ti] + 1;
            if (!_share.TryGetValue(roundNo, out sh))
            {
                if (_tGlobal < 0f) _tGlobal = Time.time;
                sh = new RoundShare { kind = KindAt(Time.time - _tGlobal), rec = Random.Range(0, 11) };
                int n = ShapeRounds.Length;
                if (n > 0) { sh.shapeIdx = Random.Range(0, n); if (n > 1 && sh.shapeIdx == _lastShareShape) sh.shapeIdx = (sh.shapeIdx + 1) % n; _lastShareShape = sh.shapeIdx; }
                _share[roundNo] = sh;
                _share.Remove(roundNo - 3);
            }
            kind = sh.kind;
        }
        else
        {
            if (_t0[ti] < 0f) _t0[ti] = Time.time;
            kind = KindAt(Time.time - _t0[ti]);
        }
        _kind[ti] = kind;
        string id = $"THT_{++_qn[ti]:00}_{kind}";   // pipeline đánh giá parse THT_<số>_<Kind>
        _tq[ti] = Make(kind, id, ti, sh);
        return _tq[ti].q;
    }

    TeamQ Make(Kind kind, string id, int ti, RoundShare sh) => kind switch
    {
        Kind.Recognize => MakeRecognize(id, sh != null ? sh.rec : Random.Range(0, 11)),
        Kind.CountEasy => MakeCount(id, kind, Random.Range(1, 6)),
        Kind.Count     => MakeCount(id, kind, Random.Range(6, 11)),
        Kind.Add       => MakeEquation(id, kind, true),
        Kind.Sub       => MakeEquation(id, kind, false),
        Kind.Shape     => MakeShape(id, ti, sh != null ? sh.shapeIdx : -1),
        _              => MakeSign(id, kind),
    };

    TeamQ MakeRecognize(string id, int value)
    {
        var t = new TeamQ { value = value, hiddenSlot = 1 };
        var opts = Options(value, 3, 0, 10, out int correct);
        t.q = Build(id, Kind.Recognize, $"Nghe số {value}", opts, correct);
        t.clip = Resources.Load<AudioClip>(AudioFolder + value);
        return t;
    }

    TeamQ MakeCount(string id, Kind kind, int n)
    {
        var t = new TeamQ { value = n, sprite = CountingAnimalPicker.GetRandom() };
        var opts = kind == Kind.CountEasy
            ? Options(n, 4, 1, 5, out int c1)
            : Options(n, 4, Mathf.Max(1, n - 3), Mathf.Min(10, n + 3), out c1);
        t.q = Build(id, kind, $"Đếm {n} con vật", opts, c1);
        t.clip = Resources.Load<AudioClip>(CountPromptPath);
        return t;
    }

    TeamQ MakeEquation(string id, Kind kind, bool isAdd)
    {
        int a, b, c;
        if (isAdd) { c = Random.Range(2, 11); a = Random.Range(1, c); b = c - a; }
        else { a = Random.Range(2, 11); b = Random.Range(1, a); c = a - b; }
        var t = new TeamQ { hiddenSlot = 2, op = isAdd ? "+" : "-" };
        t.parts[0] = a.ToString(); t.parts[1] = b.ToString(); t.parts[2] = "";
        var opts = Options(c, 4, 0, 10, out int correct);
        t.q = Build(id, kind, $"{a} {t.op} {b} = ?", opts, correct);
        t.clip = Resources.Load<AudioClip>(EquationPromptPath);
        return t;
    }

    TeamQ MakeSign(string id, Kind kind)
    {
        int a = Random.Range(1, 11);
        int b = Random.value < 0.3f ? a : Random.Range(1, 11);
        string[] signs = { "<", "=", ">" };
        int correct = a < b ? 0 : a == b ? 1 : 2;
        var t = new TeamQ { hiddenSlot = 1 };
        t.parts[0] = a.ToString(); t.parts[1] = ""; t.parts[2] = b.ToString();
        t.q = Build(id, kind, $"{a} ? {b}", new List<string>(signs), correct);
        return t;
    }

    /// <summary>Hình quanh bé: 1 đồ vật + 3 hình dạng (ảnh), chọn hình đúng của đồ vật.</summary>
    TeamQ MakeShape(string id, int ti, int forcedIdx)
    {
        var rounds = ShapeRounds;
        int idx = forcedIdx >= 0 && forcedIdx < rounds.Length ? forcedIdx : Random.Range(0, rounds.Length);
        if (forcedIdx < 0 && rounds.Length > 1 && idx == _lastShape[ti]) idx = (idx + 1 + Random.Range(0, rounds.Length - 1)) % rounds.Length;
        _lastShape[ti] = idx;
        var r = rounds[idx];

        var opts = new List<string>(r.options ?? new string[0]);
        if (!opts.Contains(r.answer)) opts.Add(r.answer);
        Shuffle(opts);
        int correct = opts.IndexOf(r.answer);
        var paths = opts.ConvertAll(o => ShapeDir + (_shapeImg.TryGetValue(o, out var f) ? f : o));

        var t = new TeamQ();
        t.q = Build(id, Kind.Shape, $"Hình quanh bé: {r.subject}", paths, correct);
        t.q.answerMediaType = AnswerMediaType.Image;
        t.sprite = Resources.Load<Sprite>(ShapeDir + (_shapeImg.TryGetValue(r.subject ?? "", out var sf) ? sf : r.subject));
        if (!string.IsNullOrEmpty(r.sound)) t.clip = Resources.Load<AudioClip>(ShapeDir + System.IO.Path.GetFileNameWithoutExtension(r.sound));
        return t;
    }

    static List<string> Options(int correctValue, int count, int min, int max, out int correctIndex)
    {
        var set = new List<int> { correctValue };
        var pool = new List<int>();
        for (int v = min; v <= max; v++) if (v != correctValue) pool.Add(v);
        Shuffle(pool);
        for (int i = 0; i < pool.Count && set.Count < count; i++) set.Add(pool[i]);
        Shuffle(set);
        correctIndex = set.IndexOf(correctValue);
        return set.ConvertAll(v => v.ToString());
    }

    static void Shuffle<T>(List<T> list)
    {
        for (int i = list.Count - 1; i > 0; i--)
        {
            int j = Random.Range(0, i + 1);
            (list[i], list[j]) = (list[j], list[i]);
        }
    }

    static QuestionData Build(string id, Kind kind, string description, List<string> answers, int correct) => new QuestionData
    {
        id = id,
        topic = "TongHopToan2_" + kind,
        difficulty = 1,
        questionType = QuestionType.Choose,
        displayMode = ChooseDisplayMode.Button,
        questionMediaType = QuestionMediaType.Text,
        questionMediaValue = description,
        answerMediaType = AnswerMediaType.Text,
        answers = answers.ToArray(),
        answerMode = AnswerMode.Single,
        correctAnswers = new[] { correct },
    };

    // ── Hiển thị (Independent: mỗi đội 1 lần, không đụng đội kia) ────────────

    protected override void SetupIndependentDisplay(Team team, QuestionData q, Action<bool, Team, int[]> onDone)
    {
        int ti = Ti(team);
        var panel = ti == 0 ? leftPanel : rightPanel;
        ClearPanel(panel);
        ShowOn(panel, _kind[ti], _tq[ti]);
        buttonDisplay.SetupPlayerIndependent(team, q, onDone);
        StartCoroutine(RelayoutNextFrame(team));
        if (!SyncIndependentRounds) StartAudio(ti, _tq[ti]);   // 2 đội cùng nhịp: base phát 1 âm chung (PlayQuestionAudioOnce)
    }

    protected override void CleanupIndependentDisplay(Team team)
    {
        int ti = Ti(team);
        StopAudio(ti);
        ClearPanel(ti == 0 ? leftPanel : rightPanel);
        if (buttonDisplay != null) buttonDisplay.HidePlayerAnswers(team);
    }

    void ShowOn(QuestionPanel p, Kind kind, TeamQ t)
    {
        if (p == null) return;
        switch (kind)
        {
            case Kind.Recognize:
                SetSlot(p, 1, "", true);
                break;
            case Kind.CountEasy:
            case Kind.Count:
                ShowIcons(p, t.value, t.sprite, IconCellPx);
                break;
            case Kind.Shape:
                ShowIcons(p, 1, t.sprite, ShapeIconPx);
                break;
            case Kind.Add:
            case Kind.Sub:
                for (int i = 0; i < 3; i++) SetSlot(p, i, t.parts[i], i == t.hiddenSlot);
                SetLabel(p.opLabel, t.op);
                SetLabel(p.equalsLabel, "=");
                break;
            default: // Sign
                SetSlot(p, 0, t.parts[0], false);
                SetSlot(p, 1, "", true);
                SetSlot(p, 2, t.parts[2], false);
                break;
        }
    }

    static void SetSlot(QuestionPanel p, int i, string text, bool hidden)
    {
        if (p.slots[i] != null) p.slots[i].SetActive(true);
        if (p.hidden[i] != null) p.hidden[i].SetActive(hidden);
        var t = p.slotTexts[i];
        if (t == null) return;
        t.gameObject.SetActive(!hidden);
        t.text = text;
        if (!hidden) NumberTextStyle.Refresh(t, text);
    }

    static void SetLabel(TextMeshProUGUI label, string text)
    {
        if (label == null) return;
        label.text = text;
        label.gameObject.SetActive(true);
    }

    static void ShowIcons(QuestionPanel p, int count, Sprite sprite, float cellPx)
    {
        if (p.iconGrid == null) return;
        var grid = p.iconGrid.GetComponent<GridLayoutGroup>();
        if (grid != null) grid.cellSize = new Vector2(cellPx, cellPx);
        p.iconGrid.gameObject.SetActive(true);
        for (int i = 0; i < count; i++)
        {
            var go = new GameObject("Icon", typeof(RectTransform), typeof(Image));
            go.transform.SetParent(p.iconGrid, false);
            var img = go.GetComponent<Image>();
            img.sprite = sprite;
            img.preserveAspect = true;
            img.raycastTarget = false;
        }
    }

    static void ClearPanel(QuestionPanel p)
    {
        if (p == null) return;
        for (int i = 0; i < 3; i++)
        {
            if (p.slots[i] != null) p.slots[i].SetActive(false);
            if (p.hidden[i] != null) p.hidden[i].SetActive(false);
        }
        if (p.opLabel != null) p.opLabel.gameObject.SetActive(false);
        if (p.equalsLabel != null) p.equalsLabel.gameObject.SetActive(false);
        if (p.iconGrid != null)
        {
            for (int i = p.iconGrid.childCount - 1; i >= 0; i--)
            {
                var child = p.iconGrid.GetChild(i);
                child.SetParent(null);
                Destroy(child.gameObject);
            }
            p.iconGrid.gameObject.SetActive(false);
        }
    }

    // ── Hàng đáp án: căn giữa số nút đang hiện ───────────────────────────────

    IEnumerator RelayoutNextFrame(Team team)
    {
        yield return null;   // đợi ButtonDisplay bật/tắt xong các nút
        RelayoutRow(team == Team.Left ? leftAnswerButtons : rightAnswerButtons, _kind[Ti(team)]);
    }

    void RelayoutRow(ButtonItem[] row, Kind kind)
    {
        if (row == null) return;
        var active = new List<ButtonItem>();
        foreach (var b in row) if (b != null && b.gameObject.activeSelf) active.Add(b);
        int n = active.Count;
        if (n == 0) return;
        float total = n * AnswerW + (n - 1) * AnswerGap;
        float x = (1f - total) * 0.5f;
        foreach (var b in active)
        {
            var rt = (RectTransform)b.transform;
            rt.anchorMin = new Vector2(x, AnswerYMin);
            rt.anchorMax = new Vector2(x + AnswerW, AnswerYMax);
            rt.offsetMin = rt.offsetMax = Vector2.zero;
            x += AnswerW + AnswerGap;
            if (kind == Kind.Sign) { b.SetFontSize(110f); b.SetTextColor(Color.white); }
        }
    }

    // ── Âm đề: vòng lặp riêng từng đội, KHOÁ ÂM CHUNG để 2 đội không chồng tiếng ─────

    void StartAudio(int ti, TeamQ t)
    {
        StopAudio(ti);
        if (t == null || t.clip == null || audioSource == null) return;
        _audio[ti] = StartCoroutine(AudioLoop(ti, t.clip));
    }

    void StopAudio(int ti)
    {
        if (_audio[ti] != null) { StopCoroutine(_audio[ti]); _audio[ti] = null; if (_audioOwner == ti) _audioOwner = -1; }
    }

    IEnumerator AudioLoop(int ti, AudioClip clip)
    {
        while (IndependentRunning)
        {
            while (_audioOwner >= 0 && _audioOwner != ti) yield return null;   // đội kia đang nói → chờ
            _audioOwner = ti;
            MusicManager.Instance?.SetMusicVolumeMultiplier(0.4f);
            yield return new WaitForSeconds(0.3f);
            if (audioSource != null) audioSource.PlayOneShot(clip);
            yield return new WaitForSeconds(clip.length + 0.2f);
            MusicManager.Instance?.SetMusicVolumeMultiplier(1f);
            _audioOwner = -1;
            yield return new WaitForSeconds(AudioRepeatPause);
        }
    }

    // ── Âm đề chung khi 2 đội cùng nhịp: base gọi từ vòng của đội trái, lặp tới khi cả 2 đội xong lượt ──
    protected override float PlayQuestionAudioOnce(QuestionData q)
    {
        var clip = _tq[0].clip;   // đội trái vừa nhận câu của lượt này; nhận biết số/Hình quanh bé 2 bên cùng 1 âm
        if (clip == null || audioSource == null) return 0f;
        MusicManager.Instance?.SetMusicVolumeMultiplier(0.4f);
        audioSource.PlayOneShot(clip);
        StartCoroutine(RestoreMusicAfter(clip.length));
        return clip.length;
    }

    IEnumerator RestoreMusicAfter(float seconds)
    {
        yield return new WaitForSeconds(seconds);
        MusicManager.Instance?.SetMusicVolumeMultiplier(1f);
    }

    protected override void OnQuestionAudioStopped()
    {
        if (audioSource != null) audioSource.Stop();
        MusicManager.Instance?.SetMusicVolumeMultiplier(1f);
    }

    protected override void OnDestroy()
    {
        MusicManager.Instance?.SetMusicVolumeMultiplier(1f);
        base.OnDestroy();
    }
}
