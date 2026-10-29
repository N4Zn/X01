using System;
using System.Collections.Generic;
using System.IO;
using System.IO.Compression;
using System.Reflection;
using UnityEditor;
using UnityEngine;

/// <summary>
/// Import hàng loạt KHÔNG hộp thoại (chạy batchmode): <c>Unity -batchmode -quit -executeMethod BatchImportNew.Run -genericDir &lt;thư mục zip GenericGame&gt;</c>.
/// Đăng ký registry trước (cat 0, group theo bảng dưới) để importer không bật hộp thoại; rồi import GenericGame zip trong -genericDir
/// và mọi zip FloorStory "flow" trong WebTools/FloorStoryFlows chưa có scene. Menu tương tác vẫn là cách import bình thường.
/// </summary>
public static class BatchImportNew
{
    static readonly Dictionary<string, string> GenericGroup = new Dictionary<string, string>
    {
        { "SauCongNoiTiep", "Cộng" }, { "SauTruNoiTiep", "Trừ" }, { "SauCongTruNoiTiep", "Cộng" }, { "BongBayTru10", "Trừ" },
    };
    static readonly Dictionary<string, string> FlowGroup = new Dictionary<string, string>
    {
        { "LatTheAnhEm", "Cộng" }, { "LatTheAnhEmBangNhau", "Cộng" }, { "LatTheCongPhamVi10", "Cộng" },
    };

    public static void Run()
    {
        try { RunInner(); }
        catch (Exception e) { Debug.LogError("[BatchImportNew] " + e); EditorApplication.Exit(1); return; }
        EditorApplication.Exit(0);
    }

    static string Arg(string name)
    {
        var a = Environment.GetCommandLineArgs();
        for (int i = 0; i < a.Length - 1; i++) if (a[i] == name) return a[i + 1];
        return null;
    }

    static void RunInner()
    {
        string root = Directory.GetParent(Application.dataPath).FullName;

        // 1) GenericGame zips (đăng ký trước → importer bỏ qua hộp thoại)
        string gdir = Arg("-genericDir");
        if (!string.IsNullOrEmpty(gdir) && Directory.Exists(gdir))
        {
            var zips = Directory.GetFiles(gdir, "*.zip");
            foreach (var z in zips)
            {
                string fn = Path.GetFileNameWithoutExtension(z);
                string id = (string)typeof(GenericGameZipImporter).GetMethod("ToGameId", BindingFlags.NonPublic | BindingFlags.Static).Invoke(null, new object[] { fn });
                string disp = ReadMetaDisplay(z, fn);
                GenericGroup.TryGetValue(id, out var grp);
                PreRegister(id, disp, grp ?? "Thử nghiệm");
            }
            typeof(GenericGameZipImporter).GetMethod("ImportAll", BindingFlags.NonPublic | BindingFlags.Static).Invoke(null, new object[] { zips });
        }

        // 2) FloorStory flow zips chưa có scene
        int n = 0;
        foreach (var z in Directory.GetFiles(Path.Combine(root, "WebTools/FloorStoryFlows"), "*.zip"))
        {
            string id = Path.GetFileNameWithoutExtension(z);
            if (File.Exists(Path.Combine(root, "Assets/Game/Scenes/FloorStory", id + ".unity"))) continue;
            try
            {
                string title = ReadFlowTitle(z, id);
                FlowGroup.TryGetValue(id, out var grp);
                PreRegister(id, title, grp ?? "Thử nghiệm");
                FloorStoryPackImporter.ImportZip(z);
                n++;
            }
            catch (Exception e) { Debug.LogError($"[BatchImportNew] Lỗi flow '{z}': {e}"); }
        }
        // 3) Tutorial zip (gameId trong tutorial.json phải = tên game trong registry)
        string tdir = Arg("-tutorialDir");
        if (!string.IsNullOrEmpty(tdir) && Directory.Exists(tdir))
            foreach (var z in Directory.GetFiles(tdir, "*.zip"))
            {
                try { Debug.Log("[BatchImportNew] Tutorial → " + TutorialZipImporter.Import(z)); }
                catch (Exception e) { Debug.LogError($"[BatchImportNew] Lỗi tutorial '{z}': {e}"); }
            }
        AssetDatabase.SaveAssets();
        AssetDatabase.Refresh();
        Debug.Log($"[BatchImportNew] Xong. Flow: {n} game.");
        if (Array.IndexOf(Environment.GetCommandLineArgs(), "-buildApk") >= 0) BuildAndroid.BuildAPK();
    }

    static void PreRegister(string id, string display, string group)
    {
        if (GenericGameRegistryWriter.IsRegistered(id)) return;
        var r = GenericGameRegistryWriter.Register(id, display, 0, group);
        Debug.Log($"[BatchImportNew] Đăng ký {id} → {r.line}");
    }

    static string ReadMetaDisplay(string zip, string fallback)
    {
        try
        {
            using (var za = ZipFile.OpenRead(zip))
            using (var sr = new StreamReader(za.GetEntry("game.json").Open()))
            {
                var m = System.Text.RegularExpressions.Regex.Match(sr.ReadToEnd(), "\"displayName\"\\s*:\\s*\"([^\"]*)\"");
                if (m.Success && m.Groups[1].Value.Length > 0) return m.Groups[1].Value;
            }
        }
        catch { }
        return fallback;
    }

    static string ReadFlowTitle(string zip, string fallback)
    {
        try
        {
            using (var za = ZipFile.OpenRead(zip))
            using (var sr = new StreamReader(za.GetEntry("game.json").Open()))
            {
                var meta = J.Obj(FsJson.Parse(sr.ReadToEnd()), "meta");
                var fs = J.Obj(meta, "fsData");
                return J.Str(fs, "title", J.Str(meta, "displayName", fallback));
            }
        }
        catch { return fallback; }
    }
}
