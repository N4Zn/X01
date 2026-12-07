# Game Ghép hình (tangram)

> **TL;DR**: Web builder v4.37 có chế độ "Ghép hình" (`meta.kind="tangram"`); zip → `Tools/Tangram/Import Zip` → scene riêng `Assets/Game/Scenes/Tangram/<id>.unity`, chạy bằng `TangramGameController`.
> **Đọc khi**: import/sửa game ghép hình, đổi luật xoay/lật, thêm mẫu con vật.
> **Cập nhật**: 2026-12-03 (port từ Drive v4.34–v4.37; v4.37: mẫu 25 màn + nút vector (`vectorButtons`, mặc định bật, Unity vẽ XOAY/LẬT bằng TgPoly); mới compile-check Roslyn, CHƯA chạy Editor/K02)

## Luồng
Web: File → Game mới → "Ghép hình (tangram)" (thuyền / mèo 7 mảnh / 5 con vật) → sửa → xuất zip. Zip: `game.json` (`meta.tangram` = toàn bộ dữ liệu) + `assets/` (ảnh nền 1024×600).
Unity: `GenericGameZipImporter` tự chuyển zip `kind=tangram` sang `TangramImporter` (hoặc menu `Tools/Tangram/Import Zip`) → `Resources/TangramData/<id>/{game.json, ảnh}`, dựng scene nếu chưa có, hỏi đăng ký registry (rồi chạy `sh Tools/build-aar.sh controlui` + build APK).

## Luật (khớp `TG.play` trong web)
- 2 đội chơi đồng thời. Chạm mảnh trên kệ = chọn; vùng tròn XOAY (+`rotStep`°, chiều kim đồng hồ) / LẬT (đối xứng gương qua trục dọc màn hình của hình hiện tại: đảo cờ lật + đảo dấu góc) nằm sẵn trong ảnh nền; debounce nút `buttonDebounceMs`.
- Chạm vào bảng: (1) MỌI ô xám chứa điểm dẫm (dung sai 0) sáng vàng 0,2s kể từ chạm cuối — nhiều ô cùng sáng, kể cả chưa chọn mảnh. (2) Mảnh đang cầm xét trong các ô đang sáng: có ô cùng hình + đúng hướng (`OrientOK`) → bay NGAY vào ô đó (nhiều ô giống hệt cùng sáng → ô sáng TRƯỚC); không có → mảnh rung đỏ tại chỗ, chạm sai liên tục thì rung liên tục, không khoá. (3) Khoá bảng `boardLockMs` (1s) CHỈ sau lần bay đúng. Không còn bóng mờ gợi ý, không còn dung sai `hitTolerancePx`.
- Ống trượt (`chute.slots`): chỉ N mảnh hiện, mảnh trên trượt xuống khi đặt xong; `order` fixed|random (2 đội cùng thứ tự).
- **Chế độ chơi (Unity)**: `TangramGameController : MiniGameControllerBase`, `playMode = Independent`. HUD chung (tên đội, thời gian, điểm), "Start in 3", hết giờ → ScoreScene, log round, chờ vùng sạch đều do Kit lo. 2 đội ĐỘC LẬP: mỗi đội có round riêng, xong hình nào nghỉ ~0,9s (thấy "HOÀN THÀNH!") rồi sang hình kế ngay (không "Next in N"); hết danh sách round thì quay lại round đầu cho tới hết giờ. Nền ảnh game được đặt làm nền HUD (`hud.SetBackground`).
- **Điểm**: mỗi ô đặt đúng +1 (`ScoreManager.AddPoint`), đặt đủ cả hình +3 (`completeBonus`, `AddPoints`). Kit không cộng điểm lượt (`AwardTaskPoint=false`).
- LiDAR: mỗi chạm = 1 PointerEventData; chọn mảnh/nút lặp lại vô hại, bảng có khoá + nút có debounce nên 1 lần dẫm nhiều chạm không phá luật.

## Code
- `Assets/Game/Scripts/UIScripts/TangramGame/TangramGameController.cs` (+ `TgPoly` đa giác uGUI, `TgInput` nhận chạm). Trạng thái round nằm trong `Side` (mỗi đội 1 round riêng). Toạ độ web (y xuống) → UI ở `ToUi`; xoay web CW = `localEulerAngles.z = -rot`. Chạm: EventSystem (LiDAR) + poll chuột/cảm ứng dự phòng (dedupe cùng frame).
- `Assets/Game/Scripts/Editor/TangramImporter.cs` (import + dựng scene có HUD + đăng ký). **Scene đã dựng trước 2026-12-03 (bản cũ không có HUD) phải dựng lại**: menu `Tools/Tangram/Build Scene (theo thư mục TangramData)` (import lại zip KHÔNG dựng lại scene đã có).
- **Web preview (`TG.play`) chưa theo**: vẫn là 2 đội cùng màn, chờ nhau, điểm = đội xong trước. Chưa có âm thanh/icon đúng-sai; nét chia mảnh trong là nét liền mờ (không đứt).

## Việc cần làm trên máy có Editor
Dựng lại scene, import `Tangram.zip`, Play thử: HUD + nền, vị trí mảnh trên kệ (`BbOff`), sáng ô/bay/rung, ống trượt, sang round kế độc lập từng đội, điểm 1/ô + 3.
