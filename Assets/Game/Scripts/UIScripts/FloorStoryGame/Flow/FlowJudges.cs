using System;
using System.Collections;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.UI;

/// <summary>
/// Lớp 4/5 — CHẠM và CHẤM: gắn xử lý chạm vào các phần tử của view và quyết định đúng/sai. Bản C# của JUDGE trong fs_flow.js (PHẢI khớp).
/// Phản hồi (đúng/sai/từng bước/xong) chạy qua hành động flow.on.* hoặc mặc định (FlowWorld.StdRight/StdWrong).
/// </summary>
public static class FlowJudges
{
    static double P(object spec, string key) => FsMod.Num("judge", spec, key);

    public static void Attach(FlowWorld w, Dictionary<string, object> spec, Dictionary<string, object> q, List<FsView> views, Action<bool, int[]> finish)
    {
        switch (J.Str(spec, "type"))
        {
            case "equals": Equals(w, spec, q, views, finish); break;
            case "order": Order(w, spec, q, views, finish); break;
            case "pairs": Pairs(w, spec, q, views, finish); break;
            case "taps": Taps(w, spec, q, views, finish); break;
            default: throw new FormatException("Cách chấm không có: " + J.Str(spec, "type"));
        }
    }

    /// <summary>Gắn chạm; nếu phần tử chưa có Graphic (vd icon ghép bằng code) thì thêm Image trong suốt để nhận chạm.</summary>
    static void Tap(FsNode n, Action cb)
    {
        var go = n.rt.gameObject;
        if (go.GetComponent<Graphic>() == null)
        {
            var im = go.AddComponent<Image>(); im.color = new Color(1, 1, 1, 0); im.raycastTarget = true;
        }
        StoryUI.OnTap(go, cb);
    }

    static ActCtx Cx(FsElem el, int step = 0, int mistakes = 0) => new ActCtx { tapped = el, tap = new Vector2(el.node.X, el.node.Y), step = step, mistakes = mistakes };

    static List<FsElem> Keyed(FlowWorld w) => w.Elems.FindAll(e => e.key >= 0);

    // ── equals ──
    static void Equals(FlowWorld w, Dictionary<string, object> spec, Dictionary<string, object> q, List<FsView> views, Action<bool, int[]> finish)
    {
        int mistakes = 0, firstWrong = -1; bool hint = false, answered = false, busy = false;
        int target = (int)J.Num(q, "target", -1);
        IEnumerator OnTap(FsElem el)
        {
            if (!w.Active || answered || busy || !w.Ready) yield break;
            if (el.locked) yield break; el.locked = true;   // LiDAR: chạm đầu tiên đổi trạng thái ô (đúng/sai) và KHÔNG nhận chạm lại nữa
            var cx = Cx(el, 0, mistakes);
            // soundWrong=0: thẻ sai không đọc tên vật. Thứ tự: chạm → NGAY tiếng đúng/sai + icon/hiệu ứng → (sau nameAfterSec) đọc tên vật; câu chỉ đi tiếp khi tên đọc xong
            var its = J.Arr(J.Get(q, "items"));
            bool nameDone = false;
            IEnumerator NameVoice()
            {
                if (el.key >= 0 && el.key < its.Count && (P(spec, "soundWrong") != 0 || el.key == target))
                {
                    yield return new WaitForSecondsRealtime((float)P(spec, "nameAfterSec"));
                    if (!w.Active || w.Stale(q)) { nameDone = true; yield break; }
                    if (w.PlayItem(its[el.key]))
                    {
                        float guard = 0f;
                        while (w.ItemBusy && guard < 8f) { if (w.Stale(q)) break; guard += Time.unscaledDeltaTime; yield return null; }
                    }
                }
                nameDone = true;
            }
            if (el.key == target)
            {
                answered = true; hint = false; busy = true;
                w.Go(NameVoice());
                yield return w.Fire("right", cx, w.StdRight);
                while (!nameDone) { if (w.Stale(q)) yield break; yield return null; }
                var stack = views.Find(v => v is FlowViews.StackView) as FlowViews.StackView;
                if (stack != null)
                {
                    bool done = false; w.Go(stack.CountAloud(() => done = true));
                    while (!done) { if (w.Stale(q)) yield break; yield return null; }
                    w.Burst(stack.SolvedAt, 14);
                }
                yield return new WaitForSeconds((float)P(spec, "finishSec"));
                if (w.Stale(q)) yield break;
                yield return w.Fire("end", cx);
                finish(mistakes == 0, new[] { mistakes == 0 ? target : firstWrong });
            }
            else
            {
                mistakes++; if (firstWrong < 0) firstWrong = el.key; busy = true;
                w.Go(NameVoice());
                yield return w.Fire("wrong", cx, w.StdWrong);
                while (!nameDone) { if (w.Stale(q)) yield break; yield return null; }
                if (w.WrongEnds)
                {
                    answered = true; w.ShowIcon(false);   // sai là hết câu: icon ✖, chờ rồi sang câu sau (câu tính sai)
                    yield return new WaitForSeconds((float)P(spec, "finishSec"));
                    if (w.Stale(q)) yield break;
                    yield return w.Fire("end", cx);
                    finish(false, new[] { el.key });
                    yield break;
                }
                busy = false;
                if (w.Stale(q)) yield break;
                if (mistakes >= P(spec, "hintAfter") && !hint)
                {
                    hint = true; foreach (var v in views) v.HintExtra();
                    foreach (var e in Keyed(w)) if (e.key == target) w.Go(StoryUI.Pulse(e.node.rt, () => hint && !answered, 0.12f, 7f));
                }
            }
        }
        foreach (var el in Keyed(w)) { var e = el; Tap(e.node, () => w.Go(OnTap(e))); }
    }

    // ── order ──
    static void Order(FlowWorld w, Dictionary<string, object> spec, Dictionary<string, object> q, List<FsView> views, Action<bool, int[]> finish)
    {
        var T = J.Obj(w.Flow, "text") ?? new Dictionary<string, object>();
        var strip = views.Find(v => v is FlowViews.StripView) as FlowViews.StripView;
        var seq = new List<int>(); foreach (var s in J.Arr(J.Get(q, "seq"))) seq.Add((int)FsExpr.ToNum(s));
        int len = seq.Count, cur = 0, stepMist = 0, total = 0, lastOk = -1; bool hint = false, finished = false, busy = false; var taps = new List<int>();
        IEnumerator OnTap(FsElem el)
        {
            if (!w.Active || !w.Ready || finished || busy) yield break;
            if (el.key == lastOk && el.key != seq[cur]) yield break;   // LiDAR: ô vừa chạm đúng không nhận chạm lại (trừ khi bước kế cũng là ô này)
            taps.Add(el.key);
            var cx = Cx(el, cur);
            if (el.key == seq[cur])
            {
                hint = false; stepMist = 0; int my = cur; cur++; lastOk = el.key;
                if (FsMod.Flag("judge", spec, "pointPerStep")) w.Point();   // mỗi ô đúng +1 điểm (điểm lượt bị tắt: StoryWorld.PointsPerStep)
                strip?.Mark(my);
                bool last = cur >= len; cx.last = last; if (last) finished = true;
                yield return w.Fire("step", cx, c => StepStd(w, el));
                if (last)
                {
                    bool perfect = total == 0;
                    yield return w.Fire("right", cx, c => OrderRightStd(w, q, T, perfect, c));
                    yield return new WaitForSeconds((float)P(spec, "finishSec"));
                    if (w.Stale(q)) yield break;
                    yield return w.Fire("end", cx);
                    finish(perfect, taps.ToArray());
                }
                else if (strip != null) { int nx = cur; strip.PulseSlot(nx, () => w.Active && !finished && cur == nx); }
            }
            else
            {
                total++; stepMist++; busy = true;
                yield return w.Fire("wrong", cx, c => OrderWrongStd(w, q, T, el, c));
                if (w.WrongEnds)
                {
                    finished = true; w.ShowIcon(false);   // sai là hết câu
                    yield return new WaitForSeconds((float)P(spec, "finishSec"));
                    if (w.Stale(q)) yield break;
                    yield return w.Fire("end", cx);
                    finish(false, taps.ToArray());
                    yield break;
                }
                busy = false;
                if (w.Stale(q)) yield break;
                if (stepMist >= P(spec, "hintAfter") && !hint)
                {
                    hint = true; int at = cur; var want = Keyed(w).Find(e => e.key == seq[cur]);
                    if (want != null) w.Go(StoryUI.Pulse(want.node.rt, () => hint && cur == at && !finished, 0.15f, 7f));
                }
            }
        }
        foreach (var el in Keyed(w)) { var e = el; Tap(e.node, () => w.Go(OnTap(e))); }
        if (strip != null) w.OnReadyOnce(() => strip.PulseSlot(0, () => w.Active && !finished && cur == 0));
    }

    static IEnumerator StepStd(FlowWorld w, FsElem el) { w.SfxRight(); w.Go(StoryUI.Bounce(el.node.rt, 0.15f, 0.3f)); yield break; }

    static IEnumerator OrderRightStd(FlowWorld w, Dictionary<string, object> q, Dictionary<string, object> T, bool perfect, ActCtx cx)
    {
        w.Burst(new Vector2(0, w.WorldH * 0.05f), 14);
        string say = perfect ? J.Str(T, "say") : (J.Str(T, "sayOk") != "" ? J.Str(T, "sayOk") : J.Str(T, "say"));
        w.Talk(FsExpr.Template(say, J.Obj(q, "vars"), w.Scope(cx.ToScope())), w.PP(0.5f, 0.55f), StoryUI.Hex("#1B5E20"), 1.6f);
        yield break;
    }

    static IEnumerator OrderWrongStd(FlowWorld w, Dictionary<string, object> q, Dictionary<string, object> T, FsElem el, ActCtx cx)
    {
        w.Sfx("tap"); w.Go(StoryUI.Shake(el.node.rt, 0.35f, 10f));
        string wrong = J.Str(T, "wrong");
        if (wrong != "")
        {
            var qv = new Dictionary<string, object>(); var src = J.Obj(q, "vars"); if (src != null) foreach (var kv in src) qv[kv.Key] = kv.Value; qv["name"] = el.name;
            string t = FsExpr.Template(wrong, qv, w.Scope(cx.ToScope()));
            if (t != "") w.Talk(t, w.PP(0.5f, 0.14f), StoryUI.Hex("#BF360C"), 1.3f);
        }
        yield break;
    }

    // ── pairs ──
    static void Pairs(FlowWorld w, Dictionary<string, object> spec, Dictionary<string, object> q, List<FsView> views, Action<bool, int[]> finish)
    {
        var T = J.Obj(w.Flow, "text") ?? new Dictionary<string, object>();
        var grid = views.Find(v => v is FlowViews.GridView) as FlowViews.GridView;
        if (grid == null) throw new FormatException("Cách chấm \"ghép cặp\" cần 1 view \"Lưới thẻ\".");
        int mistakes = 0, matched = 0, pairs = (int)J.Num(q, "pairs"); bool busy = false; var open = new List<FsElem>();
        // Nguồn "cặp thẻ có tổng" (q.sum) / "cặp thẻ bằng nhau" (q.byValue): thẻ ngửa sẵn, chạm 2 thẻ có tổng value = sum (hoặc cùng value) thì ăn; sai thì bỏ chọn (không lật). Chạm lại thẻ đang chọn: bỏ qua. Khớp JS JUDGE.pairs.
        bool openMode = grid.Open, sumMode = J.Get(q, "sum") != null, byValue = q.ContainsKey("byValue"), groupMode = J.Num(q, "group") != 0;
        bool selMode = sumMode || byValue || groupMode || openMode || P(spec, "faceUp") != 0; double sumTo = sumMode ? J.Num(q, "sum") : 0; var qItems = J.Arr(J.Get(q, "items"));
        string Grp(FsElem e) => J.Str(qItems[e.key], "pair");
        int ValOf(FsElem e) => (int)Math.Round(J.Num(qItems[e.key], "value"));
        var rings = new Dictionary<FsElem, UnityEngine.UI.Image>(); var c0 = new Dictionary<FsElem, Color>(); var pend = new HashSet<FsElem>();   // chế độ chọn: chỉ 2 thẻ đang chạy hiệu ứng bị bỏ qua chạm, thẻ khác chạm tiếp được
        void Mark(FsElem e, bool on)
        {
            if (e.front == null) return; if (!c0.ContainsKey(e)) c0[e] = e.front.Color;
            if (c0[e].a <= 0f)   // mặt thẻ trong suốt (vật có khung riêng): viền xanh dương đậm quanh khung, nằm dưới khung
            {
                if (!rings.TryGetValue(e, out var ring))
                {
                    ring = StoryUI.Pic(e.node.rt, "SelRing", ShapeSprites.RoundedRect, StoryUI.Hex("#1E6FE8"), Vector2.zero, new Vector2(e.node.W, e.node.H) * 1.3f);
                    ring.type = UnityEngine.UI.Image.Type.Sliced; ring.preserveAspect = false; ring.raycastTarget = false; ring.transform.SetAsFirstSibling(); rings[e] = ring;
                }
                ring.gameObject.SetActive(on);
            }
            else e.front.Color = on ? StoryUI.Hex("#1E6FE8") : c0[e];
            if (on) w.Go(StoryUI.Bounce(e.node.rt, 0.12f, 0.25f));
        }
        IEnumerator Resolve(FsElem a, FsElem b)
        {
            yield return new WaitForSeconds(selMode ? 0.2f : 0.45f);
            if (!w.Active || w.Stale(q)) yield break;
            if (sumMode ? ValOf(a) + ValOf(b) == sumTo : byValue ? ValOf(a) == ValOf(b) : groupMode ? (a != b && Grp(a) == Grp(b)) : a.key == b.key)
            {
                if (selMode) { Mark(a, false); Mark(b, false); }
                a.matched = b.matched = true; matched++; w.SfxRight(); w.Point();
                if (P(spec, "fireworks") != 0) w.Fireworks(5, 1.4f);
                w.Burst(new Vector2(a.node.X, a.node.Y), 6, false); w.Burst(new Vector2(b.node.X, b.node.Y), 6, false);
                w.Go(StoryUI.Bounce(a.node.rt, 0.25f, 0.4f)); yield return StoryUI.Bounce(b.node.rt, 0.25f, 0.4f);
                w.Go(StoryUI.ScaleTo(a.node.rt, 0f, 0.25f)); yield return StoryUI.ScaleTo(b.node.rt, 0f, 0.25f);
                if (!a.node.Dead) a.node.Active = false; if (!b.node.Dead) b.node.Active = false;
                busy = false;
                if (matched >= pairs || P(spec, "firstWins") != 0)
                {
                    bool perfect = mistakes == 0;
                    w.Burst(Vector2.zero, 16);
                    string say = perfect ? J.Str(T, "say") : (J.Str(T, "sayOk") != "" ? J.Str(T, "sayOk") : J.Str(T, "say"));
                    w.Talk(FsExpr.Template(say, J.Obj(q, "vars"), w.Scope()), w.PP(0.5f, 0.5f), StoryUI.Hex("#1B5E20"), 1.8f);
                    yield return new WaitForSeconds((float)P(spec, "finishSec"));
                    finish(P(spec, "bonus") != 0 && perfect, new[] { mistakes });
                }
            }
            else if (selMode)
            {
                mistakes++; w.Sfx("wrong"); w.Go(StoryUI.Shake(a.node.rt, 0.3f, 8f)); yield return StoryUI.Shake(b.node.rt, 0.3f, 8f);
                yield return new WaitForSeconds(Mathf.Max(0f, (float)P(spec, "hideSec") - 0.75f));
                if (!w.Active || w.Stale(q)) yield break;
                Mark(a, false); Mark(b, false); pend.Remove(a); pend.Remove(b);
                a.lockT = b.lockT = Time.unscaledTime + (float)P(spec, "lockSec");
            }
            else
            {
                mistakes++; w.Sfx("plop"); w.Go(StoryUI.Shake(a.node.rt, 0.3f, 8f)); yield return StoryUI.Shake(b.node.rt, 0.3f, 8f);
                yield return new WaitForSeconds(Mathf.Max(0f, (float)P(spec, "hideSec") - 0.75f));
                if (!w.Active || w.Stale(q)) yield break;
                w.Go(grid.Flip(a, false)); yield return grid.Flip(b, false); busy = false;
                a.lockT = b.lockT = Time.unscaledTime + (float)P(spec, "lockSec");   // vừa úp lại: bỏ qua chạm thêm lockSec giây (tránh lật lại ngay)
            }
        }
        foreach (var el in Keyed(w))
        {
            var e = el;
            Tap(e.node, () =>
            {
                if (!w.Active || !w.Ready || (busy && !selMode) || e.matched || pend.Contains(e) || (!selMode && e.faceUp)) return;
                if (e.lockT > 0f && Time.unscaledTime < e.lockT) return;
                if (selMode) { if (open.Contains(e)) return; w.Sfx("tap"); Mark(e, true); }
                else { w.Sfx("tap"); w.Go(grid.Flip(e, true)); }
                open.Add(e);
                if (open.Count < 2) return;
                var a = open[0]; var b = open[1]; open.Clear();
                if (selMode) { pend.Add(a); pend.Add(b); } else busy = true;
                w.Go(Resolve(a, b));
            });
        }
    }

    // ── taps ──
    // LiDAR: 1 lần dẫm = nhiều chạm tại 1 điểm → mọi chạm đều chạy on.step; KHÔNG tính hết lượt theo số lần chạm: hết lượt khi hết giờ (seconds)
    // hoặc khi biểu thức endWhen đúng. count (cũ) chỉ để tương thích. Khớp JS JUDGE.taps.
    static void Taps(FlowWorld w, Dictionary<string, object> spec, Dictionary<string, object> q, List<FsView> views, Action<bool, int[]> finish)
    {
        var fl = views.Find(v => v is FlowViews.FloorView) as FlowViews.FloorView;
        if (fl == null) throw new FormatException("Cách chấm \"đếm lượt chạm\" cần view \"Nền chạm\".");
        int count = 0; bool done = false;
        IEnumerator EndRound(ActCtx cx)
        {
            if (done) yield break;
            done = true;
            yield return w.Fire("right", cx, c => RightSfx(w));
            yield return new WaitForSeconds((float)P(spec, "finishSec"));
            if (w.Stale(q)) yield break;
            yield return w.Fire("end", cx);
            finish(true, new[] { count });
        }
        IEnumerator Step(ActCtx cx)
        {
            yield return w.Fire("step", cx);
            string ew = FsMod.Str("judge", spec, "endWhen");
            if (!done && ((P(spec, "count") > 0 && count >= P(spec, "count")) || (ew != "" && w.Cond(ew, cx.ToScope())))) yield return EndRound(cx);
        }
        float lastTap = -1e9f; float tapGap = (float)P(spec, "tapGapSec");   // nghỉ sau mỗi chạm (mỗi vùng chơi): LiDAR giữ chân = chạm liên tục
        fl.OnTap = p =>
        {
            if (!w.Active || done || !w.Ready) return;
            float now = Time.realtimeSinceStartup; if (tapGap > 0f && now - lastTap < tapGap) return; lastTap = now;
            count++; var cx = new ActCtx { tap = p, step = count - 1 };
            w.Go(Step(cx));
        };
        double secs = P(spec, "seconds");
        IEnumerator TimeUp()
        {
            yield return new WaitForSeconds((float)secs);
            if (done || !w.Active || w.Stale(q)) yield break;
            yield return EndRound(new ActCtx { tap = Vector2.zero, step = count });
        }
        if (secs > 0) w.OnReadyOnce(() => w.Go(TimeUp()));
    }

    static IEnumerator RightSfx(FlowWorld w) { w.SfxRight(); yield break; }
}
