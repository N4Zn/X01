# Game Tuyển sinh lớp 1 (`TuyenSinhLop1`, scene TuyenSinhGame)

> **Cập nhật**: 2026-12-15 @ d16ef2a3 (phiếu từng câu, trang xem trực tiếp, tốc độ, giờ thật)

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

## Phiếu kết quả theo từng câu

`python -I -X utf8 Tools/tuyen_sinh_phieu.py <log phiên *_TuyenSinhLop1.json> [--name "Tên"] [--out thư_mục]` → 1 file HTML/bé (ảnh nhúng, in A4 được).
- Câu đơn giản (màu, hình, to nhỏ, chữ cái, đếm): 1 dòng chữ "Bé chọn … · đúng …". Mix / quy luật / trái phải: cột câu hỏi có hình đề, cột đáp án vẽ lại đúng thứ tự trên sàn, viền xanh = đúng, đỏ = bé chọn sai. Câu trái phải không vẽ cây ở phần đề.
- Log round có thêm `shown` (đáp án trái→phải, ngăn `|`, dạng `ảnh@cỡ` hoặc `t:chữ`) và `pickSlot` (ô bé chạm, -1 = không trả lời), ghi từ `TuyenSinhController.Ask`. Log cũ thiếu 2 trường này → câu hình chỉ ra chữ.
- Chưa chạy thử trong Unity; công cụ đã chạy trên log cũ + log giả có `shown`.

## Trang xem trực tiếp (hiệu trưởng / giáo viên)

Chọn lớp + ngày; cột trái = "Cả lớp" rồi từng bé (tên gọi + họ tên); vùng phải = tổng hợp lớp hoặc phiếu 1 bé (trang 1 = báo cáo năng lực tổng, các trang sau = chi tiết từng câu); nút In (cả lớp / 1 bé; bé làm lại chọn lượt mới nhất hoặc tất cả). Bé làm lại: mặc định lượt MỚI NHẤT, thẻ chuyển lượt phía trên; tổng hợp lớp dùng lượt mới nhất ĐÃ XONG, lượt dở không tính.
- Nguồn: `WebTools/TuyenSinhLive/live_src.html` (sửa file này). `python -I -X utf8 Tools/build_tuyensinh_live.py [--sample <log>]` sinh `dist/live.html` (nhúng ngân hàng câu + ảnh + công thức từ `config.json`; không sửa tay bản sinh). Xem thử ngoài Apps Script: `--sample` rồi phục vụ thư mục `dist/` bằng máy chủ tĩnh (trang đọc `live_sample.json`).
- Cổng: `docs/apps-script/ReportGateway.gs` (`?t=<VIEW_TOKEN>&page=live`, `getLive(t, ngày)` đọc `EduXplore_Logs/<máy>/<ngày>/*TuyenSinhLop1*.json`, trang gọi mỗi 10 giây). Cài đặt + Deploy + kiểm tra khi chạy từng bước: `docs/apps-script/HUONG-DAN-live.md`.
- Độ trễ ~15–40 giây (K02 đẩy file log sau mỗi câu, tối thiểu 15 giây/lần).
- Cần log mới: mỗi dòng round có `className` (lớp, chỉ khi chọn người chơi ở ControlActivity chế độ TEST), `shown`, `pickSlot`, `correctSlot`. Log cũ: bé không có lớp (hiện "—"), câu hình chỉ ra chữ. Tên thường gọi hiện = 2 tiếng cuối của tên (chưa đọc alias thật từ roster).
- **Chưa chạy Unity / chưa build aar mới / chưa chạy Apps Script thật.** Đã thử trang bằng log thật 08/12 (có thêm `shown` giả) trong Chrome.

## Tốc độ và nhận định (báo cáo / trang live)

- **Giới hạn câu** L = `baseSec` (dòng `eventType:"config"` đầu phiên, mặc định 5s) × hệ số thời gian của câu (`mult`: quy luật ×4...). Log cũ không có dòng config thì coi base = 5.
- **Thời gian** dùng `realSec` (thật, từ lúc đáp án sáng tới lúc chạm; có thể > L vì lúc phát lại đề đồng hồ đứng). Log cũ không có `realSec` thì dùng `answerTimeSec` (≤ L).
- **Hệ số tốc độ** theo r = thời gian / L: r ≤ 0,5 → ×1,25; r = 1 → ×1,0 (giảm đều); vượt L giảm tiếp tới sàn ×0,75 (r ≥ 1,5). Hệ số của học phần = trung bình hệ số các câu ĐÚNG. Điểm = 80 × tỉ lệ đúng × hệ số (tối đa 100).
- **Nhận định học phần** (chỉ trên trang live, không đổi `edux_lib.py`): đúng ≥ 75% → Thành thạo (r trung vị ≤ 0,5) / Khá chắc; dưới 75% → Nhanh, hay nhầm (r ≤ 0,5) / Chưa vững (r > 0,5, hoặc từ nửa số câu hết giờ không trả lời). Dưới 3 câu → không đánh giá, gom một dòng "Chưa đủ câu".
- Gateway (`ReportGateway.gs`) trả thêm `realSec` và `base` mỗi phiên: sau khi sửa phải Deploy phiên bản mới cho dự án cổng.

## Giờ thật khi đồng hồ máy sai (K02 mất mạng)

K02 không giữ giờ khi mất mạng: mở máy ra ngày mặc định (ví dụ 14/04/2025), tên file và thư mục ngày trên Drive theo giờ đó. Log từ 11/12/2026 mang thêm:

- Mọi dòng: `boot` (mã lần mở app) + `mono` (giây từ lúc mở app, không nhảy theo đồng hồ).
- Dòng `link` đầu mỗi file: `seq` (số thứ tự file, lưu trong `GameLogs/seq.txt`), file gần nhất trước nó (`prevFile`, `prevSeq`, `prevTime`, `prevBoot`) và `clockTrusted` (đồng hồ không lùi so với dòng cuối file trước).
- Dòng `anchor`: giờ server (`serverMs`, Apps Script `DriveUpload.gs` trả trong phản hồi upload) tại `mono` đó, ghi 1 lần mỗi lần mở app.
- Trang live: có anchor thì giờ thật = serverMs + chênh `mono` (chính xác); không có thì ước lượng từ giờ Drive nhận file trừ phần `mono` còn lại (hiện `~hh:mm`); lượt sắp theo `seq`.
- Cổng (`getLive`): thư mục ngày trước 2026-09-01 hoặc sau hôm nay coi là đồng hồ sai: ngày thật lấy theo giờ Drive, chỉ nhận file có `boot` và mới từ 2026-12-11. Log cũ không có `boot` giữ nguyên, không sửa.
- Phải Deploy lại CẢ HAI dự án Apps Script (tải lên: `serverMs`; cổng: link/anchor/lọc ngày).
