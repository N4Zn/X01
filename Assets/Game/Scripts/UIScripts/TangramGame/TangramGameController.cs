using System;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

/// <summary>
/// Game "Ghép hình" (tangram) — port từ chế độ <c>meta.kind = "tangram"</c> của web builder (game_builder_v4.34+, <c>TG.play</c>).
/// Chạy trên khung MiniGameKit ở chế độ <b>Independent</b>: HUD chung (tên đội, thời gian, điểm), "Start in 3", hết giờ → ScoreScene,
/// log round đều do <see cref="MiniGameControllerBase"/> lo. 2 đội chơi ĐỘC LẬP: mỗi đội có vòng round riêng, xong round nào sang round
/// kế ngay (chỉ nghỉ ngắn để thấy HOÀN THÀNH), hết danh sách round thì quay lại round đầu cho tới hết giờ.
///
/// Điểm: mỗi ô đặt đúng +1; đặt đủ cả hình +<c>completeBonus</c> (3). Luật chạm: MỌI ô xám chứa điểm dẫm (dung sai 0) sáng vàng 0,2s;
/// mảnh đang cầm xét trong các ô đang sáng — có ô cùng hình + đúng hướng thì bay NGAY vào (nhiều ô giống hệt → ô sáng trước), không thì
/// rung đỏ tại chỗ (rung không khoá). Khoá bảng boardLockMs CHỈ sau lần bay đúng. XOAY +rotStep°; LẬT = đối xứng gương qua trục dọc màn hình.
///
/// Dữ liệu: Resources/TangramData/&lt;game&gt;/game.json (= <c>meta.tangram</c>, do TangramImporter ghi) + ảnh nền cùng thư mục (đặt làm nền HUD).
/// UI dựng bằng code (đa giác = <see cref="TgPoly"/>). Toạ độ web (gốc trên-trái, y xuống, 1024×600) → UI ở <see cref="ToUi"/>.
/// </summary>
public class TangramGameController : MiniGameControllerBase
{
    [Header("Tangram")]
    [SerializeField] RectTransform stage;
    [Tooltip("Tên game (thư mục Resources/TangramData/<tên>). Trống → GameSessionManager.SelectedGameName.")]
    [SerializeField] string gameName = "";
    [Tooltip("Điểm thưởng thêm khi đặt đủ cả hình trong 1 round (mỗi ô đúng đã +1).")]
    [SerializeField] int completeBonus = 3;

    // ── Dữ liệu ──────────────────────────────────────────────────────────────
    class PieceDef { public string id; public Color color; public Vector2[] pts; public float startRot; public bool startFlip, trayTop; public float trayDx, trayDy; }
    class RoundDef { public string name; public float unit; public List<PieceDef> pieces = new List<PieceDef>(); }
    class TeamDef
    {
        public string name; public Color color;
        public float bx0, bx1, by0, by1;                       // board
        public float shX, shW, shCellH; public float[] shYs;   // shelf
        public Vector2 xoay, lat; public float xoayR, latR;
    }
    class Data
    {
        public float W = 1024, H = 600, unit = 60, rotStep = 45, buttonDebounceMs = 1000, boardLockMs = 1000;
        public int chuteSlots; public string chuteOrder = "fixed", background = ""; public bool vectorButtons = false, autoSelectBottom = false; public string roundOrder = "random";
        public bool innerLines = true; public Color innerLineColor = new Color(1, 1, 1, .3f);
        public List<TeamDef> teams = new List<TeamDef>(); public List<RoundDef> rounds = new List<RoundDef>();
    }
    class Def { public Color color; public Vector2 c; public string kind; public Vector2[] local; }

    class Anim { public float fx, fy, tx, ty, t0, ms; public Action then; public bool toShelf, fromShelf; }
    class Piece
    {
        public string id; public float rot, dRot, dFlip = 1, x, y, s, dx, dy, shakeT; public float? top;
        public bool flip, placed, away, hidden, red; public int i; public string slot; public Anim anim;
        public RectTransform wrap, rt; public TgPoly poly; public int cat = -1; public float mirT = -1;   // wrap = vị trí + lật gương theo màn hình; rt = góc xoay/cờ lật của mảnh
    }
    /// <summary>Trạng thái 1 đội: round riêng (hình, đơn vị, ô) + UI của round đó.</summary>
    class Side
    {
        public TeamDef T; public int ti; public Team team; public int epoch;
        public RoundDef round; public int roundIdx; public float u; public Vector2 fc; public Dictionary<string, Def> def; public List<string> slots;
        public Piece sel; public float lockUntil, doneT, startT; public bool done; public Action<bool, Team, int[]> onDone;
        public float btnXoay = -1e9f, btnLat = -1e9f; public string pressB; public float pressT = -1e9f;
        public Dictionary<string, Piece> fill = new Dictionary<string, Piece>(); public List<Piece> pieces = new List<Piece>(); public List<Piece> queue = new List<Piece>();
        public Dictionary<string, (float first, float last)> touch = new Dictionary<string, (float, float)>(); public Dictionary<string, TgPoly> litPolys = new Dictionary<string, TgPoly>();
        public RectTransform root, slotsOutline, slotsFill, slotsInner, slotsLit, piecesRoot;
        public Dictionary<string, TgPoly[]> slotPolys = new Dictionary<string, TgPoly[]>();
        public TgPoly selFrame, pressPoly, chutePill; public Text chuteText, doneText, bannerText;
    }

    // ── Trạng thái ───────────────────────────────────────────────────────────
    Data _d; Texture2D _bg;
    readonly Side[] _sides = new Side[2]; readonly int[] _nextRound = new int[2]; readonly List<int>[] _order = new List<int>[2]; readonly int[] _last = { -1, -1 }; int _taskNo;
    readonly List<(float at, Side st, int ep, Action a)> _timers = new List<(float, Side, int, Action)>();
    RectTransform _fxRoot;
    readonly List<Particle> _parts = new List<Particle>(); readonly Stack<Image> _partPool = new Stack<Image>();
    class Particle { public Image img; public float x, y, vx, vy, l, r; public Color c; }

    static float NowMs => Time.time * 1000f;
    static Font _font;
    static Font TgFont { get { if (_font == null) _font = Resources.GetBuiltinResource<Font>("LegacyRuntime.ttf"); return _font; } }

    // ── Khung MiniGameKit (Independent) ──────────────────────────────────────
    protected override bool UseDefaultFeedbackFx => false;                       // không icon/âm đúng-sai mặc định
    protected override IAnswerDisplay GetDisplayForQuestion(QuestionData q) => null;   // Independent: không dùng display của Kit
    protected override bool UseIndependentRoundCountdown => false;               // xong round → sang round kế luôn (không "Next in N")
    protected override bool AwardTaskPoint(Team team) => false;                  // điểm tự cộng từng ô + thưởng đủ hình
    protected override int HudMaxScoreFallback => 50;                            // thanh điểm HUD (mỗi round tối đa 7+3)

    protected override QuestionData PullNextQuestion()
    {
        _taskNo++;
        return new QuestionData { id = "TG_" + _taskNo, topic = "Tangram" };
    }

    protected override void Start()
    {
        playMode = MiniGamePlayMode.Independent;   // luôn Independent (scene dựng cũ có thể còn Combined → base gọi GetDisplayForQuestion)
        feedbackDelayCorrect = 0.9f; feedbackDelayWrong = 0.9f;   // nghỉ ngắn để kịp thấy "HOÀN THÀNH!" rồi sang round kế
        base.Start();
        if (stage == null) { Debug.LogError("[Tangram] Thiếu stage."); return; }
        string game = !string.IsNullOrEmpty(gameName) ? gameName : GameSessionManager.ResolveActiveGameName("");
        var ta = Resources.Load<TextAsset>("TangramData/" + game + "/game");
        if (ta == null) { Debug.LogError($"[Tangram] Không thấy Resources/TangramData/{game}/game.json (import zip bằng Tools/Tangram/Import Zip)."); return; }
        try { _d = Parse(ta.text); }
        catch (Exception e) { Debug.LogError($"[Tangram] game.json '{game}' lỗi: {e.Message}"); _d = null; return; }
        if (_d.rounds.Count == 0 || _d.teams.Count < 2) { Debug.LogError("[Tangram] Thiếu rounds/teams."); _d = null; return; }
        if (!string.IsNullOrEmpty(_d.background)) _bg = Resources.Load<Texture2D>("TangramData/" + game + "/" + System.IO.Path.GetFileNameWithoutExtension(_d.background));
        stage.sizeDelta = new Vector2(_d.W, _d.H);
        if (hud != null && _bg != null) hud.SetBackground(_bg);   // nền game làm nền HUD (HUD vẽ tên đội/điểm/thời gian đè lên)
        BuildStatic();
    }

    /// <summary>Round kế của đội: roundOrder="random" (mặc định) = xáo riêng từng đội, hết vòng xáo lại (không lặp round vừa chơi); "fixed" = lần lượt 1→hết rồi quay lại.</summary>
    int NextRoundIndex(int ti)
    {
        int n = _d.rounds.Count;
        if (_d.roundOrder != "random") { int r = _nextRound[ti] % n; _nextRound[ti]++; return r; }
        if (_order[ti] == null || _nextRound[ti] >= _order[ti].Count)
        {
            var l = new List<int>(); for (int i = 0; i < n; i++) l.Add(i);
            for (int i = n - 1; i > 0; i--) { int j = UnityEngine.Random.Range(0, i + 1); (l[i], l[j]) = (l[j], l[i]); }
            if (n > 1 && l[0] == _last[ti]) { (l[0], l[n - 1]) = (l[n - 1], l[0]); }
            _order[ti] = l; _nextRound[ti] = 0;
        }
        int ri = _order[ti][_nextRound[ti]++]; _last[ti] = ri; return ri;
    }

    protected override void SetupIndependentDisplay(Team team, QuestionData q, Action<bool, Team, int[]> onDone)
    {
        if (_d == null) { Debug.LogError("[Tangram] Chưa có dữ liệu game — không dựng được round."); return; }
        int ti = team == Team.Left ? 0 : 1;
        DestroySide(ti);
        int ri = NextRoundIndex(ti);
        StartSide(ti, ri, onDone);
    }

    protected override void CleanupIndependentDisplay(Team team) => DestroySide(team == Team.Left ? 0 : 1);

    protected override void Update()
    {
        base.Update();
        if (_d == null || IsPaused) return;
        if (Input.GetKeyDown(KeyCode.Escape)) { GoBackToMenu(); return; }
        PollInput();
        float now = NowMs, dt = Mathf.Min(Time.deltaTime, 0.1f);
        for (int i = _timers.Count - 1; i >= 0; i--)
        {
            if (now < _timers[i].at) continue;
            var t = _timers[i]; _timers.RemoveAt(i);
            if (t.st.epoch == t.ep) t.a();
        }
        foreach (var st in _sides) if (st != null) UpdateSide(st, now, dt);
        UpdateParticles(dt);
    }

    // ── Parse ────────────────────────────────────────────────────────────────
    static Color Hex(string s, Color def) => !string.IsNullOrEmpty(s) && ColorUtility.TryParseHtmlString(s, out var c) ? c : def;

    static Data Parse(string json)
    {
        var o = FsJson.Parse(json);
        var d = new Data();
        var scr = J.List(o, "screen"); if (scr != null && scr.Count >= 2) { d.W = (float)(double)scr[0]; d.H = (float)(double)scr[1]; }
        d.unit = (float)J.Num(o, "unit", 60); d.rotStep = (float)J.Num(o, "rotStep", 45);
        d.buttonDebounceMs = (float)J.Num(o, "buttonDebounceMs", 1000); d.boardLockMs = (float)J.Num(o, "boardLockMs", 1000);
        d.background = J.Str(o, "background", "");
        d.innerLines = !(J.Get(o, "innerLines") is bool b && !b);
        d.autoSelectBottom = J.Get(o, "autoSelectBottom") is bool asb && asb;   // Tangram2: mảnh dưới cùng luôn được chọn, không chạm chọn
        d.vectorButtons = J.Get(o, "vectorButtons") is bool vb && vb;   // mặc định DÙNG nút in sẵn trong ảnh nền (vector bị răng cưa)
        d.roundOrder = J.Str(o, "roundOrder", "random");
        d.innerLineColor = Hex(J.Str(o, "innerLineColor", ""), d.innerLineColor);
        var ch = J.Obj(o, "chute"); if (ch != null && J.Int(ch, "slots", 0) > 0) { d.chuteSlots = J.Int(ch, "slots"); d.chuteOrder = J.Str(ch, "order", "fixed"); }
        foreach (var to in J.Arr(J.Get(o, "teams")))
        {
            var bo = J.Obj(to, "board"); var sh = J.Obj(to, "shelf"); var xo = J.Obj(to, "xoay"); var la = J.Obj(to, "lat");
            var t = new TeamDef
            {
                name = J.Str(to, "name", "ĐỘI"), color = Hex(J.Str(to, "color", ""), Color.white),
                bx0 = (float)J.Num(bo, "x0"), bx1 = (float)J.Num(bo, "x1"), by0 = (float)J.Num(bo, "y0"), by1 = (float)J.Num(bo, "y1"),
                shX = (float)J.Num(sh, "x"), shW = (float)J.Num(sh, "w", 170), shCellH = (float)J.Num(sh, "cellH", 88),
                xoay = new Vector2((float)J.Num(xo, "x"), (float)J.Num(xo, "y")), xoayR = (float)J.Num(xo, "r", 70),
                lat = new Vector2((float)J.Num(la, "x"), (float)J.Num(la, "y")), latR = (float)J.Num(la, "r", 70),
            };
            var ys = J.Arr(J.Get(sh, "ys")); t.shYs = new float[ys.Count]; for (int i = 0; i < ys.Count; i++) t.shYs[i] = (float)(double)ys[i];
            d.teams.Add(t);
        }
        foreach (var ro in J.Arr(J.Get(o, "rounds")))
        {
            var r = new RoundDef { name = J.Str(ro, "name", ""), unit = J.Has(ro, "unit") ? (float)J.Num(ro, "unit") : -1f };
            foreach (var po in J.Arr(J.Get(ro, "pieces")))
            {
                var pts = J.Arr(J.Get(po, "pts")); var arr = new Vector2[pts.Count];
                for (int i = 0; i < pts.Count; i++) { var xy = (List<object>)pts[i]; arr[i] = new Vector2((float)(double)xy[0], (float)(double)xy[1]); }
                r.pieces.Add(new PieceDef
                {
                    id = J.Str(po, "id"), color = Hex(J.Str(po, "color", ""), Color.gray), pts = arr,
                    startRot = (float)J.Num(po, "startRot"), startFlip = J.Get(po, "startFlip") is bool f && f,
                    trayTop = J.Get(po, "trayTop") is bool tt && tt, trayDx = (float)J.Num(po, "trayDx"), trayDy = (float)J.Num(po, "trayDy"),
                });
            }
            d.rounds.Add(r);
        }
        return d;
    }

    // ── Hình học (y xuống như web) ───────────────────────────────────────────
    static float Ease(float t) => t < .5f ? 2 * t * t : 1 - Mathf.Pow(-2 * t + 2, 2) / 2;
    static Vector2 Centroid(Vector2[] p) { Vector2 c = Vector2.zero; foreach (var q in p) c += q; return c / p.Length; }
    static Vector2[] Xf(Vector2[] local, float rotDeg, bool flip, float s)
    {
        float a = rotDeg * Mathf.Deg2Rad, co = Mathf.Cos(a), si = Mathf.Sin(a); var r = new Vector2[local.Length];
        for (int i = 0; i < local.Length; i++) { float x = local[i].x, y = local[i].y; if (flip) x = -x; r[i] = new Vector2((x * co - y * si) * s, (x * si + y * co) * s); }
        return r;
    }
    static string KindOf(Vector2[] p)
    {
        int n = p.Length; var L = new List<int>();
        for (int i = 0; i < n; i++) L.Add(Mathf.FloorToInt(Vector2.Distance(p[i], p[(i + 1) % n]) * 100f + .5f));
        L.Sort(); return n + ":" + string.Join(",", L);
    }
    static string Key(Vector2[] p)
    {
        var k = new List<string>();
        foreach (var q in p) k.Add(Mathf.FloorToInt(q.x * 100f + .5f) + "," + Mathf.FloorToInt(q.y * 100f + .5f));
        k.Sort(string.CompareOrdinal); return string.Join("|", k);
    }
    static bool InPoly(float x, float y, Vector2[] p)
    {
        bool o = false;
        for (int i = 0, j = p.Length - 1; i < p.Length; j = i++)
        {
            float xi = p[i].x, yi = p[i].y, xj = p[j].x, yj = p[j].y;
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) o = !o;
        }
        return o;
    }

    static Vector2 Bc(TeamDef T) => new Vector2((T.bx0 + T.bx1) / 2, (T.by0 + T.by1) / 2);
    static Vector2 SlotCenter(Side st, string id) { var D = st.def[id]; var c = Bc(st.T); return new Vector2(c.x + (D.c.x - st.fc.x) * st.u, c.y - (D.c.y - st.fc.y) * st.u); }
    static Vector2[] SlotPoly(Side st, string id)
    {
        var sc = SlotCenter(st, id); var l = st.def[id].local; var r = new Vector2[l.Length];
        for (int i = 0; i < l.Length; i++) r[i] = new Vector2(sc.x + l[i].x * st.u, sc.y + l[i].y * st.u);
        return r;
    }
    static bool OrientOK(Side st, Piece pc, string sid) => Key(Xf(st.def[pc.id].local, pc.rot, pc.flip, 1)) == Key(st.def[sid].local);

    /// <summary>Toạ độ web (gốc trên-trái, y xuống) → anchoredPosition của UI (stage pivot giữa).</summary>
    Vector2 ToUi(float x, float y) => new Vector2(x - _d.W / 2, _d.H / 2 - y);

    // ── Vòng chơi của 1 đội ──────────────────────────────────────────────────
    void StartSide(int ti, int ri, Action<bool, Team, int[]> onDone)
    {
        var T = _d.teams[ti];
        var st = new Side { T = T, ti = ti, team = ti == 0 ? Team.Left : Team.Right, roundIdx = ri, round = _d.rounds[ri], onDone = onDone, startT = NowMs };
        st.u = st.round.unit > 0 ? st.round.unit : _d.unit;
        float mnx = 1e9f, mny = 1e9f, mxx = -1e9f, mxy = -1e9f;
        foreach (var p in st.round.pieces) foreach (var q in p.pts) { mnx = Mathf.Min(mnx, q.x); mxx = Mathf.Max(mxx, q.x); mny = Mathf.Min(mny, q.y); mxy = Mathf.Max(mxy, q.y); }
        st.fc = new Vector2((mnx + mxx) / 2, (mny + mxy) / 2);
        st.def = new Dictionary<string, Def>(); st.slots = new List<string>();
        foreach (var p in st.round.pieces)
        {
            var c = Centroid(p.pts); var loc = new Vector2[p.pts.Length];
            for (int i = 0; i < loc.Length; i++) loc[i] = new Vector2(p.pts[i].x - c.x, -(p.pts[i].y - c.y));
            st.def[p.id] = new Def { color = p.color, c = c, kind = KindOf(p.pts), local = loc };
            st.slots.Add(p.id);
        }
        var order = new List<int>(); for (int i = 0; i < st.round.pieces.Count; i++) order.Add(i);
        if (_d.chuteSlots > 0 && _d.chuteOrder == "random") for (int i = order.Count - 1; i > 0; i--) { int j = UnityEngine.Random.Range(0, i + 1); (order[i], order[j]) = (order[j], order[i]); }
        for (int i = 0; i < st.round.pieces.Count; i++)
        {
            var p = st.round.pieces[i];
            st.pieces.Add(new Piece
            {
                id = p.id, rot = p.startRot, flip = p.startFlip, i = i, x = T.shX + p.trayDx, y = T.shYs[Mathf.Min(i, T.shYs.Length - 1)] + p.trayDy, s = st.u,
                dx = p.trayDx, dy = p.trayDy, top = p.trayTop ? -(T.shCellH / 2) + 4 : (float?)null, dRot = p.startRot, dFlip = p.startFlip ? -1 : 1,
            });
        }
        foreach (var i in order) st.queue.Add(st.pieces[i]);
        BuildSideUi(st);
        _sides[ti] = st;
        LayoutChute(st, false);
    }

    void DestroySide(int ti)
    {
        var st = _sides[ti]; if (st == null) return;
        st.epoch++; if (st.root != null) Destroy(st.root.gameObject);
        _sides[ti] = null;
    }

    void Schedule(Side st, float ms, Action a) => _timers.Add((NowMs + ms, st, st.epoch, a));

    void Fly(Piece pc, Vector2 to, float ms, Action then, bool toShelf = false)
    {
        pc.anim = new Anim { fx = pc.x, fy = pc.y, tx = to.x, ty = to.y, t0 = NowMs, ms = ms, then = then, toShelf = toShelf, fromShelf = !pc.placed && !pc.away };
        pc.away = !toShelf;
    }

    /// <summary>Ống trượt: mảnh chưa đặt, theo thứ tự hàng đợi, lấp các ô từ DƯỚI lên; mảnh ngoài N ô thì ẩn (chờ rơi vào).</summary>
    void LayoutChute(Side st, bool animate)
    {
        if (_d.chuteSlots <= 0) return;
        var T = st.T; var ys = T.shYs; int n = ys.Length;
        var wait = st.queue.FindAll(p => p.slot == null);
        for (int k = n; k < wait.Count; k++) wait[k].hidden = true;
        for (int j = 0; j < Mathf.Min(n, wait.Count); j++)
        {
            var p = wait[j]; int ni = n - 1 - j; var to = new Vector2(T.shX + p.dx, ys[ni] + p.dy);
            if (p.hidden)
            {
                p.hidden = false; p.i = ni; p.away = false;
                if (animate) { p.x = to.x; p.y = ys[0] - T.shCellH; Fly(p, to, 420, null, true); } else { p.x = to.x; p.y = to.y; }
            }
            else if (p.i != ni)
            {
                p.i = ni;
                if (animate && p.anim == null) Fly(p, to, 350, null, true); else { p.x = to.x; p.y = to.y; }
            }
        }
    }

    // ── Chạm ─────────────────────────────────────────────────────────────────
    int _lastFrame = -1; Vector2 _lastPos;
    /// <summary>Nhận chạm từ EventSystem (LiDAR/chuột/cảm ứng qua Graphic nền). Cùng điểm cùng frame với đường poll → chỉ tính 1 lần.</summary>
    public void OnPointerDown(PointerEventData e) => HandleScreenPoint(e.position, e.pressEventCamera);

    void HandleScreenPoint(Vector2 screen, Camera cam)
    {
        if (_d == null || stage == null) return;
        if (_lastFrame == Time.frameCount && (screen - _lastPos).sqrMagnitude < 9f) return;
        _lastFrame = Time.frameCount; _lastPos = screen;
        if (!RectTransformUtility.ScreenPointToLocalPointInRectangle(stage, screen, cam, out var lp)) return;
        Tap(lp.x + _d.W / 2, _d.H / 2 - lp.y);
    }

    /// <summary>Dự phòng khi raycast UI bị chặn (overlay khác): đọc chuột/cảm ứng trực tiếp.</summary>
    void PollInput()
    {
        if (Input.GetMouseButtonDown(0)) HandleScreenPoint(Input.mousePosition, null);
        for (int i = 0; i < Input.touchCount; i++) { var t = Input.GetTouch(i); if (t.phase == TouchPhase.Began) HandleScreenPoint(t.position, null); }
    }

    void Tap(float x, float y)
    {
        float now = NowMs;
        foreach (var st in _sides)
        {
            if (st == null) continue;
            var T = st.T;
            for (int bi = 0; bi < 2; bi++)
            {
                var pos = bi == 0 ? T.xoay : T.lat; float r = bi == 0 ? T.xoayR : T.latR;
                if (Vector2.Distance(new Vector2(x, y), pos) >= r) continue;
                float last = bi == 0 ? st.btnXoay : st.btnLat;
                if (now - last < _d.buttonDebounceMs) return;
                if (bi == 0) st.btnXoay = now; else st.btnLat = now;
                st.pressB = bi == 0 ? "xoay" : "lat"; st.pressT = now;
                var pc = st.sel; if (pc == null || pc.anim != null) return;
                if (bi == 0) pc.rot += _d.rotStep;
                else { pc.flip = !pc.flip; pc.rot = -pc.rot; pc.mirT = now; }   // LẬT = đối xứng gương qua trục dọc MÀN HÌNH: đảo cờ lật + đảo dấu góc; hiệu ứng lật gương ở UpdatePiece
                return;
            }
            if (Mathf.Abs(x - T.shX) < T.shW / 2 && y > T.shYs[0] - 55 && y < T.shYs[T.shYs.Length - 1] + 55)
            {
                if (!_d.autoSelectBottom)
                {
                    Piece best = null; float bd = 1e9f;
                    foreach (var pc in st.pieces) { if (pc.slot != null || pc.hidden) continue; float dd = Mathf.Abs(T.shYs[pc.i] - y); if (dd < bd) { bd = dd; best = pc; } }
                    if (best != null && best.anim == null) st.sel = best;   // mảnh đang bay về: bỏ qua, không chọn nhầm mảnh bên cạnh
                }
                return;   // autoSelectBottom: không cho chọn tay, chạm kệ bị bỏ qua
            }
            if (x >= T.bx0 && x <= T.bx1 && y >= T.by0 && y <= T.by1)
            {
                TouchBoard(st, x, y, now);   // MỌI ô xám chứa điểm dẫm đều sáng vàng (dung sai 0), kể cả chưa chọn mảnh
                var pc = st.sel; if (pc == null || pc.anim != null || st.done || now < st.lockUntil) return;   // khoá bảng boardLockMs CHỈ sau lần bay đúng
                var lit = LitSlots(st, now); if (lit.Count == 0) return;
                // có ô sáng ĐÚNG HƯỚNG (cùng hình+hướng với mảnh đang cầm) → bay ngay; nhiều ô giống hệt cùng sáng → ô sáng TRƯỚC được chọn
                string hit = lit.Find(id => OrientOK(st, pc, id));
                if (hit != null)
                {
                    var c = SlotCenter(st, hit);
                    st.fill[hit] = pc; pc.slot = hit; st.sel = null; st.lockUntil = now + _d.boardLockMs;
                    ScoreManager?.AddPoint(st.team);   // mỗi ô đúng +1
                    MusicManager.Instance?.PlayCorrectSfx();   // 1 hình vào đúng chỗ → tiếng đúng
                    Fly(pc, c, 450, () => { pc.placed = true; Burst(c.x, c.y, st.def[pc.id].color, 14); LayoutChute(st, true); CheckDone(st); });
                    return;
                }
                // không ô sáng nào khớp → mảnh rung đỏ tại chỗ; chạm sai liên tục thì cứ rung liên tục, KHÔNG khoá
                pc.shakeT = now; pc.red = true; Schedule(st, 500, () => { pc.red = false; });
                return;
            }
        }
    }

    const float LitMs = 200f;
    /// <summary>Ô xám chứa điểm dẫm (dung sai 0) → ghi giờ chạm; ô sáng nếu có chạm trong LitMs gần nhất. Không giới hạn số ô sáng cùng lúc.</summary>
    static void TouchBoard(Side st, float x, float y, float now)
    {
        foreach (var sid in st.slots)
        {
            if (st.fill.ContainsKey(sid) || !InPoly(x, y, SlotPoly(st, sid))) continue;
            if (st.touch.TryGetValue(sid, out var t) && now - t.last < LitMs) st.touch[sid] = (t.first, now); else st.touch[sid] = (now, now);
        }
    }

    /// <summary>Các ô đang sáng, theo thứ tự bắt đầu sáng (sáng trước đứng trước).</summary>
    static List<string> LitSlots(Side st, float now)
    {
        var r = st.slots.FindAll(id => !st.fill.ContainsKey(id) && st.touch.TryGetValue(id, out var t) && now - t.last < LitMs);
        r.Sort((a, b) => st.touch[a].first.CompareTo(st.touch[b].first));
        return r;
    }

    void CheckDone(Side st)
    {
        if (st.done) return;
        foreach (var id in st.slots) if (!st.fill.TryGetValue(id, out var f) || !f.placed) return;
        st.done = true; st.doneT = NowMs;
        ScoreManager?.AddPoints(st.team, completeBonus);   // đủ hình +3
        var bc = Bc(st.T);
        for (int i = 0; i < 5; i++) Schedule(st, i * 180, () => Burst(bc.x + (UnityEngine.Random.value - .5f) * 260, bc.y + (UnityEngine.Random.value - .5f) * 300, null, 30));
        st.onDone?.Invoke(true, st.team, new int[0]);   // base nghỉ feedbackDelay rồi CleanupIndependentDisplay → round kế của đội này
    }

    // ── Dựng UI ──────────────────────────────────────────────────────────────
    RectTransform NewRt(string name, Transform parent)
    {
        var go = new GameObject(name, typeof(RectTransform), typeof(CanvasRenderer)); go.transform.SetParent(parent, false);
        var rt = (RectTransform)go.transform; rt.anchorMin = rt.anchorMax = rt.pivot = new Vector2(.5f, .5f); rt.sizeDelta = Vector2.zero; rt.anchoredPosition = Vector2.zero;
        return rt;
    }
    TgPoly NewPoly(string name, Transform parent) { var rt = NewRt(name, parent); rt.sizeDelta = new Vector2(1, 1); var p = rt.gameObject.AddComponent<TgPoly>(); p.raycastTarget = false; return p; }
    Text NewText(string name, Transform parent, int size, Color col, Vector2 uiPos, Vector2 box)
    {
        var rt = NewRt(name, parent); rt.sizeDelta = box; rt.anchoredPosition = uiPos;
        var t = rt.gameObject.AddComponent<Text>(); t.font = TgFont; t.fontSize = size; t.fontStyle = FontStyle.Bold; t.alignment = TextAnchor.MiddleCenter; t.color = col; t.raycastTarget = false;
        t.horizontalOverflow = HorizontalWrapMode.Overflow; t.verticalOverflow = VerticalWrapMode.Overflow;
        var ol = rt.gameObject.AddComponent<Outline>(); ol.effectColor = Color.white; ol.effectDistance = new Vector2(2, -2);
        return t;
    }

    void BuildStatic()
    {
        // Sân nhận chạm: Graphic trong suốt phủ toàn stage (nền thật là nền HUD).
        var im = stage.GetComponent<Image>(); if (im == null) im = stage.gameObject.AddComponent<Image>();
        im.color = new Color(0, 0, 0, 0); im.raycastTarget = true;
        var inp = stage.GetComponent<TgInput>(); if (inp == null) inp = stage.gameObject.AddComponent<TgInput>();
        inp.target = this;
        _fxRoot = NewRt("Fx", stage);
    }

    static Vector2[] Circle(float r, int n = 28) { var p = new Vector2[n]; for (int i = 0; i < n; i++) { float a = i * Mathf.PI * 2 / n; p[i] = new Vector2(Mathf.Cos(a) * r, Mathf.Sin(a) * r); } return p; }
    static Color Shade(Color c, float a) => a < 0 ? new Color(c.r * (1 + a), c.g * (1 + a), c.b * (1 + a), 1) : new Color(c.r + (1 - c.r) * a, c.g + (1 - c.g) * a, c.b + (1 - c.b) * a, 1);
    static Vector2[] RectPts(float w, float h) => new[] { new Vector2(-w / 2, -h / 2), new Vector2(w / 2, -h / 2), new Vector2(w / 2, h / 2), new Vector2(-w / 2, h / 2) };

    void BuildSideUi(Side st)
    {
        var T = st.T;
        st.root = NewRt("Team" + st.ti, stage); _fxRoot.SetAsLastSibling();
        st.slotsOutline = NewRt("SlotOutline", st.root); st.slotsFill = NewRt("SlotFill", st.root); st.slotsInner = NewRt("SlotInner", st.root); st.slotsLit = NewRt("SlotLit", st.root);
        foreach (var id in st.slots)
        {
            var poly = SlotPoly(st, id); var ps = new TgPoly[3];
            ps[0] = NewPoly(id, st.slotsOutline); ps[0].Set(AbsUi(poly), 1, Color.clear, Color.white, 10);
            ps[1] = NewPoly(id, st.slotsFill); ps[1].Set(AbsUi(poly), 1, new Color32(0x7a, 0x7a, 0x7a, 255), new Color32(0x7a, 0x7a, 0x7a, 255), 1);
            ps[2] = NewPoly(id, st.slotsInner); ps[2].Set(AbsUi(poly), 1, Color.clear, _d.innerLineColor, 2); ps[2].gameObject.SetActive(_d.innerLines);
            st.slotPolys[id] = ps;
            var lp = NewPoly(id, st.slotsLit); lp.Set(AbsUi(poly), 1, new Color(1, .92f, .23f, .9f), Color.clear, 0); lp.gameObject.SetActive(false); st.litPolys[id] = lp;
        }
        if (_d.vectorButtons) for (int bi = 0; bi < 2; bi++)   // v4.37: nút XOAY/LẬT vẽ bằng vector (nền không còn in sẵn nút)
        {
            var pos = bi == 0 ? T.xoay : T.lat; float R = Mathf.Min(52f, (bi == 0 ? T.xoayR : T.latR) - 2f); string nm = bi == 0 ? "Xoay" : "Lat";
            var sh = NewPoly("Btn" + nm + "Shadow", st.root); sh.rectTransform.anchoredPosition = ToUi(pos.x, pos.y) + new Vector2(0, -4); sh.Set(Circle(R), 1, new Color(0, 0, 0, .3f), Color.clear, 0);
            var bd = NewPoly("Btn" + nm + "Body", st.root); bd.rectTransform.anchoredPosition = ToUi(pos.x, pos.y); bd.Set(Circle(R), 1, Shade(T.color, -.3f), Color.clear, 0);
            var fc = NewPoly("Btn" + nm + "Face", st.root); fc.rectTransform.anchoredPosition = ToUi(pos.x, pos.y); fc.Set(Circle(R - 4), 1, T.color, new Color(1, 1, 1, .9f), 3);
            var tx = NewText("Btn" + nm + "Txt", st.root, Mathf.RoundToInt(R * .42f), Color.white, ToUi(pos.x, pos.y), new Vector2(R * 2, R)); tx.text = bi == 0 ? "XOAY" : "LẬT"; tx.GetComponent<Outline>().effectColor = Shade(T.color, -.55f);
        }
        st.selFrame = NewPoly("SelFrame", st.root); st.selFrame.gameObject.SetActive(false);
        st.pressPoly = NewPoly("Press", st.root); st.pressPoly.gameObject.SetActive(false);
        st.piecesRoot = NewRt("Pieces", st.root);
        foreach (var pc in st.pieces)
        {
            pc.wrap = NewRt(pc.id + "_w", st.piecesRoot); pc.poly = NewPoly(pc.id, pc.wrap); pc.rt = pc.poly.rectTransform;
            pc.poly.Set(ToUiPts(st.def[pc.id].local), pc.s, st.def[pc.id].color, Color.white, 4);
        }
        if (_d.chuteSlots > 0)
        {
            float y = T.shYs[0] - T.shCellH / 2 - 1;
            st.chutePill = NewPoly("ChutePill", st.root); st.chutePill.rectTransform.anchoredPosition = ToUi(T.shX, y);
            st.chutePill.Set(RectPts(120, 22), 1, new Color(.43f, .30f, .17f, .9f), Color.clear, 0);
            st.chuteText = NewText("ChuteTxt", st.root, 15, Color.white, ToUi(T.shX, y), new Vector2(160, 24)); st.chuteText.GetComponent<Outline>().enabled = false;
        }
        var bcx = (T.bx0 + T.bx1) / 2;
        st.doneText = NewText("Done", st.root, 44, T.color, ToUi(bcx, T.by0 + 40), new Vector2(400, 60)); st.doneText.text = "HOÀN THÀNH!"; st.doneText.gameObject.SetActive(false);
        st.bannerText = NewText("Banner", st.root, 36, new Color(.43f, .30f, .17f), ToUi(bcx, (T.by0 + T.by1) / 2), new Vector2(400, 60));
        st.bannerText.text = (string.IsNullOrEmpty(st.round.name) ? "MÀN " + (st.roundIdx + 1) : st.round.name.ToUpperInvariant()); st.bannerText.gameObject.SetActive(false);
    }

    /// <summary>Điểm cục bộ kiểu web (y xuống) → điểm UI (y lên).</summary>
    static Vector2[] ToUiPts(Vector2[] p) { var r = new Vector2[p.Length]; for (int i = 0; i < p.Length; i++) r[i] = new Vector2(p[i].x, -p[i].y); return r; }
    /// <summary>Điểm TUYỆT ĐỐI kiểu web (gốc trên-trái, y xuống) → điểm UI quanh tâm sân; poly nằm ở tâm stage (anchoredPosition 0).</summary>
    Vector2[] AbsUi(Vector2[] p) { var r = new Vector2[p.Length]; for (int i = 0; i < p.Length; i++) r[i] = ToUi(p[i].x, p[i].y); return r; }

    // ── Cập nhật mỗi frame ───────────────────────────────────────────────────
    static Vector2 BbOff(Piece pc, Def D)
    {
        var p = Xf(D.local, pc.dRot, pc.dFlip < 0, pc.s); float a = 1e9f, b = 1e9f, c = -1e9f, d = -1e9f;
        foreach (var q in p) { a = Mathf.Min(a, q.x); c = Mathf.Max(c, q.x); b = Mathf.Min(b, q.y); d = Mathf.Max(d, q.y); }
        return new Vector2((a + c) / 2, pc.top.HasValue ? b - pc.top.Value : (b + d) / 2);
    }

    void UpdateSide(Side st, float now, float dt)
    {
        if (_d.autoSelectBottom && !st.done)
        {
            // Luôn chọn mảnh dưới cùng của kệ (chỉ số i lớn nhất trong các mảnh chưa đặt/không ẩn); mảnh đang bay thì giữ nguyên.
            if (st.sel == null || st.sel.slot != null || st.sel.hidden)
            {
                Piece b = null;
                foreach (var pc in st.pieces) { if (pc.slot != null || pc.hidden || pc.anim != null) continue; if (b == null || pc.i > b.i) b = pc; }
                st.sel = b;
            }
        }
        var T = st.T;
        // ô đã đặt → ẩn ô xám; ô đang sáng → vàng
        foreach (var id in st.slots)
        {
            bool filled = st.fill.TryGetValue(id, out var f) && f.placed; var ps = st.slotPolys[id];
            if (ps[0].gameObject.activeSelf == filled) foreach (var p in ps) p.gameObject.SetActive(!filled && (p != ps[2] || _d.innerLines));
            st.litPolys[id].gameObject.SetActive(!st.fill.ContainsKey(id) && st.touch.TryGetValue(id, out var lt) && now - lt.last < LitMs);
        }
        // khung chọn
        if (st.sel != null && st.sel.anim == null)
        {
            float y = T.shYs[st.sel.i], pul = 4 + 3 * Mathf.Sin(now / 150f), hw = T.shW / 2 - 8, ch = T.shCellH / 2;
            st.selFrame.gameObject.SetActive(true); st.selFrame.rectTransform.anchoredPosition = ToUi(T.shX, y);
            st.selFrame.Set(RectPts(hw * 2, ch * 2), 1, Color.clear, new Color(1, .92f, .23f, .95f), 6 + pul);
        }
        else st.selFrame.gameObject.SetActive(false);
        // nút vừa bấm
        if (st.pressB != null && now - st.pressT < 250)
        {
            bool xo = st.pressB == "xoay"; var pos = xo ? T.xoay : T.lat; float r = xo ? T.xoayR : T.latR;
            st.pressPoly.gameObject.SetActive(true); st.pressPoly.rectTransform.anchoredPosition = ToUi(pos.x, pos.y);
            st.pressPoly.Set(Circle(r - 4), 1, new Color(1, 1, 1, .45f), Color.clear, 0);
        }
        else st.pressPoly.gameObject.SetActive(false);

        foreach (var pc in st.pieces) UpdatePiece(st, pc, now, dt);

        if (st.chuteText != null)
        {
            int left = 0; foreach (var p in st.pieces) if (p.hidden) left++;
            st.chuteText.gameObject.SetActive(left > 0); st.chutePill.gameObject.SetActive(left > 0);
            if (left > 0) st.chuteText.text = "còn " + left + " mảnh";
        }
        // tên hình hiện 1,4s đầu mỗi round
        float bt = now - st.startT;
        if (bt < 1400)
        {
            float t = bt / 1400f, a = t < .15f ? t / .15f : t > .75f ? (1 - t) / .25f : 1;
            st.bannerText.gameObject.SetActive(true); var c = st.bannerText.color; c.a = a; st.bannerText.color = c;
        }
        else st.bannerText.gameObject.SetActive(false);
        if (st.done)
        {
            float t = Mathf.Min(1, (now - st.doneT) / 400f);
            st.doneText.gameObject.SetActive(true); st.doneText.rectTransform.localScale = new Vector3(t, t, 1);
        }
    }

    void UpdatePiece(Side st, Piece pc, float now, float dt)
    {
        if (pc.rt == null) return;
        if (pc.hidden) { pc.wrap.gameObject.SetActive(false); return; }
        pc.wrap.gameObject.SetActive(true);
        if (pc.anim != null)
        {
            var a = pc.anim; float t = Mathf.Min(1, (now - a.t0) / a.ms), e = Ease(t);
            pc.x = a.fx + (a.tx - a.fx) * e; pc.y = a.fy + (a.ty - a.fy) * e - Mathf.Sin(t * Mathf.PI) * 60;
            if (t >= 1) { pc.x = a.tx; pc.y = a.ty; pc.anim = null; a.then?.Invoke(); }
        }
        float w = 0;
        if (pc.anim != null) { float e = Ease(Mathf.Min(1, (now - pc.anim.t0) / pc.anim.ms)); w = pc.anim.fromShelf && pc.anim.toShelf ? 1 : pc.anim.fromShelf ? 1 - e : pc.anim.toShelf ? e : 0; }
        else if (!pc.placed && !pc.away) w = 1;
        float k = 1 - Mathf.Pow(.75f, dt * 60f);
        // LẬT = hiệu ứng lật gương: 260ms thu hẹp theo chiều ngang MÀN HÌNH (mx 1→−1) quanh trục dọc qua mảnh, giữ góc/cờ lật cũ; hết hiệu ứng mới nhảy sang góc/cờ mới (tương đương hình học, không giật)
        float mx = 1;
        if (pc.mirT >= 0)
        {
            float mt = (now - pc.mirT) / 260f;
            if (mt >= 1) { pc.mirT = -1; pc.dRot = pc.rot; pc.dFlip = pc.flip ? -1 : 1; }
            else mx = Mathf.Cos(Ease(mt) * Mathf.PI);
        }
        if (pc.mirT < 0) { pc.dRot += (pc.rot - pc.dRot) * k; pc.dFlip += ((pc.flip ? -1 : 1) - pc.dFlip) * k; }
        float ox = 0; if (pc.shakeT > 0) { float t = (now - pc.shakeT) / 500f; if (t < 1) ox = Mathf.Sin(t * 40) * 12 * (1 - t); else pc.shakeT = 0; }
        float offx = 0, offy = 0; if (w > 0) { var o = BbOff(pc, st.def[pc.id]); offx = -o.x * w * mx; offy = -o.y * w; }
        pc.wrap.anchoredPosition = ToUi(pc.x + ox + offx, pc.y + offy);
        pc.wrap.localScale = new Vector3(Mathf.Abs(mx) < .02f ? (mx < 0 ? -.02f : .02f) : mx, 1, 1);
        pc.rt.localEulerAngles = new Vector3(0, 0, -pc.dRot);
        pc.rt.localScale = new Vector3(pc.dFlip == 0 ? .001f : pc.dFlip, 1, 1);
        pc.poly.SetColors(pc.red ? new Color32(0xD5, 0, 0, 255) : st.def[pc.id].color, pc.red ? new Color(1, 0, 0, .8f) : Color.white, pc.red ? 7 : 4);
        // thứ tự vẽ: đã đặt < chưa đặt < đang chọn
        int cat = pc.placed ? 0 : pc == st.sel ? 2 : 1;
        if (cat != pc.cat) { pc.cat = cat; pc.wrap.SetAsLastSibling(); }
    }

    // ── Pháo giấy ────────────────────────────────────────────────────────────
    static readonly Color[] Confetti = { new Color32(0xF4, 0x43, 0x36, 255), new Color32(0xFF, 0xC1, 0x07, 255), new Color32(0x4C, 0xAF, 0x50, 255), new Color32(0x21, 0x96, 0xF3, 255), new Color32(0xE9, 0x1E, 0x63, 255), Color.white };
    void Burst(float x, float y, Color? c, int n)
    {
        if (_fxRoot == null) return;
        for (int i = 0; i < n && _parts.Count < 300; i++)
        {
            float a = UnityEngine.Random.value * 6.283f, v = 3 + UnityEngine.Random.value * 6;
            Image img = _partPool.Count > 0 ? _partPool.Pop() : MakeParticleImage();
            img.gameObject.SetActive(true);
            _parts.Add(new Particle { img = img, x = x, y = y, vx = Mathf.Cos(a) * v, vy = Mathf.Sin(a) * v - 3, c = c ?? Confetti[i % 6], l = 60 + UnityEngine.Random.value * 40, r = 4 + UnityEngine.Random.value * 4 });
        }
    }
    Image MakeParticleImage() { var rt = NewRt("p", _fxRoot); var im = rt.gameObject.AddComponent<Image>(); im.raycastTarget = false; return im; }
    void UpdateParticles(float dt)
    {
        float f = dt * 60f;
        for (int i = _parts.Count - 1; i >= 0; i--)
        {
            var p = _parts[i]; p.l -= f;
            if (p.l <= 0) { p.img.gameObject.SetActive(false); _partPool.Push(p.img); _parts.RemoveAt(i); continue; }
            p.x += p.vx * f; p.y += p.vy * f; p.vy += .25f * f;
            var rt = p.img.rectTransform; rt.sizeDelta = new Vector2(p.r, p.r); rt.anchoredPosition = ToUi(p.x, p.y);
            var c = p.c; c.a = Mathf.Min(1, p.l / 30f); p.img.color = c;
        }
    }
}

/// <summary>Đa giác lồi vẽ bằng uGUI: tô + viền (mỗi cạnh 1 quad, đầu vuông). Điểm theo toạ độ UI (y lên), nhân <c>scale</c>.</summary>
public class TgPoly : MaskableGraphic
{
    Vector2[] _pts = new Vector2[0]; float _scale = 1, _lineW; Color _fill = Color.clear, _line = Color.clear;

    public void Set(Vector2[] pts, float scale, Color fill, Color line, float lineW)
    { _pts = pts; _scale = scale; _fill = fill; _line = line; _lineW = lineW; SetVerticesDirty(); }

    public void SetColors(Color fill, Color line, float lineW)
    { if (fill == _fill && line == _line && Mathf.Approximately(lineW, _lineW)) return; _fill = fill; _line = line; _lineW = lineW; SetVerticesDirty(); }

    protected override void OnPopulateMesh(VertexHelper vh)
    {
        vh.Clear();
        int n = _pts.Length; if (n < 2) return;
        if (_fill.a > 0 && n >= 3)
        {
            for (int i = 0; i < n; i++) vh.AddVert(_pts[i] * _scale, _fill, Vector2.zero);
            for (int i = 1; i < n - 1; i++) vh.AddTriangle(0, i, i + 1);
        }
        if (_lineW > 0 && _line.a > 0)
        {
            float hw = _lineW / 2;
            for (int i = 0; i < n; i++)
            {
                if (n == 2 && i == 1) break;
                Vector2 a = _pts[i] * _scale, b = _pts[(i + 1) % n] * _scale, d = b - a; float len = d.magnitude; if (len < 1e-4f) continue;
                d /= len; Vector2 nrm = new Vector2(-d.y, d.x) * hw; a -= d * hw; b += d * hw;
                int s = vh.currentVertCount;
                vh.AddVert(a + nrm, _line, Vector2.zero); vh.AddVert(b + nrm, _line, Vector2.zero); vh.AddVert(b - nrm, _line, Vector2.zero); vh.AddVert(a - nrm, _line, Vector2.zero);
                vh.AddTriangle(s, s + 1, s + 2); vh.AddTriangle(s, s + 2, s + 3);
            }
        }
    }
}

/// <summary>Chuyển pointer-down của sân (Graphic nhận raycast) cho <see cref="TangramGameController"/>.</summary>
public class TgInput : MonoBehaviour, IPointerDownHandler
{
    [HideInInspector] public TangramGameController target;
    public void OnPointerDown(PointerEventData e) { if (target != null) target.OnPointerDown(e); }
}
