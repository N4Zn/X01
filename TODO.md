# TODO — việc cần làm (KHÔNG tự nạp vào phiên; chỉ user/Claude Code sửa, agent dùng handoff/)

Định dạng: `- [ ] việc — (ngày thêm)`. Xong thì tick `[x]` + ngày; `/logwork` dọn việc đã xong sang notes.

## Trợ giảng gọi tên theo tổ

- [ ] GĐ1 → GĐ4: danh sách chi tiết ở `docs/tro-giang-viec.md` — (2026-12-15)
- [ ] Nghe thử bộ giọng (`Tools/voice_bench/.local/giong/thu.html`), duyệt lời; chọn giọng Bắc trên Google Cloud TTS (cần bật thanh toán + `gcloud`) rồi thêm chọn giọng vào `giong.py` — (2026-12-17)
- [ ] Từ đánh thức: chốt "Xu mi ô ơi" hay "Santa ơi" (`score.py` đã sang "san ta ơi", `listen.py` còn "Xu mi ô") — (2026-12-17)
- [ ] Quyết: lệnh điều khiển bằng khớp từ khoá tại máy (LLM nhỏ gọi hàm không ổn định) — (2026-12-17)
- [ ] Bàn tiếp câu hỏi tự do về game: AI online hay LLM server riêng, cách không lộ tên/dữ liệu (chưa duyệt hướng); điều khoản Gemini API cấm ứng dụng người dưới 18 tiếp cận, Vertex AI chưa đọc — (2026-12-17)

## Game settings (ControlActivity)
- [ ] Mở Unity compile các sửa đổi của agent (FloorZoneClearer, Base, LaneTrack, controller cũ) — (2026-10-04)
- [ ] Test K02: đổi từng tham số khi đang chơi, cold-boot, Start lần 2; tắt ô "chờ clear" thử 1 game Independent + 1 game cũ — (2026-10-04)
- [ ] Quyết: `SpawnFlowDisplay` có chia `spawnInterval` cho `FlowSpeed` không — (2026-10-04)
- [ ] B8: xoá `QuestionTimeout` + panel setting cũ ở MenuScene/HomeScene? — (2026-10-04)
- [x] Ô số flow/thời gian game: chỉ áp khi Xong/rời ô, nhập ngoài dải dùng đúng số nhập (2026-10-05); còn: seekbar ghi file mỗi nấc
- [ ] Tab "Tư duy - Logic" (mục 5) đang trống, kiểm tra UI — (2026-10-04)

## Lớp / điểm (2026-10-05) — cần build APK trong Unity rồi test K02
- [ ] Build APK; mở Quản lý lớp 1 lần để chạy migration: còn đúng 2 lớp `5 tuổi` (16 bạn) + `Dev` (10 bạn); `adb pull /sdcard/EduXplore/roster.json` xem — (2026-10-05)
- [ ] Test sửa `roster.json` + `adb push` → mở lại Quản lý lớp thấy đổi; thử file sai cú pháp thấy toast lỗi — (2026-10-05)
- [ ] Test tab Lớp học (ControlActivity) hiện cả lớp, "-" cho bạn chưa chơi; Quản lý lớp tab Năng lực/Lịch sử khớp ControlActivity — (2026-10-05)
- [ ] Test cài đặt: chờ round 0 & 6s, flow nhập 0.05 / 8, thời gian game nhập 15 / 900; nhạc mặc định 50% trên máy sạch (xoá `game_settings.json` + PlayerPrefs) — (2026-10-05)
- [ ] Nhập ngày sinh/giới tính thật cho 16 bạn 5 tuổi (sửa roster.json) và thêm ảnh — (2026-10-05)

## Game: Counting / wait-clear / tutorial (2026-10-05) — cần build APK Unity rồi test K02
- [ ] Đếm đến 5 / Đếm đến 10 hiện câu hỏi (sửa `CountdownStyle.Apply` null material) — (2026-10-05)
- [ ] Chờ clear: Counting (độc lập) hiện "Go to START position!" từng bên sau mỗi câu; tắt ô "Chờ clear" thì không chặn; thử RoundEndDelay=0 — (2026-10-05)
- [ ] Mọi game vào thẳng "Start in…", không còn màn Hướng dẫn — (2026-10-05)

## Quản lý lớp — panel học sinh (2026-10-05) — cần build APK Unity rồi test K02
- [ ] Panel học sinh: thấy đủ nút Xóa/Chụp ảnh/Thêm ảnh/Lưu; Enter chuyển ô; sửa ngày sinh → Lưu → mở lại còn — (2026-10-05)
- [ ] Xoá hết ảnh 1 bạn → bạn vẫn còn trong lớp ("Cần ảnh"); mở `enrolled.json` thấy `samples` rỗng; thêm ảnh lại được — (2026-10-05)
- [ ] Ảnh mới nằm ở `/sdcard/EduXplore/enrolled_photos/<tên>/`; ảnh cũ tự chuyển sang; bạn đã đủ 3 ảnh thì thêm ảnh bị từ chối (toast) — (2026-10-05)
- [ ] ControlActivity: danh sách game dài, cuộn xuống chọn game ở dưới → giữ nguyên vị trí cuộn (đổi môn thì về đầu) — (2026-10-05)
- [ ] Lidar tự ON khi vào mọi game (kể cả game cũ không dùng Kit): vào từng game cũ, chạm sàn có ăn; Menu/Calib vẫn OFF (`LidarTouchBridge.NonGameScenes`) — (2026-10-05)
- [ ] Tab TỔNG KẾT (ControlActivity): Thời lượng hiện m:ss (trừ Pause); điểm 2 đội = điểm cuối thật (cả game cũ, trước đây 0–0); Stop tay giữa chừng không lệch round cuối; danh sách bạn hiện "X/Y câu đúng" — (2026-10-05)

- [ ] Panel live ControlActivity: bên trả lời SAI / không có điểm vẫn hiện tên (Combined: TestTongHop + Kit); bên đã nhận diện nhưng chưa có câu nào hiện 0đ·0c — (2026-10-05)

## 4 game cộng FloorStory (2026-10-29)
- [ ] Unity: import lại 3 zip Sâu (`AndroidStudioProjects/_import_new`, Tools → GenericGame → Import Zip), reload prefab TachSo2, build aar controlui + APK; test: không văng menu, Sâu/Tách số cung + sai là hết round, tutorial AddNumber/SubNumber (say_1.mp3 mới), LatTheNhoGiong2De (pháo hoa + viền xanh), thẻ 4 ô hình cung — (2026-11-01)
- [ ] AddNumber "1 + ? = 6 không có đáp án 5": generator chứng minh luôn có đáp án; cần user báo biến thể/level/ảnh chụp — (2026-11-01)
- [ ] Chữ câu hỏi FloorStory bị RectMask2D cắt dấu sắc (chờ user cho làm); tuỳ chọn: LatTheCongPhamVi10 hình U, caption tutorial AddNumber — (2026-11-01)
- [ ] Duyệt `CanThangBang`, `XeBuytDonKhach`, `NauMonCongThuc`, `XucXacTong` (web builder → Game mới); thu giọng (số 0–12 + 8 cụm, danh sách ở `docs/floor-story-mechanics.md` cuối file), import Unity, build aar (game mới cần registry) + APK, thử K02 — (2026-10-29)
- [ ] 4 game từ SGK Toán 1 (`GopLaiBangMay`, `DuongDuaOTo`, `ThoOngTimNha`, `ThapSo`): duyệt, thu giọng thêm (xem cuối `docs/floor-story-mechanics.md`), import Unity + build aar — (2026-10-29)
- [ ] Game SGK còn lại cần code engine+C#: hái bóng/hoa kết quả bằng 10 (judge nhiều đáp án đúng) — (2026-10-29)
- [ ] Game Sâu cộng/trừ/cộng-trừ nối tiếp (3 zip ở Drive `Game_file_zip`): thêm effect `Fireworks` + `settings.partialPoints/completeBonus` + `wrongEndsRound=true`; Unity cần mở Editor để biên dịch (`FireworksEffect.cs`, `GenericGameController` chấm điểm) rồi import lại 3 zip, test điểm (1/ô đúng, +3 khi trọn round) trên K02 — (2026-10-29)
- [ ] `LatTheAnhEmBangNhau` (thẻ 1+3 với 4; nguồn `eqpairs`): như dòng dưới, thu giọng `v_w_cungbang` — (2026-10-29)
- [ ] `LatTheAnhEm` (lật thẻ xúc xắc ghép tổng, nguồn mới `sumpairs`): web OK, C# biên dịch 0 lỗi (`FlowGens.SumPairs`, `FlowJudges.Pairs`); cần import Unity, thu giọng `v_w_chonhai`, build aar + APK, test K02 — (2026-10-29)
- [ ] Ý tưởng 5 "Cầu thang số" (leo bậc cộng liên tiếp, 2 đội đua) — luật khó trình bày, nghĩ thêm — (2026-10-29)

## Mầm non Casa MGB tuần 5 — 14 game Mgb* (2026-10-28)
- [ ] Duyệt 14 game (web builder → File → Game mới → `Mgb…`); Unity: `Tools → FloorStoryGame → Import Pack Zips`, build aar + APK, chạy thử trên K02 (xem `docs/mam-non-mgb-tuan5-halloween.md`).
- [ ] Thu giọng Việt: 70 file `v_*.wav` đang là WAV im lặng giữ chỗ (bảng trong doc).

## Git / hạ tầng
- [ ] Merge `scorescene-mvp-tiachop` → `main` (cách 1: `commit-tree` hoặc merge --allow-unrelated-histories -X theirs; squash khi về sau) — (2026-10-04)
- [ ] Khôi phục lại `ProjectSettings/EditorBuildSettings.asset` nếu scene lại bị bỏ tick — (2026-10-04)
- [x] Tách `CLAUDE.md` 52KB → gốc 6.9KB + `docs/` + CLAUDE.md lồng (2026-10-04)
- [x] ADR + `docs/contracts/` (2026-10-04)
- [ ] Xoá bản copy cũ `Tools/ad_autoplayer/` (đã tách sang `D:\Y_projects\AdHelper`, đang được .git/info/exclude che) khi user đồng ý — (2026-11-04)
- [ ] Pre-push build check local + Unity batch compile (CI nhẹ đã có: .github/workflows/check.yml; `Tools/check-docs.sh`; `Tools/build-aar.sh`)

## Calib / LiDAR (từ CLAUDE.md)
- [ ] Wiring Launcher: `CALIB_COMPONENT` trỏ `CalibActivity` — (2026-09-17)
- [ ] Mở Unity Editor xác nhận `CalibScene.unity` load sạch — (2026-09-17)
- [ ] Test thật: trụ Ø5cm ở góc xa có đủ ≥3 điểm; cửa sổ lắng nghe 2.5s đủ chưa; multi-touch sau sửa `sendTouch` — (2026-09-17)

## GenericGame
- [ ] Đăng ký `CuaHangKemTruocSau`/`ThuNghiem12` vào GameRegistry (import lại zip) — (2026-10-03)
- [ ] Test trong Editor: round/collect/mirror/icon grid; hộp thoại đăng ký registry — (2026-10-03)
- [ ] Tool so/reset marker Variant theo json mới; so schema `game_builder_v2.2_1003.html` — (2026-10-03)
- [ ] GenericGameBuilder: Safari chưa chơi thử được — (2026-10-04)
- [ ] Chơi lại SoSanhSo/SoSanhSo2Dau/TachSo2/CuaHangKem sau khi dọn ảnh trùng (`_shared`) — ảnh/FlyToStay đúng; ThuNghiem1 chưa có game.json nên chưa gom — (2026-10-08)

## Đóng băng (không làm cho tới khi user mở lại) — xem `handoff/FROZEN.txt`
- [ ] HaiQua: tạm bỏ (2026-10-05), mở lại sau khi update scene: bỏ `// DISABLED` ở `GameRegistry.cs`, thêm lại dòng json, xoá 2 dòng HaiQua ở `FROZEN.txt`, build lại aar — (2026-10-05)

## Điểm theo round + lịch sử chi tiết (2026-10-04)
- [ ] Compile Unity (PlayerRecognitionService/GameControlBridge/MiniGameControllerBase/GenericGameController) + build APK + test K02: round có về ControlActivity không, `class_rounds.jsonl` có ghi không.
- [ ] Kiểm tra nội dung câu hỏi ở Lịch sử với game generic thật (chữ/icon/"Câu hỏi media") và game cũ (TestTongHop... `LogRound` truyền `correctAnswer` rỗng nên không hiện dòng "Đúng:").
- [ ] Nút "Chơi lại đúng câu hỏi này" từ Lịch sử: `questionId` đã được lưu; còn thiếu phần Unity ép câu đầu tiên = id đó (GenericGame: pool theo id; game CSV: tra theo id) + message Java→Unity.
- [ ] Lịch sử trong app chưa đọc `class_rounds_archive.jsonl` (round cũ >20.000); thêm nếu cần xem lại — (2026-10-04)
- [ ] Sao lưu định kỳ `/sdcard/EduXplore/class_rounds*.jsonl` ra ngoài máy — (2026-10-04)

## Countdown + màu chữ (2026-10-05)
- [ ] Mở Unity: compile (CountdownStyle.cs + sửa MiniGameControllerBase/GenericGameController/10 View cũ), chơi DemQua xem có "Next in Ns" giữa round, kiểm tra chữ countdown trắng/cỡ 56 ở HaiQua, FamilyMember, TestTongHop, 1 game generic.
- [ ] Test màu chữ câu hỏi/đáp án: chọn màu trong web builder → Export → import Unity → chữ đúng màu (web: ô màu dưới ô cỡ chữ).
- [ ] PlanetOrderDisplay giữ countdown chữ tối trên nền trắng (cố ý); SaveTheAstronaut/LaneDash giữ số 3-2-1 to 120 (đã trắng) — đổi nếu muốn đồng bộ hẳn.
- [ ] Quyết `Editor/GameControlBridgeTester.cs` (giữ/bỏ) và xác nhận xoá scene `ThuNghiem12.unity` (đang `D` chưa commit) — (2026-10-05)

## FaceEnroll: tracking + chào + ngày sinh (2026-10-05)
- [ ] K02: 1 người đã nhận diện, người thứ 2 bước vào che người 1 → khung người 2 KHÔNG mang tên người 1 (log `lock ... dropped`); 2 người cùng khung → mỗi người giữ đúng tên, đổi chỗ trái/phải không nhảy tên. Lock giữ theo vị trí, KHÔNG kiểm chứng lại bằng embedding (tên không chớp tắt); mặt mới/đổi cỡ đột ngột = track mới => nhận diện lại. Báo "mặt mới" sau 4 lần nhận diện liên tiếp không ra ai (`unknownFramesToAnnounce`).
- [ ] K02: câu chào không còn mất đầu câu (GreetingTts: luồng im lặng keep-alive + lead 500ms khi warm / 2200ms khi lạnh). Nếu vẫn mất: tăng `WARM_LEAD_MS`.
- [ ] Quản lý lớp: bấm ô ngày sinh → hộp chọn ngày/tháng/năm: cuộn tới đâu LƯU ngay tới đó, bấm ra ngoài để đóng vẫn giữ; nút Lưu tổng của học sinh vẫn dùng được — (2026-10-05)

## Dữ liệu sống qua lần cài lại (2026-10-05)
- Gốc dữ liệu lâu dài = `/sdcard/EduXplore` (targetSdk 27 → không bị Android xoá khi gỡ app): lớp, roster, khuôn mặt + ảnh, điểm (`class_rounds.jsonl`), `game_settings.json` (đã có từ trước) + MỚI: lịch sử chơi `GameLogs/`, `lidar_config.json`, `interaction_area_calib.json`, `sheets_sync_config.json`, `attendance_log.csv`, `snapshots/` (qua `SharedStorage.cs` + `AttendanceStore`). File cũ trong thư mục riêng của app tự được CHÉP sang lần mở đầu (không xoá nguồn).
- [ ] K02: build APK, cài đè bản cũ → kiểm tra `/sdcard/EduXplore/GameLogs` có log cũ + calib/lidar_config còn nguyên; chơi 1 game → log mới nằm ở GameLogs; gỡ app rồi cài lại → mọi thứ vẫn còn.
- Cài bằng `adb install -r` (KHÔNG `uninstall` trước) nếu muốn giữ cả PlayerPrefs; PlayerPrefs chỉ còn là bản sao, nguồn thật của cài đặt là `game_settings.json`.
- Lưu ý: dữ liệu tồn tại nhưng app cài lại phải được cấp lại quyền Storage thì mới đọc được (Android 10, targetSdk 27: quyền runtime reset khi gỡ app).

## Vùng nhận diện + sửa thoát app Quản lý lớp (2026-10-06)
Code đã sửa, aar `faceenroll`/`controlui`/`unityplugin` đã build — CHƯA test trên K02, cần build lại APK trong Unity.
- [ ] Quản lý lớp -> "⚙ Vùng nhận diện" (hoặc ControlActivity -> Cài đặt -> "Mở cài đặt vùng"): hiện hình camera + 2 chữ nhật (TRÁI/PHẢI) + vòng tròn ENROLL; −/+ chỉnh X, Y, rộng, cao (bán kính), LƯU ghi `/sdcard/EduXplore/face_zones.json`.
- [ ] "Thêm từ camera": chỉ mặt có tâm trong vòng tròn được nhận/chụp; ngoài vòng tối đi và bị bỏ qua.
- [ ] Vào game 2 người: mỗi bên chỉ nhận mặt trong vùng của mình; sửa vùng xong vào chơi là áp dụng (plugin kiểm tra file mỗi 2s). Chưa có file thì hành vi cũ.
- [ ] Đối chiếu vị trí vòng tròn/khung với hình thật (preview là fitCenter 16:9, overlay co giãn theo view — có thể lệch vài %).
- [ ] Soak test Quản lý lớp: vào/ra màn camera nhiều lần, rút/cắm camera USB, vừa nhận diện vừa thêm HS. Lỗi Java ghi ở `/sdcard/EduXplore/crash_fa.txt`; crash native: `adb logcat -b crash`.
- Đã sửa (nghi vấn thoát app): callback camera bọc try/catch + bỏ frame sai kích thước + bắt RejectedExecution; đóng camera/onDisconnect an toàn; onDestroy chờ thread nhận diện dừng; `AttendanceStore` đồng bộ (@Synchronized, `samplesOf` trả bản sao); tái dùng buffer frame (đỡ RAM).
- Source plugin game nằm ở `NativePlugins/UnityFacePluginAndroidLib` (bản sao, build ở `D:\X_projects\FaceRecognition\android`).
- [ ] Thoát màn "Vùng nhận diện" bị tắt app (K02 #1, 09:33): process `:fa` chết SIGABRT ~0,5s sau khi MainActivity bị huỷ, không có backtrace (ROM không ghi tombstone), thử lại 2 lần không tái hiện. Nghi SurfaceTexture giả bị GC khi luồng preview native còn ghi (log `dequeueBuffer failed (No such device)`) hoặc lệnh cấp quyền USB bằng tay lúc đang mở camera. Đã sửa: giữ ref SurfaceTexture, `destroy()` đúng 1 lần, thả texture sau khi đóng camera. Cần build lại APK + soak test; nếu còn: `adb logcat -d -b all -v threadtime | grep -i "X01a\|am_proc_died\|Zygote"` ngay sau khi tắt.
- [ ] Logic khung mặt màn camera (2026-10-06, chưa test): lần đầu nhận ra = khung xanh + tên + confidence; giữ nguyên khi tracking (nới ngưỡng ghép track cho mặt đã có tên, mặt nghiêng/hụt detect vẫn vẽ khung cuối); verify nền = 3 lần khớp lại khi mặt thẳng rồi hiện ✓ và thôi nhận diện (quá 8 lần thử cũng chấp nhận; 2 lần liên tiếp ra người khác chắc chắn thì bỏ lock nhận lại); mất mặt quanh vị trí đó liên tục 1s mới coi là rời khung, vào lại nhận diện lại. Kiểm tra: nghiêng/quay đầu không nháy xám; ra khỏi khung >1s rồi vào lại thì nhận lại.

## K02 #1: hook boot (2026-10-06)
- `NativePlugins/K02DeviceConfig/k02_boot_hook.sh` -> `/data/local/tmp/your_script.sh` (hook sẵn trong `lidar_config.rc`): chặn thanh thông báo + tự cấp quyền USB (camera/lidar) cho `com.EduXplore.X01a` qua `UsbGrant.dex`, theo dõi mỗi 5s để cấp lại khi cài lại APK/rút cắm cáp. Hướng dẫn đầy đủ: `Hide_Notification_bar.txt`.
- Đã kiểm chứng sau reboot (`GRANT_OK 5`, `mDisabled1=0x3a50000`). Chưa test: cài lại APK không reboot, rút/cắm cáp lúc app chạy.

## Build / Tổng hợp Toán (2026-10-08)
- [x] Optimize Android Textures (áp dụng) đã chạy, commit a898f568 — (2026-10-08)
- [ ] Kiểm tra ảnh không mờ/vỡ với ASTC 6x6 (nếu mờ: hạ 4x4 cho thư mục đó); đo lại thời gian build — (2026-10-08)
- [ ] Build APK Release (Tools/Build/Profile/Release) rồi test K02: game Tổng hợp Toán (Ôn tập chung) + không còn console lỗi — (2026-10-08)
- [ ] `GameRegistry.cs`: (0,17)/(0,18) bị gán 2 lần (SubNumber5/SubNumber vs SoSanhSoChuSo/SoSanhSo2DauChuSo) → đổi index; index trống nhóm 0: 5, 7, 12 — (2026-10-08)

## FloorStory + sửa TongHopToan (2026-10-09) — chưa mở Unity, mới compile-check Roslyn
- [ ] Mở Unity compile; chạy **Tools → FloorStoryGame → Build ALL Scenes** (9 scene trong `Assets/Game/Scenes/FloorStory/`); mở & Play từng game: NgayCuaBe, HinhHoc, CongHinh, BeKhoeManh, VoBongBay, SanKyDieu, CauBacQua, DatDoVaoCho, DongHoKhongLo — (2026-10-09)
- [ ] Build APK (aar controlui đã build lại, chưa `git add`) + test K02: chạm LiDAR vào thẻ/số/vòng sáng ăn không, 2 bên chơi độc lập, log `class_rounds` có đúng id/đáp án — (2026-10-09)
- [ ] Bổ sung ảnh `Story/Day/*`, `Story/Health/*` (xem `docs/floor-story-game.md`), icon menu 8 game, giọng đọc đề; map `game_hp` cho pipeline đánh giá — (2026-10-09)
- [ ] TongHopToan: mỗi bên câu riêng (đếm/cộng/trừ/dấu), chỉ ẩn kết quả C, đếm 6-10 ở đoạn 3; thử trên K02 — `ButtonDisplay.SetupPerTeam` + hook `QuestionForTeam` ở MiniGameControllerBase — (2026-10-09)
- [ ] Thứ trong tuần + chữ cái: chờ user chọn phương án (đã bỏ Tàu 7 toa và Đi nét chữ) — (2026-10-09)

- [ ] BongBay + GenericGame v4.19 (2026-10-27): Unity compile; test `sumWrongEnds`, hiệu ứng Burst, tutorial BongBay (`TutorialPlayer`), vạch trắng chia đôi (HUD + GenericGame) trên K02
- [ ] Đọc builder v4.20 (Drive) + xử lý `BongBayTru10.zip` — (2026-10-27)
- [ ] Roster CGD: mở Quản lý lớp trên K02 để nạp, chọn lớp đang dùng 1A1–1A4 trước khi chụp ảnh; mã HS ở `Tools/roster/cgd_roster.json` — (2026-10-27)

- [ ] Mục Calib LiDAR trong Cài đặt (2026-10-27): build APK + test trên K02 — bật calib trực tiếp (máy chiếu nền trắng + vòng đỏ, cả lúc Unity chưa chạy), sửa số/± rồi ÁP DỤNG là đổi ngay, Lưu/Nạp bộ 1–4, góc thập phân 4.5 (cần liblidar_unity.so mới đã copy); xác nhận ReloadConfig thật sự đổi điểm chạm không cần mở lại app

## Game Builder (bản cuối v4.19) — tool thống nhất kiểu PowerPoint (2026-10-10) — thiết kế: `docs/game-builder-design.md`
- [ ] Đợt 1 đã xong (File menu, thư viện mẫu, chơi thử toàn màn hình, Cơ bản/Nâng cao, định dạng chữ, âm thanh file). **User dùng thử rồi chỉnh tiếp** — (2026-10-10)
- [x] Khối lệnh Hiệu ứng (tab Hiệu ứng, `on.*`) + sân khấu chia đôi 2 đội — làm trong `game_builder_v4.19.html` (bản cuối; mọi bản cũ đã xoá) 2026-10-13
- [ ] Định dạng chữ cho game kéo-thả v2 (câu hỏi/đáp án/item/slot): đổi schema + `GenericGameController`/`ButtonItem` + web preview — (2026-10-10)
- [x] Game cơ chế: sân khấu kéo-thả (chọn/kéo/đổi cỡ, Chèn hình-chữ-ảnh-vật, ghi đè vị trí `p.ov`, kéo cả nhóm, Đổi cơ chế từ mẫu) — web xong 2026-10-13; **Unity cần thử**: `FlowViews.OvPos` + `cards.x` (parity chưa chạy Editor)
- [x] Game cơ chế dùng khung chung (rail câu hỏi, tab phải, ribbon), round Tự động / Viết tay, cơ chế = chữ ký gen|views|judge, "Chỉ lấy cơ chế" khi tạo mới — web xong 2026-10-13; **Unity cần thử**: `FlowGens.FromRound`/`FlowWorld.NextRound` (khớp JS bằng test Roslyn, chưa chạy Editor)
- [ ] Còn lại: hook kế thừa round (`carry/$prev/goto`), panel phải theo đối tượng cho game kéo-thả cũ, lớp Sim thời gian thực, mô-đun mới (design doc mục 6, 10); `seesaw/stack` chưa kéo từng phần tử — (2026-10-13)
- [ ] Unity: kiểm tra trong Editor định dạng chữ (`StoryUI.TextStyle`), phát âm thanh (`FlowWorld.PlayFile`: tiếng vật, đúng/sai, nhạc nền), K02 — (2026-10-10)
- [ ] Tối ưu âm thanh (user sẽ làm): hiện web chỉ phát file đã thêm bằng `Audio`; chưa có giọng đọc tự động — (2026-10-10)

## FloorStory flow — zip game (2026-10-10) — Unity chưa chạy, mới compile-check Roslyn + test parity logic
- [ ] Test Unity các tính năng port 2026-11-05 (builder v4.24): `on.intro`, đối tượng `in:`, `firstWins`, thẻ mở sẵn (`covered=0`), round `sum`/`pair`, GEN pairs `sumMode` — game mẫu: ChoThuAn, ChoThuAnDungMon, DuaBeVeNha, GhepBongConVat, XeChoKhach — (2026-11-05)
- [ ] Mở Unity compile `FloorStoryGame/Flow/*.cs`; **Tools → FloorStoryGame → Import Pack Zips** thư mục `WebTools/FloorStoryFlows/`; mở `Assets/Game/Scenes/FloorStory/<id>.unity` Play từng game, so với web (hiển thị/hoạt hình C# chưa ai nhìn) — (2026-10-10)
- [ ] Test Unity + web **âm thông báo chung** (2026-11-05): thêm `sounds.announce` (flow) / `layout.announceAudio` (GenericGame) → chỉ phát khi có đội đang hiện câu hỏi (như Counting): phát trọn, nghỉ ≥ `QuestionAudioRepeat` (4s), phát lại; cả 2 đội xong/chờ "Next in" thì im; nhạc nền hạ lúc đọc. Code: `GameAnnounceAudio`, `FlowWorld.StartAnnounce`, `GenericGameController.BuildAnnounceAudio`.
- [ ] `NhanBietMau`: đã đăng ký tay (GameRegistry.cs `Set(0,36…)` + game_registry.json + FloorStorySceneBuilder.Games, 2026-10-13; `MAX_PER_CATEGORY` 36→48 vì Toán đầy). Còn: Tools → FloorStoryGame → Import Pack Zip `NhanBietMau.zip` (tạo scene + StoryData), build lại aar (`sh Tools/build-aar.sh controlui`), test K02 — (2026-10-10)
- [ ] Unity: chạy lại Import Pack Zips (17 zip) + Build All Scene (scene cần 4 icon ✔/✖); kiểm tra tiếng/icon đúng mặc định, `round.sound`, đổi hình trứng — (2026-10-13)
- [ ] Bi (viết tay): 9 vật chưa có ảnh (tivi, dienthoai, chaynhay, ruatay, lauao, anluon, aoam, coiao, ankem); `BeKhoeManhRound` đang `enabled:0` trong EditorBuildSettings — (2026-10-13)
- [ ] Thân/ổ/hoa/nền vẽ bằng hình tô màu ở các mẫu chưa thay được ảnh; chờ user chỉ game cần rà — (2026-10-13)
- [ ] Flow chưa có giọng đọc; khác world cũ: HinhHoc (khung nét đứt), TrungMauSac (nở nốt trứng còn lại), VoBongBay (bóng bay lên) — (2026-10-10)
- [ ] Thay world code tay bằng flow hẳn (xoá `Worlds/*` + `FloorStorySceneBuilder.Games`) sau khi flow ổn trên K02 — (2026-10-10)
- [ ] Unity: compile + test `settings.keepAnswerOrder` / `settings.mirrorAnswers` (v4.19) với 1 game GenericGame Combined + 1 Independent; web preview đã khớp logic — (2026-10-20)
- [ ] Unity: compile + test cơ chế chung mới ở base (`SyncIndependentRounds` barrier, `PlayQuestionAudioOnce` lặp 4s, `CleanupIndependentDisplay`) với `ConNaoNangHon` (sync) + `NhoChuoiHinh` + 1 game GenericGame Combined/wait-both (không hồi quy) — (2026-10-13)
- [ ] `NhoChuoiHinh2` (id trong zip user import lúc 16:52) trùng nội dung `NhoChuoiHinh` (tên hiển thị cùng "Nhớ chuỗi hình"): chọn giữ 1, xoá cái kia (scene, StoryData, registry, Build Settings, aar) — (2026-10-13)
- [ ] `NhoChuoiHinh` không thấy "Next in …": xem lại sau khi dọn câu; nếu vẫn không hiện thì kiểm `GameSettings.RoundEndDelay`/chờ vùng sạch và thêm log — (2026-10-13)
- [ ] Web builder: chơi thử chưa có audio câu hỏi lặp 4s (Unity đã có); đồng bộ `fs_game.js` — (2026-10-13)

## Đánh giá năng lực học sinh (2026-10-08)
- [ ] Mai: nhận log K02 bổ sung → chạy `python -I -X utf8 docs/danh-gia-nang-luc/tool/pipeline/run.py --from <ngày> --to <ngày>` (đọc thẳng Google Sheet), cập nhật Excel + phiếu A4; Minh Trí / Hòa Vũ / Minh Anh (`CASA-22001`) cần điểm — (2026-10-08)
- [ ] Kéo `roster.json` mới nhất từ K02 (backup 06/10 chưa có Minh Anh) để lấy alias/ngày sinh thật, kiểm lại mã `CASA-YYNNN` — (2026-10-08)
- [ ] Log chưa đủ định danh/chế độ chơi (xem README mục "Việc còn mở"); đồng hồ K02 nhảy `2025-04-14` làm log lệch ngày — cân nhắc đồng bộ giờ lúc boot — (2026-10-08)
- [ ] Build APK Unity rồi test K02: log Sheet mới (`deviceId/sessionId/rid`, mọi game độc lập đẩy qua `LogRound`, POST ≤200 dòng) — sau đó chạy `pipeline/compare_local.py` xem online = local (2026-10-09)
- [ ] Dán `docs/apps-script/Code.gs` (hoặc sửa script hiện có map cột theo tên + loại trùng `rid`) vào Apps Script rồi Deploy → New version; kiểm tra Sheet có cột mới (2026-10-09)
- [ ] Sheet đang để "ai có link đều xem" và chứa tên bé — cân nhắc khoá, tải CSV bằng tài khoản (2026-10-09)
- [ ] Hòa Vũ / Minh Anh chưa có điểm: cho chơi Tổng hợp Toán rồi chạy lại; hoặc quyết định thêm `SoSanhSo` vào `scored_games` (cần xác nhận game độc lập) và có đưa log `2025-04-14` (đồng hồ K02 sai, thực tế trước 06/10) vào "ngày chưa rõ" không (2026-10-09)
- [ ] Nhận định học phần nhiều bé chỉ 2–3 câu ("ít mẫu"): cần nhiều câu hơn mỗi học phần; ngưỡng `diag` (5s/9s/75%) do tôi tự chọn — user duyệt lại (2026-10-09)
- [ ] **Giao diện game builder chưa ok — tối ưu sau** (2026-10-14): thống nhất cách hiển thị cài đặt kiểu PowerPoint cho mọi game (tab Hiệu ứng chung/riêng đối tượng, panel phải), còn popover lẻ (Định dạng chữ, Tuỳ biến cơ chế), ghi chú nút "?" chưa có phần riêng cho cơ chế, panel hiệu ứng riêng mới có hiệu ứng chờ. Xem `WebTools/GenericGameBuilder/CLAUDE.md` mục "Cài đặt hiển thị thống nhất".

## LiDAR C1 option (2026-10-19) — cần build APK Unity rồi test K02
- [ ] Build APK (đã build lại `liblidar_unity.so` + `lidarlib-release.aar`; mặc định C# = C1 + fast + bộ #2); cài K02, push `NativePlugins/K02DeviceConfig/backups/lidar_config_C1_projector2.json` thành `/sdcard/EduXplore/lidar_config.json`, đóng hẳn app mở lại: chạm có ăn, hướng đúng; `adb logcat -s FloorGame_Main LidarUsbBridge` thấy `Lidar_SetModel → C1` + `startC1Scan` — (2026-10-19)
- [ ] Cắm D200 vào laptop, chạy `Tools/lidar_bench` (README) đo thật, điền mục 4.2 `docs/lidar-touch-algorithm.md` — (2026-10-19)
- [ ] Quyết: thêm ô chọn loại LiDAR trên ControlActivity (hiện chỉ sửa JSON)? Cần tuỳ chọn lật gương góc cho C1 không? — (2026-10-19)
- [ ] C1 đảo trục (`c1_flip_x`, `c1_flip_y` mặc định bật, xem `docs/lidar-touch-algorithm.md` §3c): test hướng chạm trên sàn K02; sai thì tắt từng trục trong `lidar_config.json`, rồi chỉnh `offset_angle`/`shift_*` — (2026-10-19)
- [x] Máy chiếu #2: bộ 2.1 (màn hình nhỏ) calib xong, đã ghi `docs/lidar-calib.md` + backup `lidar_config.json_20261020_2.1` — (2026-10-20)
- [x] Máy chiếu #2: bộ 2.2 (màn hình full, sàn 2,2 m × 3,87 m) calib xong, ghi `docs/lidar-calib.md` + backup `lidar_config.json_20261020_2.2` — (2026-10-20)

## Camera IP / FaceEnroll (2026-10-21) — cần build APK Unity rồi test K02
- [ ] Build APK; test màn chụp: nút KHUNG CHỤP và CẬP NHẬT KHUÔN MẶT hiện đồng thời, bảng chỉnh không che nút, chỉnh khung → chụp được ngay, người ngoài khung không bị nhận — (2026-10-21)
- [ ] Chụp bổ sung cho học sinh đã có (từ Quản lý lớp) không còn báo "Không có người mới"; đủ 3 ảnh vẫn báo "đã đủ" — (2026-10-21)
- [ ] Màu preview/ảnh mẫu camera IP đúng (không xanh); enroll lại học sinh bằng camera IP (mẫu cũ từ webcam) — (2026-10-21)
- [ ] Kiểm tra lệch thứ tự màu enroll (NV21) vs game (NV12) nếu `sim` vẫn thấp sau khi enroll lại bằng camera IP — (2026-10-21)
- [ ] Đổi mật khẩu camera Hikvision (từng lộ trong chat); chọn khung sắc nét nhất / RTSP nếu cần preview mượt hơn — (2026-10-21)
- [ ] Quyết: có tăng trần 3 mẫu/người (`AttendanceStore.MAX_SAMPLES_PER_PERSON`) không — (2026-10-21)

## Tutorial / giọng đọc (2026-10-22) — cần build APK Unity rồi test K02
- [ ] Build, chạy tutorial nhiều vòng: `adb logcat -s TutorialAudio` xem `bgm=True bgmVol>0`; giọng đọc hết mất đầu câu chưa (nếu `bgm=False` tìm chỗ nhạc nền bị tắt) — (2026-10-22)
- [ ] Xong chẩn đoán: đặt lại `BuildLogSilencer.SilenceInBuild = true` — (2026-10-22)
- [ ] Đặt `Resources/TongHop/Counting/Counting.mp3` (đã có) và thử Counting + Counting5: lặp 4s mỗi câu, dừng khi trả lời — (2026-10-22)
- [ ] Xác nhận đầu ra audio thật của K02 khi triển khai (HDMI/loa trong hay BT A2DP) — máy test đang ra BT — (2026-10-22)

## Quản lý lớp: vòng đứng chân, camera kiểm tra, trần 8 ảnh (2026-10-26) — cần build APK Unity rồi test K02
- [ ] Vòng tròn nét đứt xanh hiện ở màn chụp; chỉnh X/Y/kích thước ở tab ĐỨNG (Chỉnh vùng) và ở bảng KHUNG CHỤP, thoát vào lại vẫn giữ
- [ ] Nút "Camera" (Quản lý lớp): nhận diện nhiều người cả khung, hiện alias, không chào/không điểm danh
- [ ] Thêm ảnh bằng camera: chụp liên tiếp tới 8 ảnh; đủ 8 thì báo
- [ ] Chụp ảnh chỉ lấy mặt trong khung: nếu còn lọt mặt ngoài vùng, xem `adb logcat -s FaceZones` (tâm mặt so với khung) — vùng vẽ giờ khớp vùng dò thật (sửa lệch fitCenter)

## Nhận diện theo lớp / luồng thêm học sinh (2026-10-23) — cần build APK Unity rồi test K02
- [ ] Mở Quản lý lớp + tab Lớp học: đổi lớp ở một bên, bên kia mở lại đúng lớp đó (`/sdcard/EduXplore/active_class.txt`) — (2026-10-23)
- [ ] "+ Học sinh mới": camera không hiện tên/khoá ai; chụp mặt giống bạn trong lớp ⇒ hiện bảng giống; chọn thêm ảnh / lưu mới / huỷ đều đúng; bạn đủ 3 ảnh ⇒ nút thêm bị khoá — (2026-10-23)
- [ ] Gõ tên trùng khi lưu học sinh mới ⇒ hỏi thêm ảnh vào bạn đó / sửa tên, không gộp lặng lẽ — (2026-10-23)
- [ ] "Chụp ảnh" / "Thêm ảnh" cho học sinh có sẵn: không bị chặn dù mặt giống bạn khác; ảnh thư viện nhiều mặt chỉ lấy mặt to nhất — (2026-10-23)
- [ ] Game: chọn lớp A rồi chơi ⇒ chỉ nhận học sinh lớp A (bạn lớp B đứng vào ⇒ Player 1/2); đổi lớp rồi chơi lại ⇒ áp dụng ngay không cần khởi động lại; lớp rỗng ⇒ Player 1/2 — (2026-10-23)


## PoseTest — khung xương trên K02 (2026-10-23) — cần build APK Unity rồi test K02
- [ ] Build APK (không cần Build Scene lại), cài K02, xem dòng thông số cuối màn hình: nguồn (stream/snap-sub/snap-main), fps nguồn, trễ, kích thước ảnh, fps Unity.
- [ ] Tìm nguyên nhân 0.2 kq/s (bản demo adb 4–6 kq/s): nghi nhận diện mặt ván trước còn bật / LiDAR / chạy trên màn máy chiếu (GPU tranh với suy luận). Đã chặn LiDAR + dừng nhận diện mặt + trần 30 fps, chưa đo.
- [ ] Kiểm camera có `httpPreview` kênh 102 không; không thì hạ độ phân giải kênh 102 trên web camera.
- [ ] Thử 2 người thật đứng toàn thân: ngưỡng 6 tư thế (port từ HTML 4:3, khung giờ 16:9), tải khi LiDAR/game thật chạy chung, nhiệt sau ≥10 phút.
- [ ] `rotate180: true` đã ghi vào `/sdcard/EduXplore/ipcamera.json` trên K02 (camera lắp ngược) — kiểm tra FR test + Quản lý lớp hiển thị đúng chiều.

## Báo cáo / Drive (2026-11-03)
- [ ] Deploy cổng xem (dự án B): dán `ReportGateway.gs`, scope `script.external_request`, Script properties `AGG_URL`/`AGG_KEY`, `authorize()`, New version; đổi `VIEW_TOKEN` yếu; test bộ chọn ngày — (2026-11-03)
- [ ] Quyết: thêm roster CGD (`Tools/roster/cgd_roster.json`) vào `config.json` báo cáo + game nào tính điểm (`scored_games`: BongBay, SauCong…, DemQua, HinhQuanhBe…) — (2026-11-03)
- [ ] Build APK có `Blue_1/Red_1` + `SheetsSyncManager` mới, compile Unity; nhúng link cổng vào Google Sites (chia sẻ email GV) — (2026-11-03)

## Nền ảnh theo registry + giọng đọc đề Tổng hợp Toán (2026-11-17) — chưa test Unity sau lần sửa cuối
- [ ] Play `TongHopToanGame`, AddNumber*/SubNumber* trong Editor: nền `Counting_DongCo` hiện đúng, không méo/bị che (ảnh vuông kéo giãn trên màn ngang — nếu méo thì đổi ảnh ngang hoặc không kéo giãn) — (2026-11-17)
- [ ] Chốt nền rồi xoá ảnh thử `Counting_Home`, `Counting_Rainbow`, `Counting_Nen1..8` trong `Assets/Resources/Background/` — (2026-11-17)
- [ ] Nghe thử TongHopToan: round Đếm đọc "có bao nhiêu con vật", round Cộng/Trừ đọc "tìm số điền vào dấu hỏi", lặp sau `QuestionAudioRepeat`, tắt khi trả lời — (2026-11-17)
- [ ] Quyết định có áp nền chung cho Fruit/Animal/WaterAnimal/Things/SaveEnvironment (cùng scene `TestTongHopGame`) hay không — (2026-11-17)

## Tuyển sinh lớp 1 + chọn học sinh (2026-12-08) — cần build APK trong Unity rồi test K02
- [ ] Mở Unity compile; chơi thử: To và nhỏ, trái/phải (thứ tự ngẫu nhiên), câu quy luật (ô gần hơn), âm lượng chữ cái, âm đầu câu không cụt — (2026-12-08)
- [ ] Màn chọn 2 học sinh: ô to, chọn/bỏ/đổi bên, nền xám bạn đã chơi; "+ Học sinh" hiện bàn phím (cả sau 1 ván); trùng tên cùng lớp / khác lớp không dính lịch sử cũ; Quản lý lớp nạp đúng tên gọi — (2026-12-08)
- [ ] Vuốt tắt app trong Recents tắt hẳn ngay (`TaskRemovedWatcherService`) — (2026-12-08)
- [ ] Chỉnh góc camera: video đầu tiên cắt mất phần dưới vùng chiếu — (2026-12-08)
- [ ] Tuỳ chọn: Quản lý lớp (FaceEnroll) cũng đặt tên không trùng như "+ Học sinh" — (2026-12-08)

## Chế độ TEST + game mới (2026-12-07) — cần build APK trong Unity rồi test K02
- [ ] Test TEST mode: bàn phím, hộp chọn người chơi, danh sách lớp toàn màn hình, dải tên ĐỎ VS XANH (tên dài), tên giữ qua game/chơi lại, không nhận diện mặt — (2026-12-07)
- [ ] Mở Unity compile + chơi thử `TongHopToan2` (1 đội = bên kia chỉ nền; 2 đội cùng loại câu, chờ nhau) và `Tangram2`/`Tangram3` — (2026-12-07)
- [ ] Tuỳ chọn đang để ngỏ: tạo "+ Lớp mới" trong ControlActivity; ảnh thẻ riêng nét hơn cho Tangram2/3, TongHopToan2; dấu hiệu bên nào khi 2 đội chung âm — (2026-12-07)

## Trang xem trực tiếp + log Tuyển sinh (2026-12-15)
- [ ] Deploy lại CẢ HAI dự án Apps Script (upload trả `serverMs`; cổng `page=live`), đẩy `live.html` lên Drive, thử theo `docs/apps-script/HUONG-DAN-live.md` — (2026-12-15)
- [ ] Build APK; kiểm tra log mới (`shown`, `className`, `realSec`, `link`/`anchor`) và file `.wav` cạnh video — (2026-12-15)
- [ ] Mã học sinh riêng (`id`) thay khoá theo tên (tạm giữ) — (2026-12-11)
- [ ] `.git/index.lock` rỗng cứ sót lại (12-03, 12-07, 12-10) làm autosave ngừng chạy: tìm tiến trình gây ra, hoặc cho `Tools/autosave.sh` báo/dọn khi lock cũ — (2026-12-15)
