# voice_bench: đo từ đánh thức và lệnh giọng nói trên laptop

> **Cập nhật**: 2026-12-15. Phân tích trợ giảng: `docs/tro-giang.md`.

## Thu giọng thật và chấm (việc cần làm tiếp)
```powershell
powershell -ExecutionPolicy Bypass -File Tools\voice_bench\record.ps1
```
Đọc 18 dòng trong `lines.txt` (6 tên x 3 câu, nghỉ 1 giây giữa 2 dòng), bấm Enter, chờ kết quả (so chữ + so âm tiết). `.local/` (venv + mô hình, 370 MB, không commit)
đã chép sẵn trên máy này; máy khác phải dựng lại: Python 3.11, `sherpa-onnx==1.13.8`, `numpy`, `soundfile`,
mô hình `sherpa-onnx-zipformer-vi-int8-2025-04-20`, `silero_vad.onnx`.

## File
| File | Việc |
|---|---|
| `voice_cmd.py` | bộ hiểu lệnh (bản thử); bản Java: `controlui/.../voice/VoiceCommandMatcher.java` |
| `parity.py <javac> <tmp> [negatives.json]` | đối chiếu Java với Python |
| `bench.py <models> <vad> <out> names\|hotwords\|falsealarm\|noise` | sàng tên bằng giọng tổng hợp, đếm báo nhầm, đo khi ồn |
| `voice_eval.py` | chấm bản thu vòng 1 (file wav để ngoài repo) |
| `gop.py`, `gop_eval.py`, `gop_names.py` | so âm tiết kiểu Elsa Speak: xác suất câu đích so với đường nghe tốt nhất (cùng mô hình STT) |
| `record.ps1`, `score.py`, `lines.txt` | thu giọng thật rồi chấm cả hai cách |

## Kết quả 2026-12-15
Giọng tổng hợp chỉ để **loại bớt**, không để chốt: giọng `25hours` đọc hầu như không ra, không giọng nào đọc đúng "Robot",
trong khi giọng thật "Trợ lý ơi" nhận 3/3.

Giọng `vais1000`, số lần ra đúng lệnh / 12:

| Tên | không mớm | mớm tên (hotwords 1.5) |
|---|---|---|
| Trợ lý | 11 | 12 |
| Mi đu | 8 | 8 |
| Xi bo | 6 | 11 |
| Pờ lô | 6 | 6 |
| Đu lô | 5 | 8 |
| Đu pi | 3 | 3 |

- **Mớm tên (hotwords)** giúp rõ, không cần tải thêm (`modified_beam_search` + bảng `bpe.vocab` sinh từ `tokens.txt`).
- **Báo nhầm**: 0 cho cả 12 tên trên 16 phút tiếng trong `Assets/` (khớp chặt, bắt buộc có "ơi"). Ít và toàn câu đề bài,
  chưa phải tiếng lớp học.
- **Xi Bo**: ngưỡng 0,80 khiến "xo ơi" (máy chép từ "Xplore ơi") cũng tính là "Xi Bo ơi". Cần đo thêm trước khi chọn.
- **Ồn** (Trợ lý, giọng tổng hợp, so với lúc sạch 50%): nhạc game còn 47% ở 10 dB, 31% ở 0 dB; người khác nói
  còn 28% ở 10 dB, 6% ở 5 dB. Tiếng người nói chen là vấn đề lớn hơn nhạc; mic phải sát miệng cô.
- **So mẫu thô** (không biết lời): MFCC + DTW bắt 0/3 (Trợ lý ơi), 0/3 (Robot ơi), 0/7 (Xplore ơi); embedding
  openWakeWord + DTW tốt nhất 0/3, 2/3, 2/7. So chữ: 3/3, 3/3, khoảng 6/7. Script thử nằm ở thư mục tạm, không giữ.
- **So âm tiết** (`gop.py`, biết trước lời đích): với mô hình STT hiện có, tính log P("<tên> ơi" | cửa sổ) trừ log P(đường
  greedy). Vòng 1: Trợ lý ơi 3/3 (điểm +2..+3,3, câu sai cao nhất -8,3), Robot ơi 3/3 (+2,8..+4 so với -0,3, sát hơn).
  Mẫu sai: 557 file tiếng Việt trong Assets + các đoạn khác vòng 1. Cần: đo trên giọng thật, tiếng lớp ồn, K02
  (cửa sổ x tên x khung đang tính bằng Python, chưa tối ưu).

Giọng `vais1000`, bắt đúng / 6 khi 0 báo nhầm (trần = tiếng Việt Assets); cột sau là số lần so chữ có mớm tên / 12:

| Tên | so âm tiết | so chữ |
|---|---|---|
| Trợ lý | 6 | 12 |
| Xi bo | 6 | 11 |
| Mi na | 6 | 9 |
| A ri | 6 | 1 |
| Léc xi | 6 | 2 |
| Lu na | 5 | 10 |
| Lô la | 4 | 10 |
| Đu lô | 4 | 8 |
| Mi a | 6 | 4 |
| Pờ lô | 3 | 6 |
| Li a | 4 | 0 |
| Đu pi | 2 | 3 |
| Ê li | 1 | 0 |

So âm tiết cứu được các tên có âm lạ (A ri, Léc xi, Mi a) mà máy chép chữ không ra. Giọng tổng hợp chỉ là chỉ dẫn.

## Chưa làm
Giọng thật với tên mới; mic Bluetooth, đứng xa; chạy trên K02 (dịch vụ nghe `:voice`, thư viện và mô hình trong APK);
nối `VoiceCommandMatcher` vào ControlActivity.
