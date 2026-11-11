using System.Collections;
using UnityEngine;

/// <summary>
/// ÂM THÔNG BÁO CHUNG của game (cơ chế chung mọi minigame floor / flow / GenericGame — builder: `sounds.announce` (flow) / `layout.announceAudio` (GenericGame)).
/// Giữ NGUYÊN cơ chế của <see cref="SharedPromptAudio"/> (Counting), chỉ khác nguồn clip (cố định, do builder gán):
///   • Có ít nhất 1 bên đang hiện câu hỏi (<see cref="SetSide"/> true) → phát TRỌN clip (nhạc nền hạ còn 0.2), rồi nghỉ ≥ <see cref="GameSettings.QuestionAudioRepeat"/> giây (mặc định 4) → phát lại.
///   • Cả 2 bên đều hết câu (icon đúng/sai, chờ vùng sạch, đếm "Next in"...) → KHÔNG phát; khi có bên vào câu mới VÀ đã nghỉ đủ → phát.
///   • Một bên xong nhưng bên kia còn câu → vẫn lặp bình thường.
/// Timer dùng Time.deltaTime nên Pause (timeScale 0) đứng yên theo.
/// Web: Game._startAnnounce (fs_game.js) / startPtAnnounce (GenericGame chơi thử) — phải khớp.
/// </summary>
public class GameAnnounceAudio : MonoBehaviour
{
    AudioSource _src;
    AudioClip _clip;
    Coroutine _loop;
    readonly bool[] _active = new bool[2];

    bool AnyActive => _active[0] || _active[1];

    /// <summary>Gắn vào <paramref name="host"/> (tạo mới hoặc dùng lại) và bắt đầu vòng lặp với <paramref name="clip"/>; clip null = dừng. Gọi lại thì reset trạng thái các bên.</summary>
    public static GameAnnounceAudio Begin(GameObject host, AudioClip clip)
    {
        if (host == null) return null;
        var a = host.GetComponent<GameAnnounceAudio>();
        if (a == null) { if (clip == null) return null; a = host.AddComponent<GameAnnounceAudio>(); }
        a.Run(clip);
        return a;
    }

    void Run(AudioClip clip)
    {
        Stop();
        _clip = clip;
        if (clip == null) return;
        if (_src == null)
        {
            _src = gameObject.AddComponent<AudioSource>();
            _src.playOnAwake = false; _src.loop = false; _src.spatialBlend = 0f;
        }
        _loop = StartCoroutine(Loop());
    }

    /// <summary>Bên <paramref name="side"/> (0 = trái, 1 = phải) đang có / hết câu hỏi. Hết câu không cắt tiếng đang đọc.</summary>
    public void SetSide(int side, bool active)
    {
        if (side >= 0 && side <= 1) _active[side] = active;
    }

    public void Stop()
    {
        if (_loop != null) { StopCoroutine(_loop); _loop = null; }
        _active[0] = _active[1] = false;
        if (_src != null) _src.Stop();
        MusicManager.Instance?.SetMusicVolumeMultiplier(1f);
    }

    // Host có thể bị tắt/bật (FloorStory: world root tắt trong lúc "Start in 3") → coroutine chết khi tắt, phải chạy lại khi bật.
    void OnEnable() { if (_clip != null && _src != null && _loop == null) _loop = StartCoroutine(Loop()); }
    void OnDisable()
    {
        _loop = null;
        if (_src != null) _src.Stop();
        MusicManager.Instance?.SetMusicVolumeMultiplier(1f);
    }

    void OnDestroy() { MusicManager.Instance?.SetMusicVolumeMultiplier(1f); }

    IEnumerator Loop()
    {
        while (true)
        {
            while (!AnyActive || _clip == null) yield return null; // chờ có bên hiện câu hỏi

            var clip = _clip;
            MusicManager.Instance?.SetMusicVolumeMultiplier(0.2f);
            _src.clip = clip; _src.Play();
            for (float t = 0f; t < clip.length; t += Time.deltaTime) yield return null; // đọc trọn, round đổi không cắt
            MusicManager.Instance?.SetMusicVolumeMultiplier(1f);

            // Nghỉ TỐI THIỂU N giây; hết nghỉ mà chưa bên nào có câu → vòng ngoài chờ tới khi có bên vào câu rồi phát ngay.
            float rest = GameSettings.Instance != null ? GameSettings.Instance.QuestionAudioRepeat : 4f;
            for (float t = 0f; t < rest; t += Time.deltaTime) yield return null;
        }
    }
}
