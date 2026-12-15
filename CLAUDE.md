# CLAUDE.md — EduXplore 2.0

Derived from: `EduGame/edu-game` (EduXplore v1).
Unity 6000.3.11f1 · IL2CPP · Android primary target.

> **Bàn giao việc giữa agent**: xem `handoff/README.md` (quy ước + bảng trạng thái) TRƯỚC khi làm việc được giao.

## Deployment context

**Floor projection setup** — projector chiếu xuống sàn nhà, người chơi đứng/nhảy tương tác.
- Landscape locked (LandscapeLeft)
- Multi-touch bắt buộc
- Screen never sleeps (`LauncherBehaviour.keepScreenAwake = true`)
- App là **Android HOME launcher** — không thoát được bằng Back button
  > **K02 dual-display (Track A, xem section riêng bên dưới)**: `ControlActivity` (entry point
  > mới trên K02) hiện là launcher thường (`MAIN`/`LAUNCHER`), **KHÔNG** đăng ký `HOME`/`DEFAULT`
  > — chủ động tắt theo yêu cầu lúc test. Vai trò HOME thật của K02 giờ do 1 **app Launcher riêng**
  > đảm nhiệm (`D:\X_projects\Launcher`, ngoài repo này — xem section "Launcher — Home launcher
  > thật của K02" bên dưới), gọi `ControlActivity` qua 1 trong 2 "hero card" của nó chứ không tự
  > đăng ký HOME. Muốn quay lại cách cũ (chính `ControlActivity` tự làm HOME): thêm `HOME`+
  > `DEFAULT` category vào intent-filter của nó trong
  > `NativePlugins/ControlUiAndroidLib/controlui/src/main/AndroidManifest.xml`.

## Điểm khác so với v1

| | v1 (edu-game) | v2 (eduXploreGame2.0) |
|---|---|---|
| Package | com.EduCompany.EduGame | com.EduXplore.EduXploreGame20 |
| Launcher | Không | Có (HOME + DEFAULT intent) |
| Scene đầu | StartScene → HomeScene → Menu | StartScene → MenuScene thẳng |
| Back button | Thoát app | Về MenuScene / noop ở menu |
| Screen sleep | Mặc định | Never sleep |

## Scene flow

```
StartScene (load CSV + TongHopConfig + AssetOverrides)
    └── MenuScene  ← màn hình chính, không thoát được
            ├── TestTongHopGame  (game chính — Choose + Matching)
            ├── AddUpGame
            ├── TrainPathGame
            └── ... (thêm dần)
```

## Key scripts

- `LauncherBehaviour.cs` — gắn vào MenuScene: chặn Back, giữ màn hình sáng, lock landscape
- `StartMainController.cs` — load data rồi LoadScene("MenuScene") thay vì HomeScene
- `AndroidManifest.xml` — `Assets/Plugins/Android/` — HOME + DEFAULT category

## Architecture (kế thừa từ v1)

**MVC per scene** · **Custom FSM** (`CustomFSMManager.cs`) · **Singleton pattern**
**GameSessionManager** — cross-scene data (mode, player names, scores)
**TongHopConfig** — JSON tunable config tại `StreamingAssets/TestTongHop/gameconfig.json`
**GameLogger** — 3-tier logging: Click → Round → Session → JSON file

## Canvas

Reference resolution: **1024×600**, ScreenSpaceOverlay.
> Nếu projector là 1920×1080, scale UI bằng `Canvas Scaler → Match Width Or Height = 0.5`.

## Build

- **Target SDK**: 34 · **Min SDK**: 22 · **IL2CPP**
- Keystore: `Keystore/edugame.keystore` (alias: `edugame`)
- Package: `com.EduXplore.EduXploreGame20`
- **QUAN TRỌNG**: Sync CSV sau khi sửa:
  ```
  Assets/MasterData/Csv/*.csv  →  Assets/StreamingAssets/MasterData/Csv/
  ```

## Track A — K02 dual-display + LiDAR touch (tóm tắt)

Deployment K02 song song luồng MenuScene: tablet xuất HDMI ra máy chiếu, **2 display độc lập**, LiDAR thay touch sàn. Chi tiết ở `docs/`, KHÔNG nằm trong file này.

- **2 Activity, 2 display**: `ControlActivity` (Java, `NativePlugins/ControlUiAndroidLib/` → `controlui-release.aar`, display 0, View thuần, KHÔNG WebView) điều khiển; `UnityPlayerActivity` (máy chiếu) chạy game. Vào game qua `ControlBridge.LoadGame(scene, gameName)`.
- **Stop không bao giờ destroy `UnityPlayerActivity`** (Unity kill cả process). Stop = pause + che đen; Start lần 2 = `UnitySendMessage("GameControlBridge","OnLoadGameRequested","scene|game")`.
- **Settings** từ ControlActivity → Unity bằng JSON (`GameControlBridge.OnSettingsChanged` → `GameSettings.ApplyJson`; cold-boot qua Intent extra). Contract: `docs/control-activity.md`.
- **LiDAR touch** trong process Unity (`LidarTouchBridge.cs` + `liblidar_unity.so`), bắn `PointerEventData`, không qua OS. Config calib nằm TRÊN THIẾT BỊ, không trong APK.
- **Tên game**: `name` (định danh, đừng đổi) ≠ `displayName`; sửa registry ở CẢ `GameRegistry.cs` và `game_registry.json`.
- **Launcher** (Home thật) và **FaceRecognition** là project Kotlin NGOÀI repo (`D:\X_projects\...`); **AdHelper** (Python, tự xem QC/chơi màn El Dorado, không liên quan K02) ở `D:\Y_projects\AdHelper` — KHÔNG commit vào repo này.
- **7 game đóng băng** (AddUp, NumberAddUp, PathFinder, TrainPath, Monopoly, RiverCross, Balloon): không đụng, xem `AGENTS.md` + `handoff/FROZEN.txt`.

## Đọc gì khi làm gì (đừng đọc hết)

| Việc | Đọc |
|---|---|
| ControlActivity, tab Cài đặt, Start/Pause/Stop, GameControlBridge, registry | `docs/control-activity.md` |
| LiDAR không nhận/lệch, LidarTouchBridge, native, Calib, tune config | `docs/lidar-calib.md` |
| Cài/khôi phục máy K02 (HDMI, quyền USB, audio), camera IP Hikvision + mạng Ethernet | `docs/k02-device.md` |
| Launcher, Quản lý lớp, FaceEnroll | `docs/launcher-roster.md` |
| Thuật toán chạm D200 (cụm/cửa sổ/tick), độ trễ, option cảm biến C1 (`lidar_model`), tool đo trên laptop | `docs/lidar-touch-algorithm.md`, `Tools/lidar_bench/README.md` |
| Nhận diện khung xương (PoseTest, MediaPipe trên K02, số đo fps) | `docs/pose-k02.md` |
| Chạm ô này nhận ô khác / đáp án đúng bị báo sai (raycast rộng, ô chồng mép) | `docs/touch-wrong-target.md` |
| Kiểu chia sàn 1–6 người (bản vẽ đã duyệt) | `docs/floor-layouts.md` |
| Trợ giảng: chia tổ, gọi tên vào vị trí, điểm danh, lệnh giọng nói | `docs/tro-giang.md`; kịch bản cả ngày `docs/tro-giang-kich-ban.md`; việc `docs/tro-giang-viec.md` |
| Log/report/Google Sheets | `docs/sheets-report.md` |
| Báo cáo đánh giá năng lực học sinh (công thức điểm, mã HS, tool dựng báo cáo) | `docs/danh-gia-nang-luc/README.md` |
| Web báo cáo kết quả theo khối/lớp/học sinh cho máy chiếu sàn, nhúng vào web khác | `docs/danh-gia-nang-luc/web/INTEGRATION.md` |
| Game FloorStory (Ngày của bé, Hình học, Bé khỏe mạnh, Vỡ bóng bay, Sàn kỳ diệu, Dài-ngắn, Trên-dưới, Đồng hồ khổng lồ) | `docs/floor-story-game.md`, `docs/floor-story-mechanics.md` (web builder "flow") |
| 14 game mầm non Casa tuần 5 Halloween (Mgb*, bé 2-3 tuổi, thu giọng, import Unity) | `docs/mam-non-mgb-tuan5-halloween.md` |
| Game Tuyển sinh lớp 1 (đề, ngân hàng câu, bố cục, âm lượng giọng) | `docs/tuyen-sinh-lop1.md` |
| Game Ghép hình (tangram, web builder v4.37, scene Tangram riêng) | `docs/tangram-game.md` |
| Import zip GenericGame, scene riêng | `docs/generic-game-import.md`, `WebTools/GenericGameBuilder/CLAUDE.md` |
| Thiết kế lại web game builder (8 lớp, thời gian thực, giao diện kiểu PowerPoint) — bản nháp | `docs/game-builder-design.md` |
| Kiến trúc tổng quát hoá game builder (đối tượng v2 + ổ cắm Kiểu hiển thị / Kiểu chấm / Hiệu ứng) — đang phân tích | `docs/game-builder-architecture.md`; khảo sát các họ game: `docs/game-builder-generalization.md` |
| Build `.aar` (Android modules) | `/build-aar` hoặc `sh Tools/build-aar.sh changed`, `handoff/build-aar.md` |
| Giao thức Java↔Unity (message, JSON settings) | `docs/contracts/java-unity-bridge.md` |
| Vì sao kiến trúc như vậy | `docs/adr/` |
| **Tạo / import / sửa BẤT KỲ minigame nào** (cơ chế chung: Next in, chờ vùng sạch, dọn câu, đồng bộ 2 đội, âm câu hỏi lặp) | skill `newminigame` + `Assets/Game/Scripts/Core/MiniGameKit/README.md` mục "Cơ chế chung" |
| Giao việc / quy tắc agent | `AGENTS.md`, `handoff/README.md` |
| Việc đang dở | `TODO.md` · nhật ký theo ngày: `notes/YYYY-MM.md` (không tự đọc) |

Nhiều doc có thể lỗi thời so với code: kiểm tra dòng "Cập nhật" đầu mỗi doc, nghi ngờ thì đối chiếu code.

## Nguyên tắc làm việc

- **Một tham số / một dữ liệu chỉ lưu ở MỘT nguồn** (tối đa 2 chỗ: 1 bản Unity + 1 bản web). Không nhân bản setting qua nhiều file/script sinh → nhiều phiên bản, khó maintain. Game FloorStory: **zip trong `WebTools/FloorStoryFlows/` là nguồn duy nhất**; luồng: zip → mở web builder → sửa → xuất zip → import Unity. Bản Resources/StoryData và mẫu nhúng trong HTML chỉ là sản phẩm SINH từ zip (`sync_storydata.py`, `inline_web.py`), không sửa tay.
- **Định hướng game builder**: là tool dựng game CHUNG, luồng duy nhất zip → web builder → sửa → xuất zip → import Unity. Tạm chấp nhận tính năng đặc thù của game gắn thành code kèm trong zip; dài hạn không có đặc thù nào thiếu option tương ứng trên web (`docs/game-builder-architecture.md` §1).
- **LiDAR: 1 lần dẫm = NHIỀU chạm liên tiếp tại cùng vùng/điểm.** Chạm 1 lần là đổi trạng thái, KHÔNG tính chạm lại, KHÔNG dùng timeout chống lặp. 3 kiểu: (1) ô đáp án: chạm đầu đổi đúng/sai và khoá ô; (2) chạm-đâu-cũng-ra-hiệu-ứng: nhận mọi chạm, lượt hết theo giờ/điều kiện (`seconds`/`endWhen`), không đếm số chạm; (3) ghép cặp: thẻ sai úp lại rồi khoá `lockSec` (1s). Chi tiết `docs/floor-story-mechanics.md` mục "LiDAR".
- **UX chọn trong danh sách dài (vd học sinh 1 lớp): KHÔNG dùng dropdown/xổ xuống.** Dùng nút → màn danh sách TOÀN MÀN HÌNH (bảng/list như Quản lý lớp, hiện cả tên thường gọi + tên đầy đủ, sắp được theo từng loại) → chạm 1 bạn → OK quay về.
- **Làm theo hệ thống, không vá bừa.** Gặp lỗi/thiếu sót: tìm GỐC (mô hình dữ liệu, nguồn duy nhất) rồi mới sửa; không thêm dữ liệu giả vào trường này để cắt ra ở chỗ khác. Ví dụ đã sai: gắn đuôi " · tên lớp" hoặc "(B)" vào KHOÁ học sinh rồi cắt đi khi hiển thị. Đúng: tên học sinh chỉ là tên; lớp, trường là trường riêng. Gốc đang thiếu = DB học sinh dùng TÊN làm khoá (điểm, ảnh, log, roster đều theo tên) nên 2 bé cùng tên không tồn tại song song; hướng đúng là mã học sinh riêng (`id`), chưa làm (2026-12-11, tạm giữ). Trước khi vá tạm 1 chỗ, nói rõ đây là vá và gốc nằm ở đâu, đừng lặng lẽ làm.
- **Mặc định 2 đội có thứ tự câu khác nhau** (seed riêng); chỉ chế độ chơi chung (`sync`) mới cùng câu.

## Phase roadmap

- **Phase 1** ✅ — Dự án mới, launcher, vào thẳng MenuScene
- **Phase 2** — Refactor `PlayerSlot` (1P / 2P / 3-4P chung code)
- **Phase 3** — Game modes: Endless, Survival, Time Attack, Sudden Death
- **Phase 4** — 3-4 người cùng màn hình (multi-touch zones)
- **Phase 5** — Multi-device (LAN/Bluetooth)

## GenericGame Builder

Dự án web riêng, ghi chú đầy đủ tại `WebTools/GenericGameBuilder/CLAUDE.md` (runtime Unity: `Assets/Game/Scripts/Core/MiniGameKit/GenericGame/`).

## Architecture changelog (chỉ mốc lớn; chi tiết theo ngày ở `notes/`)

- 2026-09: Track A K02 dual-display + LiDAR touch; Launcher riêng; Quản lý lớp; calib vùng tương tác.
- 2026-10-03: GenericGame import zip → scene riêng; lớp/điểm thật (hết mock); USB/audio K02 cấu hình bằng root.
- 2026-10-04: settings chuyển sang ControlActivity (JSON contract); wait-clear dùng chung; đóng băng 7 game; chuẩn hoá docs (tách CLAUDE.md), LFS, workflow agent (`AGENTS.md`, `handoff/`).
- 2026-10-10: FloorStory "flow" — 16 game thành dữ liệu zip, web builder dựng/chơi thử/xuất, Unity có engine C# + importer (chưa chạy Editor); ADR 0007.
- 2026-10-13: cơ chế chung của minigame gom về `MiniGameControllerBase` (Next in, chờ vùng sạch, dọn câu, đồng bộ 2 đội, âm lặp 4s); ADR 0008. Web builder bản cuối: v4.19 (`game_builder_v4.19.html`).
- 2026-11-03: log K02 lên Drive theo FILE phiên (bỏ hàng đợi theo dòng) + báo cáo giáo viên qua Apps Script (aggregator + cổng xem riêng, chọn khoảng ngày); ADR 0009. Chưa ghi nhận lớp = Blue_1/Red_1.
