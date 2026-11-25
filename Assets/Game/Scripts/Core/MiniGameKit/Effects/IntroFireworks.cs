using System;
using System.Collections;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.UI;

/// <summary>Pháo nổ đầu lượt (web v4.32, runIntroFireworks): các ô câu hỏi có `introFirework` ẩn lúc mở câu; chờ 0.25s, MỘT quả pháo bay từ đáy `host` lên giữa đám ô (0.6s)
/// → nổ to (chớp sáng + 36 tia, 1s) → tất cả ô bung ra cùng lúc (phóng 0.2 → 1.15 → 1, 0.45s). Lớp pháo là con của host (overrideSorting), tự xoá sau ~1.2s.
/// Controller phải đặt sẵn slot ở trạng thái ẩn (alpha 0, scale 0.2) — xem <see cref="Hide"/>.</summary>
public static class IntroFireworks
{
    public const float StartDelay = 0.25f, RiseTime = 0.6f, RayTime = 1f, PopTime = 0.45f;
    static readonly Color[] Cols =
    {
        new Color32(0xff, 0xd3, 0x5a, 255), new Color32(0xff, 0x5f, 0xa8, 255), new Color32(0x5f, 0xe3, 0xff, 255),
        new Color32(0x7d, 0xff, 0x6a, 255), new Color32(0xc0, 0x7b, 0xff, 255), Color.white,
    };

    /// <summary>Đặt 1 ô vào trạng thái ẩn trước khi pháo nổ.</summary>
    public static void Hide(RectTransform root, CanvasGroup group)
    {
        if (root != null) root.localScale = Vector3.one * 0.2f;
        if (group != null) group.alpha = 0f;
    }

    /// <summary>`slots[i]` đi với `groups[i]` (CanvasGroup của ô, có thể null). `onLayer` nhận lớp pháo để caller huỷ khi đổi câu giữa chừng.</summary>
    public static IEnumerator Run(RectTransform host, IList<RectTransform> slots, IList<CanvasGroup> groups, int sortingOrder, Action<GameObject> onLayer)
    {
        yield return new WaitForSeconds(StartDelay);
        if (host == null) yield break;

        // Hộp bao của các ô (toạ độ cục bộ của host).
        float x0 = float.MaxValue, y0 = float.MaxValue, x1 = float.MinValue, y1 = float.MinValue;
        var corners = new Vector3[4];
        int live = 0;
        foreach (var s in slots)
        {
            if (s == null) continue;
            s.GetWorldCorners(corners);
            Vector2 lo = host.InverseTransformPoint(corners[0]), hi = host.InverseTransformPoint(corners[2]);
            x0 = Mathf.Min(x0, Mathf.Min(lo.x, hi.x)); x1 = Mathf.Max(x1, Mathf.Max(lo.x, hi.x));
            y0 = Mathf.Min(y0, Mathf.Min(lo.y, hi.y)); y1 = Mathf.Max(y1, Mathf.Max(lo.y, hi.y));
            live++;
        }
        if (live == 0) yield break;
        Vector2 c = new Vector2((x0 + x1) * 0.5f, (y0 + y1) * 0.5f);
        float size = Mathf.Max(x1 - x0, y1 - y0) * 0.9f;
        float bottom = host.rect.yMin;
        float hostH = host.rect.height;

        var layer = new GameObject("IntroFireworks", typeof(RectTransform));
        var lrt = (RectTransform)layer.transform;
        lrt.SetParent(host, false);
        lrt.anchorMin = lrt.anchorMax = new Vector2(0.5f, 0.5f);
        lrt.sizeDelta = Vector2.zero;
        lrt.localPosition = Vector3.zero;
        var cv = layer.AddComponent<Canvas>();
        cv.overrideSorting = true; cv.sortingOrder = sortingOrder;
        onLayer?.Invoke(layer);

        var circle = RuntimeShapeSprites.GetCircle();

        // 1) Quả pháo bay lên.
        float rs = Mathf.Max(10f, hostH * 0.018f);
        var rk = NewImage(lrt, "Rocket", null, new Color32(0xff, 0xd3, 0x5a, 255));
        rk.rectTransform.sizeDelta = new Vector2(rs, rs * 3.5f);
        float startY = bottom - rs * 3.5f;
        for (float t = 0f; t < RiseTime; t += Time.deltaTime)
        {
            float u = Mathf.Clamp01(t / RiseTime);
            float e = 1f - (1f - u) * (1f - u);
            rk.rectTransform.localPosition = new Vector3(c.x, Mathf.Lerp(startY, c.y, e), 0f);
            yield return null;
        }
        UnityEngine.Object.Destroy(rk.gameObject);

        // 2) Chớp sáng + tia.
        var flash = NewImage(lrt, "Flash", circle, new Color(1f, 0.93f, 0.55f, 0.9f));
        flash.rectTransform.sizeDelta = new Vector2(size, size);
        flash.rectTransform.localPosition = c;
        const int n = 36;
        var rays = new Image[n];
        var dirs = new Vector2[n];
        var lens = new float[n];
        float rw = Mathf.Max(4f, size * 0.018f), rh = size * 0.14f;
        for (int i = 0; i < n; i++)
        {
            float a = i / (float)n * Mathf.PI * 2f + (UnityEngine.Random.value - 0.5f) * 0.15f;
            dirs[i] = new Vector2(Mathf.Cos(a), Mathf.Sin(a));
            lens[i] = size * (0.42f + UnityEngine.Random.value * 0.18f);
            var im = NewImage(lrt, "Ray", null, Cols[i % Cols.Length]);
            im.rectTransform.sizeDelta = new Vector2(rw, rh);
            im.rectTransform.localRotation = Quaternion.Euler(0f, 0f, a * Mathf.Rad2Deg - 90f);
            rays[i] = im;
        }

        float total = Mathf.Max(RayTime, PopTime);
        for (float t = 0f; t < total; t += Time.deltaTime)
        {
            // chớp: scale 0.15 → 1.3, mờ dần trong 0.65s
            float fu = Mathf.Clamp01(t / 0.65f);
            if (flash != null)
            {
                flash.rectTransform.localScale = Vector3.one * Mathf.Lerp(0.15f, 1.3f, 1f - (1f - fu) * (1f - fu));
                var fc = flash.color; fc.a = 0.9f * (1f - fu); flash.color = fc;
            }
            // tia: đi ra 0 → len (60% đầu) → len×1.12, thu ngắn dần, mờ ở cuối
            float ru = Mathf.Clamp01(t / RayTime);
            for (int i = 0; i < n; i++)
            {
                if (rays[i] == null) continue;
                float d = ru < 0.6f ? Mathf.Lerp(0f, lens[i], 1f - Mathf.Pow(1f - ru / 0.6f, 2f))
                                    : Mathf.Lerp(lens[i], lens[i] * 1.12f, (ru - 0.6f) / 0.4f);
                float sy = ru < 0.6f ? Mathf.Lerp(0.3f, 1f, ru / 0.6f) : Mathf.Lerp(1f, 0.4f, (ru - 0.6f) / 0.4f);
                rays[i].rectTransform.localPosition = c + dirs[i] * (d + rh * sy * 0.5f);
                rays[i].rectTransform.localScale = new Vector3(1f, sy, 1f);
                var rc = rays[i].color; rc.a = ru < 0.6f ? 1f : Mathf.Lerp(1f, 0f, (ru - 0.6f) / 0.4f); rays[i].color = rc;
            }
            // các ô bung ra: scale 0.2 → 1.15 (60%) → 1; alpha 0 → 1
            float pu = Mathf.Clamp01(t / PopTime);
            float ps = pu < 0.6f ? Mathf.Lerp(0.2f, 1.15f, pu / 0.6f) : Mathf.Lerp(1.15f, 1f, (pu - 0.6f) / 0.4f);
            for (int i = 0; i < slots.Count; i++)
            {
                if (slots[i] != null) slots[i].localScale = Vector3.one * ps;
                if (groups != null && i < groups.Count && groups[i] != null) groups[i].alpha = Mathf.Clamp01(pu / 0.6f);
            }
            yield return null;
        }
        for (int i = 0; i < slots.Count; i++)
        {
            if (slots[i] != null) slots[i].localScale = Vector3.one;
            if (groups != null && i < groups.Count && groups[i] != null) groups[i].alpha = 1f;
        }
        if (layer != null) UnityEngine.Object.Destroy(layer);
    }

    static Image NewImage(RectTransform parent, string name, Sprite sprite, Color col)
    {
        var go = new GameObject(name, typeof(RectTransform), typeof(Image));
        var rt = (RectTransform)go.transform;
        rt.SetParent(parent, false);
        rt.anchorMin = rt.anchorMax = new Vector2(0.5f, 0.5f);
        var im = go.GetComponent<Image>();
        im.sprite = sprite; im.color = col; im.raycastTarget = false;
        return im;
    }
}
