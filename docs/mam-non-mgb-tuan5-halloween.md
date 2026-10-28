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

## 14 game
| # | Game (id) | Chơi thế nào | Cơ chế FloorStory |
|---|---|---|---|
| 1 | Bí ngô, ma, dơi đâu rồi? (`MgbHwNhanBiet`) | Nghe tên → chạm đúng hình Halloween; mở dần từ 3 → 9 vật | `set` + `cards` + `equals` |
| 2 | Màu của bạn Halloween (`MgbHwMauSac`) | Bí ngô/ma/dơi/táo/chuối… màu gì? Chạm ô màu đúng | `match` + `cards` |
| 3 | Đếm kẹo cho ma (`MgbHwDemKeo`) | Có mấy cái kẹo/bí ngô/ma (1–3)? Chạm số | `number` + `stack` (3 flow xen kẽ) |
| 4 | Tìm đôi Halloween (`MgbHwGhepCap`) | Lật 2 thẻ giống nhau, 2 → 4 cặp | `pairs` + `grid` |
| 5 | Sàn ma thuật (`MgbHwSanMaThuat`) | Chạm đâu hiện bí ngô/ma/dơi đó, đổi nền mỗi lượt; không đúng/sai | `none` + `floor` + `taps` |
| 6 | Chổi phù thủy: dài – ngắn (`MgbHwChoiDaiNgan`) | Chọn chổi DÀI hơn / NGẮN hơn (xen kẽ) | `calc` + `props` |
| 7 | Bí ngô to – nhỏ (`MgbHwBiNgoToNho`) | Chọn quả TO hơn / NHỎ hơn (xen kẽ) | `calc` + `props` |
| 8 | Mặt bí ngô còn thiếu gì? (`MgbHwMatBiNgo`) | Thiếu mắt/mũi/miệng → chọn bộ phận, mặt hiện đủ | `match` + `cards` + cảnh có `bind` |
| 9 | Ai thích ăn gì? (`MgbHwAiAnGi`) | Khỉ–chuối, thỏ–cà rốt, gấu–mật ong… | `match` |
| 10 | Bé cần gì? (`MgbHwBeLamGi`) | Đói→thìa, khát→cốc, tay bẩn→xà phòng, răng→bàn chải, buồn ngủ→giường, đi học→cặp | `match` |
| 11 | Ghép hình mặt nạ (`MgbHwGhepHinh`) | Chọn hình giống hình mặt nạ (tròn, vuông, tam giác, chữ nhật, sao, tim) | `match` |
| 12 | Bước chân kiễng gót (`MgbHwBuocChan`) | Chạm dấu chân 1-2-3(-4-5) theo thứ tự | `sequence` viết tay + `props` + `order` |
| 13 | Bé đến lớp mang gì? (`MgbBeDenLop`) | Cặp, giày, mũ, sách, bút… nghe tên → chạm | `set` + `cards` |
| 14 | Bóng nảy cao (`MgbBongNayCao`) | Chạm đâu, quả bóng nảy cao lên từ đó | `none` + `floor` + `taps` + hành động `spawn/move` |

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
- **Web**: cả 14 game đã chạy thử trong engine web (nạp được, chạm đúng tính điểm, ghép cặp sang bảng sau, thứ tự 1-2, chạm sàn sinh vật). Mẫu đã nhúng vào `game_builder_v4.19.html` (File → Game mới → chọn `Mgb…`).
- **Unity: CHƯA import** (Editor đang mở, không chạy batch; user không cho điều khiển Editor). Làm: `Tools → FloorStoryGame → Import Pack Zips` (hoặc `Tools/GenericGame/Import Zip`) → dựng 14 scene `Assets/Game/Scenes/FloorStory/Mgb*.unity` + `Resources/StoryData/Mgb*` + đăng ký registry → `sh Tools/build-aar.sh controlui` → build APK. C# FloorStory vẫn chưa từng chạy trong Editor: nếu game nào lệch web thì ghi lại tên game.
- Điểm cần nhìn kỹ trên Unity: `MgbHwMatBiNgo` (cảnh `bind show` + ảnh trong `scene`), `MgbHwChoiDaiNgan`/`MgbHwBiNgoToNho` (props `tpl` theo giá trị `opt.v`), `MgbBongNayCao` (`spawn` + `move` với đích `{ref:"@tap", dy}`), `MgbHwBuocChan` (round viết tay + judge `order`).
- Zip là nguồn duy nhất (không còn script sinh trong repo): sửa bằng web builder → xuất zip → ghi đè.
