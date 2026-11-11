# Dẫm ô này nhưng nhận ô khác / đáp án đúng bị báo sai

> **TL;DR**: Lỗi "chạm ô 3 mà ăn ô 2", "chọn đúng 5 mà báo sai" thường KHÔNG phải logic chấm điểm mà là **vùng raycast của nút rộng hơn phần nhìn thấy** (hoặc các ô chồng mép) → chạm rơi vào nút kề. Kiểm tra theo thứ tự dưới đây trước khi nghi model/validator.
> **Đọc khi**: người chơi báo đáp án đúng bị chấm sai, chạm một ô nhưng ô khác phản ứng, chạm "ma" ở rìa ô.
> **Cập nhật**: 2026-11-11

## Cơ chế (vì sao xảy ra)

- `LidarTouchBridge.DispatchTap` lấy **`RaycastResults[0]`** (Graphic trên cùng trúng điểm) rồi `ExecuteHierarchy` lên cha → nút nào có Graphic nằm trên cùng tại điểm đó thì ăn chạm. Không có bước "chọn nút gần tâm nhất". Chạm thật qua `GraphicRaycaster` cũng y hệt.
- Hit area của `ButtonItem` = toàn bộ rect của `bgImage` — kể cả viền trong suốt, góc ô tròn (`slotShape = circle` vẫn là hình chữ nhật), và khi nền `alpha = 0` (`SetBackgroundTransparent`).
- Hai ô có rect giao nhau → vùng giao thuộc ô **vẽ sau** (sibling index lớn hơn) → dẫm ô trước nhận ô sau.
- Graphic con còn `raycastTarget = true` (Text/Image/icon) mà tràn ra ngoài ô cha cũng bubble về nút cha → ăn chạm của ô khác. `ButtonItem.Awake` đã tắt raycast của `textLabel`/`imageHolder`; icon sinh runtime phải tự tắt.

## Cách kiểm tra (theo thứ tự)

1. **Log LiDAR**: `[LidarTouchBridge][DEBUG] DispatchTap: TRÚNG '<tên>'` — tên Graphic trúng có đúng ô đang dẫm không? Sai ⇒ vùng chạm.
2. **Chồng mép trong dữ liệu**: với mỗi `rounds[].answers.slots[]` (`xPct,yPct,wPct,hPct`) kiểm tra giao nhau từng cặp. Script mẫu: `Tools/` không có — viết nhanh bằng Python (giao > 0.5% cả hai chiều). Lưu ý: ô nằm trong `arrangement` = matrix/random/autoStretch được **xếp lại lúc chạy**, toạ độ trong json chỉ là mẫu → chồng ở json không chắc là lỗi; layout cung (Sâu*) thì toạ độ là thật.
3. **Prefab/scene**: Graphic con có `raycastTarget` bật, `Image` có sprite lớn hơn ô, ô có `ignoreLayout`, overlay (thẻ `?` ẩn) đè lên nút.
4. Chỉ khi 1–3 sạch mới nghi chấm điểm: `AnswerValidator`, `correctIndices`, thứ tự `_storedAnswers` (đã rà SubNumber/TongHopToan/ButtonDisplay 2026-11-11: không thấy lỗi; mô phỏng 240k câu SubNumber không có ca đúng bị chấm sai).

## Biện pháp đã áp dụng

- `ButtonItem` implement `ICanvasRaycastFilter`: **GenericGame** (nơi gọi `ApplyShape`) thu vùng chạm mỗi cạnh 8% (ô tròn: chỉ nhận trong elip). Game cũ/đóng băng không gọi `ApplyShape` → giữ nguyên.
- Khi thiết kế layout: để khoảng hở giữa các ô đáp án ≥ 2% chiều rộng; không dùng ô trong suốt rộng hơn ảnh.

## Ca đã gặp

- 2026-11: báo "8 − ? = 3, chọn 5 báo sai" (game trừ/tổng hợp). Chấm điểm đúng; nghi chạm trượt sang ô kề. Layout Sâu(Trừ/Cộng)NốiTiếp có ô 0-1 và 3-4 chồng góc 2,8% × 1,5% (đã được thu vùng chạm). Trước đó cũng từng có "dẫm ô 3 nhận đáp án 2" do raycast rộng hơn nút.
