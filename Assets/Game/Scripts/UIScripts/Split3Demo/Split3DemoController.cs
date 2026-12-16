using System.Collections;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.SceneManagement;
using UnityEngine.UI;

/// <summary>
/// Bản THỬ chia sàn 3 người (cols3): 3 cột ngang bằng nhau, mỗi cột có tên + điểm, câu hỏi riêng (cộng đơn giản),
/// 3 đáp án. 1 đồng hồ chung. UI dựng lúc chạy (không cần prefab), nút dùng Button nên chạm LiDAR/PointerEventData đều nhận.
/// Không dính GenericGame / MiniGameControllerBase / 7 game đóng băng. Mục đích: xem bố cục + độ chính xác chạm 3 vùng.
/// Tạo scene: menu Tools ▸ EduXplore ▸ Tạo scene Split3Demo.
/// </summary>
public class Split3DemoController : MonoBehaviour
{
    const float GameSeconds = 60f;
    const float WrongLockSeconds = 1f;   // sai: khoá ô đó 1s (chạm lặp của 1 lần dẫm không tính lại)
    static readonly Color[] ColBg = { new Color(0.16f, 0.36f, 0.75f, 0.85f), new Color(0.20f, 0.60f, 0.30f, 0.85f), new Color(0.80f, 0.35f, 0.25f, 0.85f) };

    public string[] playerNames = { "Tổ 1", "Tổ 2", "Tổ 3" };

    class Side
    {
        public Text name, score, question;
        public Button[] answers = new Button[3];
        public Image[] answerBg = new Image[3];
        public int points, correctIndex;
        public bool[] locked = new bool[3];
        public bool busy;
    }

    readonly Side[] _sides = { new Side(), new Side(), new Side() };
    Text _timer;
    Font _font;
    float _left;
    bool _running;

    void Start()
    {
        _font = Resources.GetBuiltinResource<Font>("LegacyRuntime.ttf");
        Build();
        for (int i = 0; i < 3; i++) NewQuestion(i);
        _left = GameSeconds;
        _running = true;
    }

    void Update()
    {
        if (!_running) return;
        _left -= Time.deltaTime;
        _timer.text = Mathf.CeilToInt(Mathf.Max(0, _left)).ToString();
        if (_left <= 0) { _running = false; StartCoroutine(Finish()); }
    }

    IEnumerator Finish()
    {
        int best = 0;
        foreach (var s in _sides) best = Mathf.Max(best, s.points);
        for (int i = 0; i < 3; i++)
        {
            _sides[i].question.text = _sides[i].points == best ? "Nhất!" : "Hết giờ";
            foreach (var b in _sides[i].answers) b.gameObject.SetActive(false);
        }
        yield return new WaitForSeconds(5f);
        SceneManager.LoadScene("MenuScene");
    }

    // ---------- dựng UI ----------
    void Build()
    {
        if (FindObjectOfType<EventSystem>() == null)
        {
            var es = new GameObject("EventSystem", typeof(EventSystem), typeof(StandaloneInputModule));
            es.transform.SetParent(transform, false);
        }
        var cv = new GameObject("Canvas", typeof(Canvas), typeof(CanvasScaler), typeof(GraphicRaycaster));
        cv.transform.SetParent(transform, false);
        var canvas = cv.GetComponent<Canvas>();
        canvas.renderMode = RenderMode.ScreenSpaceOverlay;
        var cs = cv.GetComponent<CanvasScaler>();
        cs.uiScaleMode = CanvasScaler.ScaleMode.ScaleWithScreenSize;
        cs.referenceResolution = new Vector2(1024, 600);
        cs.screenMatchMode = CanvasScaler.ScreenMatchMode.MatchWidthOrHeight;
        cs.matchWidthOrHeight = 0.5f;

        for (int i = 0; i < 3; i++) BuildColumn(cv.transform, i);

        _timer = MakeText(cv.transform, "Timer", 44, TextAnchor.MiddleCenter);
        SetRect(_timer.rectTransform, 0.5f, 1f, 0.5f, 1f, new Vector2(-50, -60), new Vector2(50, -4));
        _timer.color = Color.white;
        var o = _timer.gameObject.AddComponent<Outline>(); o.effectColor = Color.black;
    }

    void BuildColumn(Transform parent, int i)
    {
        var s = _sides[i];
        float x0 = i / 3f, x1 = (i + 1) / 3f;
        var col = new GameObject("Col" + (i + 1), typeof(RectTransform), typeof(Image));
        col.transform.SetParent(parent, false);
        var rt = (RectTransform)col.transform;
        SetRect(rt, x0, 0, x1, 1, Vector2.zero, Vector2.zero);
        var bg = col.GetComponent<Image>();
        bg.color = ColBg[i];
        bg.raycastTarget = false;

        s.name = MakeText(col.transform, "Name", 30, TextAnchor.MiddleCenter);
        s.name.text = playerNames[i];
        SetRect(s.name.rectTransform, 0, 0.88f, 0.7f, 1f, new Vector2(8, 0), new Vector2(0, -4));
        s.score = MakeText(col.transform, "Score", 34, TextAnchor.MiddleRight);
        s.score.text = "0";
        SetRect(s.score.rectTransform, 0.7f, 0.88f, 1f, 1f, Vector2.zero, new Vector2(-10, -4));
        s.question = MakeText(col.transform, "Question", 54, TextAnchor.MiddleCenter);
        SetRect(s.question.rectTransform, 0, 0.62f, 1, 0.86f, new Vector2(6, 0), new Vector2(-6, 0));

        for (int a = 0; a < 3; a++)
        {
            var go = new GameObject("Ans" + a, typeof(RectTransform), typeof(Image), typeof(Button));
            go.transform.SetParent(col.transform, false);
            float top = 0.60f - a * 0.20f;
            SetRect((RectTransform)go.transform, 0.1f, top - 0.17f, 0.9f, top, Vector2.zero, Vector2.zero);
            var img = go.GetComponent<Image>();
            img.color = Color.white;
            s.answerBg[a] = img;
            var btn = go.GetComponent<Button>();
            btn.transition = Selectable.Transition.None;
            s.answers[a] = btn;
            var t = MakeText(go.transform, "T", 52, TextAnchor.MiddleCenter);
            t.color = Color.black;
            SetRect(t.rectTransform, 0, 0, 1, 1, Vector2.zero, Vector2.zero);
            int side = i, idx = a;
            btn.onClick.AddListener(() => OnAnswer(side, idx));
        }
    }

    Text MakeText(Transform parent, string n, int size, TextAnchor anchor)
    {
        var go = new GameObject(n, typeof(RectTransform), typeof(Text));
        go.transform.SetParent(parent, false);
        var t = go.GetComponent<Text>();
        t.font = _font; t.fontSize = size; t.alignment = anchor; t.color = Color.white;
        t.horizontalOverflow = HorizontalWrapMode.Wrap; t.verticalOverflow = VerticalWrapMode.Overflow;
        t.raycastTarget = false;
        return t;
    }

    static void SetRect(RectTransform r, float ax0, float ay0, float ax1, float ay1, Vector2 offMin, Vector2 offMax)
    {
        r.anchorMin = new Vector2(ax0, ay0); r.anchorMax = new Vector2(ax1, ay1);
        r.offsetMin = offMin; r.offsetMax = offMax;
    }

    // ---------- luật ----------
    void NewQuestion(int i)
    {
        var s = _sides[i];
        int a = Random.Range(1, 10), b = Random.Range(1, 10), sum = a + b;
        s.question.text = a + " + " + b;
        s.correctIndex = Random.Range(0, 3);
        var used = new System.Collections.Generic.HashSet<int> { sum };
        for (int k = 0; k < 3; k++)
        {
            int v = sum;
            if (k != s.correctIndex)
            {
                do { v = Mathf.Max(0, sum + Random.Range(-4, 5)); } while (used.Contains(v));
                used.Add(v);
            }
            s.answers[k].GetComponentInChildren<Text>().text = v.ToString();
            s.answerBg[k].color = Color.white;
            s.locked[k] = false;
        }
        s.busy = false;
    }

    void OnAnswer(int side, int idx)
    {
        if (!_running) return;
        var s = _sides[side];
        if (s.busy || s.locked[idx]) return;   // 1 lần dẫm = nhiều chạm: chạm đầu đổi trạng thái, chạm sau bỏ qua
        if (idx == s.correctIndex)
        {
            s.busy = true;
            s.points++;
            s.score.text = s.points.ToString();
            s.answerBg[idx].color = new Color(0.4f, 1f, 0.4f);
            StartCoroutine(NextAfter(side, 0.6f));
        }
        else
        {
            s.locked[idx] = true;
            s.answerBg[idx].color = new Color(1f, 0.4f, 0.4f);
            StartCoroutine(Unlock(side, idx));
        }
    }

    IEnumerator NextAfter(int side, float t)
    {
        yield return new WaitForSeconds(t);
        if (_running) NewQuestion(side);
    }

    IEnumerator Unlock(int side, int idx)
    {
        yield return new WaitForSeconds(WrongLockSeconds);
        var s = _sides[side];
        if (!s.busy) { s.locked[idx] = false; s.answerBg[idx].color = Color.white; }
    }
}
