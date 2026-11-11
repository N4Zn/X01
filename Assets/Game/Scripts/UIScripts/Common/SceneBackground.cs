using UnityEngine;
using UnityEngine.UI;

/// <summary>
/// Áp nền khai báo trong GameRegistry (<c>bg</c>) cho scene KHÔNG có GameHUD (AddNumber/SubNumber...):
/// tìm Image của GameObject tên "Background" trong scene rồi đổi sprite. Không có bg / không có ảnh → giữ nền cũ.
/// </summary>
public static class SceneBackground
{
    public static void Apply(string gameName)
    {
        string path = FindPath(gameName);
        if (string.IsNullOrEmpty(path)) return;

        var go = GameObject.Find("Background");
        var img = go != null ? go.GetComponent<Image>() : null;
        if (img == null) { Debug.LogWarning("[SceneBackground] Không thấy Image 'Background' trong scene"); return; }

        var tex = Resources.Load<Texture2D>(path);
        if (tex != null)
        {
            img.sprite = Sprite.Create(tex, new Rect(0f, 0f, tex.width, tex.height),
                                       new Vector2(0.5f, 0.5f), 100f, 0, SpriteMeshType.FullRect);
            return;
        }
        var sp = Resources.Load<Sprite>(path);
        if (sp != null) img.sprite = sp;
        else Debug.LogWarning($"[SceneBackground] Không tìm thấy Resources/{path}");
    }

    static string FindPath(string gameName)
    {
        var sel = GameSessionManager.Instance != null ? GameSessionManager.Instance.SelectedEntry : default;
        if (!string.IsNullOrEmpty(sel.name) && sel.name == gameName) return sel.backgroundSprite;

        // Chạy thẳng scene trong Editor (không qua máy điều khiển): tra registry theo tên.
        return GameRegistry.FindByName(gameName).backgroundSprite;
    }
}
