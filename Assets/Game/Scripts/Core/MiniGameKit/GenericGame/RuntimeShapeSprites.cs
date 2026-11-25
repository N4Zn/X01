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
