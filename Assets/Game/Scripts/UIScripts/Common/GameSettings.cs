using UnityEngine;

/// <summary>
/// Persistent game settings — saved via PlayerPrefs.
/// Accessible globally via GameSettings.Instance.
/// Settings: SFX volume, Music volume, Game time, Feedback speed.
/// </summary>
public class GameSettings : Singleton<GameSettings>
{
    // Keys
    private const string KeySfxVolume = "setting_sfx_volume";
    private const string KeyMusicVolume = "setting_music_volume";
    private const string KeyGameTime = "setting_game_time";
    private const string KeyQuestionTimeout = "setting_question_timeout";
    private const string KeyRoundEndDelay = "setting_round_end_delay";
    private const string KeyQuestionAudioRepeat = "setting_question_audio_repeat";
    private const string KeyFlowSpeed = "setting_flow_speed";
    private const string KeyWaitForClear = "setting_wait_for_clear";
    private const string KeyShowTutorial = "setting_show_tutorial";
    private const string KeyShowRealName = "setting_show_real_name";
    private const string KeyTeamPlay = "setting_team_play";
    private const string KeyTestRoundSeconds = "setting_test_round_seconds";

    /// <summary>Game Tuyển sinh lớp 1: giây cơ bản mỗi câu (3–15, mặc định 5); câu khó nhân hệ số trong questions.json.</summary>
    public int TestRoundSeconds { get; set; } = 5;

    // Values
    public float SfxVolume { get; set; }
    public float MusicVolume { get; set; }
    public int GameTime { get; set; }           // seconds: 60, 90, 120, or custom
    /// <summary>DEPRECATED — thời gian mỗi câu giờ KHÔNG giới hạn (yêu cầu 2026-10-03, Control panel
    /// không còn tham số này). Field giữ lại chỉ để code cũ còn compile; xem
    /// handoff/2026-10-04-game-settings.md việc B7 (gỡ dần ở từng controller).</summary>
    public int QuestionTimeout { get; set; }
    public float RoundEndDelay { get; set; }    // seconds delay between questions/rounds: 0-6 (0 = không chờ)

    public const float RoundEndDelayMin = 0f, RoundEndDelayMax = 6f;

    /// <summary>Nghỉ giữa 2 lần đọc câu hỏi (giây, 0–10, mặc định 4): đọc xong → nghỉ chừng này → đọc lại. Mọi game có vòng lặp âm câu hỏi dùng chung.</summary>
    public float QuestionAudioRepeat { get; set; } = 4f;
    public const float QuestionAudioRepeatMin = 0f, QuestionAudioRepeatMax = 10f;
    /// <summary>Sàn an toàn (chia cho flow ở vài chỗ). KHÔNG có trần: Control panel cho nhập số ngoài dải 0.1–5 và dùng đúng số nhập.</summary>
    public const float FlowSpeedMin = 0.01f;

    /// <summary>Hệ số tốc độ cho game có spawn liên tục (slider 0.1–5x nhưng nhập tay được ngoài dải, 1 = nguyên bản). Nhân vào speed
    /// gốc; xem SpawnFlowDisplay.</summary>
    public float FlowSpeed { get; set; } = 1f;

    /// <summary>Bật = chờ vùng chơi sạch (không còn ai đứng/chạm) mới chuyển round. Mặc định BẬT.
    /// OR với cờ riêng từng scene (MiniGameControllerBase.waitForZoneClearBeforeCountdown).</summary>
    public bool WaitForClear { get; set; } = true;

    /// <summary>Bật (mặc định, từ 2026-10-22) = chạy hướng dẫn cho game có tutorial: <see cref="TutorialPlayer"/>
    /// (Resources/Tutorials/{game}) và GenericSumTutorial; tắt = mọi game vào thẳng "Start in…". Ô tick ở tab Cài đặt
    /// của ControlActivity. KHÔNG áp cho <see cref="TutorialPanel"/> (panel video cũ, đã ngừng dùng).</summary>
    public bool ShowTutorial { get; set; } = true;

    /// <summary>Tên người chơi hiện trên màn chiếu: false (mặc định) = tên thường gọi, true = tên thật.
    /// Cả 2 chế độ chỉ hiện 2 tiếng cuối — xem <see cref="PlayerNameDisplay"/>.</summary>
    public bool ShowRealName { get; set; } = false;

    /// <summary>true (mặc định) = chơi theo đội (GameMode.Team); false = 1 vs 1: mỗi bên chỉ 1 người cả ván, tên hiển thị
    /// theo người được nhận diện nhiều lần nhất — xem <see cref="PlayerRecognitionService"/>.</summary>
    public bool TeamPlay { get; set; } = true;

    protected override void OnCreated()
    {
        Load();
    }

    public void Load()
    {
        SfxVolume = PlayerPrefs.GetFloat(KeySfxVolume, 1f);
        MusicVolume = PlayerPrefs.GetFloat(KeyMusicVolume, 0.5f);
        GameTime = PlayerPrefs.GetInt(KeyGameTime, 100);
        QuestionTimeout = PlayerPrefs.GetInt(KeyQuestionTimeout, 15);
        RoundEndDelay = Mathf.Clamp(PlayerPrefs.GetFloat(KeyRoundEndDelay, 2f), RoundEndDelayMin, RoundEndDelayMax);
        QuestionAudioRepeat = Mathf.Clamp(PlayerPrefs.GetFloat(KeyQuestionAudioRepeat, 4f), QuestionAudioRepeatMin, QuestionAudioRepeatMax);
        FlowSpeed = Mathf.Max(FlowSpeedMin, PlayerPrefs.GetFloat(KeyFlowSpeed, 1f));
        WaitForClear = PlayerPrefs.GetInt(KeyWaitForClear, 1) != 0;
        ShowTutorial = PlayerPrefs.GetInt(KeyShowTutorial, 1) != 0;
        ShowRealName = PlayerPrefs.GetInt(KeyShowRealName, 0) != 0;
        TeamPlay = PlayerPrefs.GetInt(KeyTeamPlay, 1) != 0;
        TestRoundSeconds = PlayerPrefs.GetInt(KeyTestRoundSeconds, 5);
    }

    // JSON do ControlActivity (Java) gửi sang — tên field PHẢI khớp SettingsStore.java.
    [System.Serializable]
    class Dto
    {
        public float musicVolume = -1f, sfxVolume = -1f, roundEndDelay = -1f, flowSpeed = -1f, questionAudioRepeat = -1f;
        public int gameTime = -1;
        public int testRoundSeconds = -1;
        public int waitForClear = -1; // -1 = không đổi, 0/1 = tắt/bật
        public int showTutorial = -1; // -1 = không đổi, 0/1 = tắt/bật (mặc định bật)
        public int showRealName = -1; // -1 = không đổi, 0/1 = tên thường gọi/tên thật (mặc định 0)
        public int teamPlay = -1;     // -1 = không đổi, 1 = chơi đội (mặc định), 0 = 1 vs 1
    }

    /// <summary>Áp JSON từ ControlActivity: field vắng/âm = giữ nguyên. Lưu PlayerPrefs + áp âm lượng
    /// ngay (đang chơi vẫn nghe thay đổi). Game đang chạy đọc lại GameTime/RoundEndDelay ở lần dùng kế.</summary>
    public void ApplyJson(string json)
    {
        if (string.IsNullOrEmpty(json)) return;
        Dto d;
        try { d = JsonUtility.FromJson<Dto>(json); }
        catch (System.Exception e) { Debug.LogWarning("GameSettings.ApplyJson lỗi: " + e.Message); return; }
        if (d == null) return;
        if (d.musicVolume >= 0f) MusicVolume = Mathf.Clamp01(d.musicVolume);
        if (d.sfxVolume >= 0f) SfxVolume = Mathf.Clamp01(d.sfxVolume);
        if (d.gameTime > 0) GameTime = d.gameTime;
        if (d.testRoundSeconds > 0) TestRoundSeconds = d.testRoundSeconds;
        if (d.roundEndDelay >= 0f) RoundEndDelay = Mathf.Clamp(d.roundEndDelay, RoundEndDelayMin, RoundEndDelayMax);
        if (d.questionAudioRepeat >= 0f) QuestionAudioRepeat = Mathf.Clamp(d.questionAudioRepeat, QuestionAudioRepeatMin, QuestionAudioRepeatMax);
        if (d.flowSpeed > 0f) FlowSpeed = Mathf.Max(FlowSpeedMin, d.flowSpeed);
        if (d.waitForClear >= 0) WaitForClear = d.waitForClear != 0;
        if (d.showTutorial >= 0) ShowTutorial = d.showTutorial != 0;
        if (d.showRealName >= 0) ShowRealName = d.showRealName != 0;
        if (d.teamPlay >= 0) TeamPlay = d.teamPlay != 0;
        Save();
        if (MusicManager.Instance != null) MusicManager.Instance.ApplyVolumes();
    }

    public void Save()
    {
        PlayerPrefs.SetFloat(KeySfxVolume, SfxVolume);
        PlayerPrefs.SetFloat(KeyMusicVolume, MusicVolume);
        PlayerPrefs.SetInt(KeyGameTime, GameTime);
        PlayerPrefs.SetInt(KeyQuestionTimeout, QuestionTimeout);
        PlayerPrefs.SetFloat(KeyRoundEndDelay, Mathf.Clamp(RoundEndDelay, RoundEndDelayMin, RoundEndDelayMax));
        PlayerPrefs.SetFloat(KeyQuestionAudioRepeat, Mathf.Clamp(QuestionAudioRepeat, QuestionAudioRepeatMin, QuestionAudioRepeatMax));
        PlayerPrefs.SetFloat(KeyFlowSpeed, FlowSpeed);
        PlayerPrefs.SetInt(KeyWaitForClear, WaitForClear ? 1 : 0);
        PlayerPrefs.SetInt(KeyShowTutorial, ShowTutorial ? 1 : 0);
        PlayerPrefs.SetInt(KeyShowRealName, ShowRealName ? 1 : 0);
        PlayerPrefs.SetInt(KeyTeamPlay, TeamPlay ? 1 : 0);
        PlayerPrefs.SetInt(KeyTestRoundSeconds, TestRoundSeconds);
        PlayerPrefs.Save();
        Debug.Log("GameSettings: saved");
    }
}
