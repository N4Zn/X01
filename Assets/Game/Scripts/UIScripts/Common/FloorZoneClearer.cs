using System;
using System.Collections;
using TMPro;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

/// <summary>
/// Floor-projector: hiện "Go to START position!" và chờ người chơi bước ra vùng
/// (không có click trong EXIT_DELAY giây). Khi xong gọi onDone.
/// Countdown "Next in X" do TestTongHopController xử lý sau đó.
///
/// Await          — 1 zone (nửa màn hình): dùng khi chỉ 1 bên cần clear.
/// AwaitBothSides — toàn màn hình, 2 nhãn: dùng khi cả 2 bên cùng cần clear.
/// </summary>
[RequireComponent(typeof(Image))]
public class FloorZoneClearer : MonoBehaviour, IPointerClickHandler
{
    const float EXIT_DELAY = 1f;

    Action _onDone;
    float  _lastClickTime;

    // ── Public API ────────────────────────────────────────────────────────────

    /// <summary>
    /// Zone clearer trên 1 nửa màn hình (<paramref name="zone"/>).
    /// Sau EXIT_DELAY giây không click → gọi <paramref name="onDone"/> rồi tự hủy.
    /// </summary>
    public static FloorZoneClearer Await(RectTransform zone, Action onDone)
    {
        zone = ResolveRoot(zone);
        if (zone == null) { onDone?.Invoke(); return null; }
        zone.SetAsLastSibling();
        return Create(zone, onDone, labelXMin: 0f, labelXMax: 1f);
    }

    /// <summary>
    /// Await specific side (Left/Right) of a root RectTransform.
    /// </summary>
    public static FloorZoneClearer AwaitSide(Team team, RectTransform root, Action onDone, Rect[] zones = null)
    {
        root = ResolveRoot(root);
        if (root == null) { onDone?.Invoke(); return null; }
        bool left = team == Team.Left;
        return Build($"_FloorZoneClearer_{team}", root,
            new Vector2(left ? 0f : 0.5f, 0f), new Vector2(left ? 0.5f : 1f, 1f),
            new[] { new Vector2(0f, 1f) }, onDone, zones);
    }

    /// <summary>
    /// Zone clearer toàn màn hình — 2 nhãn trái/phải (1 nửa mỗi bên).
    /// Bất kỳ click nào đều reset timer. Sau EXIT_DELAY giây không click → gọi onDone.
    /// <paramref name="zones"/> (tuỳ chọn, world-space): chỉ các hình chữ nhật này tính là "còn người";
    /// chạm ngoài chúng (rìa màn hình...) đi xuyên xuống, không reset timer. null = cả màn hình như cũ.
    /// </summary>
    public static FloorZoneClearer AwaitBothSides(RectTransform root, Action onDone, Rect[] zones = null)
    {
        root = ResolveRoot(root);
        if (root == null) { onDone?.Invoke(); return null; }
        return Build("_FloorZoneClearer_Both", root, Vector2.zero, Vector2.one,
            new[] { new Vector2(0f, 0.5f), new Vector2(0.5f, 1f) }, onDone, zones);
    }

    /// <summary>
    /// Chờ clear nếu GameSettings.WaitForClear bật, ngược lại gọi callback ngay.
    /// </summary>
    public static void AwaitIfEnabled(RectTransform root, Action onDone, Rect[] zones = null)
    {
        if (GameSettings.Instance != null && GameSettings.Instance.WaitForClear)
        {
            AwaitBothSides(root, onDone, zones);
        }
        else
        {
            onDone?.Invoke();
        }
    }

    /// <summary>
    /// Chờ clear 1 bên nếu GameSettings.WaitForClear bật, ngược lại gọi callback ngay.
    /// </summary>
    public static void AwaitSideIfEnabled(Team team, RectTransform root, Action onDone, Rect[] zones = null)
    {
        if (GameSettings.Instance != null && GameSettings.Instance.WaitForClear)
        {
            AwaitSide(team, root, onDone, zones);
        }
        else
        {
            onDone?.Invoke();
        }
    }

    // ── Vùng đáp án (world-space) ─────────────────────────────────────────────

    /// <summary>Hình chữ nhật world-space của 1 RectTransform (canvas không xoay).</summary>
    public static Rect WorldRectOf(RectTransform rt)
    {
        var c = new Vector3[4];
        rt.GetWorldCorners(c);
        return new Rect(c[0].x, c[0].y, c[2].x - c[0].x, c[2].y - c[0].y);
    }

    /// <summary>Hình chữ nhật bao của nhiều RectTransform (kể cả đang ẩn — vị trí vẫn còn). null/rỗng → null.</summary>
    public static Rect[] ZonesOf(System.Collections.Generic.IEnumerable<RectTransform> rts)
    {
        if (rts == null) return null;
        bool any = false; Rect u = default;
        foreach (var rt in rts)
        {
            if (rt == null) continue;
            var r = WorldRectOf(rt);
            if (r.width <= 0f || r.height <= 0f) continue;
            u = any ? Union(u, r) : r; any = true;
        }
        return any ? new[] { u } : null;
    }

    /// <summary>
    /// Vùng đáp án cho game cũ (view có p1Boxes/p2Boxes hoặc 4 nút đáp án mỗi bên).
    /// <paramref name="playerIndex"/> ≥ 0 → 1 vùng của người đó; &lt; 0 → [trái, phải] (game chờ cả 2 bên).
    /// Thiếu dữ liệu → null (controller rơi về vùng cũ = cả nửa/màn hình).
    /// </summary>
    public static Rect[] ButtonZones(int playerIndex, UnityEngine.UI.Button[] p1, UnityEngine.UI.Button[] p2)
    {
        if (playerIndex >= 0) return ZonesOf(ToRects(playerIndex == 0 ? p1 : p2));
        var l = ZonesOf(ToRects(p1)); var r = ZonesOf(ToRects(p2));
        return (l != null && r != null) ? new[] { l[0], r[0] } : null;
    }

    /// <summary>
    /// Nhóm game "hành tinh" (ChuCai, ListenSelect, Numbers, SoDem, PlanetAlphabet, PlanetOrder): mỗi câu ShowBoxes
    /// xếp lại các nút theo layout ngẫu nhiên nhưng luôn nằm trong 1 khung cố định của nửa mình
    /// (x 0.04-0.46 / 0.54-0.96, y 0.10-0.85 so với parent của nút — PHẢI khớp hằng halfLeft/halfRight/yMin/yMax trong ShowBoxes).
    /// Vì vị trí nút hiện tại là của câu TRƯỚC nên không dùng được → lấy cả khung.
    /// playerIndex &lt; 0 → [trái, phải]. Không có parent → rơi về <see cref="ButtonZones"/>.
    /// </summary>
    public static Rect[] PlanetAreaZones(int playerIndex, UnityEngine.UI.Button[] p1, UnityEngine.UI.Button[] p2)
    {
        RectTransform Parent(UnityEngine.UI.Button[] bs)
        {
            if (bs != null) foreach (var b in bs) if (b != null && b.transform.parent is RectTransform p) return p;
            return null;
        }
        Rect? Side(UnityEngine.UI.Button[] bs, float x0, float x1)
        {
            var p = Parent(bs);
            if (p == null) return null;
            return WorldRectFromPct(p, x0 * 100f, (1f - 0.85f) * 100f, (x1 - x0) * 100f, (0.85f - 0.10f) * 100f);
        }
        var l = Side(p1, 0.04f, 0.46f); var r = Side(p2, 0.54f, 0.96f);
        if (playerIndex == 0) return l.HasValue ? new[] { l.Value } : ButtonZones(0, p1, p2);
        if (playerIndex > 0)  return r.HasValue ? new[] { r.Value } : ButtonZones(1, p1, p2);
        return (l.HasValue && r.HasValue) ? new[] { l.Value, r.Value } : ButtonZones(-1, p1, p2);
    }

    /// <summary>
    /// Như <see cref="ButtonZones"/> nhưng cho bất kỳ Component có RectTransform (ButtonItem, Image...).
    /// team null → [trái, phải] (thiếu 1 bên → null).
    /// </summary>
    public static Rect[] SideZones(Team? team, System.Collections.Generic.IEnumerable<Component> left,
                                   System.Collections.Generic.IEnumerable<Component> right)
    {
        if (team.HasValue) return ZonesOf(ToRects(team.Value == Team.Left ? left : right));
        var l = ZonesOf(ToRects(left)); var r = ZonesOf(ToRects(right));
        return (l != null && r != null) ? new[] { l[0], r[0] } : null;
    }

    static System.Collections.Generic.IEnumerable<RectTransform> ToRects(System.Collections.Generic.IEnumerable<Component> cs)
    {
        if (cs == null) yield break;
        foreach (var c in cs) if (c != null) yield return c.transform as RectTransform;
    }

    static System.Collections.Generic.IEnumerable<RectTransform> ToRects(UnityEngine.UI.Button[] bs)
    {
        if (bs == null) yield break;
        foreach (var b in bs) if (b != null) yield return b.transform as RectTransform;
    }

    /// <summary>% (gốc trên-trái, 0-100) bên trong <paramref name="parent"/> → world-space.</summary>
    public static Rect WorldRectFromPct(RectTransform parent, float xPct, float yPct, float wPct, float hPct)
    {
        var p = WorldRectOf(parent);
        float w = p.width * wPct / 100f, h = p.height * hPct / 100f;
        return new Rect(p.x + p.width * xPct / 100f, p.yMax - p.height * yPct / 100f - h, w, h);
    }

    public static Rect Union(Rect a, Rect b)
        => Rect.MinMaxRect(Mathf.Min(a.xMin, b.xMin), Mathf.Min(a.yMin, b.yMin),
                           Mathf.Max(a.xMax, b.xMax), Mathf.Max(a.yMax, b.yMax));

    // ── Internals ─────────────────────────────────────────────────────────────

    /// <summary>
    /// Nhiều controller truyền gameView.GetComponent&lt;RectTransform&gt;(), nhưng view có thể nằm trên
    /// object gốc chỉ có Transform thường (vd AddNumberGame/SubNumberGame) → null, hoặc nằm ngoài Canvas.
    /// Khi đó vùng clear bị tạo ngoài Canvas (phủ cả 2 bên, nhận click của bên kia → không bao giờ clear)
    /// hoặc crash. Fallback: dùng Canvas gốc (không phải World Space) của scene.
    /// </summary>
    static RectTransform ResolveRoot(RectTransform root)
    {
        if (root != null && root.GetComponentInParent<Canvas>() != null) return root;

        foreach (var c in FindObjectsOfType<Canvas>())
        {
            if (c.isRootCanvas && c.renderMode != RenderMode.WorldSpace)
                return c.transform as RectTransform;
        }
        Debug.LogWarning("NDL: FloorZoneClearer — không tìm thấy Canvas gốc, bỏ qua chờ clear.");
        return null;
    }

    const float ZONE_PAD = 0.015f; // đệm quanh vùng đáp án (tỉ lệ cạnh vùng clearer) — chân đứng sát mép ô vẫn tính

    static FloorZoneClearer Build(string name, RectTransform root, Vector2 aMin, Vector2 aMax,
                                  Vector2[] labels, Action onDone, Rect[] zones)
    {
        var go = new GameObject(name);
        var rt = go.AddComponent<RectTransform>();
        rt.SetParent(root, false);
        rt.anchorMin = aMin;
        rt.anchorMax = aMax;
        rt.offsetMin = rt.offsetMax = Vector2.zero;
        rt.SetAsLastSibling();

        var cv = go.AddComponent<Canvas>();
        cv.overrideSorting = true;
        cv.sortingOrder    = 20;
        go.AddComponent<GraphicRaycaster>();

        var img = go.AddComponent<Image>();
        img.color = Color.clear;

        foreach (var l in labels) BuildLabel(rt, l.x, l.y);

        // Có vùng đáp án: thân clearer KHÔNG nhận raycast, chỉ các "catcher" con phủ đúng vùng đó nhận
        // (click nổi bọt lên FloorZoneClearer ở cha). Không có vùng hợp lệ → giữ nguyên cả nửa/cả màn hình.
        if (zones != null && zones.Length > 0)
        {
            int made = 0;
            foreach (var z in zones) if (AddCatcher(rt, z)) made++;
            if (made > 0) img.raycastTarget = false;
        }

        var c = go.AddComponent<FloorZoneClearer>();
        c._onDone        = onDone;
        c._lastClickTime = Time.time;
        c.StartCoroutine(c.Run());
        return c;
    }

    /// <summary>Tạo ô bắt chạm phủ <paramref name="world"/> (giao với clearer, + đệm). false nếu vùng không giao.</summary>
    static bool AddCatcher(RectTransform parent, Rect world)
    {
        var r = parent.rect;
        if (r.width <= 0f || r.height <= 0f) return false;
        Vector3 a = parent.InverseTransformPoint(new Vector3(world.xMin, world.yMin, 0f));
        Vector3 b = parent.InverseTransformPoint(new Vector3(world.xMax, world.yMax, 0f));
        float x0 = Mathf.Min(a.x, b.x), x1 = Mathf.Max(a.x, b.x);
        float y0 = Mathf.Min(a.y, b.y), y1 = Mathf.Max(a.y, b.y);
        // local → anchor 0..1 trong clearer, thêm đệm, cắt về trong clearer
        float ax0 = (x0 - r.xMin) / r.width  - ZONE_PAD, ax1 = (x1 - r.xMin) / r.width  + ZONE_PAD;
        float ay0 = (y0 - r.yMin) / r.height - ZONE_PAD, ay1 = (y1 - r.yMin) / r.height + ZONE_PAD;
        ax0 = Mathf.Clamp01(ax0); ax1 = Mathf.Clamp01(ax1); ay0 = Mathf.Clamp01(ay0); ay1 = Mathf.Clamp01(ay1);
        if (ax1 - ax0 < 0.005f || ay1 - ay0 < 0.005f) return false;

        var go = new GameObject("ZoneCatcher");
        var crt = go.AddComponent<RectTransform>();
        crt.SetParent(parent, false);
        crt.anchorMin = new Vector2(ax0, ay0);
        crt.anchorMax = new Vector2(ax1, ay1);
        crt.offsetMin = crt.offsetMax = Vector2.zero;
        crt.SetAsFirstSibling(); // dưới nhãn (nhãn không raycast nên không ảnh hưởng)
        var ci = go.AddComponent<Image>();
        ci.color = Color.clear;
        return true;
    }

    static FloorZoneClearer Create(RectTransform parent, Action onDone, float labelXMin, float labelXMax)
    {
        var go = new GameObject("_FloorZoneClearer");
        var rt = go.AddComponent<RectTransform>();
        rt.SetParent(parent, false);
        rt.anchorMin = Vector2.zero;
        rt.anchorMax = Vector2.one;
        rt.offsetMin = rt.offsetMax = Vector2.zero;

        var cv = go.AddComponent<Canvas>();
        cv.overrideSorting = true;
        cv.sortingOrder    = 20;
        go.AddComponent<GraphicRaycaster>();

        var img = go.AddComponent<Image>();
        img.color = Color.clear;

        BuildLabel(rt, labelXMin, labelXMax);

        var c = go.AddComponent<FloorZoneClearer>();
        c._onDone        = onDone;
        c._lastClickTime = Time.time;
        c.StartCoroutine(c.Run());
        return c;
    }

    static void BuildLabel(RectTransform parent, float xMin, float xMax)
    {
        var go = new GameObject("HintLabel");
        var rt = go.AddComponent<RectTransform>();
        rt.SetParent(parent, false);
        rt.anchorMin = new Vector2(xMin, 0.1f);
        rt.anchorMax = new Vector2(xMax, 0.4f);
        rt.offsetMin = rt.offsetMax = Vector2.zero;

        var bgImg = go.AddComponent<Image>();
        bgImg.color         = new Color(0f, 0f, 0f, 0.75f);
        bgImg.raycastTarget = false;

        var textGo = new GameObject("Text");
        var textRt = textGo.AddComponent<RectTransform>();
        textRt.SetParent(rt, false);
        textRt.anchorMin = Vector2.zero;
        textRt.anchorMax = Vector2.one;
        textRt.offsetMin = textRt.offsetMax = Vector2.zero;

        var tmp = textGo.AddComponent<TextMeshProUGUI>();
        tmp.text          = "Go to START position!";
        tmp.fontSize      = 48f;
        tmp.fontStyle     = FontStyles.Bold;
        tmp.alignment     = TextAlignmentOptions.Center;
        tmp.color         = new Color(1f, 0.92f, 0.2f, 1f);
        tmp.raycastTarget = false;
    }

    public void OnPointerClick(PointerEventData _) => _lastClickTime = Time.time;

    IEnumerator Run()
    {
        while (Time.time - _lastClickTime < EXIT_DELAY)
            yield return null;

        var cb = _onDone;
        Destroy(gameObject);
        cb?.Invoke();
    }
}
