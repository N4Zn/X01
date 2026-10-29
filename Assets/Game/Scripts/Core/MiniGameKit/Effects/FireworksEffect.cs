using System.Collections;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.UI;

/// <summary>Pháo hoa: bắn lần lượt `loops` (mặc định 5) quả pháo nhiều màu ở NỬA TRÊN vùng chứa (host = cha của target), mỗi quả `pieces` (22) hạt toả
/// tròn ra, rơi nhẹ rồi mờ. Không động tới target (khác Burst) nên gắn được vào onCorrectTap của đáp án cuối: đáp án vẫn chạy hiệu ứng riêng.
/// `duration` = tổng thời gian (1.4s), `spread` = bán kính quả pháo theo cạnh nhỏ của host (0.2). Hạt nằm ở lớp riêng nên chạy tiếp dù target bị huỷ.
/// Bản web: runFireworks trong game_builder.</summary>
public class FireworksEffect : IVisualEffect
{
    static readonly Color[] Palette =
    {
        new Color(1f, 0.35f, 0.3f), new Color(1f, 0.78f, 0.15f), new Color(0.3f, 0.85f, 0.4f),
        new Color(0.3f, 0.65f, 1f), new Color(0.75f, 0.4f, 0.95f), new Color(1f, 0.55f, 0.15f), new Color(0.2f, 0.85f, 0.85f),
    };

    struct Piece { public RectTransform rt; public Image img; public Vector2 origin, dir; public float start, life, rot, size; public Color col; public bool light; }

    public IEnumerator Play(RectTransform target, EffectParams p, MonoBehaviour runner)
    {
        if (target == null) yield break;
        var host = target.parent as RectTransform;
        if (host == null) yield break;

        float dur = p.duration > 0f ? Mathf.Max(0.6f, p.duration) : 1.4f;
        int bursts = p.loops > 0 ? Mathf.Clamp(p.loops, 1, 12) : 5;
        int n = p.pieces > 0f ? Mathf.Max(6, Mathf.RoundToInt(p.pieces)) : 22;
        float spreadK = p.spread > 0f ? p.spread : 0.2f;
        Rect hr = host.rect;
        float radius = Mathf.Min(hr.width, hr.height) * spreadK;
        if (radius < 4f) yield break;

        var layer = new GameObject("FireworksLayer", typeof(RectTransform));
        var lrt = (RectTransform)layer.transform;
        lrt.SetParent(host, false);
        lrt.anchorMin = lrt.anchorMax = new Vector2(0.5f, 0.5f);
        lrt.sizeDelta = Vector2.zero;
        lrt.anchoredPosition = Vector2.zero;
        var parentCanvas = target.GetComponentInParent<Canvas>();
        var cv = layer.AddComponent<Canvas>();
        cv.overrideSorting = true;
        cv.sortingOrder = (parentCanvas != null ? parentCanvas.sortingOrder : 0) + 2;

        var circle = RuntimeShapeSprites.GetCircle();
        var pieces = new List<Piece>();
        var flashes = new List<(Image img, Vector2 pos, float start)>();
        float gap = dur * 0.45f / bursts, life = dur * 0.55f;
        for (int b = 0; b < bursts; b++)
        {
            float start = b * gap;
            Vector2 c = new Vector2(Random.Range(-0.36f, 0.36f) * hr.width, Random.Range(-0.02f, 0.3f) * hr.height);
            Color col = Palette[Random.Range(0, Palette.Length)];
            flashes.Add((NewPiece(lrt, circle, c, new Vector2(radius * 0.5f, radius * 0.5f), new Color(1f, 1f, 1f, 0f)), c, start));
            for (int i = 0; i < n; i++)
            {
                float a = (i / (float)n) * Mathf.PI * 2f + (Random.value - 0.5f) * 0.35f;
                float dist = radius * (0.7f + Random.value * 0.5f);
                bool light = Random.value < 0.22f;
                float sz = radius * (0.07f + Random.value * 0.06f);
                pieces.Add(new Piece
                {
                    rt = null, origin = c, dir = new Vector2(Mathf.Cos(a), Mathf.Sin(a)) * dist, start = start, life = life * (0.85f + Random.value * 0.3f),
                    rot = (Random.value - 0.5f) * 360f, size = sz, col = col, light = light,
                    img = NewPiece(lrt, circle, c, new Vector2(sz, sz), light ? Color.white : col),
                });
            }
        }
        for (int i = 0; i < pieces.Count; i++) { var pc = pieces[i]; pc.rt = pc.img.rectTransform; pieces[i] = pc; pc.img.enabled = false; }

        float t = 0f, total = dur + 0.1f;
        while (t < total)
        {
            t += Time.deltaTime;
            foreach (var f in flashes)
            {
                if (f.img == null) continue;
                float u = Mathf.Clamp01((t - f.start) / (life * 0.3f));
                f.img.enabled = t >= f.start && u < 1f;
                f.img.rectTransform.localScale = Vector3.one * Mathf.Lerp(0.4f, 1.6f, u);
                f.img.color = new Color(1f, 1f, 0.85f, 0.9f * (1f - u));
            }
            foreach (var pc in pieces)
            {
                if (pc.rt == null) continue;
                float u = (t - pc.start) / pc.life;
                if (u < 0f) continue;
                pc.img.enabled = u <= 1f;
                if (u > 1f) continue;
                float move = 1f - Mathf.Pow(1f - Mathf.Min(1f, u / 0.6f), 3f);   // toả nhanh rồi chậm
                Vector2 off = pc.dir * (u < 0.6f ? move : 1f);
                off.y -= radius * 0.55f * Mathf.Clamp01((u - 0.4f) / 0.6f) * Mathf.Clamp01((u - 0.4f) / 0.6f);   // rơi dần
                pc.rt.anchoredPosition = pc.origin + off;
                pc.rt.localRotation = Quaternion.Euler(0f, 0f, pc.rot * u);
                pc.rt.localScale = Vector3.one * Mathf.Lerp(1.15f, 0.45f, u);
                var c = pc.light ? Color.white : pc.col;
                c.a = u < 0.6f ? 1f : 1f - (u - 0.6f) / 0.4f;
                pc.img.color = c;
            }
            yield return null;
        }
        if (layer != null) Object.Destroy(layer);
    }

    static Image NewPiece(RectTransform parent, Sprite sprite, Vector2 pos, Vector2 size, Color c)
    {
        var go = new GameObject("p", typeof(RectTransform), typeof(Image));
        var rt = (RectTransform)go.transform;
        rt.SetParent(parent, false);
        rt.anchorMin = rt.anchorMax = new Vector2(0.5f, 0.5f);
        rt.pivot = new Vector2(0.5f, 0.5f);
        rt.sizeDelta = size;
        rt.anchoredPosition = pos;
        var img = go.GetComponent<Image>();
        img.sprite = sprite;
        img.color = c;
        img.raycastTarget = false;
        return img;
    }
}
