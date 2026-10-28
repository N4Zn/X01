# Game Mầm non Casa — lớp MGB tuần 5 (Halloween)

> **TL;DR**: 14 game FloorStory cho bé 2–3 tuổi (chưa đọc, chưa cộng trừ), sinh từ chương trình `LICH HOC MGB TUAN 5` (Halloween, 26–30/10/2026). Mỗi game = 1 zip `WebTools/FloorStoryFlows/Mgb*.zip` (nguồn duy nhất), chơi thử trên web builder, import vào Unity như mọi game FloorStory. Chưa có giọng đọc: mỗi chỗ cần giọng là 1 file `.wav` im lặng giữ chỗ — thu giọng rồi thay đúng tên file.
> **Đọc khi**: duyệt game mầm non, thu giọng, thêm/sửa game Mgb*.
> **Cập nhật**: 2026-10-28.

## Chương trình tuần 5 → game
| Nội dung tuần | Game |
|---|---|
| Tạo hình: mặt nạ bí ngô; Khám phá: lễ hội Halloween | `MgbHwNhanBiet`, `MgbHwMatBiNgo`, `MgbHwSanMaThuat`, `MgbHwGhepCap` |
| Hoạt động góc: màu sắc, hình học | `MgbHwMauSac`, `MgbHwGhepHinh` |
| LQVT: phân biệt dài – ngắn | `MgbHwChoiDaiNgan` (+ to – nhỏ: `MgbHwBiNgoToNho`) |
| Ôn số lượng 1–2 | `MgbHwDemKeo` (1–3) |
| Thể dục VĐCB: đi kiễng gót chân; VĐN: bóng nảy cao | `MgbHwBuocChan`, `MgbBongNayCao` |
| LQVH thơ "Bé đến lớp"; ngoại khóa vệ sinh cá nhân | `MgbBeDenLop`, `MgbHwBeLamGi` |
| Góc phân vai (gia đình/bán hàng: nấu ăn, mua đồ); KN không cười đùa khi ăn | `MgbHwAiAnGi`, `MgbHwBeLamGi` |

## Quy tắc thiết kế cho máy chiếu sàn LiDAR
1 lần dẫm = nhiều chạm liên tiếp tại cùng vùng/điểm: chạm đầu tiên vào ô đáp án đổi trạng thái ngay và ô đó không nhận chạm lại (không timeout); chạm-đâu-cũng-ra-hiệu-ứng thì nhận mọi chạm nhưng lượt chỉ hết khi hết giờ hoặc đủ điều kiện (không đếm số chạm); ghép cặp: thẻ sai úp lại rồi khoá 1s. Chi tiết `docs/floor-story-mechanics.md` mục "LiDAR". Hai game chạm sàn (5, 14) mỗi lượt = 20 giây.

## Quy tắc âm thanh khi chạm đáp án
Dẫm đáp án → NGAY tiếng đúng/sai (bé biết đã được nhận) → sau 0,5s mới đọc tên vật. Engine tự làm (`nameAfterSec`); game viết `on.right/on.wrong` riêng phải có `sfx right/wrong`. Chi tiết `docs/floor-story-mechanics.md`.

## 14 game — mô tả và cách chơi
**Quy tắc chung (cả 14 game):** chơi chung — 2 đội thấy CÙNG 1 câu, chỉ có 1 giọng đọc (lặp lại sau 4s nếu chưa ai trả lời); đội xong trước chờ, cả 2 xong mới sang câu sau. Trên màn có dòng chữ đề cho giáo viên (bé đọc bằng giọng). Chạm sai thì thử lại (có nhấp nháy gợi ý sau 2 lần sai); đúng NGAY lần đầu mới +1 điểm. Khen "Giỏi quá!", nhắc "Chưa đúng, thử lại nhé!".

| # | Game | Màn hình hiện | Bé làm gì | Đúng khi | Độ khó tăng |
|---|---|---|---|---|---|
| 1 | `MgbHwNhanBiet` Bí ngô, ma, dơi đâu rồi? | 3 thẻ hình Halloween | Nghe/đọc tên ("Chạm vào Con ma!") → chạm hình đó | chạm đúng hình | cứ 3 câu mở thêm 2 vật (3 → 9 vật) |
| 2 | `MgbHwMauSac` Màu của bạn Halloween | 1 vật to ở giữa (bí ngô, ma, dơi, táo, chuối, ếch, nho, việt quất) + 3 ô màu | "Con ếch màu gì?" → chạm ô màu | ô màu đúng với vật | — |
| 3 | `MgbHwDemKeo` Đếm kẹo cho ma | một đống 1–3 cái kẹo / quả bí ngô / con ma + 3 ô số | Đếm → chạm số đúng | số bằng số lượng | tối đa 3, xen kẽ 3 loại vật |
| 4 | `MgbHwGhepCap` Tìm đôi Halloween | các thẻ úp (4 → 8 thẻ) | Lật 2 thẻ; giống nhau thì ăn (+1 điểm), khác thì úp lại | tìm hết các cặp | bảng sau nhiều hơn 1 cặp (2 → 4 cặp) |
| 5 | `MgbHwSanMaThuat` Sàn ma thuật | nền trống | Chạm đâu hiện bí ngô/ma/dơi/kẹo… đó (không đúng/sai) | hết 20 giây = xong lượt | đổi màu nền mỗi lượt |
| 6 | `MgbHwChoiDaiNgan` Chổi phù thủy: dài – ngắn | 2 cây chổi dài ngắn khác nhau (mép trái thẳng hàng) | "Cây chổi nào DÀI hơn?" (hoặc NGẮN hơn, xen kẽ) → chạm chổi | chọn đúng chổi | — |
| 7 | `MgbHwBiNgoToNho` Bí ngô to – nhỏ | 2 quả bí ngô to nhỏ khác nhau | "quả nào TO hơn?" (hoặc NHỎ hơn, xen kẽ) → chạm quả | chọn đúng quả | — |
| 8 | `MgbHwMatBiNgo` Mặt bí ngô còn thiếu gì? | quả bí ngô thiếu mắt / mũi / miệng (chỗ thiếu nhấp nháy vàng) + 3 ô bộ phận | Chạm bộ phận còn thiếu | đúng bộ phận → mặt hiện đủ | — |
| 9 | `MgbHwAiAnGi` Ai thích ăn gì? | 1 con vật (khỉ, thỏ, gấu, chó, gà con, bò, gấu trúc) + 3 món ăn | "Khỉ thích ăn gì?" → chạm món | khỉ–chuối, thỏ–cà rốt, gấu–mật ong, chó–xương, gà–bắp, bò–cỏ, gấu trúc–tre | — |
| 10 | `MgbHwBeLamGi` Bé cần gì? | 1 tình huống của bé (đói, khát, tay bẩn, răng, buồn ngủ, đi học) + 3 đồ dùng | "Bé đang đói. Bé cần dùng gì?" → chạm đồ | đói–thìa, khát–cốc, tay bẩn–xà phòng, răng–bàn chải, ngủ–giường, đi học–cặp | — |
| 11 | `MgbHwGhepHinh` Ghép hình mặt nạ | 1 hình màu cam to + 3 hình xám | Chạm hình xám giống hình cam | cùng hình (tròn, vuông, tam giác, chữ nhật, sao, tim) | — |
| 12 | `MgbHwBuocChan` Bước chân kiễng gót | các dấu chân đánh số 1, 2, 3… | Chạm theo thứ tự 1 → 2 → 3 (vừa chạm vừa kiễng gót) | chạm đúng thứ tự | 2 → 3 → 4 → 5 dấu chân |
| 13 | `MgbBeDenLop` Bé đến lớp mang gì? | 3 thẻ đồ dùng (cặp, giày, mũ, sách, bút chì, bút màu, gấu bông, hộp nước) | "Bé đến lớp cần Cái mũ. Chạm vào Cái mũ!" | chạm đúng thẻ | cứ 3 câu mở thêm 2 vật (3 → 8) |
| 14 | `MgbBongNayCao` Bóng nảy cao | nền trời | Chạm đâu, quả bóng nảy cao lên từ đó (không đúng/sai) | hết 20 giây = xong lượt | — |

Cơ chế FloorStory dùng (ý nghĩa kỹ thuật): 1 `set`+`cards`; 2, 8, 9, 10, 11 `match`+`cards`; 3 `number`+`stack`; 4 `pairs`+`grid`; 5, 14 `none`+`floor`+`taps`; 6, 7 `calc`+`props`; 12 `sequence` viết tay+`props`+`order`; 13 `set`+`cards`.

Toàn bộ dùng cơ chế sẵn có của engine (không thêm cơ chế mới, JS ⇄ C# không đổi). Ảnh: Resources (`GameImages/Animal`, `Story/Food`) + emoji render sang PNG; mặt bí ngô (mắt/mũi/miệng) và dấu chân đánh số vẽ bằng Pillow.

## Giọng đọc (chưa có — chỗ trống)
Mỗi file bên dưới hiện là WAV im lặng 0,05s nằm trong `assets/` của zip. Thu giọng Việt rồi thay đúng tên (đuôi `.wav`/`.mp3` đều được nếu đổi tên trong `game.json`): mở zip trong web builder (File → Mở) → thẻ vật → "Chèn audio", hoặc ghi đè file trong zip rồi `python Tools/floorstory_pack/sync_storydata.py`.
- `v_<vật>.wav` = tên vật; phát khi câu hỏi nhắc tới vật (game `set`) và khi bé chạm vào vật.
- `v_q_*.wav` = câu đọc đề chung của cả dạng câu hỏi (game `match`/`calc`/`number`); trong game `match` KHÔNG đọc tên đáp án trong câu đề vì sẽ lộ đáp án.


**MgbHwNhanBiet**

- `v_pumpkin.wav` — Bí ngô
- `v_ghost.wav` — Con ma
- `v_bat.wav` — Con dơi
- `v_spider.wav` — Con nhện
- `v_web.wav` — Mạng nhện
- `v_cat.wav` — Con mèo
- `v_candy.wav` — Cái kẹo
- `v_lolly.wav` — Kẹo mút
- `v_witch.wav` — Phù thủy

**MgbHwMauSac**

- `v_c_orange.wav` — Màu cam
- `v_c_white.wav` — Màu trắng
- `v_c_black.wav` — Màu đen
- `v_c_red.wav` — Màu đỏ
- `v_c_yellow.wav` — Màu vàng
- `v_c_green.wav` — Màu xanh lá
- `v_c_purple.wav` — Màu tím
- `v_c_blue.wav` — Màu xanh dương
- `v_q_mau.wav` — Con vật / đồ vật này màu gì? Chạm vào màu đúng nhé.

**MgbHwDemKeo**

- `v_so_1.wav` — Số 1
- `v_so_2.wav` — Số 2
- `v_so_3.wav` — Số 3
- `v_so_4.wav` — Số 4
- `v_so_5.wav` — Số 5
- `v_q_dem_candy.wav` — Có mấy cái kẹo? Chạm vào số đúng nhé.
- `v_q_dem_pumpkin.wav` — Có mấy quả bí ngô? Chạm vào số đúng nhé.
- `v_q_dem_ghost.wav` — Có mấy con ma? Chạm vào số đúng nhé.

**MgbHwChoiDaiNgan**

- `v_q_dai_hon.wav` — Cây chổi nào dài hơn?
- `v_q_ngan_hon.wav` — Cây chổi nào ngắn hơn?

**MgbHwBiNgoToNho**

- `v_q_to_hon.wav` — Quả bí ngô nào to hơn?
- `v_q_nho_hon.wav` — Quả bí ngô nào nhỏ hơn?

**MgbHwMatBiNgo**

- `v_o_eyes.wav` — Đôi mắt
- `v_o_nose.wav` — Cái mũi
- `v_o_mouth.wav` — Cái miệng
- `v_q_thieu.wav` — Mặt bí ngô còn thiếu gì nhỉ? Chạm vào bộ phận còn thiếu nhé.

**MgbHwAiAnGi**

- `v_f_banana.wav` — Chuối
- `v_f_carrot.wav` — Cà rốt
- `v_f_honey.wav` — Mật ong
- `v_f_bone.wav` — Khúc xương
- `v_f_corn.wav` — Bắp ngô
- `v_f_grass.wav` — Cỏ
- `v_f_bamboo.wav` — Tre
- `v_q_an_gi.wav` — Bạn này thích ăn gì nhỉ? Chạm vào thức ăn đúng nhé.

**MgbHwBeLamGi**

- `v_o_spoon.wav` — Cái thìa
- `v_o_cup.wav` — Cốc nước
- `v_o_soap.wav` — Xà phòng
- `v_o_brush.wav` — Bàn chải
- `v_o_bed.wav` — Cái giường
- `v_o_bag.wav` — Cặp sách
- `v_q_can_gi.wav` — Bạn nhỏ cần dùng cái gì? Chạm vào đồ dùng đúng nhé.

**MgbHwGhepHinh**

- `v_h_circle.wav` — Hình tròn
- `v_h_square.wav` — Hình vuông
- `v_h_triangle.wav` — Hình tam giác
- `v_h_rect.wav` — Hình chữ nhật
- `v_h_star.wav` — Ngôi sao
- `v_h_heart.wav` — Trái tim
- `v_q_hinh.wav` — Chọn hình giống chiếc mặt nạ nào.

**MgbHwBuocChan**

- `v_s1.wav` — Bước 1
- `v_s2.wav` — Bước 2
- `v_s3.wav` — Bước 3
- `v_s4.wav` — Bước 4
- `v_s5.wav` — Bước 5
- `v_q_buoc.wav` — Mình cùng đi kiễng gót nào! Chạm vào các dấu chân theo thứ tự 1, 2, 3.

**MgbBeDenLop**

- `v_bag.wav` — Cặp sách
- `v_shoes.wav` — Đôi giày
- `v_cap.wav` — Cái mũ
- `v_book.wav` — Quyển sách
- `v_pencil.wav` — Cái bút chì
- `v_crayon.wav` — Bút màu
- `v_teddy.wav` — Gấu bông
- `v_juice.wav` — Hộp nước

## Trạng thái & việc user làm khi duyệt (2026-10-28)
- **Web**: cả 14 game đã chạy thử trong engine web (cả 14 để `sync` = chơi chung, có dòng chữ đề; đã kiểm tra đội xong trước chờ đội kia) (nạp được, chạm đúng tính điểm, ghép cặp sang bảng sau, thứ tự 1-2, chạm sàn sinh vật). Mẫu đã nhúng vào `game_builder_v4.19.html` (File → Game mới → chọn `Mgb…`).
- **Unity: CHƯA import** (Editor đang mở, không chạy batch; user không cho điều khiển Editor). Làm: `Tools → FloorStoryGame → Import Pack Zips` (hoặc `Tools/GenericGame/Import Zip`) → dựng 14 scene `Assets/Game/Scenes/FloorStory/Mgb*.unity` + `Resources/StoryData/Mgb*` + đăng ký registry → `sh Tools/build-aar.sh controlui` → build APK. C# FloorStory vẫn chưa từng chạy trong Editor: nếu game nào lệch web thì ghi lại tên game.
- Điểm cần nhìn kỹ trên Unity: `MgbHwMatBiNgo` (cảnh `bind show` + ảnh trong `scene`), `MgbHwChoiDaiNgan`/`MgbHwBiNgoToNho` (props `tpl` theo giá trị `opt.v`), `MgbBongNayCao` (`spawn` + `move` với đích `{ref:"@tap", dy}`), `MgbHwBuocChan` (round viết tay + judge `order`).
- Zip là nguồn duy nhất (không còn script sinh trong repo): sửa bằng web builder → xuất zip → ghi đè.
