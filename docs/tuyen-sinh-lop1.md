# Game Tuyển sinh lớp 1 (`TuyenSinhLop1`, scene TuyenSinhGame)

> **Cập nhật**: 2026-12-08 @ 4bc0a61b

Bài kiểm tra 2 bé (xanh = nửa trái sàn, đỏ = nửa phải): chơi thử → cô bấm VÀO CHƠI → bài thi. Không báo đúng/sai; cố ý KHÔNG dùng MiniGameControllerBase. Code: `UIScripts/TuyenSinhGame/TuyenSinhController.cs`.

## Dữ liệu
- Nguồn duy nhất: `Resources/TuyenSinh/questions.json` (ảnh `images/`, giọng `audio/`). Zip web builder trên Drive (`Game_file_zip`) là nguyên liệu, chuyển vào JSON này.
- `bank` + câu giữ chỗ `{id, pool}` trong đề: mỗi ván rút 1 câu. `perSide` = 2 bé nhận 2 biến thể. `subject` = 1 đề không hỏi lại cùng con/vật (dùng tiền tố riêng cho từng nhóm, vd `tp_tho`, kẻo nhóm trước loại sạch nhóm sau).
- Nhóm hiện có: quy luật `ql1..3`, `mix1/2`, `tn_to`/`tn_nho` (8 vật), `tp_trai`/`tp_phai` (thỏ/mèo; thứ tự trái–phải ngẫu nhiên).
- Thêm ảnh/giọng mới: chép `.meta` của file cùng loại và đổi guid. Thiếu giọng thì game hiện chữ cho cô đọc.

## Bố cục (khung 1024×600, bàn chân y=553)
- Mép ô đáp án cách bàn chân ≈145 px ở mọi loại câu: ô nhỏ hơn thì bán kính cung nhỏ hơn (`Layouts`: u4 = 190, arc3low = 200; ô 135–140 ≈ 215).
- `tonho`: ảnh trần, cỡ theo `size` từng đáp án (215 / 113), chung đáy y=480 (đúng tỉ lệ bản web 42% / 22%).

- Ô đáp án quy luật (`dh_*`) là ảnh ô sẵn hình: hình to / nhỏ phải đúng cỡ trong đề (nhỏ = nửa to, trên sàn ≈ 28 / 56 px). Ảnh `dh_*_nho` đã thu 0,72 so với bản web; chép lại từ zip phải thu lại.

## Âm thanh
- `LoadClip`/`Level`: mọi câu đọc cân về RMS 0,15 lúc chạy (file chữ cái thu nhỏ hơn ~6 dB), đệm lặng 0,3 s đầu câu.
- `AudioKeepAlive`: tín hiệu 25 Hz rất nhỏ giữ loa/HDMI không ngủ (tránh cụt âm đầu), chạy cả lúc Pause/Stop.
