# MiniGameKit

Mô tả kit: `README.md` cùng thư mục. Cài đặt game/wait-clear: `docs/control-activity.md` (mục Cài đặt game) và `handoff/2026-10-04-game-settings.md`.
- Wait-clear = OR(`waitForZoneClearBeforeCountdown`, `GameSettings.WaitForClear`); helper `FloorZoneClearer.Await*`.
- Vùng wait-clear = HÌNH CHỮ NHẬT BAO VÙNG ĐÁP ÁN (không phải cả nửa/cả màn hình), để chạm ở rìa không chặn sang câu. Truyền `Rect[] zones` (world) vào `Await*`; ngoài vùng → catcher không nhận chạm. Kit: override `GetClearZones(Team?)` (mặc định lấy từ display cài `IAnswerZoneProvider` — ButtonDisplay/MatchingDisplay/WordGridDisplay); game cũ: `view.AnswerZones(playerIndex)` → `FloorZoneClearer.ButtonZones` (nút cố định) hoặc `PlanetAreaZones` (6 game "hành tinh": nút xếp lại mỗi câu trong khung cố định — hằng phải khớp `ShowBoxes`). Vùng phải bao MỌI chỗ đáp án có thể xuất hiện ở câu sau, tính từ toạ độ/RectTransform (ô đang ẩn vẫn tính được). Không có zone (null) = cách cũ. Chưa có zone: TestTongHop display Floating/SolarSystem/PlanetOrder, FloorStory, HaiQua (đóng băng).
- 7 game đóng băng: không đụng (`AGENTS.md`, `handoff/FROZEN.txt`).
- Ghi log: tên game qua `GameSessionManager.ResolveActiveGameName` (`docs/sheets-report.md`).
- Nền ảnh: khai `bg:` trong `GameRegistry.Set` (Resources path, không đuôi). `GameHUD.SetBackground` tự kéo kín canvas + tắt Image "Background" riêng của scene (`ClaimBackground`); chạy thẳng scene trong Editor tra qua `GameRegistry.FindByName`. Scene không có HUD (AddNumber/SubNumber) gọi `SceneBackground.Apply(gameName)`.
