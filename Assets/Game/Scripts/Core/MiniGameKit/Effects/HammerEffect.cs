using System;
using System.Collections;
using UnityEngine;
using UnityEngine.UI;

/// <summary>Búa đập xuống (web v4.25, runHammer): búa vung từ trên-phải (nửa phải: trên-trái, flip) đập trúng TÂM ô, nảy nhẹ rồi mờ; chấn động vòng trắng tại chỗ đập;
/// burst&gt;=0.5 → ô nổ tung (BurstEffect) đúng lúc búa chạm. Búa nằm ở lớp riêng của host (cha của target) nên không bị khung ô cắt.
/// Ảnh búa: asset "bua.png" của game (đầu búa ở TRÊN, cán thẳng xuống DƯỚI) qua <see cref="Configure"/>; không có thì dùng búa ghép từ hình chữ nhật.
/// Tham số: duration (0.55s), size (× cạnh nhỏ ô, 1.1), burst, flip.</summary>
public class HammerEffect : IVisualEffect
{
    static Func<Sprite> _provider;
    static Sprite _custom;
    static bool _resolved;

    /// <summary>Controller đăng ký cách lấy ảnh bua.png của game đang chạy (gọi mỗi lần dựng game; reset cache).</summary>
    public static void Configure(Func<Sprite> provider) { _provider = provider; _custom = null; _resolved = false; }

    static Sprite CustomSprite()
    {
        if (!_resolved) { _resolved = true; _custom = _provider != null ? _provider() : null; }
        return _custom;
    }

    public IEnumerator Play(RectTransform target, EffectParams p, MonoBehaviour runner)
    {
        if (target == null) yield break;
        var host = target.parent as RectTransform;
        if (host == null) yield break;

        float dur = p.duration > 0f ? Mathf.Max(0.2f, p.duration) : 0.55f;
        var corners = new Vector3[4];
        target.GetWorldCorners(corners);
        Vector2 lo = host.InverseTransformPoint(corners[0]), hi = host.InverseTransformPoint(corners[2]);
        Vector2 c = (lo + hi) * 0.5f;                       // toạ độ so với pivot của host (dùng với localPosition)
        float cell = Mathf.Min(Mathf.Abs(hi.x - lo.x), Mathf.Abs(hi.y - lo.y));
        if (cell < 1f) yield break;

        bool flip = p.flip >= 0.5f;
        float sg = flip ? -1f : 1f;
        float H = cell * (p.size > 0f ? p.size : 1.1f) * 1.3f, W = H * 100f / 130f;
        float L = H * 0.86f;                                // từ chốt (đáy cán) tới tâm đầu búa
        float aStrike = -80f * sg, aUp = -5f * sg, aBounce = -68f * sg;   // góc kiểu CSS (dương = theo chiều kim đồng hồ)
        float rad = aStrike * Mathf.Deg2Rad;
        Vector2 pivot = new Vector2(c.x - L * Mathf.Sin(rad), c.y - L * Mathf.Cos(rad));   // chốt sao cho đầu búa trúng tâm ô

        var layer = new GameObject("HammerLayer", typeof(RectTransform));
        var lrt = (RectTransform)layer.transform;
        lrt.SetParent(host, false);
        lrt.anchorMin = lrt.anchorMax = new Vector2(0.5f, 0.5f);
        lrt.sizeDelta = Vector2.zero;
        lrt.localPosition = Vector3.zero;
        var parentCanvas = target.GetComponentInParent<Canvas>();
        var cv = layer.AddComponent<Canvas>();
        cv.overrideSorting = true;
        cv.sortingOrder = (parentCanvas != null ? parentCanvas.sortingOrder : 0) + 2;

        // Búa: gốc xoay ở ĐÁY cán (pivot 0.5,0).
        var hamGo = new GameObject("Hammer", typeof(RectTransform), typeof(CanvasGroup));
        var hrt = (RectTransform)hamGo.transform;
        hrt.SetParent(lrt, false);
        hrt.anchorMin = hrt.anchorMax = new Vector2(0.5f, 0.5f);
        hrt.pivot = new Vector2(0.5f, 0f);
        hrt.sizeDelta = new Vector2(W, H);
        hrt.localPosition = pivot;
        hrt.localScale = new Vector3(flip ? -1f : 1f, 1f, 1f);
        var hcg = hamGo.GetComponent<CanvasGroup>();
        hcg.alpha = 0f; hcg.blocksRaycasts = false; hcg.interactable = false;
        BuildHammerArt(hrt, W, H);

        float t = 0f;
        bool impacted = false;
        float ringStart = dur * 0.42f;
        RectTransform ring = null; Image ringImg = null;
        float ringSize = cell * 0.9f * 1.3f;
        while (t < dur + 0.08f)
        {
            t += Time.deltaTime;
            float u = Mathf.Clamp01(t / dur);
            Pose(u, aUp, aStrike, aBounce, sg, out float ang, out float op);
            if (hrt != null)
            {
                hrt.localRotation = Quaternion.Euler(0f, 0f, -ang);   // CSS rotate dương = cùng chiều kim đồng hồ; Unity z dương = ngược lại
                hcg.alpha = op;
            }
            if (!impacted && t >= ringStart)
            {
                impacted = true;
                ringImg = NewRing(lrt, c, cell * 0.9f);
                ring = ringImg.rectTransform;
                if ((p.burst) >= 0.5f && target != null)
                    runner.StartCoroutine(new BurstEffect().Play(target, new EffectParams { duration = 0.55f, pieces = 16f, spread = 0.9f }, runner));
            }
            if (ring != null)
            {
                float rt = Mathf.Clamp01((t - ringStart) / (dur * 0.5f));
                float e = 1f - (1f - rt) * (1f - rt);
                ring.localScale = Vector3.one * Mathf.Lerp(0.3f, 1.3f, e);
                ringImg.color = new Color(1f, 1f, 1f, 0.9f * (1f - rt));
            }
            yield return null;
        }
        if (layer != null) UnityEngine.Object.Destroy(layer);
    }

    /// <summary>Keyframe web: (0: aUp, op0) → (0.18: aUp-8, 1) → (0.42: aStrike, 1, ease-out) → (0.6: aBounce) → (0.75: aStrike+4) → (1: giữ, op0).</summary>
    static void Pose(float u, float aUp, float aStrike, float aBounce, float sg, out float ang, out float op)
    {
        float[] ts = { 0f, 0.18f, 0.42f, 0.6f, 0.75f, 1f };
        float[] a = { aUp, aUp - 8f * sg, aStrike, aBounce, aStrike + 4f * sg, aStrike + 4f * sg };
        float[] o = { 0f, 1f, 1f, 1f, 1f, 0f };
        int i = 0;
        while (i < ts.Length - 2 && u > ts[i + 1]) i++;
        float k = Mathf.Clamp01((u - ts[i]) / (ts[i + 1] - ts[i]));
        if (i == 1) k = 1f - (1f - k) * (1f - k) * (1f - k);   // đoạn đập xuống: tăng tốc rồi dừng gắt (ease-out như web)
        else if (i == 0) k = k * k;
        ang = Mathf.Lerp(a[i], a[i + 1], k);
        op = Mathf.Lerp(o[i], o[i + 1], k);
    }

    static Image NewRing(RectTransform parent, Vector2 pos, float size)
    {
        var go = new GameObject("Shock", typeof(RectTransform), typeof(Image));
        var rt = (RectTransform)go.transform;
        rt.SetParent(parent, false);
        rt.anchorMin = rt.anchorMax = new Vector2(0.5f, 0.5f);
        rt.sizeDelta = new Vector2(size, size);
        rt.localPosition = pos;
        var img = go.GetComponent<Image>();
        img.sprite = RuntimeShapeSprites.GetRing();
        img.raycastTarget = false;
        return img;
    }

    static void BuildHammerArt(RectTransform root, float W, float H)
    {
        var custom = CustomSprite();
        if (custom != null)
        {
            var go = new GameObject("Art", typeof(RectTransform), typeof(Image));
            var rt = (RectTransform)go.transform;
            rt.SetParent(root, false);
            rt.anchorMin = Vector2.zero; rt.anchorMax = Vector2.one; rt.offsetMin = rt.offsetMax = Vector2.zero;
            var im = go.GetComponent<Image>();
            im.sprite = custom; im.preserveAspect = true; im.raycastTarget = false;
            return;
        }
        // Búa vẽ sẵn — toạ độ theo viewBox 100×130 của web (y xuống).
        float k = H / 130f;
        Color outline = new Color32(0x3a, 0x22, 0x10, 255);
        Block(root, k, 43, 34, 14, 92, outline, 4);                                  // cán (viền)
        Block(root, k, 43, 34, 14, 92, new Color32(0xc8, 0x84, 0x3f, 255), 0);
        Block(root, k, 47, 40, 4, 80, new Color32(0xe8, 0xb0, 0x73, 255), 0);        // vệt sáng cán
        Block(root, k, 8, 6, 84, 36, outline, 4);                                    // đầu búa
        Block(root, k, 8, 6, 84, 36, new Color32(0xe8, 0x46, 0x3c, 255), 0);
        Block(root, k, 14, 11, 72, 9, new Color32(0xff, 0x8f, 0x86, 255), 0);
        Block(root, k, 2, 9, 12, 30, outline, 4);                                    // hai nắp bạc
        Block(root, k, 2, 9, 12, 30, new Color32(0x9a, 0xa3, 0xad, 255), 0);
        Block(root, k, 86, 9, 12, 30, outline, 4);
        Block(root, k, 86, 9, 12, 30, new Color32(0x9a, 0xa3, 0xad, 255), 0);
    }

    /// <summary>Hình chữ nhật (x,y,w,h theo viewBox, y xuống); `grow` > 0 = nở ra mỗi cạnh (làm viền).</summary>
    static void Block(RectTransform root, float k, float x, float y, float w, float h, Color col, float grow)
    {
        var go = new GameObject("r", typeof(RectTransform), typeof(Image));
        var rt = (RectTransform)go.transform;
        rt.SetParent(root, false);
        rt.anchorMin = rt.anchorMax = new Vector2(0.5f, 0f);
        rt.pivot = new Vector2(0.5f, 0.5f);
        rt.sizeDelta = new Vector2((w + 2f * grow) * k, (h + 2f * grow) * k);
        rt.anchoredPosition = new Vector2((x + w / 2f - 50f) * k, (130f - (y + h / 2f)) * k);
        var im = go.GetComponent<Image>();
        im.color = col; im.raycastTarget = false;
    }
}
