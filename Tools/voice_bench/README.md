# voice_bench: đo từ đánh thức và lệnh giọng nói trên laptop

> **Cập nhật**: 2026-12-17 @ 0e130c0b. Phân tích trợ giảng: `docs/tro-giang.md`.
>
> Mục "Kết quả" là số đo với "Xu mi ô ơi". `score.py` đang thử "san ta ơi" (chưa ghi kết quả), `listen.py` vẫn nghe "Xu mi ô".

## Giọng trả lời (offline)
```powershell
Tools\voice_bench\.local\venv\Scripts\python Tools\voice_bench\giong.py
```
Đọc câu từ `docs/tro-giang-cau-thu.md`, tên game từ `game_registry.json`, tải phần còn thiếu (Google TTS không chính thức) rồi dựng
`.local/giong/thu.html` (mở bằng Chrome). Thêm tên: `.local/giong/Them_Ten.bat`. `ghep.py` là thử ghép từ đơn, **đã bỏ** (dính âm đuôi).

## Thử LLM nhỏ
`llm_bench.py`: 20 câu tiếng Việt, llama.cpp + model ở `D:\LLM_test` (ngoài repo, ~2,1 GB; ổ C gần đầy nên không để ở C).
Kết quả ở `.local/llm/ket_qua.md`. 2026-12-17, CPU laptop, câu dặn gốc:

| Model | gọi hàm /12 (3 cách khai báo) | trả lời /8 | RAM |
|---|---|---|---|
| Gemma 3 270M | 0 · 0 · 0 | 2 | 0,4 GB |
| Qwen3.5 0.8B | 5 · 9 · 6 | 5 | 1 GB |
| Qwen3.5 2B | 3 · 2 · 5 | 5 | 2 GB |

Kết quả đổi hẳn theo câu dặn và thứ tự khai báo hàm (dặn gắt "phải gọi hàm": 0.8B 6/12, 2B 9/12).

## Thu giọng thật và chấm (việc cần làm tiếp)
```powershell
powershell -ExecutionPolicy Bypass -File Tools\voice_bench\record.ps1
```
Máy hiện từng câu trong `lines.txt` (`+` phải bắt, `-` câu dễ nhầm), đọc xong bấm Enter; hết câu thì tự chấm (so âm tiết, đích "san ta ơi"). `.local/` (venv + mô hình, 370 MB, không commit)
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
| `record.ps1`, `score.py`, `lines.txt` | thu giọng thật từng câu rồi chấm từ đánh thức đang thử |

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

## Giọng thật (2026-12-15, 1 người đọc, phòng yên tĩnh, mic laptop; so âm tiết, so chữ đã bỏ vì máy chép "tonio", "sunio", "sumi ôi")
Trần báo nhầm = điểm cao nhất trên 557 file tiếng Việt trong Assets (`stage1.py`). 12 đoạn nói chuyện thật (~60 s) không vượt trần nào.

| Tên | Bắt đúng | Chênh so với trần |
|---|---|---|
| Xu mi ô ơi, người 1 | 5/5 | +12,3 .. +19,5 |
| Xu mi ô ơi, người 2 | 5/5 | +12,0 .. +23,1 |
| Xu mi ô (không ơi), người 1 | 5/5 | +2,9 .. +9,8 (câu gọi trơn chỉ +2,9) |
| Xu mi ô (không ơi), người 2 | 5/5 | +6,1 .. +16,6 |

Nhận cả hai (đích nào vượt trần của nó thì bắt): 10/10 cả hai người, chênh nhỏ nhất +2,9. Mọi câu có "ơi" đều vượt cả trần của đích không ơi,
nên "nhận cả hai" thực chất là dùng đích không ơi (biên mỏng hơn). Dòng không ơi lọt trần đích ơi: người 1 2/5 (+0,4, +5,6), người 2 2/5 (+0,1, +1,9).

Giọng tổng hợp, sáu tên (`stage1.py`): Xu ni ô ơi và Xu mi ô ơi có biên lớn nhất (~12); bỏ "ơi" làm biên giảm còn ~6; Vi ta ơi báo nhầm với "vitamin";
Xu ta ơi và Vi ta ơi vượt trần của nhau; mi và ni không tách được. Điểm giọng tổng hợp của cùng một câu dao động vài chục phần trăm giữa các lần sinh.

Đã thu thử bằng `record.ps1` rồi: bản thu nằm ở `%TEMP%\voice_bench\thu_ten.wav` (ghi đè mỗi lần, không vào repo).

## Chưa làm
Giọng thật với tên mới; mic Bluetooth, đứng xa; chạy trên K02 (dịch vụ nghe `:voice`, thư viện và mô hình trong APK);
nối `VoiceCommandMatcher` vào ControlActivity.
