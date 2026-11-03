# 0009 — Log lên Drive theo file phiên + báo cáo qua Apps Script

Ngày: 2026-11-03 · Trạng thái: đã chạy thật (K02-01), range-picker chờ deploy cổng.

**Bối cảnh.** Hàng đợi theo dòng lên Google Sheet bị lỗi/không ổn định trên K02.

**Quyết định.**
- `SheetsSyncManager` gửi NGUYÊN file `GameLogs/yyyy-MM-dd_HHmmss_Game.json` lên Apps Script `DriveUpload.gs`
  (`EduXplore_Logs/<máy>/<ngày>/<file>`); ack `bytes` phải khớp; backoff 30s→15 phút. File tên cũ / rỗng không gửi.
- Báo cáo: `Aggregate.gs` (trigger 10 phút, JS port của pipeline Python) → `_report/report.json`;
  cổng xem `ReportGateway.gs` là dự án Apps Script RIÊNG, chỉ đọc, bảo vệ bằng `VIEW_TOKEN`, nhúng Google Sites.
  Chọn khoảng ngày: cổng gọi `?action=report&from&to` ở dự án tổng hợp.

**Hệ quả.** Không còn push từng dòng. Python (`docs/danh-gia-nang-luc/tool/pipeline`) vẫn là bản tham chiếu, có test khớp JS.
Chi tiết: `docs/sheets-report.md`.
