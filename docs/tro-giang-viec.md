# Trợ giảng: danh sách việc

> **TL;DR**: việc theo giai đoạn, làm từ trên xuống. Phân tích: [tro-giang.md](tro-giang.md), [tro-giang-kich-ban.md](tro-giang-kich-ban.md).
> **Đọc khi**: làm bất kỳ mục nào dưới đây.
> **Cập nhật**: 2026-12-15 (user duyệt thứ tự) — đã có `roster/TurnPlanner.java` (B1–B3, test đạt) và `roster/RosterDb.java` (N2 phần DB, build aar qua, CHƯA nối vào ControlActivity/:fa).

## GĐ1 — Nền dữ liệu
- [ ] N1. Mã học sinh, thay khoá bằng tên (game, điểm, ảnh, log, roster).
- [~] N2. (đã viết `RosterDb`: bảng lớp/học sinh có mã/điểm danh/sổ lớp/kv, `importLegacy`, `backup`; còn: nối vào ControlActivity, :fa ghi qua DB) Cơ sở dữ liệu lớp (SQLite) + module chung `RosterLib` (.aar, 1 đoạn code ghi, dùng cho `ControlActivity` và `:fa`): năm học, nhiều lớp, 3 tổ (đổi 2–4), thứ tự trong tổ, điểm danh, sổ lớp, tiến trình lượt. Chuyển dữ liệu cũ (`enrolled.json`, `roster.json`, `classes.json`, field `group`).
- [ ] N3. Giờ tin cậy: đồng bộ khi bật, chưa tin được thì cô xác nhận ngày.
- [ ] N4. Sao lưu, khôi phục, chuyển năm học, xoá hồ sơ.

## GĐ2 — Gọi tên 3 tổ, chơi 3 người (`cols3`)

### Điều phối lượt (thay `CallNames.java`)
- [x] B1. Lượt = mỗi tổ 1 bạn (3 người); mỗi tổ 1 con trỏ, tổ ít người quay vòng; bỏ bạn vắng, bạn đi muộn thêm lại.
- [x] B2. Luôn có lượt hiện tại + lượt sau; lưu tiến trình.
- [x] B3. Test Java thuần trên laptop: lệch người, vắng giữa lượt, tổ rỗng, khởi động lại.
- [ ] B4. Cô xếp tay thứ tự cho 1 game (không mặc định).

### 3 người chơi
- [ ] P1. Mô hình slot N (vùng + góc xoay + tên + điểm) thay trái/phải.
- [ ] P2. `PlayerRecognitionService`, `GameSessionManager`: bỏ mảng 2 slot.
- [ ] P3. `MiniGameControllerBase`, `GenericGameController`: 3 bên, thứ tự câu riêng, vùng chờ-sạch.
- [ ] P4. HUD, ScoreScene, báo cáo trực tiếp, log.
- [ ] P5. Web builder khai game hỗ trợ layout nào. Game cũ giữ 2 người (tạm xoay cặp tổ 1-2, 3-1, 2-3); game đóng băng không đụng.

### Giọng đọc (file thu sẵn, 1 giọng)
2026-12-17: tạm dùng Google TTS tải sẵn (`Tools/voice_bench/giong.py`, chỉ tách ở tên); thu người thật (C1) tính sau. Tốc độ mặc định 1.1, cô chỉnh được.
- [ ] C1. Màn thu âm: thu / nghe lại câu và tên đầy đủ ([tro-giang-cau-thu.md](tro-giang-cau-thu.md)); nhập file chép vào.
- [ ] C2. Ghép phát câu + tên + số, thay `CallVoice`.
- [ ] C3. Báo câu / tên chưa thu.

### Sàn và tự chạy
- [ ] D1. Hợp đồng `OnCallTurn {layout, now[], next[]}`, `OnCallHide`, `OnPlayersReady` (`docs/contracts/java-unity-bridge.md`).
- [ ] D2. Lớp phủ gọi tên tại chấm đứng, lượt sau mờ.
- [ ] D3. Mở Unity ngay lúc gọi tên.
- [ ] D4. Dẫm đủ chấm → bắt đầu; nút "Vào chơi" dự phòng.
- [ ] E1. Hết ván tự gọi lượt sau; "Chơi lại" trên ScoreScene đi qua điều phối.
- [ ] E2. Dừng khi cô bấm Stop hoặc cả lớp xong 1 vòng; không ai vào thì gọi lại 1 lần rồi chờ.

### Tablet
- [ ] F1. Khung lượt: đang gọi / chuẩn bị; Vắng, Bỏ qua, Gọi lại, Tạm dừng.
- [ ] F2. Chia tổ: danh sách toàn màn hình; đặt số tổ (cả Quản lý lớp).

## GĐ3 — Cơ chế tương tác, sổ lớp, tổng kết ([tro-giang.md](tro-giang.md) §9)
- [ ] I1. Danh mục lệnh + lớp thực thi; nút trên tablet gọi qua đây.
- [ ] I2. Ngữ cảnh + hỏi lại.
- [ ] I3. `game_registry.json`: tên gọi khác, từ khoá.
- [ ] I4. "Tắt tiếng" → tạm dừng.
- [ ] S1. Sổ lớp (chỉ ghi, có PIN), nhập bằng chạm.
- [ ] S2. Tổng kết ngày: sĩ số, việc đã ghi theo từng bạn, điểm chơi.

## GĐ4 — Giọng nói
- [ ] V1. Đo trước: mic, cô đứng xa, game đang phát tiếng, tải K02.
- [ ] V2. `:voice` service: VAD + STT offline; nút giữ-để-nói.
- [ ] V3. Lệnh khớp mờ theo danh mục; lệnh sửa dữ liệu phải xác nhận; tắt nghe khi loa nói.
- [ ] V4. Từ đánh thức "Trợ lý ơi" (tạm).
- [ ] V5. AI online cho câu tự do, chỉ gọi lệnh trong danh mục, ẩn tên trước khi gửi.

## Ưu tiên thấp — Chế độ điểm danh
- [ ] A1. Cô bật "Điểm danh": màn hình + camera gắn trên máy, danh sách đủ / vắng cập nhật liên tục (tận dụng chế độ "Camera kiểm tra" của Quản lý lớp); cô sửa tay được; lưu vào DB.

## Để sau
- Camera gắn rời ở cửa, điểm danh chạy nền, giờ đến / về.
- Loa riêng khi máy chiếu tắt; tự mở app + tự kiểm tra thiết bị.
- Phiếu đồng ý phụ huynh, hướng dẫn cô, tuần chạy song song (trước khi dùng thật).
- Phương án offline cho câu hỏi tự do.

## Rủi ro
- Câu trả lời tự do của AI không có file thu: chỉ hiện chữ, hoặc giọng online.
- Nhận giọng khi loa đang mở chưa thử.
- GĐ2 gồm cả sửa lõi cho 3 người chơi, là phần lớn nhất của giai đoạn đó.
