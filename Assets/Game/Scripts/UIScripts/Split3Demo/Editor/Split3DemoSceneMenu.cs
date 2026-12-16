#if UNITY_EDITOR
using System.Linq;
using UnityEditor;
using UnityEditor.SceneManagement;
using UnityEngine;

/// <summary>Menu tạo scene thử chia 3: Tools ▸ EduXplore ▸ Tạo scene Split3Demo. Scene chỉ có 1 camera + Split3DemoController (UI dựng lúc chạy).</summary>
public static class Split3DemoSceneMenu
{
    const string Path = "Assets/Game/Scenes/Split3Demo/Split3Demo.unity";

    [MenuItem("Tools/EduXplore/Tạo scene Split3Demo")]
    public static void Create()
    {
        var scene = EditorSceneManager.NewScene(NewSceneSetup.EmptyScene, NewSceneMode.Single);
        var cam = new GameObject("Main Camera", typeof(Camera));
        cam.tag = "MainCamera";
        var c = cam.GetComponent<Camera>();
        c.clearFlags = CameraClearFlags.SolidColor;
        c.backgroundColor = Color.black;
        new GameObject("Split3Demo", typeof(Split3DemoController));
        System.IO.Directory.CreateDirectory("Assets/Game/Scenes/Split3Demo");
        EditorSceneManager.SaveScene(scene, Path);

        var list = EditorBuildSettings.scenes.ToList();
        if (!list.Any(s => s.path == Path)) list.Add(new EditorBuildSettingsScene(Path, true));
        EditorBuildSettings.scenes = list.ToArray();
        Debug.Log("Đã tạo " + Path + " và thêm vào Build Settings. Mở scene và bấm Play để thử (Game view 1024x600).");
    }
}
#endif
