using System;
using System.Collections;
using UnityEngine;

/// <summary>
/// 2-player split: leftButtons (nửa trái) và rightButtons (nửa phải).
/// Mỗi bên có validator độc lập. Ai đúng trước → win round.
/// </summary>
public class ButtonDisplay : MonoBehaviour, IAnswerDisplay, IRevealable, IAnswerZoneProvider
{
    /// <summary>Hộp bao các nút của mỗi bên (kể cả nút đang ẩn). team null → [trái, phải].</summary>
    public Rect[] AnswerZones(Team? team)
    {
        Rect[] Side(ButtonItem[] items)
        {
            var rts = new System.Collections.Generic.List<RectTransform>();
            if (items != null) foreach (var b in items) if (b != null) rts.Add((RectTransform)b.transform);
            return FloorZoneClearer.ZonesOf(rts);
        }
        if (team.HasValue) return Side(team.Value == Team.Left ? leftButtons : rightButtons);
        var l = Side(leftButtons); var r = Side(rightButtons);
        return l != null && r != null ? new[] { l[0], r[0] } : null;
    }

    [SerializeField] ButtonItem[] leftButtons;   // 4-5 buttons phía trái màn hình
    [SerializeField] ButtonItem[] rightButtons;  // 4-5 buttons phía phải màn hình

    /// <summary>Optional — fires on EVERY tap (mọi answerMode), NGAY SAU khi validator đã tính
    /// xong result, mang theo (team, answerIndex, result). Không ảnh hưởng luồng chính
    /// (onResult/onPlayerFailed) — để null thì không có gì thay đổi so với trước. Dùng cho hiệu
    /// ứng phụ không cần biết ở tầng validator (vd phát âm thanh từng từ, tự vẽ UI điền chỗ trống
    /// theo OrderedSequence — xem SentenceBuilderGameController).</summary>
    public Action<Team, int, ClickResult> onAnswerTapped;

    /// <summary>true = Combined "chờ cả 2 đội": đội đúng KHÔNG khoá bên kia, cả 2 bên sai cũng không tự báo
    /// kết thúc round — controller (MiniGameControllerBase) tự đếm số đội đã xong qua onResult/onPlayerFailed.</summary>
    public bool WaitBothTeams { get; set; }

    /// <summary>true = KHÔNG xáo: đáp án hiện đúng thứ tự trong <c>QuestionData.answers</c> (ô i = đáp án thứ i). Mặc định false (xáo mỗi round như cũ) —
    /// chỉ game nào đặt true (vd GenericGame qua settings.keepAnswerOrder) mới đổi, các game dùng chung ButtonDisplay không bị ảnh hưởng.</summary>
    public bool KeepAnswerOrder { get; set; }

    Action<bool, Team, int[]> _onResult;
    Action<Team>              _onPlayerFailed;
    Action<Team>              _onPartialCorrect;
    AnswerValidator           _leftValidator;
    AnswerValidator           _rightValidator;
    QuestionData              _current;
    bool                      _leftAnsweredWrong;
    bool                      _rightAnsweredWrong;
    // Khoá sau WrongFinal / CorrectFinal — tránh click tiếp sau khi đã submit
    bool                      _leftFinalised;
    bool                      _rightFinalised;

    // selectTime[answerIndex] = Time.time khi item được chọn (CorrectPartial)
    // Dùng để chặn deselect/re-click quá nhanh (chooseDeselectDelay).
    readonly System.Collections.Generic.Dictionary<int, float> _leftSelectTimes  = new();
    readonly System.Collections.Generic.Dictionary<int, float> _rightSelectTimes = new();

    // ── Independent play mode (từng player câu hỏi riêng) ───────────────────
    bool                      _isIndependent;
    QuestionData              _leftQuestionInd;
    QuestionData              _rightQuestionInd;
    Action<bool, Team, int[]> _leftOnDone;
    Action<bool, Team, int[]> _rightOnDone;

    // ── Combined nhưng MỖI BÊN 1 câu riêng (SetupPerTeam) — dùng lại _left/_rightQuestionInd ──
    bool                      _perTeamQuestions;

    bool UsesOwnQuestions => _isIndependent || _perTeamQuestions;

    // ─── IAnswerDisplay ───────────────────────────────────────────────────────

    public void SetPartialCorrectCallback(Action<Team> cb) => _onPartialCorrect = cb;

    public void Setup(QuestionData q, Action<bool, Team, int[]> onResult, Action<Team> onPlayerFailed)
    {
        _current             = q;
        _perTeamQuestions    = false;
        _onResult            = onResult;
        _onPlayerFailed      = onPlayerFailed;
        _onPartialCorrect    = null;
        _leftValidator       = new AnswerValidator(q);
        _rightValidator      = new AnswerValidator(q);
        _leftAnsweredWrong   = false;
        _rightAnsweredWrong  = false;
        _leftFinalised       = false;
        _rightFinalised      = false;
        _leftSelectTimes.Clear();
        _rightSelectTimes.Clear();

        // Lọc đáp án không rỗng.
        // PickSlots đảm bảo đáp án đúng LUÔN có mặt trong danh sách nút bấm.
        var valid = BuildValidList(q);

        int[] leftOrder  = PickSlots(valid, leftButtons.Length,  q.correctAnswers);
        int[] rightOrder = PickSlots(valid, rightButtons.Length, q.correctAnswers);

        SetupGroup(leftButtons,  leftOrder,  valid, q, Team.Left);
        SetupGroup(rightButtons, rightOrder, valid, q, Team.Right);

        gameObject.SetActive(true);
    }

    /// <summary>
    /// Combined (cùng nhịp round, callback như <see cref="Setup"/>) nhưng MỖI BÊN CÓ CÂU HỎI RIÊNG —
    /// để 2 bạn đứng cạnh nhau không nhìn đáp án của nhau. Đáp án đúng luôn có mặt ở mỗi bên.
    /// </summary>
    public void SetupPerTeam(QuestionData leftQ, QuestionData rightQ,
                             Action<bool, Team, int[]> onResult, Action<Team> onPlayerFailed)
    {
        _current             = leftQ;
        _perTeamQuestions    = true;
        _leftQuestionInd     = leftQ;
        _rightQuestionInd    = rightQ;
        _onResult            = onResult;
        _onPlayerFailed      = onPlayerFailed;
        _onPartialCorrect    = null;
        _leftValidator       = new AnswerValidator(leftQ);
        _rightValidator      = new AnswerValidator(rightQ);
        _leftAnsweredWrong   = false;
        _rightAnsweredWrong  = false;
        _leftFinalised       = false;
        _rightFinalised      = false;
        _leftSelectTimes.Clear();
        _rightSelectTimes.Clear();

        var leftValid  = BuildValidList(leftQ);
        var rightValid = BuildValidList(rightQ);
        SetupGroup(leftButtons,  PickSlots(leftValid,  leftButtons.Length,  leftQ.correctAnswers),  leftValid,  leftQ,  Team.Left);
        SetupGroup(rightButtons, PickSlots(rightValid, rightButtons.Length, rightQ.correctAnswers), rightValid, rightQ, Team.Right);

        gameObject.SetActive(true);
    }

    public void HidePlayerAnswers(Team team)
    {
        var group = team == Team.Left ? leftButtons : rightButtons;
        foreach (var b in group) b.gameObject.SetActive(false);
    }

    /// <summary>
    /// Independent mode: setup button group của MỘT player, không ảnh hưởng player kia.
    /// Đảm bảo đáp án đúng luôn xuất hiện trong danh sách nút bấm.
    /// </summary>
    public void SetupPlayerIndependent(Team team, QuestionData q, Action<bool, Team, int[]> onDone)
    {
        _isIndependent = true;
        bool isLeft    = team == Team.Left;

        if (isLeft)
        {
            _leftQuestionInd = q;
            _leftValidator   = new AnswerValidator(q);
            _leftFinalised   = false;
            _leftOnDone      = onDone;
            _leftSelectTimes.Clear();

            var valid     = BuildValidList(q);
            int[] order   = PickSlots(valid, leftButtons.Length, q.correctAnswers);
            SetupGroup(leftButtons, order, valid, q, Team.Left);
            LogButtonSetup(Team.Left, q, leftButtons);
        }
        else
        {
            _rightQuestionInd = q;
            _rightValidator   = new AnswerValidator(q);
            _rightFinalised   = false;
            _rightOnDone      = onDone;
            _rightSelectTimes.Clear();

            var valid     = BuildValidList(q);
            int[] order   = PickSlots(valid, rightButtons.Length, q.correctAnswers);
            SetupGroup(rightButtons, order, valid, q, Team.Right);
            LogButtonSetup(Team.Right, q, rightButtons);
        }

        gameObject.SetActive(true);
    }

    public void Cleanup()
    {
#if UNITY_EDITOR
        UnityEditor.Selection.activeGameObject = null;
#endif
        _isIndependent    = false;
        _perTeamQuestions = false;
        _leftQuestionInd  = null;
        _rightQuestionInd = null;
        _leftOnDone       = null;
        _rightOnDone      = null;
        foreach (var b in leftButtons)  b.SetState(ItemState.Normal);
        foreach (var b in rightButtons) b.SetState(ItemState.Normal);
        gameObject.SetActive(false);
    }

    /// <summary>
    /// Highlight đáp án đúng màu xanh trên CẢ 2 bên — gọi sau khi round kết thúc.
    /// Các đáp án sai/bị khoá giữ nguyên trạng thái.
    /// </summary>
    public void RevealCorrectAnswer()
    {
        if (_perTeamQuestions)
        {
            if (_leftQuestionInd?.correctAnswers != null)  HighlightCorrectOnGroup(leftButtons,  _leftQuestionInd.correctAnswers);
            if (_rightQuestionInd?.correctAnswers != null) HighlightCorrectOnGroup(rightButtons, _rightQuestionInd.correctAnswers);
            return;
        }
        if (_current?.correctAnswers == null) return;
        HighlightCorrectOnGroup(leftButtons,  _current.correctAnswers);
        HighlightCorrectOnGroup(rightButtons, _current.correctAnswers);
    }

    void HighlightCorrectOnGroup(ButtonItem[] group, int[] correctAnswers)
    {
        foreach (var b in group)
        {
            if (!b.gameObject.activeSelf) continue;
            if (System.Array.IndexOf(correctAnswers, b.AnswerIndex) >= 0)
                b.SetState(ItemState.Correct);
        }
    }

    // ─── Setup group ─────────────────────────────────────────────────────────

    // order[i] là index trong valid → valid[order[i]] là AnswerIndex thực tế
    void SetupGroup(ButtonItem[] group, int[] order,
                    System.Collections.Generic.List<int> valid, QuestionData q, Team team)
    {
        for (int i = 0; i < group.Length; i++)
        {
            if (i < order.Length)
            {
                int answerIdx = valid[order[i]];
                group[i].Setup(q.answers[answerIdx], q.answerMediaType, answerIdx, OnItemClicked, team);
                group[i].gameObject.SetActive(true);
            }
            else
            {
                group[i].gameObject.SetActive(false);
            }
        }
    }

    // ─── Click ────────────────────────────────────────────────────────────────

    void OnItemClicked(int answerIndex, Team team)
    {
        bool isLeft = team == Team.Left;
        if (isLeft ? _leftFinalised : _rightFinalised) return;

        // Resolve câu hỏi của player này (shared hoặc independent)
        var myQuestion = UsesOwnQuestions
            ? (isLeft ? _leftQuestionInd : _rightQuestionInd)
            : _current;
        if (myQuestion == null) return;

        var validator  = isLeft ? _leftValidator : _rightValidator;
        var myGroup    = isLeft ? leftButtons    : rightButtons;
        var theirGroup = isLeft ? rightButtons   : leftButtons;

        var result = validator.RegisterClick(answerIndex);
        GameLogger.Current?.LogClick(team, answerIndex, result);
        onAnswerTapped?.Invoke(team, answerIndex, result);

        string clickedValue = (myQuestion?.answers != null && answerIndex >= 0 && answerIndex < myQuestion.answers.Length)
            ? myQuestion.answers[answerIndex] : "?";
        string correctDesc = myQuestion?.correctAnswers != null && myQuestion.answers != null
            ? string.Join(", ", System.Array.ConvertAll(myQuestion.correctAnswers,
                ca => $"idx{ca}=\"{(ca < myQuestion.answers.Length ? myQuestion.answers[ca] : "?")}\""))
            : "?";
        var clickedBtn = GetButton(isLeft ? leftButtons : rightButtons, answerIndex);
        int clickedSib = clickedBtn != null ? clickedBtn.transform.GetSiblingIndex() : -1;
        Debug.Log($"[C5:Click] {team} | q={myQuestion?.id} | clicked idx={answerIndex} value=\"{clickedValue}\" visual[{clickedSib}] | correct=[{correctDesc}] | result={result}");

        switch (result)
        {
            case ClickResult.WrongFinal:
                if (isLeft) _leftFinalised = true; else _rightFinalised = true;
                if (myQuestion.answerMode == AnswerMode.OrderedSequence)
                    ApplyOrderedFinalState(myGroup, validator, answerIndex);
                else
                    ApplyMultiFinalState(myGroup, validator, myQuestion.correctAnswers);

                if (_isIndependent)
                {
                    // Independent: thông báo riêng cho player này, không ảnh hưởng bên kia
                    (isLeft ? _leftOnDone : _rightOnDone)?.Invoke(false, team, new[] { answerIndex }); // đáp án ĐÃ CHỌN (trước đây truyền nhầm đáp án đúng)
                }
                else
                {
                    if (isLeft) _leftAnsweredWrong = true; else _rightAnsweredWrong = true;
                    _onPlayerFailed?.Invoke(team);
                    CheckBothWrong();
                }
                break;

            case ClickResult.CorrectPartial:
            {
                var picked = GetButton(myGroup, answerIndex);
                if (myQuestion.answerMode == AnswerMode.OrderedSequence)
                {
                    picked?.SetState(ItemState.Correct);
                    picked?.Lock();
                }
                else // MultiSelect: ẩn button + +1 điểm + SFX, round tiếp tục
                {
                    if (picked != null) picked.gameObject.SetActive(false);
                    _onPartialCorrect?.Invoke(team);
                }
                break;
            }

            case ClickResult.CorrectFinal:
                if (isLeft) _leftFinalised = true; else _rightFinalised = true;
                ApplyFinalState(myGroup, myQuestion.correctAnswers);

                if (_isIndependent)
                {
                    // Independent: KHÔNG khoá player kia, chỉ thông báo cho player này
                    (isLeft ? _leftOnDone : _rightOnDone)?.Invoke(true, team, myQuestion.correctAnswers);
                }
                else
                {
                    if (!WaitBothTeams) LockGroup(theirGroup);
                    _onResult?.Invoke(true, team, myQuestion.correctAnswers);
                }
                break;
        }
    }

    // OrderedSequence WrongFinal: đã chọn đúng → Correct, item gây fail → Wrong, còn lại → Locked
    void ApplyOrderedFinalState(ButtonItem[] group, AnswerValidator validator, int wrongIndex)
    {
        foreach (var b in group)
        {
            if (validator.IsSelected(b.AnswerIndex))
                b.SetState(ItemState.Correct);
            else if (b.AnswerIndex == wrongIndex)
                b.SetState(ItemState.Wrong);
            else
                b.SetState(ItemState.Locked);
        }
    }

    /// <summary>
    /// MultiSelect WrongFinal: hiện đúng/sai từng ô đã chọn, lock những ô chưa chọn.
    /// </summary>
    void ApplyMultiFinalState(ButtonItem[] group, AnswerValidator validator, int[] correctAnswers)
    {
        foreach (var b in group)
        {
            if (validator.IsSelected(b.AnswerIndex))
            {
                bool ok = System.Array.IndexOf(correctAnswers, b.AnswerIndex) >= 0;
                b.SetState(ok ? ItemState.Correct : ItemState.Wrong);
            }
            else
            {
                b.SetState(ItemState.Locked);
            }
        }
    }

    // ─── Both-wrong check ────────────────────────────────────────────────────

    void CheckBothWrong()
    {
        if (!WaitBothTeams && _leftAnsweredWrong && _rightAnsweredWrong)
            _onResult?.Invoke(false, Team.Left, System.Array.Empty<int>());
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────

    void ApplyFinalState(ButtonItem[] group, int[] correctAnswers)
    {
        foreach (var b in group)
        {
            bool ok = System.Array.IndexOf(correctAnswers, b.AnswerIndex) >= 0;
            b.SetState(ok ? ItemState.Correct : ItemState.Locked);
        }
    }

    void LockGroup(ButtonItem[] group)
    {
        foreach (var b in group) b.SetState(ItemState.Locked);
    }

    ButtonItem GetButton(ButtonItem[] group, int answerIndex)
        => System.Array.Find(group, b => b.AnswerIndex == answerIndex);

    /// <summary>API công khai cho hiệu ứng phụ tự viết (vd hiệu ứng bay/vị trí quả — xem
    /// HaiQuaController/DemQuaController) cần TÌM ĐÚNG button vừa chạm từ answerIndex nhận được
    /// qua onAnswerTapped. QUAN TRỌNG: answerIndex là chỉ số LOGIC (ButtonItem.AnswerIndex),
    /// KHÔNG PHẢI vị trí trong mảng leftButtons/rightButtons — PickSlots() xáo việc gán answerIndex
    /// cho từng slot hiển thị mỗi round, nên "leftButtons[answerIndex]" hầu như luôn SAI. Đồng
    /// thời PHẢI lọc activeSelf — slot đã bị ẩn (round trước) vẫn giữ NGUYÊN answerIndex cũ, không
    /// lọc dễ khớp nhầm sang 1 slot đã ẩn từ trước (2 bug thật đã xảy ra ở HaiQua/DemQua trước khi
    /// rút ra được cách làm đúng này — không tự viết lại pattern GetButton() nội bộ, dùng thẳng
    /// hàm này).</summary>
    public ButtonItem GetActiveButtonByAnswerIndex(Team team, int answerIndex)
    {
        var group = team == Team.Left ? leftButtons : rightButtons;
        if (group == null) return null;
        foreach (var b in group)
            if (b != null && b.gameObject.activeSelf && b.AnswerIndex == answerIndex) return b;
        return null;
    }

    /// <summary>Gán leftButtons/rightButtons TỪ CODE — dùng cho engine dựng slot lúc RUNTIME
    /// (vd GenericGameController đọc layout từ JSON, Instantiate ButtonItem prefab theo số lượng/
    /// vị trí tuỳ game, không qua Editor SceneBuilder cố định). Game dùng SceneBuilder như thường
    /// lệ (gán leftButtons/rightButtons qua Inspector/SerializedObject lúc build scene) KHÔNG cần
    /// gọi hàm này.</summary>
    public void ConfigureSlots(ButtonItem[] left, ButtonItem[] right)
    {
        leftButtons = left;
        rightButtons = right;
    }

    /// <summary>Mở khoá lại ĐÚNG 1 bên về trạng thái "chưa trả lời" sau WrongFinal — dùng cho game
    /// muốn "chạm sai thử lại", KHÔNG kết thúc round ngay (khác hành vi mặc định: sai luôn khoá +
    /// kết thúc, xem AnswerValidator.cs). Validator mới tinh (giữ nguyên câu hỏi hiện tại), màu về
    /// Normal, bên kia KHÔNG bị đụng tới. Gọi sau khi đã hiện xong hiệu ứng/feedback sai của round
    /// đó — gọi quá sớm sẽ xoá mất hiệu ứng tô đỏ/khoá đang hiện cho người chơi xem.</summary>
    public void ResetTeamAttempt(Team team)
    {
        bool isLeft = team == Team.Left;
        var question = UsesOwnQuestions ? (isLeft ? _leftQuestionInd : _rightQuestionInd) : _current;
        if (question == null) return;

        if (isLeft) { _leftFinalised = false; _leftAnsweredWrong = false; _leftValidator = new AnswerValidator(question); _leftSelectTimes.Clear(); }
        else { _rightFinalised = false; _rightAnsweredWrong = false; _rightValidator = new AnswerValidator(question); _rightSelectTimes.Clear(); }

        var group = isLeft ? leftButtons : rightButtons;
        foreach (var b in group)
            if (b != null && b.gameObject.activeSelf) b.SetState(ItemState.Normal);
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────────

    /// <summary>Tạo danh sách các answerIndex hợp lệ (không rỗng) từ QuestionData.</summary>
    static System.Collections.Generic.List<int> BuildValidList(QuestionData q)
    {
        var valid = new System.Collections.Generic.List<int>();
        if (q.answers == null) return valid;
        for (int i = 0; i < q.answers.Length; i++)
            if (!string.IsNullOrWhiteSpace(q.answers[i])) valid.Add(i);
        return valid;
    }

    /// <summary>
    /// Chọn min(valid.Count, take) indices từ valid, đảm bảo mọi đáp án đúng
    /// (correctAnswers) LUÔN có mặt trong kết quả. Các slot còn lại lấy ngẫu nhiên.
    /// Trả về mảng đã shuffle (vị trí của đáp án đúng ngẫu nhiên, không cố định).
    /// </summary>
    void LogButtonSetup(Team team, QuestionData q, ButtonItem[] group)
    {
        if (q?.answers == null || q.correctAnswers == null) return;
        string correctDesc = string.Join(", ", System.Array.ConvertAll(q.correctAnswers,
            ca => $"idx{ca}=\"{(ca < q.answers.Length ? q.answers[ca] : "?")}\""));
        var parts = new System.Collections.Generic.List<string>();
        for (int i = 0; i < group.Length; i++)
        {
            var b = group[i];
            if (!b.gameObject.activeSelf) continue;
            int sib = b.transform.GetSiblingIndex();
            string val = b.AnswerIndex < q.answers.Length ? q.answers[b.AnswerIndex] : "?";
            var rt = b.GetComponent<RectTransform>();
            Vector3[] corners = new Vector3[4];
            rt.GetWorldCorners(corners); // [0]=BL [1]=TL [2]=TR [3]=BR  (ScreenOverlay = screen px)
            parts.Add($"arr[{i}]/sib[{sib}]=idx{b.AnswerIndex}\"{val}\"@x[{corners[0].x:F0}~{corners[2].x:F0}]y[{corners[0].y:F0}~{corners[1].y:F0}]");
        }
        Debug.Log($"[C5:Setup] {team} | q={q.id} | correct=[{correctDesc}] | buttons=[{string.Join(", ", parts)}]");
    }

    int[] PickSlots(System.Collections.Generic.List<int> valid, int take, int[] correctAnswers)
    {
        int n = valid.Count;
        take  = Mathf.Min(n, take);

        var included = new System.Collections.Generic.HashSet<int>(); // indices vào valid
        var result   = new System.Collections.Generic.List<int>(take);

        // 1. Ưu tiên đưa đáp án đúng vào trước
        if (correctAnswers != null)
        {
            foreach (int ca in correctAnswers)
            {
                int pos = valid.IndexOf(ca);
                if (pos >= 0 && included.Add(pos))
                {
                    result.Add(pos);
                    if (result.Count >= take) break;
                }
            }
        }

        // 2. Shuffle toàn bộ valid indices rồi lấy các phần tử chưa được chọn
        var idx = new int[n];
        for (int i = 0; i < n; i++) idx[i] = i;
        if (KeepAnswerOrder)
        {
            // Không xáo: lấp chỗ còn lại theo thứ tự gốc, rồi trả về theo thứ tự gốc (đáp án i ở ô i khi đủ chỗ).
            foreach (int i in idx)
            {
                if (result.Count >= take) break;
                if (included.Add(i)) result.Add(i);
            }
            result.Sort();
            return result.ToArray();
        }
        for (int i = n - 1; i > 0; i--)
        {
            int j = UnityEngine.Random.Range(0, i + 1);
            (idx[i], idx[j]) = (idx[j], idx[i]);
        }
        foreach (int i in idx)
        {
            if (included.Contains(i)) continue;
            result.Add(i);
            if (result.Count >= take) break;
        }

        // 3. Shuffle lại result để vị trí đáp án đúng không cố định ở đầu
        var arr = result.ToArray();
        for (int i = arr.Length - 1; i > 0; i--)
        {
            int j = UnityEngine.Random.Range(0, i + 1);
            (arr[i], arr[j]) = (arr[j], arr[i]);
        }
        return arr;
    }
}
