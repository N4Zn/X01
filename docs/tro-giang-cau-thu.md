# Trợ giảng: danh sách câu nói

> **TL;DR**: nguồn DUY NHẤT của lời trợ giảng. Đọc cả câu, chỉ tách ở chỗ tên bé / tên game; tải sẵn để chạy offline.
> **Đọc khi**: thêm/sửa câu, làm phần phát giọng.
> **Cập nhật**: 2026-12-17 — user chốt: không ghép từ đơn; giọng tạm dùng Google TTS tải sẵn (thu người thật tính sau).

## Quy tắc
- Tool đọc các bảng dưới đây: `Tools/voice_bench/giong.py` (mỗi dòng bảng = 1 câu, cột đầu là mã, không trùng).
- Chỗ tách (mỗi chỗ là 1 file tiếng riêng, cả cụm):
  - `{tên}` = "bạn <tên>" (đừng viết thêm chữ "bạn" trước nó) · `{tên…}` = đọc nối nhiều bạn · `{tên_ơi}` = "<tên> ơi"
  - `{game}` = "trò <tên game>" (đừng viết thêm chữ "trò"), lấy từ `game_registry.json`
- Chỗ điền ít giá trị thì dựng sẵn **cả câu**, không tách: `{số}` 1–30 · `{tổ}` 1–4 · `{đội}` đội xanh, đội đỏ · `{điểm}` 0–30.
- Phần cố định đứng cạnh chỗ tách phải từ 2 tiếng trở lên (một tiếng đứng riêng bị đọc kéo dài).

## Khởi động và hệ thống

| Mã | Lời | Khi nào |
|---|---|---|
| start_hello | Em chào cô, em đã sẵn sàng. | bật máy |
| start_class | Em chào cả lớp. | |
| start_cam | Em chưa thấy camera, cô kiểm tra giúp em. | |
| start_mic | Em chưa nghe được mic, cô kiểm tra giúp em. | |
| start_net | Hiện không có mạng, em vẫn làm được các việc chính. | |
| start_date | Cô kiểm tra giúp em ngày hôm nay. | giờ chưa tin được |
| off | Em chào cô, hẹn gặp lại. | tắt máy |

## Trả lời khi cô gọi

| Mã | Lời | Khi nào |
|---|---|---|
| wake | Dạ em nghe. | sau từ đánh thức |
| wake2 | Dạ, em đây ạ. | |
| ok | Dạ, vâng ạ. | nhận lệnh chung |
| ok_now | Dạ, em làm ngay ạ. | |
| done | Em làm xong rồi ạ. | |
| pause | Dạ, đã tạm dừng. | lệnh tạm dừng |
| resume | Dạ, đã chạy tiếp. | lệnh chạy tiếp |
| stop | Dạ, đã kết thúc trò chơi. | lệnh kết thúc |
| begin | Dạ, đã bắt đầu. | lệnh bắt đầu |
| replay | Dạ, mình chơi lại từ đầu. | |
| next | Dạ, em chuyển sang lượt tiếp theo. | |
| skip | Dạ, em bỏ qua lượt này. | |
| louder | Dạ, em nói to hơn đây ạ. | |
| softer | Dạ, em nói nhỏ lại rồi ạ. | |
| music_off | Dạ, đã tắt nhạc nền. | |
| music_on | Dạ, đã bật nhạc nền. | |
| time_more | Dạ, đã tăng thời gian chơi. | |
| time_less | Dạ, đã giảm thời gian chơi. | |
| harder | Dạ, em tăng độ khó lên một chút. | |
| easier | Dạ, em cho dễ hơn một chút. | |
| thanks | Dạ, không có gì ạ. | cô cảm ơn |

## Chọn game

| Mã | Lời | Khi nào |
|---|---|---|
| game_time | Đến giờ chơi rồi. | |
| game_ask | Cô muốn chơi trò nào ạ? | |
| game_open | Em mở {game}. | |
| game_play | Bây giờ cả lớp cùng chơi {game}. | |
| game_confirm | Cô muốn chơi {game}, đúng không ạ? | |
| game_again | Cô có muốn chơi tiếp không ạ? | hết game |
| game_other | Cô có muốn đổi trò khác không ạ? | |
| game_none | Em chưa tìm thấy trò đó. | |
| game_many | Có nhiều trò giống vậy, cô chọn trên máy giúp em. | |
| game_loading | Cả lớp chờ một chút nhé. | đang nạp |

## Gọi vào vị trí và lượt chơi

| Mã | Lời | Khi nào |
|---|---|---|
| call_now | Xin mời {tên…} vào vị trí. | đầu lượt |
| call_next | Tiếp theo, xin mời {tên…} chuẩn bị. | |
| call_again | Em gọi lại, xin mời {tên…} vào vị trí. | chưa ai vào |
| call_you | {tên_ơi}, đến lượt con rồi! | |
| call_hurry | {tên_ơi}, con vào vị trí nhanh nhé! | |
| call_team | Mời {đội} vào vị trí xuất phát. | |
| call_group | Mời tổ {tổ} vào vị trí. | |
| call_group_next | Mời tổ {tổ} chuẩn bị. | |
| call_both | Mời hai đội vào vị trí xuất phát. | |
| stand_dot | Các con đứng vào chấm tròn nhé. | chưa đứng đúng chỗ |
| step_out | Các con đứng ra ngoài vùng chơi nhé. | dọn sàn |
| ready | Cả lớp đã sẵn sàng chưa? | |
| countdown | Ba, hai, một, bắt đầu! | |
| go | Sẵn sàng. Bắt đầu! | đủ chấm đứng |
| turn_done | Cảm ơn các con, mời các con về chỗ. | hết lượt |
| round_done | Cả lớp đã chơi xong một vòng. | |

## Trong khi chơi

| Mã | Lời | Khi nào |
|---|---|---|
| listen_q | Các con nghe câu hỏi nhé. | |
| repeat_q | Em đọc lại câu hỏi nhé. | |
| think | Các con suy nghĩ thật kĩ nhé. | |
| time_10 | Còn mười giây. | |
| time_last | Sắp hết giờ rồi, nhanh lên các con! | |
| time_up | Hết giờ rồi, các con dừng lại nhé. | |
| step_answer | Các con dẫm vào đáp án đúng nhé. | |
| last_q | Đây là câu cuối cùng. | |

## Khen và động viên

| Mã | Lời | Khi nào |
|---|---|---|
| good1 | Giỏi lắm, các con làm đúng rồi! | |
| good2 | Chính xác, các con giỏi quá! | |
| good3 | Tuyệt vời! | |
| good4 | Cả lớp vỗ tay khen bạn nào! | |
| good_name | Cả lớp vỗ tay khen {tên}! | |
| good_name2 | {tên_ơi}, con giỏi lắm! | |
| try1 | Chưa đúng rồi, con thử lại nhé. | |
| try2 | Không sao đâu, mình làm lại nào. | |
| try3 | Gần đúng rồi, con cố lên! | |
| try_name | {tên_ơi}, con thử lại nhé. | |
| cheer_team | Cố lên {đội}! | |

## Nhắc nề nếp

| Mã | Lời | Khi nào |
|---|---|---|
| quiet | Các con giữ trật tự nào. | |
| listen_t | Cả lớp nhìn lên cô giáo nào. | |
| sit | Các con ngồi ngay ngắn về chỗ nhé. | |
| line | Các con xếp thành hàng nhé. | |
| no_push | Các con đừng chen lấn, xô đẩy nhau nhé. | |
| one_by_one | Lần lượt từng bạn thôi nhé. | |
| careful | Các con đi nhẹ, cẩn thận kẻo ngã. | |
| drink | Các con đi uống nước nhé. | |
| clean | Cả lớp cùng dọn đồ chơi nào. | |
| name_quiet | {tên_ơi}, con chú ý nhé. | chỉ khi cô bảo nhắc |

## Điểm số và kết thúc

| Mã | Lời | Khi nào |
|---|---|---|
| score | {đội} được {điểm} điểm. | |
| win | {đội} chiến thắng, cả lớp vỗ tay nào! | |
| draw | Hai đội hoà nhau, cả hai đều giỏi! | |
| game_over | Trò chơi kết thúc rồi. | |
| thank_all | Cảm ơn các con đã chơi rất vui. | |
| see_you | Hẹn gặp lại các con nhé! | |

## Điểm danh

| Mã | Lời | Khi nào |
|---|---|---|
| att_start | Cô cho em điểm danh nhé. | |
| hi | Em chào {tên}. | qua cửa |
| hi_late | {tên} đã đến rồi ạ. | đến sau chốt sĩ số |
| bye | Tạm biệt {tên}. | về |
| att_all | Hôm nay lớp mình đi học đủ. | chốt sĩ số |
| att_miss_n | Em chưa thấy {số} bạn. | đọc trước tên |
| att_miss | Em chưa thấy {tên…} | |
| att_ask | Cô xác nhận giúp em. | |
| att_saved | Em đã ghi điểm danh. | |
| absent_ok | Em đã ghi {tên} nghỉ học. | |
| present_ok | Em đã ghi {tên} có mặt. | |
| moved_ok | Em đã chuyển {tên} sang tổ {tổ}. | |

## Sổ lớp và tổng kết

| Mã | Lời | Khi nào |
|---|---|---|
| noted | Em ghi rồi ạ. | ghi sổ, không đọc nội dung, tên |
| sum_wait | Cô đợi em tổng kết một chút. | |
| sum_ready | Em đã làm xong tổng kết, cô xem trên máy. | |

## Hỏi lại và báo lỗi

| Mã | Lời | Khi nào |
|---|---|---|
| again | Cô nói lại giúp em ạ. | nghe không rõ |
| which | Cô chọn bạn trên máy tính bảng giúp em. | trùng tên |
| confirm | Cô nói đúng, để em lưu lại. | lệnh sửa hồ sơ |
| cancelled | Em bỏ qua lệnh này. | |
| cannot | Việc này em chưa làm được. | |
| no_name | Em chưa có tên bạn này. | |
| ai_wait | Cô đợi em một chút. | gọi AI |
| ai_off | Hiện không có mạng, em chưa trả lời được câu này. | hỏi tự do khi offline |

## Không dựng sẵn được
Câu trả lời tự do của AI (hỏi về game): làm ở bước sau, cần mạng.
