# Kiểu chia sàn chiếu

> **TL;DR**: các kiểu chia sàn theo số người, chọn trong cài đặt game. Ảnh đã duyệt: [floor-layouts/chia-san.png](floor-layouts/chia-san.png).
> **Đọc khi**: làm setting layout, game nhiều hơn 2 người, màn gọi tên vào vị trí.
> **Cập nhật**: 2026-12-15 (duyệt bản vẽ; CHƯA có code)

## Danh sách

| Mã | Người | Bố cục | Đáp án/người | Ghi chú |
|---|---|---|---|---|
| `full` | 1 | toàn sàn | 4 | 1 tên, 1 điểm |
| `cols2` | 2 | chia dọc | 3 | đang dùng |
| `face2` | 2 | đối mặt, đứng hai hông | 3 | mỗi nửa xoay 90° |
| `cols3` | 3 | 3 cột | 3 | |
| `cols4` | 4 | 4 cột | 2 | |
| `quad4` | 4 | 4 vùng: 2 hông + 2 cạnh dưới | 3 ô nhỏ | |
| `side5` / `side6` | 5 / 6 | 2 bạn mỗi hông (quay 90°) + 1 / 2 bạn ở giữa | 3 / 2 | các vùng bằng diện tích (hông rộng X = 410 / 341 trên canvas 1024) |
| `cols5` / `cols6` | 5 / 6 | cột dọc | 2 | 6 cột: chỉ câu hình / từ ngắn |
| `fan5` / `fan6` | 5 / 6 | quạt gần tròn | 3 / 2 | phương án phụ (tạm giữ); nan bằng diện tích, vùng câu hỏi là cung quanh đồng hồ |
| `shared` | cả nhóm | chung sàn, không chia | tuỳ game | 1 điểm chung |

Đã bỏ: 3 vùng toả tâm; làn ngang (bạn trên che máy chiếu của bạn dưới).

## Quy tắc chung
- Máy chiếu ở cạnh trên; không xếp ai đứng cạnh trên.
- Nhìn từ người chơi, xa → gần: tên + điểm, câu hỏi, đáp án, **chấm tròn** chỗ đứng (không vẽ bàn chân).
- 1 đồng hồ chung.
- Canvas 1024×600 (tham chiếu).

## Chưa làm / vướng
- Code chỉ có 2 bên (`MiniGamePlayMode`, Team Left/Right, preset `{left,right}`): cần mô hình "slot" N người = vùng (đa giác) + góc xoay.
- Vùng chờ-sạch (`IAnswerZoneProvider`) đang là hình chữ nhật theo trục; vùng xoay / quạt cần xử lý thêm.
- Game đóng băng không áp dụng.
