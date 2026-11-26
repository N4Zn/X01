using UnityEngine;

/// <summary>Sinh sprite hình tròn LÚC RUNTIME (không cần import ảnh có sẵn trong project) — dùng
/// cho `ButtonItem.ApplyShape("circle")`. Cache tĩnh — chỉ sinh 1 lần cho cả app, dùng chung mọi
/// GenericGame cần hình tròn.</summary>
public static class RuntimeShapeSprites
{
    const int Size = 128;
    static Sprite _circle;

    public static Sprite GetCircle()
    {
        if (_circle != null) return _circle;

        var tex = new Texture2D(Size, Size, TextureFormat.RGBA32, false);
        var center = new Vector2(Size / 2f, Size / 2f);
        float r = Size / 2f - 1f;
        var pixels = new Color32[Size * Size];
        for (int y = 0; y < Size; y++)
        {
            for (int x = 0; x < Size; x++)
            {
                float d = Vector2.Distance(new Vector2(x + 0.5f, y + 0.5f), center);
                pixels[y * Size + x] = d <= r ? new Color32(255, 255, 255, 255) : new Color32(255, 255, 255, 0);
            }
        }
        tex.SetPixels32(pixels);
        tex.Apply();
        tex.filterMode = FilterMode.Bilinear;

        _circle = Sprite.Create(tex, new Rect(0, 0, Size, Size), new Vector2(0.5f, 0.5f), 100f);
        return _circle;
    }

    static Sprite _ring, _check;

    /// <summary>Vành tròn trắng (dày ~7% đường kính) — kéo giãn thành elip khi cần (vòng đỏ khoanh vật, sóng chấn động).</summary>
    public static Sprite GetRing()
    {
        if (_ring != null) return _ring;
        _ring = Bake(128, (x, y) =>
        {
            float d = Vector2.Distance(new Vector2(x, y), new Vector2(64f, 64f));
            float outer = 63f, inner = 63f - 9f;
            return Mathf.Clamp01(Mathf.Min(outer - d, d - inner) + 0.5f);
        });
        return _ring;
    }

    static readonly System.Collections.Generic.Dictionary<long, Sprite> _fixedRings = new System.Collections.Generic.Dictionary<long, Sprite>();

    /// <summary>Vành elip trắng NÉT DÀY CỐ ĐỊNH `strokePx` (đơn vị canvas) bất kể cỡ vòng — vòng đỏ khoanh đáp án (GlowEffect).
    /// Bake theo kích thước (w×h) và cache; vẽ Image.Type.Simple đúng kích thước đó thì nét đúng `strokePx`. Texture tối đa 512px/cạnh
    /// (lớn hơn thì nét được nhân tỉ lệ ngược để sau khi kéo giãn vẫn đúng `strokePx`).</summary>
    public static Sprite GetRing(float w, float h, float strokePx)
    {
        int iw = Mathf.Max(8, Mathf.RoundToInt(w)), ih = Mathf.Max(8, Mathf.RoundToInt(h));
        float s = Mathf.Min(1f, 512f / Mathf.Max(iw, ih));
        int tw = Mathf.Max(8, Mathf.RoundToInt(iw * s)), th = Mathf.Max(8, Mathf.RoundToInt(ih * s));
        int st = Mathf.Max(1, Mathf.RoundToInt(strokePx));
        long key = ((long)tw << 40) | ((long)th << 20) | (uint)(st * 64 + Mathf.RoundToInt(s * 63f));
        if (_fixedRings.TryGetValue(key, out var cached) && cached != null) return cached;

        float a = tw * 0.5f, b = th * 0.5f, stroke = strokePx * s;
        var tex = new Texture2D(tw, th, TextureFormat.RGBA32, false);
        var px = new Color32[tw * th];
        for (int y = 0; y < th; y++)
            for (int x = 0; x < tw; x++)
            {
                float dx = x + 0.5f - a, dy = y + 0.5f - b;
                // Khoảng cách xấp xỉ tới elip viền ngoài (f/|∇f|) → độ dày đều quanh vòng, không mỏng ở 2 đầu trục dài.
                float f = (dx * dx) / (a * a) + (dy * dy) / (b * b) - 1f;
                float gx = 2f * dx / (a * a), gy = 2f * dy / (b * b);
                float dOut = -f / Mathf.Max(1e-6f, Mathf.Sqrt(gx * gx + gy * gy));   // >0 = bên trong elip, khoảng cách tới mép
                float al = Mathf.Clamp01(Mathf.Min(dOut, stroke - dOut) + 0.5f);
                px[y * tw + x] = new Color32(255, 255, 255, (byte)Mathf.RoundToInt(al * 255f));
            }
        tex.SetPixels32(px);
        tex.Apply();
        tex.filterMode = FilterMode.Bilinear;
        var sp = Sprite.Create(tex, new Rect(0, 0, tw, th), new Vector2(0.5f, 0.5f), 100f);
        _fixedRings[key] = sp;
        return sp;
    }

    /// <summary>Dấu tích ✔ trắng (nét dày, đầu tròn) trên nền trong suốt — tô màu bằng Image.color.</summary>
    public static Sprite GetCheck()
    {
        if (_check != null) return _check;
        // Toạ độ web (viewBox 100, y xuống): 22,53 → 42,72 → 79,31, nét 15.
        Vector2 a = new Vector2(22f, 53f), b = new Vector2(42f, 72f), c = new Vector2(79f, 31f);
        _check = Bake(128, (x, y) =>
        {
            var p = new Vector2(x / 128f * 100f, (128f - y) / 128f * 100f);
            float d = Mathf.Min(DistSeg(p, a, b), DistSeg(p, b, c));
            return Mathf.Clamp01((7.5f - d) * 1.28f + 0.5f);
        });
        return _check;
    }

    static float DistSeg(Vector2 p, Vector2 a, Vector2 b)
    {
        Vector2 ab = b - a;
        float t = Mathf.Clamp01(Vector2.Dot(p - a, ab) / ab.sqrMagnitude);
        return Vector2.Distance(p, a + ab * t);
    }

    static Sprite Bake(int size, System.Func<float, float, float> alphaAt)
    {
        var tex = new Texture2D(size, size, TextureFormat.RGBA32, false);
        var px = new Color32[size * size];
        for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++)
                px[y * size + x] = new Color32(255, 255, 255, (byte)Mathf.RoundToInt(alphaAt(x + 0.5f, y + 0.5f) * 255f));
        tex.SetPixels32(px);
        tex.Apply();
        tex.filterMode = FilterMode.Bilinear;
        return Sprite.Create(tex, new Rect(0, 0, size, size), new Vector2(0.5f, 0.5f), 100f);
    }
}
