using System.IO;
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;

/// <summary>Dựng scene game Tuyển sinh lớp 1 (UI tạo lúc chạy, scene chỉ có camera + canvas + controller).</summary>
public static class TuyenSinhSceneBuilder
{
    const string ScenePath = "Assets/Game/Scenes/TuyenSinhGame/TuyenSinhGame.unity";
    const string ImageDir = "Assets/Game/Resources/TuyenSinh/images";

    [MenuItem("Tools/TuyenSinh/Build Scene")]
    public static void Build()
    {
        ImportImages();
        MiniGameSceneBuilderHelpers.EnsureFolder("Assets/Game/Scenes/TuyenSinhGame");
        var scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
        MiniGameSceneBuilderHelpers.CreateMainCamera();
        var canvas = MiniGameSceneBuilderHelpers.CreateCanvasWithEventSystem();
        var controller = new GameObject("TuyenSinhController").AddComponent<TuyenSinhController>();
        var hud = MiniGameSceneBuilderHelpers.InstantiateGameHudPrefab(canvas.transform);
        controller.Bind((RectTransform)canvas.transform, hud);
        EditorUtility.SetDirty(controller);
        EditorSceneManager.SaveScene(scene, ScenePath);
        MiniGameSceneBuilderHelpers.AddSceneToBuildSettings(ScenePath);
        AssetDatabase.SaveAssets();
        Debug.Log("[TuyenSinh] Đã dựng " + ScenePath);
    }

    static void ImportImages()
    {
        AssetDatabase.Refresh();
        foreach (var guid in AssetDatabase.FindAssets("t:Texture2D", new[] { ImageDir }))
        {
            var importer = (TextureImporter)AssetImporter.GetAtPath(AssetDatabase.GUIDToAssetPath(guid));
            if (importer.textureType == TextureImporterType.Sprite && !importer.mipmapEnabled) continue;
            importer.textureType = TextureImporterType.Sprite;
            importer.spriteImportMode = SpriteImportMode.Single;
            importer.mipmapEnabled = false;
            importer.SaveAndReimport();
        }
    }

    /// <summary>Chụp vài màn ra thư mục -shotDir (chạy batchmode CÓ đồ hoạ) để soát bố cục.</summary>
    public static void Shots()
    {
        var args = System.Environment.GetCommandLineArgs();
        string dir = args[System.Array.IndexOf(args, "-shotDir") + 1];
        Directory.CreateDirectory(dir);
        foreach (var id in new[] { "tap_meo", "mau_1", "hinh_3", "tonho_2", "dem_5", "chu", "traiphai_2", "mix_1", "quyluat_1", "quyluat_2" })
        {
            EditorSceneManager.OpenScene(ScenePath, OpenSceneMode.Single);
            var controller = Object.FindFirstObjectByType<TuyenSinhController>();
            var canvas = Object.FindFirstObjectByType<Canvas>();
            var camera = Camera.main;
            var target = new RenderTexture(1024, 600, 24);
            camera.targetTexture = target;
            camera.orthographic = true;
            canvas.renderMode = RenderMode.ScreenSpaceCamera;
            canvas.worldCamera = camera;
            canvas.planeDistance = 5;
            controller.EditorPreview(id);
            Canvas.ForceUpdateCanvases();
            camera.Render();
            RenderTexture.active = target;
            var shot = new Texture2D(1024, 600, TextureFormat.RGB24, false);
            shot.ReadPixels(new Rect(0, 0, 1024, 600), 0, 0);
            File.WriteAllBytes(Path.Combine(dir, id + ".png"), shot.EncodeToPNG());
            RenderTexture.active = null;
            camera.targetTexture = null;
        }
        EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
    }
}
