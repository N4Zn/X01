using System.Linq;
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;
using UnityEngine.SceneManagement;

// TẠM: chạy thử cả ván trong batchmode, xoá sau khi kiểm.
[InitializeOnLoad]
public static class TuyenSinhSmokeTmp
{
    static int _errors, _frames, _after;
    static float _nextTap;

    static TuyenSinhSmokeTmp()
    {
        if (!SessionState.GetBool("tsSmoke", false)) return;
        Application.logMessageReceived += (msg, trace, type) =>
        {
            if ((type == LogType.Exception || type == LogType.Error) && !msg.StartsWith("Some objects were not cleaned"))
            { _errors++; System.Console.WriteLine("SMOKE-ERR " + msg + "\n" + trace); }
        };
        EditorApplication.update += Tick;
    }

    public static void Run()
    {
        SessionState.SetBool("tsSmoke", true);
        EditorSceneManager.OpenScene("Assets/Game/Scenes/TuyenSinhGame/TuyenSinhGame.unity");
        EditorApplication.EnterPlaymode();
    }

    static void Tick()
    {
        if (!EditorApplication.isPlaying) return;
        Time.captureDeltaTime = 0.1f;
        _frames++;
        if (_frames == 400) TuyenSinhController.RequestStart();
        bool score = SceneManager.GetActiveScene().name == "ScoreScene";
        if (!score && Time.time > _nextTap)
        {
            _nextTap = Time.time + 1.3f;
            var tiles = Object.FindObjectsByType<TuyenSinhTile>(FindObjectsSortMode.None);
            var answers = tiles.Where(t => t.group != null).ToArray();
            if (answers.Length > 0) answers[Random.Range(0, answers.Length)].OnPointerDown(null);
            foreach (var t in tiles.Where(t => t.group == null)) t.OnPointerDown(null);
        }
        if (score) _after++;
        if (_after > 60 || _frames > 30000)
        {
            var l = PlayerRecognitionService.Instance.GetPlayerStats(0).Sum(s => s.answered);
            var s0 = GameSessionManager.Instance;
            System.Console.WriteLine($"SMOKE score={score} frames={_frames} roundsL={l} points={s0.Player1FinalScore}-{s0.Player2FinalScore} errors={_errors}");
            SessionState.SetBool("tsSmoke", false);
            EditorApplication.Exit(score && _errors == 0 ? 0 : 1);
        }
    }
}
