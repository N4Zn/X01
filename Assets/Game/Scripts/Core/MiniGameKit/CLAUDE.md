# MiniGameKit

Mô tả kit: `README.md` cùng thư mục. Cài đặt game/wait-clear: `docs/control-activity.md` (mục Cài đặt game) và `handoff/2026-10-04-game-settings.md`.
- Wait-clear = OR(`waitForZoneClearBeforeCountdown`, `GameSettings.WaitForClear`); helper `FloorZoneClearer.Await*`.
- 7 game đóng băng: không đụng (`AGENTS.md`, `handoff/FROZEN.txt`).
- Ghi log: tên game qua `GameSessionManager.ResolveActiveGameName` (`docs/sheets-report.md`).
- Nền ảnh: khai `bg:` trong `GameRegistry.Set` (Resources path, không đuôi). `GameHUD.SetBackground` tự kéo kín canvas + tắt Image "Background" riêng của scene (`ClaimBackground`); chạy thẳng scene trong Editor tra qua `GameRegistry.FindByName`. Scene không có HUD (AddNumber/SubNumber) gọi `SceneBackground.Apply(gameName)`.
