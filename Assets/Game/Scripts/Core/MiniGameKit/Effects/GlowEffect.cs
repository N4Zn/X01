using System.Collections;
using UnityEngine;
using UnityEngine.UI;

/// <summary>Sáng lên tại chỗ (web v4.26+, nhánh 'Glow' của runCorrectRemove): target (thường là BẢN SAO của đáp án đúng, controller giữ nó tới hết round) đứng yên,
/// phồng 1→1.18→1 trong `duration`. Các phần phụ là CON của target nên bị huỷ cùng nó khi round mới:
/// glow&gt;=0.5 quầng vàng nhấp nháy sau vật · ring&gt;=0.5 vòng đỏ khoanh quanh vật · tick&gt;=0.5 dấu tích xanh nảy nhẹ giữa vật.
/// Chấm "vùng thu thập" (dot) do controller dựng vì cần biết ô kế tiếp. Khác web: vòng đỏ khoanh cả khung ô (không đo vùng alpha của ảnh).</summary>
public class GlowEffect : IVisualEffect
{
    /// <summary>Độ dày nét vòng đỏ (đơn vị canvas, canvas tham chiếu 1024×600) — cố định cho mọi cỡ đáp án.</summary>
    const float RingStrokePx = 8f;

    public IEnumerator Play(RectTransform target, EffectParams p, MonoBehaviour runner)
    {
        if (target == null) yield break;
        float dur = p.duration > 0f ? Mathf.Max(0.1f, p.duration) : 0.35f;
        Rect r = target.rect;
        float w = Mathf.Abs(r.width), h = Mathf.Abs(r.height);
        float minSide = Mathf.Min(w, h);
        var circle = RuntimeShapeSprites.GetCircle();

        RectTransform ring = null, tick = null;
        CanvasGroup ringCg = null;
        float tickSize = 0f;

        if (p.glow >= 0.5f)
        {
            var halo = NewImage(target, "Halo", circle, new Color(1f, 0.88f, 0.2f, 0.5f));
            halo.rectTransform.anchorMin = halo.rectTransform.anchorMax = new Vector2(0.5f, 0.5f);
            float d = Mathf.Max(w, h) * 1.3f;
            halo.rectTransform.sizeDelta = new Vector2(d, d);
            halo.rectTransform.anchoredPosition = Vector2.zero;
            halo.transform.SetAsFirstSibling();
            halo.gameObject.AddComponent<GlowPulse>().Setup(halo, null);
        }
        if (p.ring >= 0.5f)
        {
            float m = Mathf.Min(w, h) * 0.16f + 8f;
            // Nét vòng CỐ ĐỊNH (RingStrokePx) — sprite bake đúng cỡ vòng nên đáp án to không làm nét dày theo.
            var im = NewImage(target, "RedRing", RuntimeShapeSprites.GetRing(w + 2f * m, h + 2f * m, RingStrokePx), new Color(0.91f, 0.14f, 0.12f, 1f));
            ring = im.rectTransform;
            ring.anchorMin = Vector2.zero; ring.anchorMax = Vector2.one;
            ring.offsetMin = new Vector2(-m, -m); ring.offsetMax = new Vector2(m, m);
            ringCg = im.gameObject.AddComponent<CanvasGroup>();
            ringCg.alpha = 0f; ringCg.blocksRaycasts = false;
        }
        if (p.tick >= 0.5f)
        {
            tickSize = Mathf.Clamp(minSide * 0.42f, 34f, 90f);
            var rim = NewImage(target, "Tick", circle, Color.white);
            tick = rim.rectTransform;
            tick.anchorMin = tick.anchorMax = new Vector2(0.5f, 0.5f);
            tick.sizeDelta = new Vector2(tickSize, tickSize);
            tick.anchoredPosition = Vector2.zero;
            float border = Mathf.Max(3f, tickSize * 0.08f);
            var fill = NewImage(tick, "Fill", circle, new Color32(0x2e, 0xc0, 0x4f, 255));
            fill.rectTransform.anchorMin = Vector2.zero; fill.rectTransform.anchorMax = Vector2.one;
            fill.rectTransform.offsetMin = new Vector2(border, border); fill.rectTransform.offsetMax = new Vector2(-border, -border);
            var chk = NewImage(tick, "Check", RuntimeShapeSprites.GetCheck(), Color.white);
            chk.rectTransform.anchorMin = new Vector2(0.14f, 0.14f); chk.rectTransform.anchorMax = new Vector2(0.86f, 0.86f);
            chk.rectTransform.offsetMin = chk.rectTransform.offsetMax = Vector2.zero;
            tick.localScale = Vector3.zero;
        }

        float introDur = dur + 0.2f;
        Vector3 baseScale = target.localScale;
        float t = 0f;
        while (t < introDur)
        {
            t += Time.deltaTime;
            if (target == null) yield break;
            // Phồng 1 → 1.18 (ease-out) → 1 trong `dur`.
            float u = Mathf.Clamp01(t / dur);
            target.localScale = baseScale * (1f + 0.18f * Mathf.Sin(u * Mathf.PI));
            float v = Mathf.Clamp01(t / introDur);
            if (ring != null)
            {
                float s = v < 0.65f ? Mathf.Lerp(1.35f, 0.95f, v / 0.65f) : Mathf.Lerp(0.95f, 1f, (v - 0.65f) / 0.35f);
                float rot = v < 0.65f ? Mathf.Lerp(-12f, 3f, v / 0.65f) : Mathf.Lerp(3f, 0f, (v - 0.65f) / 0.35f);
                ring.localScale = Vector3.one * s;
                ring.localRotation = Quaternion.Euler(0f, 0f, -rot);
                ringCg.alpha = Mathf.Clamp01(v / 0.65f);
            }
            if (tick != null)
            {
                float s = v < 0.6f ? Mathf.Lerp(0f, 1.3f, v / 0.6f) : Mathf.Lerp(1.3f, 1f, (v - 0.6f) / 0.4f);
                float rot = v < 0.6f ? Mathf.Lerp(-30f, 8f, v / 0.6f) : Mathf.Lerp(8f, 0f, (v - 0.6f) / 0.4f);
                tick.localScale = Vector3.one * s;
                tick.localRotation = Quaternion.Euler(0f, 0f, -rot);
            }
            yield return null;
        }
        if (target == null) yield break;
        target.localScale = baseScale;
        if (ring != null) { ring.localScale = Vector3.one; ring.localRotation = Quaternion.identity; ringCg.alpha = 1f; }
        if (tick != null)
        {
            tick.localScale = Vector3.one; tick.localRotation = Quaternion.identity;
            tick.gameObject.AddComponent<GlowPulse>().Setup(null, tick);   // nảy nhẹ mãi tới khi bản sao bị huỷ
        }
    }

    static Image NewImage(RectTransform parent, string name, Sprite sprite, Color col)
    {
        var go = new GameObject(name, typeof(RectTransform), typeof(Image));
        var rt = (RectTransform)go.transform;
        rt.SetParent(parent, false);
        var im = go.GetComponent<Image>();
        im.sprite = sprite; im.color = col; im.raycastTarget = false;
        return im;
    }
}

/// <summary>Chuyển động lặp của Glow (quầng nhấp nháy / dấu tích nảy) — chạy theo Update để không giữ coroutine suốt round; tự dừng khi object bị huỷ.</summary>
public class GlowPulse : MonoBehaviour
{
    Image _halo;
    RectTransform _tick;
    Vector2 _tickBase;
    float _t0;

    public void Setup(Image halo, RectTransform tick)
    {
        _halo = halo; _tick = tick; _t0 = Time.time;
        if (tick != null) _tickBase = tick.anchoredPosition;
    }

    void Update()
    {
        float t = Time.time - _t0;
        if (_halo != null)
        {
            float k = 0.5f + 0.5f * Mathf.Sin(t * Mathf.PI / 0.6f);          // chu kỳ 1.2s
            var c = _halo.color; c.a = Mathf.Lerp(0.3f, 0.62f, k); _halo.color = c;
        }
        if (_tick != null)
        {
            float ph = (t % 1f);                                              // chu kỳ 1s: nảy lên ở 40% đầu rồi nghỉ
            float k = ph < 0.4f ? Mathf.Sin(ph / 0.4f * Mathf.PI) : 0f;
            _tick.anchoredPosition = _tickBase + new Vector2(0f, _tick.sizeDelta.y * 0.14f * k);
            _tick.localScale = Vector3.one * (1f + 0.12f * k);
        }
    }
}
