using UnityEngine;
using UnityEngine.UI;

/// <summary>
/// Cầu nối 2 chiều giữa ControlActivity (Java, display 0 — nút Pause/Stop) và game đang
/// chạy trong Unity (display máy chiếu) — CÙNG process, khác Activity/task/display.
///
/// Chiều vào (Java → C#): ControlActivity gọi UnityPlayer.UnitySendMessage("GameControlBridge",
/// "OnPauseRequested"/"OnResumeRequested", "") qua reflection (tránh phụ thuộc biên dịch,
/// giống LidarUsbBridge.java) — GameObject PHẢI tên đúng "GameControlBridge".
///
/// Chiều ra (C# → Java): PushReport() gọi AndroidJavaClass("com.eduxplore.control.ControlActivity")
/// .CallStatic("UpdateReport", ...) — AndroidJavaClass luôn resolve qua reflection lúc chạy,
/// không có vấn đề phụ thuộc biên dịch chiều nào (khác UnitySendMessage ở trên, đây là C#
/// gọi Java, không phải Java gọi C#).
///
/// Singleton&lt;T&gt; (cùng pattern LidarTouchBridge) — RuntimeInitializeOnLoadMethod warm-up
/// để đảm bảo GameObject tồn tại TRƯỚC khi ControlActivity có thể gửi lệnh (nút Pause chỉ
/// bấm được sau khi UnityPlayerActivity đã khởi động, nhưng cứ warm-up sớm cho chắc, khớp
/// pattern đã dùng cho LidarTouchBridge).
/// </summary>
public class GameControlBridge : Singleton<GameControlBridge>
{
    private const string ControlActivityClass = "com.eduxplore.control.ControlActivity";

    [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
    static void WarmUp() => _ = Instance;

    protected override void OnCreated()
    {
        gameObject.name = "GameControlBridge";
        Debug.Log("[GameControlBridge] OnCreated — singleton sống, DontDestroyOnLoad.");

        // Tạo sẵn blank overlay ngay từ lúc khởi động (ẩn), thay vì tạo MỚI lúc bấm Stop —
        // nguyên nhân treo máy thật đã xác nhận qua log Dev Build trên K02: main thread Unity
        // ngừng tick HẲN ngay sau khi OnStopRequested() chạy xong dòng log cuối cùng — đúng lúc
        // CreateBlankOverlay() lần đầu dựng 1 Canvas hoàn toàn mới trên display phụ (kiến trúc
        // 2-display tuỳ biến của K02). Dựng sẵn lúc app còn đang ổn định (ngay sau khi warm-up),
        // Stop chỉ cần SetActive(true) trên object đã có sẵn — rẻ, không tạo GameObject/Canvas/
        // load Sprite mới giữa lúc đang xử lý sự kiện Stop.
        _blankOverlay = CreateBlankOverlay();
        _blankOverlay.gameObject.SetActive(false);
        Debug.Log("[GameControlBridge] Blank overlay đã tạo sẵn (ẩn) lúc khởi động.");
        if (ControlBridge.PendingLiveCalib) SetLiveCalib(true); // ControlActivity mở Unity chỉ để calib trực tiếp
    }

    // ── Calib trực tiếp: máy chiếu nền trắng + vòng tròn đỏ tại điểm chạm (LidarTouchBridge vẽ), chỉnh lidar_config.json
    // ở tab Cài đặt của ControlActivity rồi ÁP DỤNG (LidarTouchBridge.OnConfigChanged) là thấy đổi ngay. ──
    Canvas _liveCalibCanvas;

    /// <summary>Gọi từ ControlActivity: payload "1" = bật, "0" = tắt (về màn chờ như Stop).</summary>
    public void OnLiveCalibRequested(string payload) => SetLiveCalib(payload == "1");

    void SetLiveCalib(bool on)
    {
        var lidar = LidarTouchBridge.Instance;
        if (on)
        {
            if (_liveCalibCanvas == null) _liveCalibCanvas = CreateLiveCalibCanvas();
            _liveCalibCanvas.gameObject.SetActive(true);
            ShowBlankOverlay(false);
            lidar.LiveCalibMode = true;
            lidar.SetTouchEnabled(true, force: true);
        }
        else
        {
            if (_liveCalibCanvas != null) _liveCalibCanvas.gameObject.SetActive(false);
            lidar.LiveCalibMode = false;
            lidar.SetTouchEnabled(false);
            ShowBlankOverlay(true); // quay về màn chờ giống sau Stop
        }
        Debug.Log($"[GameControlBridge] Calib trực tiếp {(on ? "BẬT" : "TẮT")}");
    }

    static Canvas CreateLiveCalibCanvas()
    {
        var go = new GameObject("[GameControlBridge_LiveCalib]");
        Object.DontDestroyOnLoad(go);
        var canvas = go.AddComponent<Canvas>();
        canvas.renderMode = RenderMode.ScreenSpaceOverlay;
        canvas.sortingOrder = 32000; // dưới vòng tròn chạm (32760) và blank overlay (32767), đè mọi UI scene
        var bgGo = new GameObject("White");
        bgGo.transform.SetParent(go.transform, false);
        var rt = bgGo.AddComponent<RectTransform>();
        rt.anchorMin = Vector2.zero; rt.anchorMax = Vector2.one;
        rt.offsetMin = rt.offsetMax = Vector2.zero;
        var img = bgGo.AddComponent<Image>();
        img.color = Color.white;
        img.raycastTarget = true; // chặn UI bên dưới
        return canvas;
    }

    // ── DEBUG: heartbeat — bằng chứng trực tiếp main thread Unity còn chạy hay không (log
    // mỗi ~2s từ 1 object DontDestroyOnLoad, sống xuyên suốt mọi scene). Nếu log này NGỪNG xuất
    // hiện trong lúc app "treo" (màn chiếu đứng hình, ControlActivity gửi lệnh không phản hồi)
    // → xác nhận main thread Unity thực sự bị block/deadlock, không phải lỗi hiển thị/display.
    // Xoá khối DEBUG này sau khi tìm ra nguyên nhân treo (xem CLAUDE.md/phiên debug "Chơi lại").
    float _lastHeartbeatLog;
    float _lastFallbackPush;
    void Update()
    {
        PushLiveFallback();
        if (Time.unscaledTime - _lastHeartbeatLog < 2f) return;
        _lastHeartbeatLog = Time.unscaledTime;
        Debug.Log($"[GameControlBridge][HEARTBEAT] t={Time.unscaledTime:F1} scene={UnityEngine.SceneManagement.SceneManager.GetActiveScene().name} frame={Time.frameCount}");
    }

    /// <summary>Realtime cho MỌI game: MiniGameControllerBase/TestTongHop tự đẩy report mỗi giây, còn các game có controller
    /// riêng (AddNumber, SubNumber, ChuCai, SoDem...) trước đây không đẩy gì trong lúc chơi nên panel live đứng ở "0 – 0,
    /// chưa nhận diện được ai" tới hết ván. Ở đây đẩy dự phòng (theo unscaledTime, không phụ thuộc controller/timeScale):
    /// tên bên trái/phải + điểm mỗi bên = tổng số câu đúng của các bạn ở bên đó (1 điểm/câu đúng — khớp ScoreManager) + breakdown.</summary>
    void PushLiveFallback()
    {
        if (Time.unscaledTime - _lastFallbackPush < 1f) return;
        _lastFallbackPush = Time.unscaledTime;
        if (MiniGameControllerBase.Current != null || TestTongHopController.Current != null) return; // đã tự đẩy
        var rec = PlayerRecognitionService.Instance;
        var session = GameSessionManager.Instance;
        if (rec == null || session == null || !rec.IsSessionSceneActive) return;

        var left = rec.GetPlayerStats(0);
        var right = rec.GetPlayerStats(1);
        int leftScore = 0, rightScore = 0;
        foreach (var s in left) leftScore += s.correct;
        foreach (var s in right) rightScore += s.correct;
        PushReport(0, session.GetDisplayName1(), leftScore, session.GetDisplayName2(), rightScore);
        PushPlayerBreakdown(left, right);
    }

    /// <summary>Gọi từ ControlActivity (UnitySendMessage) khi bấm Pause. Dừng timer/logic
    /// của minigame đang chạy (nếu có) VÀ tắt Lidar touch cùng lúc — 2 việc luôn đi đôi vì
    /// nguồn touch duy nhất trên thiết bị là Lidar (xem LidarTouchBridge).</summary>
    public void OnPauseRequested(string unused)
    {
        MiniGameControllerBase.Current?.Pause();
        // TestTongHopController (game chính, engine TongHopGame) có FSM/state hoàn toàn
        // riêng, KHÔNG kế thừa MiniGameControllerBase — phải gọi thêm nhánh này, nếu không
        // Pause/report luôn no-op với game chính (đã xác nhận qua test thực tế).
        TestTongHopController.Current?.Pause();
        // Pause CHUNG cho mọi game: nhiều scene (SoDem, ChuCai, ListenSelect, Numbers, PlanetOrder,
        // PlanetAlphabet, SaveTheAstronaut, LaneDash, SolarSystem, AddNumber...) không có controller
        // nào ở trên nên nút Pause trước đây là no-op. timeScale=0 đóng băng timer/coroutine/animation
        // theo deltaTime của mọi game; touch đã tắt riêng ở dưới.
        Time.timeScale = 0f;
        LidarTouchBridge.Instance.SetTouchEnabled(false);
        MusicManager.Instance?.PauseBgm();
        FreezeAudio(true);
        TutorialPlayer.SetPaused(true);
        Debug.Log("[GameControlBridge] OnPauseRequested");
    }

    public void OnResumeRequested(string unused)
    {
        MiniGameControllerBase.Current?.Resume();
        TestTongHopController.Current?.Resume();
        FreezeAudio(false);
        TutorialPlayer.SetPaused(false);
        // Đang chạy tutorial thì game phía sau vẫn phải đứng (TutorialPlayer tự trả timeScale khi kết thúc).
        Time.timeScale = TutorialPlayer.Current != null ? 0f : 1f;
        LidarTouchBridge.Instance.SetTouchEnabled(true);
        MusicManager.Instance?.ResumeBgm();
        Debug.Log("[GameControlBridge] OnResumeRequested");
    }

    /// <summary>Gọi từ ControlActivity khi cô bấm "VÀO CHƠI" (nút chỉ hiện lúc màn hướng dẫn đang lặp — xem
    /// PushTutorialRunning): dừng hướng dẫn, vào game ("Start in 3,2,1").</summary>
    public void OnStartPlayRequested(string unused)
    {
        Debug.Log("[GameControlBridge] OnStartPlayRequested");
        GenericSumTutorial.RequestStart();
        TutorialPlayer.RequestStart();
        TuyenSinhController.RequestStart();
    }

    /// <summary>Gọi từ ControlActivity khi bấm Stop — KHÔNG destroy/finish UnityPlayerActivity
    /// (khác finishUnityTask() cũ). Unity tự kill() cả process (dùng chung với ControlActivity)
    /// khi Activity của nó bị destroy — hành vi engine, không sửa được từ code app (xem lịch sử
    /// bug "Stop thoát cả app"). Né hẳn vấn đề bằng cách giữ UnityPlayerActivity SỐNG NGUYÊN,
    /// chỉ dừng game + che đen display — giống hệt việc bấm Home để app chạy nền, chỉ khác là
    /// phải tự làm thủ công vì 2 display riêng biệt không có 1 cử chỉ Home áp dụng đúng cho
    /// riêng display máy chiếu.</summary>
    public void OnStopRequested(string unused)
    {
        // Chốt số liệu cuối (report đang throttle 1s) để màn Tổng kết không lệch round cuối.
        MiniGameControllerBase.Current?.ForcePushReport();
        TestTongHopController.Current?.ForcePushReport();
        MiniGameControllerBase.Current?.Pause();
        TestTongHopController.Current?.Pause();
        LidarTouchBridge.Instance.SetTouchEnabled(false);
        MusicManager.Instance?.PauseBgm();
        // Stop = dừng TOÀN BỘ như Pause (chỉ khác là không chơi tiếp được): đóng băng game + tắt mọi âm thanh rồi che màn chiếu.
        // Trước đây Stop không đặt timeScale=0 nên game không có controller (AddNumber, ChuCai...) vẫn chạy ngầm sau lớp che.
        Time.timeScale = 0f;
        FreezeAudio(true);
        TutorialPlayer.Abort();       // tutorial (nếu đang chạy) tắt luôn cả giọng đọc, không vào game
        ShowBlankOverlay(true);
        Debug.Log("[GameControlBridge] OnStopRequested");
    }

    /// <summary>Gọi từ ControlActivity (UnitySendMessage) mỗi khi đổi Cài đặt game. payload = JSON
    /// (xem GameSettings.Dto). Áp + lưu ngay, không cần load lại scene.</summary>
    public void OnSettingsChanged(string json)
    {
        if (GameSettings.Instance != null) GameSettings.Instance.ApplyJson(json);
        else Debug.LogWarning("[GameControlBridge] OnSettingsChanged: GameSettings.Instance null.");
    }

    /// <summary>Gọi từ ControlActivity TRƯỚC mỗi lần Start (cả lần đầu qua Intent extra, xem ControlBridge): người chơi do máy đã gọi tên.
    /// json = {"left":"Tên thật","right":"Tên thật"}; rỗng = không gọi tên (quay về nhận diện mặt).</summary>
    public void OnPlayersAssigned(string json) => PlayerRecognitionService.SetPresetFromJson(json);

    /// <summary>Gọi từ ControlActivity khi bấm Start LẦN 2 TRỞ ĐI — UnityPlayerActivity đã
    /// sống sẵn từ lần chơi trước (Stop không còn destroy nó nữa), nên chỉ cần lệnh nạp game
    /// mới qua message thay vì khởi động lại Activity (Intent extra chỉ đọc được 1 lần lúc
    /// cold-boot — xem ControlBridge.Init()). payload: "sceneName|gameName".</summary>
    public void OnLoadGameRequested(string payload)
    {
        Debug.Log($"[GameControlBridge][DEBUG] OnLoadGameRequested NHẬN được payload='{payload}' (chứng minh UnitySendMessage TỚI được C#).");
        if (string.IsNullOrEmpty(payload)) { Debug.LogWarning("[GameControlBridge][DEBUG] payload rỗng — return sớm, KHÔNG load gì cả."); return; }
        int sep = payload.IndexOf('|');
        string sceneName = sep >= 0 ? payload.Substring(0, sep) : payload;
        string gameName  = sep >= 0 ? payload.Substring(sep + 1) : null;
        Debug.Log($"[GameControlBridge][DEBUG] Parsed sceneName='{sceneName}' gameName='{gameName}'");

        Time.timeScale = 1f; // phòng khi ván trước kết thúc lúc đang Pause chung
        FreezeAudio(false); // Pause/Stop trước đó đã tắt hẳn âm thanh
        if (_liveCalibCanvas != null) _liveCalibCanvas.gameObject.SetActive(false); // vào game thì thoát calib trực tiếp
        LidarTouchBridge.Instance.LiveCalibMode = false;
        ShowBlankOverlay(false);
        Debug.Log("[GameControlBridge][DEBUG] ShowBlankOverlay(false) xong.");
        LidarTouchBridge.Instance.SetTouchEnabled(true);
        Debug.Log("[GameControlBridge][DEBUG] SetTouchEnabled(true) xong. Gọi ControlBridge.LoadGame()...");
        ControlBridge.LoadGame(sceneName, gameName);
        Debug.Log("[GameControlBridge][DEBUG] ControlBridge.LoadGame() ĐÃ RETURN (không có nghĩa là scene đã load xong, chỉ là lệnh gọi không bị treo/exception ở tầng này).");
    }

    // Nguồn âm bỏ qua AudioListener.pause (ignoreListenerPause) và đang phát lúc đóng băng → pause riêng, resume lại đúng các nguồn đó.
    readonly System.Collections.Generic.List<AudioSource> _frozenSources = new System.Collections.Generic.List<AudioSource>();

    /// <summary>Tắt/bật TOÀN BỘ âm thanh: AudioListener.pause (mọi AudioSource thường: giọng câu hỏi, SFX, nhạc...) + quét các
    /// nguồn đặt ignoreListenerPause (giọng tutorial, hay nguồn nào sau này) để pause riêng. Dùng chung cho Pause/Resume/Stop/nạp game mới.</summary>
    void FreezeAudio(bool freeze)
    {
        AudioListener.pause = freeze;
        if (freeze)
        {
            foreach (var a in FindObjectsByType<AudioSource>(FindObjectsSortMode.None))
                // AudioKeepAlive (không nghe thấy) phải chạy cả lúc Pause/Stop, kẻo loa ngủ rồi cụt tiếng khi chơi lại
                if (a != null && a.ignoreListenerPause && a.isPlaying && a.name != nameof(AudioKeepAlive)) { a.Pause(); _frozenSources.Add(a); }
        }
        else
        {
            foreach (var a in _frozenSources) if (a != null) a.UnPause();
            _frozenSources.Clear();
        }
    }

    // ── Blank overlay — che display máy chiếu lúc Stop, thay cho việc destroy Activity ──────

    Canvas _blankOverlay;

    void ShowBlankOverlay(bool visible)
    {
        // _blankOverlay giờ luôn được tạo sẵn từ OnCreated() — không còn nhánh "tạo mới lúc
        // này" nữa (xem lý do đầy đủ ở OnCreated()). Log cảnh báo nếu vì lý do gì đó vẫn null,
        // để không im lặng bỏ qua Stop.
        if (_blankOverlay != null) _blankOverlay.gameObject.SetActive(visible);
        else Debug.LogWarning("[GameControlBridge] ShowBlankOverlay: _blankOverlay vẫn null — chưa tạo được lúc khởi động?");
    }

    // Nền màn hình che display máy chiếu lúc Stop — cùng ảnh logo dùng cho lúc mới mở app
    // (ControlActivity.showLogoOnSecondaryDisplay(), NativePlugins/ControlUiAndroidLib) để
    // đồng nhất: Stop trông giống "quay lại màn chờ", không phải màn đen như tắt máy.
    const string LogoResourcePath = "ui/splash/Logo_Full";

    static Canvas CreateBlankOverlay()
    {
        var go = new GameObject("[GameControlBridge_BlankOverlay]");
        Object.DontDestroyOnLoad(go);
        var canvas = go.AddComponent<Canvas>();
        canvas.renderMode = RenderMode.ScreenSpaceOverlay;
        canvas.sortingOrder = 32767; // đè lên mọi UI khác, kể cả debug touch indicator

        var bgGo = new GameObject("Background");
        bgGo.transform.SetParent(go.transform, false);
        var bgRt = bgGo.AddComponent<RectTransform>();
        bgRt.anchorMin = Vector2.zero;
        bgRt.anchorMax = Vector2.one;
        bgRt.offsetMin = bgRt.offsetMax = Vector2.zero;
        var bgImg = bgGo.AddComponent<Image>();
        // Khớp màu nền trong ảnh logo (navy) thay vì đen thui — logo có viền cùng tông nên
        // không bị "khung" lệch màu nếu tỉ lệ khung hình không khớp đúng ảnh.
        bgImg.color = new Color32(0x0C, 0x11, 0x1D, 0xFF);
        bgImg.raycastTarget = false; // không cần chặn touch riêng — LidarTouchBridge đã tắt touch

        var logoSprite = Resources.Load<Sprite>(LogoResourcePath);
        if (logoSprite != null)
        {
            var logoGo = new GameObject("Logo");
            logoGo.transform.SetParent(go.transform, false);
            var logoRt = logoGo.AddComponent<RectTransform>();
            // Neo theo tỉ lệ % màn hình (không dùng sizeDelta cố định theo pixel) — canvas này
            // không có CanvasScaler nên px cố định sẽ to/nhỏ khác nhau tuỳ độ phân giải máy
            // chiếu thật; preserveAspect co ảnh vừa khít khung 50% mà không méo.
            logoRt.anchorMin = new Vector2(0.25f, 0.3f);
            logoRt.anchorMax = new Vector2(0.75f, 0.7f);
            logoRt.offsetMin = logoRt.offsetMax = Vector2.zero;
            var logoImg = logoGo.AddComponent<Image>();
            logoImg.sprite = logoSprite;
            logoImg.preserveAspect = true;
            logoImg.raycastTarget = false;
        }
        else
        {
            Debug.LogWarning($"[GameControlBridge] Không load được logo tại Resources/{LogoResourcePath} — chỉ hiện nền màu.");
        }

        return canvas;
    }

    /// <summary>Báo ControlActivity game vừa TỰ kết thúc (hết giờ/hết vòng — GameOver tự
    /// nhiên, KHÔNG phải do bấm Stop) — gọi từ StateMachineEnter_GameOver của
    /// TestTongHopController/MiniGameControllerBase. ControlActivity tự quay Menu để chọn game
    /// tiếp theo, coi như hết 1 round, không cần user bấm Stop thủ công. Display máy chiếu
    /// KHÔNG bị đụng tới — Unity tự chuyển ScoreScene như bình thường, vẫn hiện kết quả.</summary>
    public void PushGameEnded()
    {
#if UNITY_ANDROID && !UNITY_EDITOR
        try
        {
            using (var controlActivityClass = new AndroidJavaClass(ControlActivityClass))
            {
                controlActivityClass.CallStatic("OnGameEnded");
            }
        }
        catch (System.Exception e)
        {
            Debug.LogWarning($"[GameControlBridge] PushGameEnded lỗi (ControlActivity có thể chưa chạy/khác display): {e.Message}");
        }
#endif
    }

    /// <summary>Báo ControlActivity: người chơi vừa bấm "Chơi lại" trên ScoreScene (máy chiếu) và Unity đã tự nạp lại game
    /// → tablet chuyển sang màn đang chơi (live + VÀO CHƠI nếu có tutorial + TẠM DỪNG/DỪNG HẲN). Gọi từ ScoreSceneController.</summary>
    public void PushGameReplayed(string sceneName, string gameName)
    {
#if UNITY_ANDROID && !UNITY_EDITOR
        try
        {
            using (var controlActivityClass = new AndroidJavaClass(ControlActivityClass))
            {
                controlActivityClass.CallStatic("OnGameReplayed", sceneName ?? "", gameName ?? "");
            }
        }
        catch (System.Exception e)
        {
            Debug.LogWarning($"[GameControlBridge] PushGameReplayed lỗi (ControlActivity có thể chưa chạy/khác display): {e.Message}");
        }
#endif
    }

    /// <summary>Báo ControlActivity màn hướng dẫn đang lặp (true) / đã xong (false) — để đổi nút dưới cùng thành
    /// "VÀO CHƠI" trong lúc hướng dẫn chạy. Gọi từ GenericSumTutorial.</summary>
    public static void PushTutorialRunning(bool running)
    {
#if UNITY_ANDROID && !UNITY_EDITOR
        try
        {
            using (var controlActivityClass = new AndroidJavaClass(ControlActivityClass))
            {
                controlActivityClass.CallStatic("SetTutorialRunning", running);
            }
        }
        catch (System.Exception e)
        {
            Debug.LogWarning($"[GameControlBridge] PushTutorialRunning lỗi (ControlActivity có thể chưa chạy/khác display): {e.Message}");
        }
#endif
    }

    /// <summary>Đẩy report (giây còn lại, tên + điểm TỪNG BÊN trái/phải riêng) sang
    /// ControlActivity — gọi từ MiniGameControllerBase.Update()/TestTongHopController.Update(),
    /// throttle 1 lần/giây ở phía gọi. Trước đây chỉ gộp 1 tổng điểm, không có tên — sửa lại
    /// tách riêng + kèm tên (GameSessionManager.GetDisplayName1/2, cập nhật liên tục từ
    /// PlayerRecognitionService) vì control panel cần biết "ai" đang chơi, không chỉ điểm số.</summary>
    public void PushReport(int secondsLeft, string leftName, int leftScore, string rightName, int rightScore)
    {
#if UNITY_ANDROID && !UNITY_EDITOR
        try
        {
            using (var controlActivityClass = new AndroidJavaClass(ControlActivityClass))
            {
                controlActivityClass.CallStatic("UpdateReport", secondsLeft + "s",
                    leftName, leftScore.ToString(), rightName, rightScore.ToString());
            }
        }
        catch (System.Exception e)
        {
            Debug.LogWarning($"[GameControlBridge] PushReport lỗi (ControlActivity có thể chưa chạy/khác display): {e.Message}");
        }
#endif
    }

    [System.Serializable] class RoundDto
    {
        public string name, game, slot, questionId, question, answer, correctAnswer;
        public int round; public bool correct, recognized; public float sec;
    }

    /// <summary>Đẩy TỪNG câu/round vừa trả lời sang ControlActivity (ScoreStore lưu từng round để tính điểm
    /// 50 round gần nhất + xem lịch sử chi tiết từng câu). Gọi từ PlayerRecognitionService.LogRound — điểm
    /// chèn chung của mọi game. `recognized`=false (tên mặc định Player_1...) thì ControlActivity bỏ qua.</summary>
    public void PushRound(string name, bool recognized, string game, string slot, int round,
        string questionId, string question, string answer, string correctAnswer, bool correct, float sec)
    {
#if UNITY_ANDROID && !UNITY_EDITOR
        try
        {
            string json = JsonUtility.ToJson(new RoundDto
            {
                name = name, recognized = recognized, game = game, slot = slot, round = round,
                questionId = questionId, question = question, answer = answer, correctAnswer = correctAnswer, correct = correct, sec = sec
            });
            using (var controlActivityClass = new AndroidJavaClass(ControlActivityClass))
            {
                controlActivityClass.CallStatic("OnRound", json);
            }
        }
        catch (System.Exception e)
        {
            Debug.LogWarning($"[GameControlBridge] PushRound lỗi (ControlActivity có thể chưa chạy/khác display): {e.Message}");
        }
#endif
    }

    [System.Serializable] class LivePlayerDto { public string name; public string display; public int correct; public int answered; public float avgTime; public float avgCorrectTime; }
    [System.Serializable] class LivePlayerListDto { public System.Collections.Generic.List<LivePlayerDto> players; }

    /// <summary>Đẩy điểm/số liệu THẬT từng người chơi đã nhận diện được (PlayerRecognitionService.
    /// GetPlayerStats) sang ControlActivity — cùng nhịp throttle 1s với PushReport() ở nơi gọi.
    /// Thay cho roster MockData.classData(...).playedStudents cũ trên panel_live (danh sách CẢ
    /// LỚP với số liệu random, không liên quan ván đang chơi — đã xác nhận qua báo cáo thực tế
    /// trên K02: số liệu hiện ra không khớp điểm ván đang chơi).</summary>
    public void PushPlayerBreakdown(System.Collections.Generic.List<PlayerRecognitionService.PlayerRoundStat> leftStats,
        System.Collections.Generic.List<PlayerRecognitionService.PlayerRoundStat> rightStats)
    {
#if UNITY_ANDROID && !UNITY_EDITOR
        try
        {
            using (var controlActivityClass = new AndroidJavaClass(ControlActivityClass))
            {
                controlActivityClass.CallStatic("UpdateLivePlayers", ToJson(leftStats), ToJson(rightStats));
            }
        }
        catch (System.Exception e)
        {
            Debug.LogWarning($"[GameControlBridge] PushPlayerBreakdown lỗi (ControlActivity có thể chưa chạy/khác display): {e.Message}");
        }
#endif
    }

    static string ToJson(System.Collections.Generic.List<PlayerRecognitionService.PlayerRoundStat> stats)
    {
        var dto = new LivePlayerListDto { players = new System.Collections.Generic.List<LivePlayerDto>() };
        if (stats != null)
        {
            foreach (var s in stats)
            {
                dto.players.Add(new LivePlayerDto
                {
                    name = s.name,
                    display = PlayerNameDisplay.Format(s.name),
                    correct = s.correct,
                    answered = s.answered,
                    avgTime = s.AvgAnswerTimeSec,
                    avgCorrectTime = s.AvgCorrectAnswerTimeSec
                });
            }
        }
        return JsonUtility.ToJson(dto);
    }
}
