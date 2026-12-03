using System;
using System.IO;
using System.IO.Compression;
using System.Text;
using System.Text.RegularExpressions;
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;
using UnityEngine.SceneManagement;
using UnityEngine.UI;

/// <summary>
/// Import zip game "Ghép hình" (tangram) từ web builder (game_builder_v4.34+, <c>meta.kind = "tangram"</c>).
/// zip: game.json (meta.tangram = toàn bộ dữ liệu game) + assets/* (ảnh nền). Kết quả:
/// <c>Assets/Game/Resources/TangramData/&lt;gameId&gt;/{game.json, ảnh}</c> + scene <c>Assets/Game/Scenes/Tangram/&lt;gameId&gt;.unity</c>
/// (chỉ dựng nếu chưa có) + đăng ký GameRegistry (hộp thoại, như GenericGame). Runtime: <see cref="TangramGameController"/>.
/// Import lại cùng zip = ghi đè dữ liệu + ảnh, giữ scene. Không rebuild aar (xem docs/generic-game-import.md).
/// </summary>
public static class TangramImporter
{
    const string DataRoot = "Assets/Game/Resources/TangramData";
    const string SceneFolder = "Assets/Game/Scenes/Tangram";

    [MenuItem("Tools/Tangram/Import Zip (1 file)...")]
    public static void ImportOne()
    {
        string zip = EditorUtility.OpenFilePanel("Chọn gói Ghép hình .zip", "", "zip");
        if (string.IsNullOrEmpty(zip)) return;
        if (!IsTangram(zip)) { EditorUtility.DisplayDialog("Tangram", "zip này không phải game Ghép hình (meta.kind != \"tangram\").", "OK"); return; }
        Import(zip);
        AssetDatabase.Refresh();
    }

    [MenuItem("Tools/Tangram/Build Scene (theo thư mục TangramData)")]
    public static void BuildAllScenes()
    {
        string abs = MiniGameSceneBuilderHelpers.ToAbsolutePath(DataRoot);
        if (!Directory.Exists(abs)) return;
        foreach (var d in Directory.GetDirectories(abs)) BuildScene(Path.GetFileName(d));
    }

    /// <summary>zip có game.json với meta.kind == "tangram" không (GenericGameZipImporter dùng để chuyển hướng).</summary>
    public static bool IsTangram(string zipPath)
    {
        try
        {
            using (var z = ZipFile.OpenRead(zipPath))
            {
                var e = z.GetEntry("game.json"); if (e == null) return false;
                using (var r = new StreamReader(e.Open(), Encoding.UTF8))
                    return J.Str(J.Obj(FsJson.Parse(r.ReadToEnd()), "meta"), "kind") == "tangram";
            }
        }
        catch { return false; }
    }

    /// <summary>Import 1 zip; trả về gameId (null nếu lỗi).</summary>
    public static string Import(string zipPath)
    {
        try
        {
            string gid, title; int files = 0;
            using (var z = ZipFile.OpenRead(zipPath))
            {
                var je = z.GetEntry("game.json"); if (je == null) throw new Exception("Không có game.json");
                string text; using (var r = new StreamReader(je.Open(), Encoding.UTF8)) text = r.ReadToEnd();
                var meta = J.Obj(FsJson.Parse(text), "meta"); var tg = J.Obj(meta, "tangram");
                if (tg == null) throw new Exception("Thiếu meta.tangram");
                gid = Regex.Replace(J.Str(meta, "gameId", ""), @"[^A-Za-z0-9_]", "");
                if (string.IsNullOrEmpty(gid)) gid = Regex.Replace(Path.GetFileNameWithoutExtension(zipPath), @"[^A-Za-z0-9_]", "");
                if (string.IsNullOrEmpty(gid) || !char.IsLetter(gid[0])) gid = "G" + gid;
                title = J.Str(meta, "displayName", gid);

                string dir = $"{DataRoot}/{gid}"; string absDir = MiniGameSceneBuilderHelpers.ToAbsolutePath(dir);
                if (Directory.Exists(absDir)) AssetDatabase.DeleteAsset(dir);
                Directory.CreateDirectory(absDir);
                File.WriteAllText(absDir + "/game.json", FsJson.Stringify(tg), new UTF8Encoding(false)); files++;
                foreach (var e in z.Entries)
                {
                    if (!e.FullName.StartsWith("assets/") || e.FullName.EndsWith("/")) continue;
                    using (var src = e.Open()) using (var dst = File.Create(absDir + "/" + Path.GetFileName(e.FullName))) src.CopyTo(dst);
                    files++;
                }
            }
            AssetDatabase.Refresh();

            string scenePath = $"{SceneFolder}/{gid}.unity";
            if (!File.Exists(MiniGameSceneBuilderHelpers.ToAbsolutePath(scenePath)))
            {
                if (EditorSceneManager.SaveCurrentModifiedScenesIfUserWantsTo()) BuildScene(gid);
            }
            if (!GenericGameRegistryWriter.IsRegistered(gid))
            {
                var rr = GenericGameRegistryWriter.RegisterWithPrompt(gid, title);
                if (rr.registered) Debug.Log($"[Tangram] Đã đăng ký '{gid}'" + (rr.jsonChanged ? ". game_registry.json đã sửa → CHẠY: sh Tools/build-aar.sh controlui rồi build lại APK (K02 mới thấy game)." : "."));
                else Debug.LogWarning($"[Tangram] '{gid}' CHƯA đăng ký (bỏ qua hộp thoại) — import lại zip để đăng ký, không thì ControlActivity/menu không có game.");
            }
            Debug.Log($"[Tangram] '{gid}': {files} file → {DataRoot}/{gid}");
            return gid;
        }
        catch (Exception e) { Debug.LogError($"[Tangram] Lỗi import '{zipPath}': {e}"); return null; }
    }

    /// <summary>Dựng scene: camera + canvas 1024×600 + HUD chung (tên đội, thời gian, điểm) + sân (stage) + chữ đếm ngược + <see cref="TangramGameController"/>
    /// (MiniGameKit, chế độ Independent). GHI ĐÈ scene cùng tên (import lại zip KHÔNG dựng lại scene — muốn lấy bản dựng mới chạy menu Build Scene).</summary>
    public static void BuildScene(string game)
    {
        string scenePath = $"{SceneFolder}/{game}.unity";
        MiniGameSceneBuilderHelpers.EnsureFolder("Assets/Game/Scenes");
        MiniGameSceneBuilderHelpers.EnsureFolder(SceneFolder);
        EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
        MiniGameSceneBuilderHelpers.CreateMainCamera();
        var canvasGo = MiniGameSceneBuilderHelpers.CreateCanvasWithEventSystem();

        var root = new GameObject(game + "Root");
        var ctrl = root.AddComponent<TangramGameController>();

        var bg = MiniGameSceneBuilderHelpers.CreateImage("Background", canvasGo.transform, new Color(0.92f, 0.96f, 1f, 1f));
        MiniGameSceneBuilderHelpers.SetRect(bg.GetComponent<RectTransform>(), Vector2.zero, Vector2.one, Vector2.zero, Vector2.zero);
        bg.GetComponent<Image>().raycastTarget = false;
        var hud = MiniGameSceneBuilderHelpers.InstantiateGameHudPrefab(canvasGo.transform);   // nền game (ảnh nền tangram) được controller đặt làm nền HUD lúc chạy

        var stageGo = new GameObject("Stage", typeof(RectTransform));
        stageGo.transform.SetParent(canvasGo.transform, false);
        var rt = (RectTransform)stageGo.transform;
        rt.anchorMin = rt.anchorMax = rt.pivot = new Vector2(.5f, .5f); rt.sizeDelta = new Vector2(1024, 600); rt.anchoredPosition = Vector2.zero;

        var leftCd = CreateCountdown("LeftCountdownText", canvasGo.transform, new Vector2(0.02f, 0.35f), new Vector2(0.48f, 0.65f));
        var rightCd = CreateCountdown("RightCountdownText", canvasGo.transform, new Vector2(0.52f, 0.35f), new Vector2(0.98f, 0.65f));

        var so = new SerializedObject(ctrl);
        so.FindProperty("hud").objectReferenceValue = hud;
        so.FindProperty("sceneNameForRegistry").stringValue = game;
        so.FindProperty("playMode").enumValueIndex = (int)MiniGamePlayMode.Independent;
        so.FindProperty("leftCountdownText").objectReferenceValue = leftCd;
        so.FindProperty("rightCountdownText").objectReferenceValue = rightCd;
        so.FindProperty("stage").objectReferenceValue = rt;
        so.FindProperty("gameName").stringValue = game;
        so.ApplyModifiedPropertiesWithoutUndo();

        MiniGameSceneBuilderHelpers.AddSceneToBuildSettings(scenePath);
        EditorUtility.SetDirty(root);
        EditorSceneManager.SaveScene(SceneManager.GetActiveScene(), scenePath);
        Debug.Log("[Tangram] Xong " + scenePath);
    }

    static Text CreateCountdown(string name, Transform parent, Vector2 min, Vector2 max)
    {
        var go = MiniGameSceneBuilderHelpers.CreateText(name, parent, "Start in 3", 56, TextAnchor.MiddleCenter);
        MiniGameSceneBuilderHelpers.SetRect(go.GetComponent<RectTransform>(), min, max, Vector2.zero, Vector2.zero);
        var text = go.GetComponent<Text>();
        text.color = Color.white; text.fontStyle = FontStyle.Bold;
        var outline = go.AddComponent<Outline>(); outline.effectColor = Color.black; outline.effectDistance = new Vector2(2f, -2f);
        go.transform.SetAsLastSibling();
        return text;
    }
}
