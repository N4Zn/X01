# Trợ giảng: kịch bản triển khai và một ngày ở lớp

> **TL;DR**: từ lắp máy đến hết ngày học; mỗi bước ghi CÓ / THIẾU; cuối file là các chỗ còn vướng.
> **Đọc khi**: thiết kế điểm danh, sổ lớp, lệnh của cô, tổng kết, dữ liệu năm học.
> **Cập nhật**: 2026-12-15 — bản phân tích, chờ user duyệt. Liên quan: [tro-giang.md](tro-giang.md), [tro-giang-viec.md](tro-giang-viec.md).

## A. Lắp đặt (1 lần)

| # | Bước | Ghi chú |
|---|---|---|
| A1 | Khảo sát: cửa lớp, chỗ chiếu sàn, điện, mạng, khoảng cách dây | camera cửa và chỗ chơi là 2 nơi khác nhau |
| A2 | Lắp K02 + máy chiếu + LiDAR, chỉnh vùng chạm | CÓ (`k02-device.md`, `lidar-calib.md`) |
| A3 | Camera: **tạm dùng camera gắn trên máy**; camera gắn rời ở cửa tính sau | |
| A4 | Loa dùng được khi máy chiếu tắt; mic cho cô (Bluetooth) | THIẾU |
| A5 | Mạng + giờ: máy tự lấy đúng giờ khi bật | K02 không có pin giữ giờ |
| A6 | Máy tự mở app khi có điện, tự kiểm tra camera/mic/loa, báo lỗi | một phần (watchdog) |

## B. Chuẩn bị lớp (đầu năm học)

| # | Bước | Trạng thái |
|---|---|---|
| B1 | Phụ huynh đồng ý cho chụp và lưu khuôn mặt | THIẾU (mẫu phiếu; bạn không đồng ý → cô điểm danh tay) |
| B2 | Nhập danh sách: họ tên, tên gọi ở lớp, ngày sinh, giới tính | CÓ (Quản lý lớp, `roster.json`) |
| B3 | Chia 3 tổ | một phần (spinner, 4 tổ) |
| B4 | Chụp mẫu mặt 3 ảnh/bạn | CÓ |
| B5 | Thu âm tên đầy đủ từng bạn + các câu cố định | THIẾU |
| B6 | Hướng dẫn cô: các câu lệnh, cách sửa khi máy sai | THIẾU |
| B7 | **Tuần chạy thử**: máy điểm danh song song cô, so kết quả, đạt mới dùng thật | THIẾU |

## C. Một ngày

| Giờ | Máy làm | Cô làm | Dữ liệu | Trạng thái |
|---|---|---|---|---|
| Bật máy | đồng bộ giờ, tự kiểm tra, "Em sẵn sàng" | cắm điện | log | THIẾU |
| Đón trẻ | camera cửa nhận mặt, chào tên, ghi giờ đến | không | có mặt + giờ | nhận mặt + ghi CSV + chào CÓ, nhưng chỉ chạy khi mở màn camera; cần chạy nền |
| Chốt sĩ số | đọc "chưa thấy 3 bạn: …" | xác nhận vắng / có phép / máy sót | điểm danh ngày | THIẾU |
| Đi muộn, về sớm | ghi giờ | nói hoặc chạm | giờ đến/về | THIẾU |
| Giờ học | ghi việc cô dặn; nhắc đúng giờ | "Trợ lý ơi, bạn A quên làm bài tập"; "bạn B nói chuyện riêng" | sổ lớp | THIẾU |
| Giờ chơi | gọi tên theo tổ, tự chạy lượt | chọn game | điểm theo bạn | xem `tro-giang-viec.md` GĐ1 |
| Cuối ngày | đọc và hiện tổng kết; bản từng bạn | "giúp cô tổng kết", sửa, duyệt | báo cáo ngày | THIẾU (mới có báo cáo điểm game) |
| Tắt | sao lưu | rút điện | bản sao | tải log lên Drive CÓ; dữ liệu lớp chưa |

## D. Dữ liệu cả năm học

```
Năm học → Lớp → Học sinh (mã riêng, tên, tên gọi, tổ)
                  ├─ Điểm danh: ngày, trạng thái, giờ đến/về, do máy hay cô ghi
                  ├─ Sổ lớp: thời điểm, loại (bài tập / kỷ luật / khen / ghi chú), nội dung
                  └─ Kết quả game
```
- Cần **mã học sinh** ngay từ đầu: hồ sơ 1 năm không thể lấy tên làm khoá.
- Chuyển từ file JSON/CSV rời sang 1 cơ sở dữ liệu (SQLite), 1 chủ ghi.
- Sao lưu ngoài máy; khôi phục được khi hỏng máy; chuyển năm (lên lớp, lưu trữ); xoá khi học sinh nghỉ hẳn / phụ huynh yêu cầu.

## E. Chỗ còn vướng

| # | Vướng | Đề xuất | Cần user quyết |
|---|---|---|---|
| E1 | Vị trí camera | ĐÃ CHỐT: tạm gắn trên máy; điểm danh là chế độ cô bật, không tự chạy ở cửa | |
| E2 | Tiếng đang ra qua HDMI máy chiếu; trong giờ học máy chiếu tắt | loa dây riêng (loa Bluetooth + HDMI từng làm treo K02) | |
| E3 | Nhận mặt trẻ đang đi qua cửa sẽ sót, có thể nhầm | máy chỉ ghi "có mặt"; "vắng" phải do cô xác nhận | |
| E4 | Đồng hồ sai khi mất mạng → sai ngày điểm danh | giờ chưa tin được thì hỏi cô xác nhận ngày | |
| E5 | "Nhắc bạn A" là nói to trước lớp hay chỉ ghi? | ĐÃ CHỐT: chỉ ghi | |
| E6 | "Cô bảo gì làm nấy": nhận giọng offline chỉ chắc với bộ lệnh cố định | lệnh cố định + "ghi chú cho bạn …" tự do; câu hỏi tự do: ĐÃ CHỐT tạm dùng AI online | |
| E7 | Lớp ồn, trẻ nhại lệnh, tên trùng | mic sát miệng cô; lệnh sửa hồ sơ phải xác nhận; trùng tên thì hỏi lại | |
| E8 | Giọng đọc | ĐÃ CHỐT: thu sẵn câu + tên đầy đủ rồi ghép ([tro-giang-cau-thu.md](tro-giang-cau-thu.md)) | |
| E9 | Hồ sơ kỷ luật, khuôn mặt là dữ liệu nhạy cảm của trẻ | mã PIN cho sổ lớp; phiếu đồng ý; trường rà theo Luật Bảo vệ dữ liệu cá nhân (91/2025/QH15) | |
| E10 | Tổng kết gửi cho ai | ĐÃ CHỐT: chỉ cô xem | |
| E11 | Một máy dùng cho mấy lớp, mấy cô | ĐÃ CHỐT: nhiều lớp (mục G) | |
| E12 | Chạy nguội/nóng cả ngày: nghe + camera + game trên K02 | đo trước khi cam kết | |

## G. Đã chốt (2026-12-15)
1. **Nhắc việc** ("bạn A quên làm bài tập"): chỉ ghi sổ, không đọc to, không chiếu.
2. **Câu hỏi tự do**: tạm dùng AI trên mạng. Lệnh cố định vẫn chạy trên máy. Tên học sinh thay bằng mã ("HS1") trước khi gửi, khớp lại trên máy.
3. **Tổng kết**: chỉ cô xem; gửi phụ huynh hay không là việc của cô.
4. **Nhiều lớp** (hiện tại, cho giờ chơi); sau có chế độ 1 lớp. Mọi dữ liệu gắn theo lớp ngay từ đầu nên chế độ 1 lớp chỉ là cài đặt ẩn chọn lớp. Riêng điểm danh cửa đi theo lớp đang chọn (máy dùng chung nhiều lớp thì cửa chỉ đúng cho lớp đó).

### Để sau: phương án offline cho câu hỏi tự do
- [ ] Ghi lại các câu cô hỏi thật (ẩn tên) → câu nào lặp nhiều thì thành lệnh cố định.
- [ ] Đánh giá mô hình chạy trên máy (K02 3,7 GB RAM, đã dùng cho camera + game) hoặc một máy chủ nhỏ trong trường.

## H. Chốt thêm và thứ tự (2026-12-15)
- Điểm danh: ưu tiên thấp. Cô bật chế độ điểm danh → màn hình + camera trên máy, danh sách đủ / vắng cập nhật liên tục. Phần "Đón trẻ / Chốt sĩ số" tự động ở mục C để sau.
- Lớp 3 tổ chơi theo setup **3 người**.
- Từ đánh thức tạm dùng "Trợ lý ơi".
- Tổng kết: sĩ số, việc cô đã ghi theo từng bạn, điểm chơi trong ngày.
- Thứ tự: nền dữ liệu → gọi tên + chơi 3 người → cơ chế tương tác + sổ lớp → giọng nói. Chi tiết: [tro-giang-viec.md](tro-giang-viec.md).
