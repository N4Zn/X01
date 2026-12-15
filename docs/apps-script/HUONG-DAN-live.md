# Hướng dẫn cài trang xem Tuyển sinh TRỰC TIẾP (Apps Script) — từng bước

> **TL;DR**: dán lại `ReportGateway.gs` vào dự án cổng → Deploy bản mới → đẩy `live.html` lên Drive → mở link `?t=<VIEW_TOKEN>&page=live`.
> **Đọc khi**: cài lần đầu, hoặc sửa `live_src.html` / `ReportGateway.gs` rồi cần đưa lên.
> **Cập nhật**: 2026-12-10. Chưa chạy trên Apps Script thật: mục "Xử lý lỗi" ở cuối là các lỗi dễ gặp, đối chiếu khi cài.

Trang xem trực tiếp dùng **dự án Apps Script cổng đã có** (`ReportGateway`, cùng dự án với báo cáo giáo viên). Không tạo dự án mới. Nếu CHƯA từng cài cổng này, làm trước các bước 1–4 trong đầu file `ReportGateway.gs` rồi quay lại đây.

## Cần có trước

| Thứ | Lấy ở đâu |
|---|---|
| Dự án Apps Script cổng (ReportGateway) | script.google.com → danh sách dự án (tên bạn đã đặt lúc cài báo cáo giáo viên) |
| `VIEW_TOKEN` | đã đặt ở dự án cổng (Project Settings → Script properties). Quên thì đặt chuỗi mới ≥ 20 ký tự: link cũ sẽ hết dùng |
| `EDUX_DRIVE_KEY` (SECRET của dự án tải lên `DriveUpload.gs`) | người cài dự án tải lên giữ; KHÔNG ghi vào repo |
| Máy tính có Python + thư mục repo | để sinh và đẩy trang |

## Bước 1 — Cập nhật code cổng

1. Mở [script.google.com](https://script.google.com) → chọn dự án **cổng** (ReportGateway).
2. Bên trái bấm file `Code.gs` (hoặc tên file chứa mã cổng).
3. Bấm vào vùng mã, `Ctrl+A` để chọn hết, `Delete`.
4. Mở `docs/apps-script/ReportGateway.gs` trong repo, `Ctrl+A`, `Ctrl+C`, quay lại trình soạn thảo `Ctrl+V`.
5. Bấm biểu tượng 💾 (hoặc `Ctrl+S`). Không báo lỗi đỏ là được.

## Bước 2 — Quyền đọc Drive

Mã mới đọc cả thư mục log nên cần quyền Drive **đọc**:

1. Bên trái bấm ⚙ **Project Settings** → tích **Show "appsscript.json" manifest file in editor**.
2. Quay về **Editor**, mở file `appsscript.json`. Phải có dòng (nếu thiếu thì thêm):
   ```json
   "oauthScopes": [
     "https://www.googleapis.com/auth/drive.readonly",
     "https://www.googleapis.com/auth/script.external_request"
   ],
   "webapp": { "executeAs": "USER_DEPLOYING", "access": "ANYONE_ANONYMOUS" }
   ```
3. Lưu. Trên thanh công cụ, ô chọn hàm chọn **`authorize`** → bấm **Run**.
4. Hộp "Authorization required" hiện ra → **Review permissions** → chọn tài khoản Google đang chứa thư mục `EduXplore_Logs` → nếu thấy "Google hasn't verified this app" bấm **Advanced** → **Go to <tên dự án> (unsafe)** → **Allow**.
5. Khung Execution log bên dưới hiện `Execution completed` là xong. Nếu báo `thiếu thư mục EduXplore_Logs`: tài khoản bạn vừa cấp quyền không phải chủ thư mục đó; chạy lại bước 4 bằng đúng tài khoản chủ.

## Bước 3 — Deploy bản mới (QUAN TRỌNG)

Sửa code trong editor **không** làm link `/exec` đang chạy đổi theo. Phải deploy phiên bản mới:

1. Góc trên phải bấm **Deploy** → **Manage deployments**.
2. Bấm biểu tượng bút chì ✏ cạnh deployment **Web app** đang có.
3. Ô **Version** chọn **New version**; ô Description gõ `live Tuyen sinh`.
4. Kiểm tra: **Execute as** = *Me*, **Who has access** = *Anyone*.
5. Bấm **Deploy**. Link `https://script.google.com/macros/s/…/exec` giữ nguyên (không đổi).
6. Không thấy deployment nào? Chọn **New deployment** → biểu tượng bánh răng → **Web app** → đặt như bước 4 → **Deploy**, chép link `/exec` mới.

## Bước 4 — Sinh và đẩy trang lên Drive

Trên máy tính, mở PowerShell **tại thư mục gốc repo**:

```powershell
$env:EDUX_DRIVE_KEY = "<SECRET>"
python -I -X utf8 docs/danh-gia-nang-luc/web/tools/push_to_drive.py --only live
```

- Lệnh tự chạy `Tools/build_tuyensinh_live.py` (sinh `WebTools/TuyenSinhLive/dist/live.html`) rồi tải lên `EduXplore_Logs/_report/live.html`.
- Thành công in `OK live.html (… byte)`. Cần cả `DriveUpload.gs` ở dự án tải lên có hàm `put` (đã có từ báo cáo giáo viên).
- Mỗi lần sửa `live_src.html` chỉ cần chạy lại lệnh này, **không** phải Deploy lại (Deploy chỉ cần khi sửa `.gs`).

## Bước 5 — Mở trang

Link xem:

```
https://script.google.com/macros/s/<ID>/exec?t=<VIEW_TOKEN>&page=live
```

Mở trên điện thoại hoặc laptop của cô hiệu trưởng. Có thể gắn vào Google Sites: **Nhúng → Theo URL**, dán link trên.

## Kiểm tra khi chạy (có K02 đang cho bé làm bài)

1. K02 phải có mạng và đã cài APK mới (có dòng log `className`, `shown`…). Bấm vào ControlActivity: chọn lớp → TEST → chọn 2 bé → Start.
2. Sau mỗi câu, chờ **15–40 giây** (K02 đẩy file log lên Drive mỗi 15–30 giây) rồi xem trang: bé hiện ở cột trái, số câu tăng.
3. Kiểm tra nhanh phía K02: `adb logcat -s Unity | grep SheetsSyncManager` phải có "Chu kỳ: gửi n/m file".
4. Kiểm tra Drive: `EduXplore_Logs/<tên máy>/<ngày hôm nay>/` có file `…_TuyenSinhLop1.json` mới sửa gần đây.
5. Thử chạy tay (không cần mở trang): trong editor chọn hàm **`getLive`** không chạy được vì cần tham số. Cách thử: mở link ở bước 5; hoặc tạm thêm hàm
   ```js
   function thu() { Logger.log(getLive(PropertiesService.getScriptProperties().getProperty('VIEW_TOKEN'), '').slice(0, 500)); }
   ```
   chạy `thu` rồi xem **Execution log**. Thấy `{"days":[…],"sessions":[{"file":…` là đọc Drive được. Xoá hàm `thu` sau khi thử.

## Xử lý lỗi hay gặp

| Triệu chứng | Nguyên nhân / cách xử lý |
|---|---|
| Trang chỉ ghi "Không có quyền truy cập." | thiếu hoặc sai `t=` trong link; so với Script property `VIEW_TOKEN` |
| "Chưa có báo cáo (thiếu live.html)" | chưa đẩy trang (bước 4), hoặc đẩy nhầm sang thư mục khác |
| Trang hiện nhưng cột trái trống, "Chưa có bé nào làm bài" | chưa có file log hôm nay trên Drive (K02 chưa gửi / chưa có mạng), hoặc chọn sai lớp/ngày; thử ngày khác ở ô **Ngày** |
| Chạy `authorize` báo "Các quyền được chỉ định không đủ để gọi UrlFetchApp.fetch … script.external_request" | `appsscript.json` thiếu scope `https://www.googleapis.com/auth/script.external_request` (khi đã khai `oauthScopes` thì Google KHÔNG tự thêm quyền nào khác). Thêm đủ 2 scope ở bước 2.2, lưu, chạy lại `authorize` và bấm Allow lại |
| Báo đỏ "Không lấy được dữ liệu: Exception: … DriveApp" | chưa cấp quyền (bước 2); chạy lại `authorize` |
| Báo đỏ "Không lấy được dữ liệu: thiếu thư mục EduXplore_Logs" | tài khoản deploy (Execute as: Me) không phải chủ thư mục log; deploy lại bằng đúng tài khoản |
| Đẩy trang báo `name not allowed` | dự án TẢI LÊN (DriveUpload.gs) còn bản cũ chỉ cho 2 tên; dán lại `docs/apps-script/DriveUpload.gs` vào dự án đó, Deploy **New version**, rồi đẩy lại |
| Sửa code xong chạy vẫn như cũ | chưa **New version** ở bước 3 |
| Bé hiện ở lớp "—" | log từ app cũ, hoặc không chọn người chơi ở ControlActivity (chế độ nhận diện mặt chưa ghi lớp) |
| Câu hình (mix, quy luật…) chỉ ra chữ, không vẽ đáp án | log từ app cũ chưa có `shown`; cài APK mới |
| Trang chậm, "hết thời gian" | ngày có quá nhiều file; Apps Script giới hạn 6 phút/lượt, thử chọn ngày ít file hơn |
| Đổi `VIEW_TOKEN` | link cũ hết hiệu lực: đưa link mới cho người xem |

## Bảo mật

Link có `t=<VIEW_TOKEN>` cho xem **tên và kết quả của bé**: chỉ gửi cho ban giám hiệu / giáo viên. Cổng chỉ **đọc** Drive, không ghi hay xoá được gì.
