# Trợ giảng: gọi tên theo tổ, tổ chức lượt chơi, nghe lệnh cô

> **TL;DR**: cô chọn game; máy gọi tên theo tổ, hiện người vào sân + người chuẩn bị, tự chuyển lượt; cô nói để báo vắng / đổi tổ / điều khiển.
> **Đọc khi**: làm chia tổ, gọi tên, điểm danh, lệnh giọng nói.
> **Cập nhật**: 2026-12-17 @ 0e130c0b — phân tích; giọng trả lời đổi (mục 9). Kiểu chia sàn: [floor-layouts.md](floor-layouts.md).

Danh sách việc: [tro-giang-viec.md](tro-giang-viec.md).

## 1. Yêu cầu
1. Lớp mặc định 3 tổ. Lượt = mỗi tổ 1 bạn: "A1, A2, A3 vào vị trí; B1, B2, B3 chuẩn bị" (A1 = bạn A tổ 1). Màn hình hiện tên lượt này, lượt sau hiện mờ.
2. Cô tự xếp thứ tự trong tổ cho 1 game: có, nhưng không phải đường mặc định.
3. Cô nói: ai nghỉ → ghi lại; ai chuyển tổ → cập nhật DB.
4. Máy làm trợ giảng: gọi tên, tổ chức lượt theo game cô chọn.

## 2. Hiện có (đọc từ code)

| Phần | Ở đâu | Giới hạn |
|---|---|---|
| Tổ của học sinh (1–4) | `enrolled.json` field `group`; gán bằng spinner ở Quản lý lớp | chỉ sửa được ở Quản lý lớp |
| Hàng đợi gọi tên | `CallNames.java` | cố định 2 người/ván (tổ 1-2, 3-4); vắng + tiến trình chỉ nằm trong RAM |
| Giọng đọc | `CallVoice.java` (Google TTS, lưu mp3) | câu chưa lưu cần mạng |
| Hộp gọi tên | `ControlActivity.showCallNamesDialog` | chỉ trên tablet, sàn không hiện |
| Gửi người chơi sang Unity | `OnPlayersAssigned {left,right}` | 2 slot |
| Nghe lệnh | chưa có trong repo; đã đo thử sherpa-onnx trên K02 | |

## 3. Vấn đề gốc
- **Dữ liệu lớp có 2 tiến trình cùng dùng** (`ControlActivity` và `:fa`), chỉ FaceEnroll ghi `enrolled.json`; ControlActivity phải đi vòng qua `roster.json`, và thay đổi tổ của bạn đã có sẽ không thấy cho tới khi mở Quản lý lớp. Lệnh giọng nói thêm người ghi thứ 3 → cần **1 chủ ghi duy nhất**.
- **Người chơi = trái/phải** ở cả Java lẫn Unity.
- **Khoá học sinh = tên** (xem CLAUDE.md). Đổi tổ / báo vắng chưa bị ảnh hưởng; chưa bắt buộc đổi ở giai đoạn 1.

## 4. Kiến trúc đề xuất

```
 Cô: chạm tablet ─────────┐
 Cô: nói (mic BT) → VAD → STT → hiểu lệnh ┘→ LỆNH → Điều phối ──→ Loa (CallVoice)
                                                    │   │
                                        RosterStore ┘   ├─→ Tablet (lượt, nút Vắng/Bỏ qua)
                                  (lớp, tổ, điểm danh)  └─→ Unity (sàn: vị trí + lượt sau mờ) → kết quả → log
```

| Khối | Việc | Nguyên tắc |
|---|---|---|
| **RosterStore** | lớp, tên tổ, học sinh, tổ, thứ tự trong tổ; điểm danh theo ngày | 1 nguồn, 1 đoạn code ghi (module chung, khoá file vì 2 tiến trình); embedding khuôn mặt vẫn riêng |
| **Điều phối** (thay `CallNames`) | dựng lượt = 1 bạn mỗi tổ; giữ lượt hiện tại + lượt sau; bỏ bạn vắng; lưu tiến trình | tiến trình lưu file theo lớp + ngày (ngày lấy lúc chạy) |
| **Lớp lệnh** | `MarkAbsent`, `MarkPresent`, `MoveGroup`, `Next`, `Repeat`, `Pause`, `Resume`, `Stop`, `StartGame` | nút bấm và giọng nói gọi CÙNG lệnh |
| **Loa** | đọc "… vào vị trí. … chuẩn bị." | đầu buổi tải sẵn cả hàng đợi để chạy khi mất mạng |
| **Nghe** (tiến trình `:voice`) | VAD → zipformer-vi-int8-2025-04-20 → khớp mờ không dấu, tên chỉ khớp trong lớp | lệnh sửa dữ liệu phải đọc lại + cô xác nhận; tắt nghe khi loa đang nói |
| **Màn gọi tên (Unity)** | tên tại chấm đứng theo layout; lượt sau mờ | bắt đầu khi đủ chấm được dẫm, hoặc cô bấm |

Hợp đồng Java → Unity mới: `{"layout":"cols3","now":[{slot,name,display,group}],"next":[...]}`; `{left,right}` là trường hợp riêng 2 slot.

Một lượt: cô Start → Điều phối dựng lượt → loa gọi + sàn hiện → dẫm chấm → chơi → điểm → tự sang lượt sau.

## 5. Số đo đã có (K02, 2026-12-02)
Nạp mô hình STT ~9,4 s, RAM ~177 MB, giải mã câu 1–3 s mất 0,15–0,6 s. Mic onboard không thu được; mic Bluetooth tốt nhất. Chưa thử: game đang phát tiếng, giọng trẻ, cô đứng xa. Tên riêng rời hay bị nghe sai → khớp theo danh sách lớp + xác nhận.

Đo trên laptop (từ đánh thức, mớm tên, ồn, so âm): [../Tools/voice_bench/README.md](../Tools/voice_bench/README.md).

## 6. Lộ trình

Xem [tro-giang-viec.md](tro-giang-viec.md): nền dữ liệu → gọi tên + chơi 3 người → cơ chế tương tác + sổ lớp → giọng nói; điểm danh ưu tiên thấp.

## 7. Đã chốt (2026-12-15)
- Tổ ít người: quay vòng.
- Kích hoạt nghe: GĐ3 làm nút giữ-để-nói trước; **bắt buộc có từ đánh thức sau đó** vì cô không đứng ở máy. Đường ống nghe thiết kế sẵn 2 nguồn kích hoạt (nút, từ đánh thức) dùng chung phần sau. Đã thử: "Trợ lý ơi" nhận 3/3 (mic laptop, gần); chưa thử xa và khi game đang phát tiếng.

## 8. Chốt thêm
- Lớp 3 tổ: chơi 3 người (`cols3`). Game chỉ có 2 người thì tạm xoay cặp tổ.

## 9. Cơ chế tương tác (chọn game, đổi cài đặt, mọi lệnh)

Ví dụ: "Trợ giảng ơi, tắt tiếng đi", "cho chơi đếm số", "to lên", "chơi lại".

```
Chạm tablet ──────────────────────┐
Giọng → STT → hiểu lệnh cố định ──┼→ BỘ LỆNH (1 danh mục) → thực thi → phản hồi (tiếng thu sẵn + chữ)
          └→ không khớp: AI online ┘            ↑
                                   ngữ cảnh: đang ở menu / đang chơi game nào / lớp nào / đang chờ trả lời gì
```

| Cấu phần | Việc |
|---|---|
| **Danh mục lệnh** | mỗi lệnh khai 1 lần: mã, tham số, câu nói mẫu, khi nào dùng được, mức xác nhận, hàm chạy. Nút bấm, giọng cố định và AI (khai làm "công cụ") đều dùng danh mục này. AI chỉ được gọi lệnh có trong danh mục, không tự làm |
| **Ngữ cảnh** | biết màn hiện tại để hiểu "chơi lại", "to lên", "game kia" |
| **Hội thoại** | hỏi lại khi thiếu / mơ hồ ("Đếm đến 5 hay đến 10?"), chờ trả lời, hết giờ thì bỏ |
| **Danh mục game** | `game_registry.json` thêm tên gọi khác + từ khoá để chọn bằng lời; không lập danh sách thứ hai |
| **Cài đặt** | đi qua `SettingsStore` (nguồn duy nhất) → `OnSettingsChanged`; giọng và tab Cài đặt luôn khớp |
| **Phản hồi** | mọi lệnh đều có tiếng hoặc chữ báo đã làm / không làm được; lệnh đổi được thì "hoàn tác" |

| Nhóm lệnh | Ví dụ | Xác nhận |
|---|---|---|
| Điều khiển ván | tạm dừng, chơi tiếp, dừng, chơi lại | không (dừng hẳn: hỏi lại) |
| Chọn game / lớp | "chơi đếm số", "lớp 5 tuổi" | đọc lại tên game |
| Cài đặt | tắt tiếng, bật tiếng, to / nhỏ, nhạc nền, thời gian chơi, nhanh / chậm | không |
| Lượt chơi | gọi lại, bỏ qua, vắng, chuyển tổ | khi sửa hồ sơ |
| Sổ lớp, tổng kết | ghi việc, tổng kết | không |
| Cài đặt hệ thống | calib, mạng, xoá dữ liệu, ghi video | KHÔNG mở cho giọng nói |

ĐÃ CHỐT (2026-12-15): chưa làm tắt tiếng tổng, dùng **tạm dừng** thay. Giọng trợ giảng là 1 giọng duy nhất, tải/thu sẵn: đọc cả câu, chỉ tách ở tên bé / tên game (2026-12-17; tạm dùng Google TTS, câu nói ở [tro-giang-cau-thu.md](tro-giang-cau-thu.md)). Cài đặt hệ thống không mở cho giọng nói.
