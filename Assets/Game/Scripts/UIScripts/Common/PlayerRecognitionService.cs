using System;
using System.Collections;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using UnityEngine;

/// <summary>
/// Headless (no camera preview, no bounding-box UI) face-recognition hook shared across all
/// mini-games. Each slot (0=left, 1=right) is enabled/cleared independently via
/// FaceRecognitionPlugin's per-slot API, so independent per-player timers (e.g. a game with
/// separate left/right countdowns) can each request recognition without disturbing the other
/// slot's state or paying its align+embed+match cost.
///
/// Usage per game:
///   PlayerRecognitionService.Instance.BeginGameSession("AddNumberGame");  // once, at game start
///   PlayerRecognitionService.Instance.RecognizeSlot(playerIndex, name => { ... });  // at countdown
/// </summary>
public class PlayerRecognitionService : Singleton<PlayerRecognitionService>
{
    int _activeRequests;
    string _currentGameName;
    string _sessionFileName;
    readonly List<LogEntry> _logEntries = new();

    // Last recognition result per slot (0=left, 1=right) this session — LogRound() stamps each
    // round entry with whoever was most recently recognized for that slot, so a per-round result
    // never has to re-run recognition itself to know who answered.
    readonly string[] _lastName = new string[2];
    readonly bool[] _lastRecognized = new bool[2];

    // Mỗi RecognizeSlot() của 1 slot tăng _gen[slot]; request cũ thấy _gen đổi thì tự thoát (không ghi đè kết quả của
    // request mới). _slotActive đếm request còn chạy trên slot đó — chỉ tắt nhận diện native khi về 0, nếu không request
    // cũ kết thúc sẽ tắt nhầm slot mà request mới đang chờ. _requested: slot đã từng được yêu cầu nhận diện trong ván này.
    readonly int[] _gen = new int[2];
    readonly int[] _slotActive = new int[2];
    readonly bool[] _requested = new bool[2];

    // ── Chế độ 1 vs 1 (cá nhân): mỗi bên chỉ có 1 người chơi cả ván ─────────────────────────────
    // Mỗi lần nhận ra 1 người (1 request = 1 phiếu) thì cộng phiếu cho người đó; người đang hiển thị/ghi log (_owner) chỉ
    // đổi khi có người KHÁC có số phiếu NHIỀU HƠN hẳn. Không nhận ra ai → không cộng phiếu, giữ nguyên _owner.
    // Người nhiễu thoáng qua vì vậy không làm đổi tên. Chế độ đội không dùng 2 mảng này.
    readonly Dictionary<string, int>[] _votes = { new Dictionary<string, int>(), new Dictionary<string, int>() };
    readonly string[] _owner = new string[2];

    static bool Individual => GameSessionManager.Instance != null && GameSessionManager.Instance.CurrentGameMode != GameMode.Team;

    /// <summary>Cộng phiếu (nếu nhận ra) rồi trả tên dùng cho slot: người đang giữ chỗ, hoặc <paramref name="fallback"/> khi chưa có ai.</summary>
    string ResolveOwner(int slot, string name, bool recognized, string fallback)
    {
        if (recognized && !string.IsNullOrEmpty(name))
        {
            var votes = _votes[slot];
            votes.TryGetValue(name, out int n);
            votes[name] = ++n;
            string owner = _owner[slot];
            if (owner == null || (name != owner && n > votes[owner])) _owner[slot] = name;
        }
        return _owner[slot] ?? fallback;
    }

    // ── Người chơi do MÁY GỌI TÊN (ControlActivity "Gọi tên vào vị trí") ─────────────────────────
    // ControlActivity gọi tên từng cặp (đội xanh = slot 0, đội đỏ = slot 1) rồi gửi cho Unity TRƯỚC khi nạp game. Slot nào có tên ở
    // đây thì KHÔNG nhận diện mặt nữa: RecognizeSlot() lấy luôn tên đã gọi (coi như nhận ra, độ tin cậy 1). Tên = khoá (tên thật).
    // static: sống qua các scene/ván; ControlActivity gửi lại (hoặc xoá) trước MỖI lần Start. Chỉ áp ở chế độ cá nhân (1 vs 1).
    static readonly string[] _preset = new string[2];

    [Serializable] class PresetDto { public string left; public string right; public string solo; public bool test; public string cls; }

    // Lớp của 2 bạn đã chọn ở ControlActivity (chế độ TEST) — ghi vào mỗi dòng log round; rỗng = không biết.
    static string _presetClass = "";

    // Chế độ TEST của ControlActivity: KHÔNG nhận diện mặt; slot không có tên dùng tên mặc định.
    static bool _testMode;

    /// <summary>Chế độ TEST chỉ chọn 1 đội: 0 = chỉ đội Xanh (left máy chiếu) chơi, 1 = chỉ đội Đỏ, -1 = cả hai. Game hỗ trợ (vd TongHopToan2) đọc để tắt bên kia.</summary>
    public static int SoloSide { get; private set; } = -1;

    /// <summary>json = {"left":"Tên thật","right":"Tên thật"}; thiếu/rỗng = slot đó quay về nhận diện mặt. null/rỗng = xoá cả hai.</summary>
    public static void SetPresetFromJson(string json)
    {
        _preset[0] = _preset[1] = null;
        SoloSide = -1;
        _testMode = false;
        _presetClass = "";
        if (!string.IsNullOrWhiteSpace(json))
        {
            try
            {
                var d = JsonUtility.FromJson<PresetDto>(json);
                if (d != null)
                {
                    _preset[0] = string.IsNullOrWhiteSpace(d.left) ? null : d.left.Trim();
                    _preset[1] = string.IsNullOrWhiteSpace(d.right) ? null : d.right.Trim();
                    SoloSide = d.solo == "left" ? 0 : d.solo == "right" ? 1 : -1;
                    _testMode = d.test;
                    _presetClass = d.cls ?? "";
                }
            }
            catch (Exception e) { Debug.LogWarning("[PlayerRecognitionService] preset JSON lỗi: " + e.Message); }
        }
        Debug.Log($"[PlayerRecognitionService] Người chơi đã gọi tên: xanh='{_preset[0]}' đỏ='{_preset[1]}'");
    }

    /// <summary>Tên đã gọi cho slot (null = không có). Áp ở cả chế độ cá nhân lẫn đội: máy chỉ gọi 1 bạn mỗi bên.</summary>
    static string PresetFor(int slot) => slot >= 0 && slot < 2 ? _preset[slot] : null;

    IEnumerator PresetRoutine(int slot, string name, Action<string> onDone, bool recognized = true)
    {
        _requested[slot] = true;
        int myGen = ++_gen[slot];
        yield return null; // giữ cùng nhịp bất đồng bộ như nhận diện thật: nơi gọi gán xong onDone/biến rồi mới nhận kết quả
        if (_gen[slot] != myGen) yield break; // có request/ván mới thay thế
        ApplyRecognition(slot, name, recognized, 0f, recognized ? 1f : 0f, onDone);
    }

    /// <summary>Tên mặc định khi không nhận ra ai ở slot (cùng quy ước với nhánh timeout): mọi chế độ đều Blue_1 / Red_1.</summary>
    static string DefaultName(int slot) => slot == 0 ? "Blue_1" : "Red_1";

    void SetSessionName(int slot, string name)
    {
        if (GameSessionManager.Instance != null && GameSessionManager.Instance.Players.Count > slot)
            GameSessionManager.Instance.Players[slot].PlayerName = name;
    }

    // Scene đang chạy lúc BeginGameSession — GameControlBridge chỉ đẩy realtime dự phòng khi còn ở đúng scene này
    // (sang scene khác = ván cũ đã hết, không đẩy số liệu cũ đè lên ván mới).
    int _sessionSceneHandle = -1;

    /// <summary>true = đang trong ván (scene hiện tại chính là scene đã gọi BeginGameSession).</summary>
    public bool IsSessionSceneActive =>
        _sessionFileName != null && UnityEngine.SceneManagement.SceneManager.GetActiveScene().handle == _sessionSceneHandle;

    /// <summary>Call once when a mini-game session starts, before any RecognizeSlot calls.</summary>
    public void BeginGameSession(string gameName)
    {
        _sessionSceneHandle = UnityEngine.SceneManagement.SceneManager.GetActiveScene().handle;
        _currentGameName = gameName;
        // Nhận diện chỉ trong LỚP đang chọn (ControlActivity/Quản lý lớp ghi active_class.txt): nạp lại DB + lớp mỗi đầu ván.
        FaceRecognitionPlugin.Instance?.ReloadDatabase();
        _logEntries.Clear();
        _lastName[0] = _lastName[1] = null;
        _lastRecognized[0] = _lastRecognized[1] = false;
        _requested[0] = _requested[1] = false;
        GameSessionManager.Instance?.ApplyPlayModeFromSettings();
        for (int s = 0; s < 2; s++) { _votes[s].Clear(); _owner[s] = null; }
        // Huỷ mọi request/dò muộn còn sót từ ván trước, và bỏ tên người chơi ván trước còn nằm trong
        // GameSessionManager (singleton sống qua các scene) — nếu không HUD/ControlActivity hiện tên cũ
        // cho tới khi nhận diện xong.
        _gen[0]++; _gen[1]++;
        for (int s = 0; s < 2; s++) SetSessionName(s, PresetFor(s) ?? DefaultName(s));
        // File này tự được SheetsSyncManager gửi nguyên văn lên Drive (mỗi phiên 1 file, cùng tên).
        _sessionFileName = $"{DateTime.Now:yyyy-MM-dd_HHmmss}_{gameName}.json";
        AddLinkEntries();
    }

    // ── Thời gian thật khi đồng hồ máy sai (K02 không có pin giữ giờ: mất mạng thì mở máy ra ngày mặc định) ──
    // Mỗi dòng log mang `boot` (mã lần mở app) + `mono` (giây từ lúc mở app, không nhảy theo đồng hồ). Có "anchor" (giờ server nhận
    // được lúc upload) thì giờ thật = anchor + chênh mono. Không có anchor: dòng "link" đầu file cho biết file gần nhất trước nó + số thứ tự `seq`.
    static readonly string _bootId = Guid.NewGuid().ToString("N").Substring(0, 8);
    static long _anchorServerMs;
    static float _anchorMono;
    int _seq;
    static string StatePath => Path.Combine(SharedStorage.LogsDir, "seq.txt");   // seq|file|giờ dòng cuối|boot (nằm cạnh log, sống qua cài lại app)

    LogEntry Special(string type) => new LogEntry
    {
        time = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss"), game = _currentGameName ?? "Unknown", eventType = type,
        slot = "", name = "", questionId = "", question = "", answer = "", correctAnswer = "", shown = "",
        round = -1, answerTimeSec = -1f, recognizeElapsedSec = -1f, recognizeConfidence = -1f, pickSlot = -1, correctSlot = -1, realSec = -1f,
        className = _presetClass, seq = _seq,
    };

    void AddLinkEntries()
    {
        string prevFile = "", prevTime = "", prevBoot = "";
        int prevSeq = 0;
        try
        {
            if (File.Exists(StatePath))
            {
                var a = File.ReadAllText(StatePath).Split('|');
                if (a.Length >= 4) { int.TryParse(a[0], out prevSeq); prevFile = a[1]; prevTime = a[2]; prevBoot = a[3]; }
            }
        }
        catch { }
        _seq = prevSeq + 1;
        bool trusted = !(DateTime.TryParseExact(prevTime, "yyyy-MM-dd HH:mm:ss", CultureInfo.InvariantCulture, DateTimeStyles.None, out var pt) && DateTime.Now < pt);
        var link = Special("link");
        link.prevFile = prevFile; link.prevSeq = prevSeq; link.prevTime = prevTime; link.prevBoot = prevBoot; link.clockTrusted = trusted;
        _logEntries.Add(link);
        if (_anchorServerMs > 0) AddAnchorEntry();
        SaveState();
    }

    void AddAnchorEntry()
    {
        var a = Special("anchor");
        a.serverMs = _anchorServerMs; a.mono = _anchorMono;
        _logEntries.Add(a);
    }

    void SaveState()
    {
        try { File.WriteAllText(StatePath, $"{_seq}|{_sessionFileName}|{DateTime.Now:yyyy-MM-dd HH:mm:ss}|{_bootId}"); } catch { }
    }

    /// <summary>SheetsSyncManager gọi khi script Drive trả giờ server (ms UTC) sau 1 lần upload thành công: ghi dòng "anchor" 1 lần mỗi lần mở app.</summary>
    public void SetAnchor(long serverMs)
    {
        if (_anchorServerMs > 0 || serverMs <= 0) return;
        _anchorServerMs = serverMs;
        _anchorMono = Time.realtimeSinceStartup;
        if (_sessionFileName == null) return;
        AddAnchorEntry();
        WriteLogNow();
    }

    /// <summary>
    /// Recognizes one slot (0 = left, 1 = right). Updates GameSessionManager.Players[slot].PlayerName,
    /// appends a realtime log entry, then invokes onDone with the resolved name (never null — falls
    /// back to the configured default name on timeout). Safe to call for both slots on independent
    /// timers — recognition only actually stops once every in-flight request has finished.
    /// </summary>
    public void RecognizeSlot(int slot, Action<string> onDone = null)
    {
        string preset = PresetFor(slot);
        if (!string.IsNullOrEmpty(preset)) { StartCoroutine(PresetRoutine(slot, preset, onDone)); return; } // máy đã gọi tên: bỏ nhận diện mặt
        if (_testMode) { StartCoroutine(PresetRoutine(slot, DefaultName(slot), onDone, false)); return; }
        StartCoroutine(RecognizeSlotRoutine(slot, onDone));
    }

    IEnumerator RecognizeSlotRoutine(int slot, Action<string> onDone)
    {
        var plugin = FaceRecognitionPlugin.Instance;

        // Singleton<T> can create the GameObject this frame, but Start() (which actually runs
        // UnityFaceBridge.initialize() and flips IsInitialized) isn't guaranteed to have run yet
        // — happens the first time ANY game touches .Instance before FRTest ever has. Calling
        // ClearRoundVotes()/SetSlotRecognitionEnabled() while still uninitialized silently
        // no-ops with no retry, permanently losing that round's recognition. Wait briefly for it
        // instead of assuming it's already ready.
        if (plugin != null && !plugin.IsInitialized)
        {
            float waitStart = Time.time;
            while (!plugin.IsInitialized && Time.time - waitStart < 3f)
                yield return null;
        }

        // First request in this window: a full clear (both slots) is safe since nobody else is
        // active — guarantees no stale lock from an earlier cycle can leak into either slot
        // later. A request joining an already-active window only clears its OWN slot, leaving
        // the other slot's in-flight/locked state untouched. Either way, only THIS slot gets
        // enabled — the other slot's align+embed+match cost is never paid unless something is
        // actually waiting on it too.
        if (_activeRequests == 0) plugin?.ClearRoundVotes();
        else                      plugin?.ClearSlotVote(slot);
        plugin?.SetSlotRecognitionEnabled(slot, true);
        _activeRequests++;
        _slotActive[slot]++;
        int myGen = ++_gen[slot];
        // Từ lúc này tới khi có kết quả, "ai đang đứng ở slot" là CHƯA BIẾT: không để LogRound() gán câu trả lời
        // cho người của round trước (trước đây câu trả lời đến trước kết quả nhận diện bị ghi nhầm sang bạn cũ).
        _requested[slot] = true;
        _lastName[slot] = null;
        _lastRecognized[slot] = false;

        float timeout   = plugin != null ? plugin.GetTimeoutSec() : 4f;
        float startTime  = Time.time;
        float t          = 0f;
        string result    = null;
        float confidence = -1f;

        // Frame đầu tiên nhận được người → hiện tên NGAY (tạm); sau đó native bỏ phiếu, đủ phiếu thì KHOÁ
        // (có thể ra người khác → hiện lại tên đúng) và kết thúc sớm. Hết timeout mà chưa khoá thì dùng
        // người nhận được đầu tiên; không nhận được ai → khoá tên mặc định.
        string shown = null;
        while (t < timeout && _gen[slot] == myGen)
        {
            var (left, right, leftSim, rightSim, leftLocked, rightLocked) =
                plugin != null ? plugin.GetConfirmedLocked() : (null, null, -1f, -1f, false, false);
            string candidate = slot == 0 ? left : right;
            float  sim       = slot == 0 ? leftSim : rightSim;
            bool   isLocked  = slot == 0 ? leftLocked : rightLocked;
            if (candidate != null)
            {
                if (isLocked) { result = candidate; confidence = sim; break; }
                if (shown == null) { shown = candidate; confidence = sim; ShowTentative(slot, shown, onDone); }
            }
            yield return null;
            t += Time.deltaTime;
        }
        if (result == null) result = shown;   // chưa khoá: giữ người đầu tiên

        // _gen đổi = có RecognizeSlot() mới cho cùng slot (hoặc ván mới) thay thế request này → không ghi đè kết quả của nó.
        if (_gen[slot] == myGen)
        {
            bool recognized = result != null;
            if (!recognized) result = DefaultName(slot);
            ApplyRecognition(slot, result, recognized, Time.time - startTime, confidence, onDone);
        }

        // Chỉ tắt slot khi không còn request nào khác đang chờ nó (request mới cùng slot có thể đã thay thế request này);
        // slot còn lại có request riêng vẫn chạy bình thường.
        _slotActive[slot]--;
        if (_slotActive[slot] <= 0) { _slotActive[slot] = 0; plugin?.SetSlotRecognitionEnabled(slot, false); }
        _activeRequests--;
        if (_activeRequests < 0) _activeRequests = 0;
    }

    /// <summary>Hiện tên tạm của frame đầu tiên nhận được người (HUD/session) — chưa cộng phiếu 1 vs 1, chưa ghi log
    /// (ApplyRecognition làm khi kết thúc request). 1 vs 1: người đang giữ chỗ vẫn được ưu tiên hiển thị.</summary>
    void ShowTentative(int slot, string name, Action<string> onDone)
    {
        if (Individual && _owner[slot] != null) name = _owner[slot];
        SetSessionName(slot, name);
        _lastName[slot] = name;
        _lastRecognized[slot] = true;
        onDone?.Invoke(name);
    }

    void ApplyRecognition(int slot, string name, bool recognized, float elapsed, float confidence, Action<string> onDone)
    {
        // 1 vs 1: log "recognition" giữ tên nhận được thô; tên dùng cho HUD/ControlActivity/log round là người đang giữ chỗ.
        string detected = name;
        if (Individual) name = ResolveOwner(slot, name, recognized, name);
        SetSessionName(slot, name);
        _lastName[slot] = name;
        _lastRecognized[slot] = recognized;
        AppendRecognitionLog(slot, detected, recognized, elapsed, confidence, Individual ? name : "");
        onDone?.Invoke(name);
    }

    // ── Realtime log — rewritten to disk after every single event, not batched ─────────────────
    // Two event kinds share one file/list so each game ends up with ONE full log: "recognition"
    // entries (who was detected, how long it took) and "round" entries (question/answer/correct,
    // stamped with whoever was most recently recognized for that slot at LogRound() time).

    void AppendRecognitionLog(int slot, string name, bool recognized, float elapsedSec, float confidence, string owner = "")
    {
        float roundedElapsed = (float)Math.Round(elapsedSec, 2);
        // Làm tròn 3 chữ số (không phải 2 như thời gian) — cosine sim đủ nhạy để cần độ chính
        // xác cao hơn khi so sánh các lần nhận diện gần ngưỡng match.
        float roundedConfidence = confidence >= 0f ? (float)Math.Round(confidence, 3) : -1f;
        _logEntries.Add(new LogEntry
        {
            time                = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss"),
            game                = _currentGameName ?? "Unknown",
            slot                = slot == 0 ? "left" : "right",
            eventType           = "recognition",
            name                = name,
            owner               = owner,
            recognized          = recognized,
            recognizeElapsedSec = roundedElapsed,
            recognizeConfidence = roundedConfidence, // -1 = không nhận diện được (dùng tên mặc định)
            round               = -1,
            question            = "",
            answer              = "",
            correct             = false,
            answerTimeSec       = -1f,
        });
        WriteLogNow();
    }

    /// <summary>
    /// Call after a round/question is answered (correct or not) to log the full gameplay result —
    /// question text, given answer, correct/wrong, and time taken — merged with whoever was last
    /// recognized for that slot. Safe to call even if RecognizeSlot was never called for this slot
    /// (falls back to the current GameSessionManager display name).
    /// Trả về tên đã gán cho round (cùng tên ghi vào log local). `pushSheets`, `topic`: GIỮ CHỮ KÝ cho nơi gọi cũ,
    /// không còn tác dụng — log lên Drive đi theo nguyên file phiên (SheetsSyncManager), không đẩy từng dòng.
    /// </summary>
    public string LogRound(int slot, int round, string question, string answer, bool correct, float answerTimeSec, string correctAnswer = "", string questionId = "", bool pushSheets = true, string topic = "", string shown = "", int pickSlot = -1, int correctSlot = -1, float realSec = -1f)
    {
        string name = (slot == 0 || slot == 1) ? _lastName[slot] : null;
        // 1 vs 1: cả ván chỉ có 1 người mỗi bên → mọi round ghi tên người đang giữ chỗ, kể cả round không nhận ra ai.
        if (Individual && (slot == 0 || slot == 1) && _owner[slot] != null) name = _owner[slot];
        bool recognized = (slot == 0 || slot == 1) && _lastRecognized[slot];
        if (string.IsNullOrEmpty(name))
        {
            var session = GameSessionManager.Instance;
            // Slot đã yêu cầu nhận diện mà chưa có kết quả: tên trong session là của người round trước → dùng tên mặc định.
            bool pending = (slot == 0 || slot == 1) && _requested[slot];
            if (!pending && session != null && session.Players.Count > slot && !string.IsNullOrEmpty(session.Players[slot].PlayerName))
                name = session.Players[slot].PlayerName;
            else
                name = DefaultName(slot);
        }

        _logEntries.Add(new LogEntry
        {
            time                = DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss"),
            game                = _currentGameName ?? "Unknown",
            slot                = slot == 0 ? "left" : "right",
            eventType           = "round",
            name                = name,
            recognized          = recognized,
            recognizeElapsedSec = -1f,
            recognizeConfidence = -1f,
            round               = round,
            questionId          = questionId ?? "",
            question            = question ?? "",
            answer              = answer ?? "",
            correctAnswer       = correctAnswer ?? "",
            correct             = correct,
            answerTimeSec       = (float)Math.Round(answerTimeSec, 2),
            className           = _presetClass,
            shown               = shown ?? "",
            pickSlot            = pickSlot,
            correctSlot         = correctSlot,
            realSec             = realSec < 0f ? -1f : (float)Math.Round(realSec, 2),
        });
        WriteLogNow();
        // Đẩy từng round sang ControlActivity (tính điểm 50 round gần nhất + lịch sử chi tiết từng câu).
        GameControlBridge.Instance?.PushRound(name, recognized, _currentGameName ?? "Unknown", slot == 0 ? "left" : "right",
            round, questionId ?? "", question ?? "", answer ?? "", correctAnswer ?? "", correct, (float)Math.Round(answerTimeSec, 2));
        // Lên Drive: SheetsSyncManager gửi nguyên file log vừa ghi ở trên (WriteLogNow), không đẩy từng dòng nữa.
        return name;
    }

    /// <summary>Ghi 1 dòng cấu hình đầu ván (eventType "config"): `baseSec` = thời gian cơ bản mỗi câu lúc bắt đầu chơi.
    /// Báo cáo nhân với hệ số thời gian của từng câu để ra giới hạn, không phải đoán.</summary>
    public void LogConfig(float baseSec)
    {
        var c = Special("config");
        c.baseSec = baseSec;
        _logEntries.Add(c);
        WriteLogNow();
    }

    /// <summary>Điểm/số liệu gộp theo TỪNG người chơi thật (tên nhận diện được) trong 1 bên
    /// (slot) — dùng cho bảng "điểm cá nhân trong đội" ở ScoreScene, khác với
    /// ScoreManager.ScoreLeft/Right vốn chỉ gộp theo BÊN (có thể nhiều bạn thay phiên nhau chơi
    /// cùng 1 bên qua các round khác nhau).</summary>
    [Serializable]
    public struct PlayerRoundStat
    {
        public string name;
        public int    answered;
        public int    correct;
        public float  totalAnswerTimeSec;
        public float  totalCorrectAnswerTimeSec;

        public float AvgAnswerTimeSec => answered > 0 ? totalAnswerTimeSec / answered : 0f;
        public float AvgCorrectAnswerTimeSec => correct > 0 ? totalCorrectAnswerTimeSec / correct : 0f;
    }

    /// <summary>Gộp mọi entry "round" của 1 slot (0=trái, 1=phải) theo tên người chơi thật, sort
    /// điểm (số câu đúng) giảm dần — khớp đúng cách ScoreManager.AddPoint() cộng điểm (1 điểm/
    /// câu đúng), nên correct count của từng người CỘNG LẠI đúng bằng tổng điểm của cả bên.</summary>
    public List<PlayerRoundStat> GetPlayerStats(int slot)
    {
        string slotTag = slot == 0 ? "left" : "right";
        var map = new Dictionary<string, PlayerRoundStat>();
        foreach (var e in _logEntries)
        {
            if (e.eventType != "round" || e.slot != slotTag) continue;
            string name = string.IsNullOrEmpty(e.name) ? "?" : e.name;
            if (!map.TryGetValue(name, out var stat)) stat = new PlayerRoundStat { name = name };
            float t = Mathf.Max(0f, e.answerTimeSec);
            stat.answered++;
            stat.totalAnswerTimeSec += t;
            if (e.correct) { stat.correct++; stat.totalCorrectAnswerTimeSec += t; }
            map[name] = stat;
        }
        // Người đã được NHẬN DIỆN ở bên này nhưng chưa có round nào (vừa vào chơi, hoặc chưa trả lời kịp/chưa đúng câu nào)
        // vẫn phải hiện tên (0/0) — trước đây chỉ liệt kê người có round nên panel live báo "chưa nhận diện được ai".
        foreach (var e in _logEntries)
        {
            if (e.eventType != "recognition" || e.slot != slotTag || !e.recognized || string.IsNullOrEmpty(e.name)) continue;
            if (Individual && e.name != _owner[slot]) continue; // 1 vs 1: người nhiễu không phải người chơi
            if (!map.ContainsKey(e.name)) map[e.name] = new PlayerRoundStat { name = e.name };
        }
        var list = new List<PlayerRoundStat>(map.Values);
        list.Sort((a, b) => b.correct != a.correct ? b.correct.CompareTo(a.correct) : b.answered.CompareTo(a.answered));
        return list;
    }

    void WriteLogNow()
    {
        if (string.IsNullOrEmpty(_sessionFileName)) return;
        string json = JsonUtility.ToJson(new LogWrapper { entries = _logEntries }, prettyPrint: true);

        // Lịch sử chơi lưu ở /sdcard/EduXplore/GameLogs (sống qua lần cài lại app).
        WriteFile(Path.Combine(SharedStorage.LogsDir, _sessionFileName), json);
        SaveState();
    }

    static void WriteFile(string path, string json)
    {
        try   { File.WriteAllText(path, json); }
        catch (Exception e) { Debug.LogWarning($"[PlayerRecognitionService] Write failed ({path}): {e.Message}"); }
    }

    [Serializable] class LogWrapper { public List<LogEntry> entries; }

    [Serializable]
    class LogEntry
    {
        public string time;
        public string game;
        public string slot;                // "left" / "right"
        public string eventType;           // "recognition" or "round"
        public string name;
        public string owner;               // chỉ 1 vs 1: người đang giữ chỗ sau lần nhận diện này (rỗng ở chế độ đội)
        public bool   recognized;
        public float  recognizeElapsedSec; // -1 for "round" entries
        public float  recognizeConfidence; // cosine sim 0..1; -1 for "round" entries or no match
        public int    round;               // -1 for "recognition" entries
        public string questionId;          // id câu hỏi (rỗng nếu game không có QuestionData)
        public string question;
        public string answer;
        public string correctAnswer;       // đáp án đúng (rỗng nếu game chưa cung cấp)
        public bool   correct;
        public float  answerTimeSec;       // -1 for "recognition" entries
        public string className;           // lớp (chỉ khi chọn người chơi ở ControlActivity), rỗng = không biết
        public string shown;               // đáp án đúng thứ tự hiện trên sàn (trái→phải), ngăn bởi '|' — cho phiếu báo cáo từng câu
        public int    pickSlot;            // ô bé chạm (chỉ số trong `shown`), -1 = không trả lời
        public int    correctSlot;         // ô đáp án đúng (chỉ số trong `shown`)
        public float  realSec;             // thời gian THẬT từ lúc đáp án sáng (đọc đề xong) tới lúc chạm; -1 = không có (log cũ). Có thể > giới hạn vì lúc phát lại đề đồng hồ đứng
        public float  baseSec;             // chỉ dòng "config": thời gian cơ bản mỗi câu
        public string boot = _bootId;      // mã lần mở app (mọi dòng)
        public float  mono = Time.realtimeSinceStartup;   // giây từ lúc mở app, không nhảy theo đồng hồ máy (mọi dòng)
        public int    seq;                 // số thứ tự file log (tăng dần, lưu cạnh log)
        public long   serverMs;            // chỉ dòng "anchor": giờ server (ms UTC) lúc nhận ở `mono`
        public string prevFile, prevTime, prevBoot;   // chỉ dòng "link": file log gần nhất trước file này
        public int    prevSeq;
        public bool   clockTrusted;        // chỉ dòng "link": đồng hồ máy không lùi so với dòng cuối của file trước
    }
}
