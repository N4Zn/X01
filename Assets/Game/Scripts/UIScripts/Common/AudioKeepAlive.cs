using UnityEngine;

/// <summary>
/// Giữ đường tiếng luôn mở cho TOÀN app: phát lặp 1 tín hiệu 25 Hz rất nhỏ (tai không nghe được).
/// Loa/ampli/HDMI thường tự tắt tiếng khi im lặng, lúc có tiếng lại mất vài trăm ms để bật → cụt âm đầu
/// của giọng đọc. Không phụ thuộc âm lượng nhạc nền trong Cài đặt (tắt nhạc vẫn còn tác dụng).
/// </summary>
public static class AudioKeepAlive
{
    const int Rate = 44100;
    const int Hz = 25;
    const float Level = 0.006f;   // khoảng -44 dB

    [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
    static void Start()
    {
        var data = new float[Rate];   // đúng 1 giây = 25 chu kỳ trọn → lặp không bị "tách"
        for (int i = 0; i < data.Length; i++)
            data[i] = Mathf.Sin(2f * Mathf.PI * Hz * i / Rate) * Level;
        var clip = AudioClip.Create("keep_alive", Rate, 1, Rate, false);
        clip.SetData(data, 0);

        var go = new GameObject("AudioKeepAlive");
        Object.DontDestroyOnLoad(go);
        var source = go.AddComponent<AudioSource>();
        source.clip = clip;
        source.loop = true;
        source.priority = 0;                  // không bao giờ bị bỏ khi nhiều tiếng cùng phát
        source.ignoreListenerPause = true;
        source.ignoreListenerVolume = true;
        source.Play();
    }
}
