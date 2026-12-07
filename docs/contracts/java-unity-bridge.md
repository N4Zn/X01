# Contract: ControlActivity (Java) ↔ Unity

> **TL;DR**: mọi thay đổi ở đây phải sửa CẢ Java và C# cùng lúc, rồi `sh Tools/build-aar.sh controlui` + build lại APK.
> **Đọc khi**: thêm/đổi message, Intent extra, hoặc field settings.
> **Cập nhật**: 2026-12-07 (`OnPlayersAssigned` solo/test; 2026-10-05: khoảng giá trị + mặc định nhạc; trước đó 2026-10-04 đối chiếu `GameControlBridge.cs`, `ControlBridge.cs`, `SettingsStore.java`, `GameSettings.cs`)

## Java → Unity: `UnitySendMessage(gameObject, method, string)`
GameObject `GameControlBridge` (`Assets/Game/Scripts/UIScripts/Common/GameControlBridge.cs`):

| Method | Payload | Ý nghĩa |
|---|---|---|
| `OnPauseRequested` | bỏ qua | Pause game (timer/touch/nhạc) |
| `OnResumeRequested` | bỏ qua | Tiếp tục |
| `OnStopRequested` | bỏ qua | Pause + che đen máy chiếu. **Không** destroy Activity |
| `OnSettingsChanged` | JSON settings (dưới) | Áp + lưu settings ngay, không load lại scene |
| `OnLoadGameRequested` | `"sceneName\|gameName"` | Start lần 2 trở đi, load game mới trong Unity đang sống |
| `OnPlayersAssigned` | `{"left","right","solo"?,"test"?}` hoặc `""` | Người chơi đã chọn/gọi tên (đội xanh = left = slot 0, đỏ = slot 1). Gửi TRƯỚC `OnLoadGameRequested`; cold-boot qua Intent extra `com.eduxplore.control.PLAYERS_JSON`. Slot có tên → `RecognizeSlot` bỏ nhận diện mặt. `test:true` (chế độ TEST) = không nhận diện mặt, slot trống = Blue_1/Red_1. `solo:"left"/"right"` → `PlayerRecognitionService.SoloSide`. `""` = nhận diện mặt như cũ |

GameObject `CalibControlBridge` (`UIScripts/Calib/CalibControlBridge.cs`): `OnStartCalibRequested`, `OnStartSequentialRequested`, `OnCaptureStepRequested`, `OnStepBackRequested`, `OnCandidateChosen` (payload = chỉ số ứng viên), `OnSaveRequested`, `OnExitRequested`.

## Unity → Java: `AndroidJavaClass("com.eduxplore.control.ControlActivity").CallStatic`
`OnRound(json)` (MỖI câu/round vừa trả lời — xem bên dưới), `UpdateReport(...)` (điểm + thời gian, throttle 1 lần/giây), `UpdateLivePlayers(leftJson, rightJson)`, `OnGameEnded()` (hết giờ tự nhiên → ControlActivity quay Menu). Calib gọi ngược `com.eduxplore.control.CalibActivity`.

## Intent extras (cold-boot, đọc 1 lần ở `ControlBridge.Init`)
- `com.eduxplore.control.SCENE_NAME`, `com.eduxplore.control.GAME_NAME` (định danh nội bộ `name`, không phải `displayName`)
- `com.eduxplore.control.SETTINGS_JSON` (cùng format JSON settings)

## JSON settings
Nguồn: `ui/SettingsStore.java` (lưu `/sdcard/EduXplore/game_settings.json`); bên nhận: `GameSettings.ApplyJson` (`GameSettings.cs`).

| Field | Kiểu | Khoảng / mặc định | Ghi chú |
|---|---|---|---|
| `musicVolume`, `sfxVolume` | float | 0–1; mặc định nhạc **0.5**, SFX 1 | mặc định nhạc 0.5 (2026-10-05) ở cả `SettingsStore.java` và `GameSettings.cs` |
| `gameTime` | int (giây) | ≥ 1, mặc định 100 | slider 10–600 + ô nhập số; số nhập được dùng nguyên, không trần |
| `roundEndDelay` | float (giây) | **0–6**, mặc định 2 | slider số nguyên; 0 = không chờ; clamp phía Unity (`RoundEndDelayMin/Max`) |
| `questionAudioRepeat` | float (giây) | **0–10**, mặc định 4 | nghỉ giữa 2 lần đọc câu hỏi; Unity `GameSettings.QuestionAudioRepeat` (Base `QuestionAudioRepeatPause`, `QuestionMediaDisplay`, `SharedPromptAudio`) |
| `flowSpeed` | float | > 0, mặc định 1 (slider 0.1–5) | ô nhập tay được ngoài dải 0.1–5 và dùng ĐÚNG số nhập; Unity chỉ chặn sàn 0.01, KHÔNG có trần |
| `waitForClear` | int | 1 bật (mặc định), 0 tắt, -1 không đổi | OR với cờ riêng từng scene; áp cho MỌI game không đóng băng (kể cả Counting độc lập, GenericGame countdown=none, RoundEndDelay=0) |
| `showTutorial` | int | 1 bật (mặc định từ 2026-10-22), 0 tắt, -1 không đổi | ô tick "Hiện hướng dẫn" ở tab Cài đặt. Tắt = mọi game vào thẳng "Start in…". Unity: `GameSettings.ShowTutorial` → `TutorialPlayer.WaitThenPlay` + `GenericGameController` (GenericSumTutorial); `TutorialPanel.Enabled` (panel video cũ) luôn false |
| `showRealName` | int | 0 tên thường gọi (mặc định), 1 tên thật, -1 không đổi | chỉ đổi cách HIỂN THỊ trên màn chiếu (cả 2 chế độ chỉ hiện 2 tiếng cuối); khoá log/điểm vẫn là tên thật. Unity: `PlayerNameDisplay.Format` |
| `teamPlay` | int | 1 chơi theo đội (mặc định), 0 = 1 vs 1, -1 không đổi | ô tick ở tab Cài đặt. Đội: nhận ra ai thì đổi tên, không nhận ra → `Blue_1`/`Red_1`. 1 vs 1: mỗi bên 1 người cả ván; mỗi lần nhận ra = 1 phiếu, tên (HUD + log round) chỉ đổi khi người khác có NHIỀU phiếu hơn hẳn; không nhận ra ai thì không tính phiếu, giữ tên cũ. Unity: `GameSettings.TeamPlay` → `GameSessionManager.ApplyPlayModeFromSettings` (lúc nạp game + `BeginGameSession`), logic ở `PlayerRecognitionService.ResolveOwner` |

Quy tắc: field vắng hoặc âm (`gameTime` ≤ 0, `flowSpeed` ≤ 0) = **không đổi**. Thêm field mới: thêm cả vào `SettingsStore.java`, `GameSettings.Dto` và bảng này, mặc định -1 ở Dto.

## Unity → Java: `OnRound(json)` (từng câu, 2026-10-04)
Gửi từ `PlayerRecognitionService.LogRound` → `GameControlBridge.PushRound` (điểm chèn chung của mọi game; game cũ gọi `LogRound` trực tiếp cũng được phủ). ControlActivity lưu vào `/sdcard/EduXplore/class_rounds.jsonl` (`ui/ScoreStore.java`).

| Field | Ý nghĩa |
|---|---|
| `name`, `recognized` | tên học sinh nhận diện; `recognized=false` (Player_1...) thì bị bỏ qua |
| `game` | định danh game (`GameSessionManager.ResolveActiveGameName`); không có trong registry thì dùng game đang chọn |
| `slot` | `left`/`right` |
| `round`, `questionId` | số thứ tự câu; id câu hỏi (`QuestionData.id`, GenericGame = `<gameId>_<chỉ số round>`) |
| `question`, `answer`, `correctAnswer` | chữ đọc được; câu hỏi chỉ ảnh/âm thanh → `"Câu hỏi media"` (override `DescribeQuestionForLog`/`DescribeAnswerForLog`/`DescribeCorrectForLog` ở `MiniGameControllerBase`) |
| `correct`, `sec` | đúng/sai, số giây trả lời |

Điểm: học phần = round đúng / round đã chơi trong **50 round gần nhất** của học sinh ở học phần đó; môn = TB các học phần đã có điểm; "Tất cả" = TB các môn đã có điểm (chưa chơi hiện 0 nhưng không tính vào TB).
