/// <summary>
/// GameRegistry — nguồn sự thật duy nhất cho toàn bộ danh sách game.
///
/// Mỗi game được khai báo 1 lần bằng GameEntry (name + displayName + sceneName + engine).
/// Không có mảng song song, không có nguy cơ lệch index.
///
/// `name` là ĐỊNH DANH NỘI BỘ ổn định (khoá tra icon + thư mục CSV variant) — KHÔNG đổi giá trị
/// này khi chỉnh câu chữ hiển thị, sẽ làm mất icon/CSV. `displayName` mới là tên tiếng Việt hiện
/// lên UI (control panel, danh sách chọn game...) — sửa thoải mái, không ảnh hưởng gì khác.
///
/// Cách thêm game mới:
///   Set(category, index, "TenGame", "Tên hiển thị", "SceneName", Engine.XxxGame);
///   → Thêm icon:  Assets/Resources/GameIcons/TenGame.png
///   → Thêm CSV:   Assets/Resources/TongHop/TenGame/  (chỉ với Engine.TongHopGame)
/// </summary>
public static class GameRegistry
{
    // ── BgmTrack: nhạc nền của mỗi game ─────────────────────────────────────
    public enum BgmTrack
    {
        Gameplay    = 0,  // mặc định — MusicManager.PlayGameplayMusic()
        SolarSystem = 1,  // MusicManager.PlaySolarSystemMusic()
        None        = 2,  // không phát nhạc
    }

    // ── Engine enum: nhóm game theo cơ chế ──────────────────────────────────
    public enum Engine
    {
        MathGame,       // Phép tính — AddUp, NumberAddUp, AddNumber
        TrainGame,      // Lưới xoay — TrainPath
        PathGame,       // Chọn đường — PathFinder
        TongHopGame,    // Choose + Matching từ CSV — ChuCai, SoDem, Numbers, TongHop...
        PlanetGame,     // Planet order/alphabet
        ListenGame,     // Audio-based
        ArcadeGame,     // Vận động / chiếu sàn — RiverCross, ...
        BalloonGame,    // Cooperative balloon-pop — BalloonAlpha, BalloonNumber
        ExploreGame,    // Khám phá / mô phỏng — SolarSystem, ...
        MiniGameKit,    // Game dựng từ Assets/Game/Scripts/Core/MiniGameKit — mỗi game 1 scene riêng
    }

    // ── GameEntry: 1 struct thay cho 2 mảng song song ────────────────────────
    public struct GameEntry
    {
        public string   name;              // Định danh nội bộ: dùng cho icon + CSV variant key
        public string   displayName;       // Tên tiếng Việt hiển thị lên UI (control panel, ...)
        public string   group;             // Tiêu đề nhóm chủ đề trong danh sách chọn game, vd
                                            // "Đếm", "Cộng" (control panel gom theo group này,
                                            // hiện dạng tiêu đề collapse/expand được) — "" = game
                                            // đứng riêng, không thuộc nhóm nào (hiện phẳng như cũ)
        public string   sceneName;         // Unity scene cần load (null = chưa implement)
        public Engine   engine;            // Nhóm cơ chế

        // Visual / audio identity — khai báo 1 lần ở đây, không cần per-variant config.json
        public BgmTrack bgmTrack;          // Nhạc nền (default = Gameplay)
        public string   backgroundSprite;  // Resources path đến texture nền ("" = dùng default của prefab)
        public int      pointsPerCorrect;  // 0 = dùng mặc định (1 điểm/câu đúng)
        public bool     hideScoreBars;     // true → ẩn fill bar + star icon (vd: SolarQuiz)

        /// <summary>Game có scene đã làm xong → có thể bấm chơi.</summary>
        public bool IsImplemented => !string.IsNullOrEmpty(sceneName);

        /// <summary>Slot trống — không hiển thị trong grid.</summary>
        public bool IsEmpty => string.IsNullOrEmpty(name);
    }

    // ── Kích thước lưới ──────────────────────────────────────────────────────
    // CATEGORY_COUNT giờ là trục MÔN HỌC (trước đây là cấp lớp Mầm Non/Lớp 1-5 — trục cấp
    // lớp bị bỏ, "chia sau" theo quyết định của user, xem CLAUDE.md Track A). Có thể tăng thêm
    // nữa sau này — chỉ cần tăng số này + thêm dòng CategoryNames + Set() tương ứng, không cần
    // sửa gì khác.
    public const int CATEGORY_COUNT   = 10;
    public const int MAX_PER_CATEGORY = 200;

    // ── Tên hiển thị cho từng tab category (= môn học) ────────────────────────
    public static readonly string[] CategoryNames =
    {
        "Toán",           // 0
        "Tiếng Việt",     // 1
        "Tiếng Anh",      // 2 — chưa có game nào, để sẵn chỗ
        "Khoa học",       // 3
        "Kỹ năng sống",   // 4
        "Tư duy - Logic", // 5
        "Trí nhớ",        // 6
        "Vận động",       // 7
        "Khác",           // 8
        "Tuyển sinh",     // 9 — control panel xếp đầu (categoryOrder trong game_registry.json); không đổi chỉ số các môn cũ
    };

    // ── Bảng game ────────────────────────────────────────────────────────────
    public static readonly GameEntry[,] Games;

    /// <summary>Tra entry theo tên game (default = IsEmpty nếu không có). Dùng khi chạy thẳng scene trong Editor (chưa có SelectedEntry).</summary>
    public static GameEntry FindByName(string name)
    {
        if (!string.IsNullOrEmpty(name))
            for (int c = 0; c < CATEGORY_COUNT; c++)
                for (int i = 0; i < MAX_PER_CATEGORY; i++)
                    if (Games[c, i].name == name) return Games[c, i];
        // Không có tên khớp: thử theo tên scene (vd "TongHopToanGame" → entry TongHopToan); scene dùng chung nhiều game thì lấy entry đầu tiên.
        if (!string.IsNullOrEmpty(name))
            for (int c = 0; c < CATEGORY_COUNT; c++)
                for (int i = 0; i < MAX_PER_CATEGORY; i++)
                    if (Games[c, i].sceneName == name) return Games[c, i];
        return default;
    }

    static GameRegistry()
    {
        Games = new GameEntry[CATEGORY_COUNT, MAX_PER_CATEGORY];

        // ── Category 0: Toán ─────────────────────────────────────────────────
        // group gom game theo chủ đề — control panel hiện dạng tiêu đề collapse/expand được
        // (xem ControlActivity.java). "Hình học" chưa có game nào, sẽ thêm sau (chỉ cần Set()
        // game mới với group:"Hình học", tự động xuất hiện thành 1 mục mới, không cần sửa UI).
        // THỬ background (bg = đường dẫn Resources, không đuôi file): đổi chuỗi bg để thử ảnh khác, "" = nền mặc định của prefab.
        // Ảnh sẵn trong Resources/Background: Counting_Rainbow (cầu vồng, từ BeThayTheNao), Counting_Nen1..8 (từ LatTheCongPhamVi10:
        // 1 xanh trời · 2 vàng · 3 hồng · 4 biển · 5 hồng nhạt · 6 tím nhạt · 7 quà · 8 vũ trụ), Counting_Home (HomeBackground), Carrot_BG (vườn, ảnh dọc).
        Set(0, 0, "Counting5",  "Đếm số (dễ)",         "TestTongHopGame", Engine.TongHopGame, bg: "Background/Counting_DongCo", group: "Đếm");
        Set(0, 1, "Counting",   "Đếm số",               "TestTongHopGame", Engine.TongHopGame, bg: "Background/Counting_DongCo", group: "Đếm");
        // Mỗi game cộng/trừ có 2 mức: gốc = (Khó) (level tăng dần: ẩn c → b → a → nhiều ô) và bản clone đuôi "Easy" = (Dễ)
        // (khoá level 1: chỉ ẩn ô c). Cùng scene, controller đọc đuôi "Easy" của tên game; `name` đừng đổi.
        Set(0, 2, "AddNumber5", "Cộng trong phạm vi 5 (Khó)",   "AddNumberGame",   Engine.MathGame,    bg: "Background/Counting_DongCo", group: "Cộng");
        Set(0, 3, "AddNumber",  "Cộng trong phạm vi 10 (Khó)",  "AddNumberGame",   Engine.MathGame,    bg: "Background/Counting_DongCo", group: "Cộng");
        Set(0, 17, "SubNumber5", "Trừ trong phạm vi 5 (Khó)",   "SubNumberGame",   Engine.MathGame,    bg: "Background/Counting_DongCo", group: "Trừ");
        Set(0, 18, "SubNumber",  "Trừ trong phạm vi 10 (Khó)",  "SubNumberGame",   Engine.MathGame,    bg: "Background/Counting_DongCo", group: "Trừ");
        Set(0, 42, "AddNumber5Easy", "Cộng trong phạm vi 5 (Dễ)",   "AddNumberGame", Engine.MathGame, bg: "Background/Counting_DongCo", group: "Cộng");
        Set(0, 43, "AddNumberEasy",  "Cộng trong phạm vi 10 (Dễ)",  "AddNumberGame", Engine.MathGame, bg: "Background/Counting_DongCo", group: "Cộng");
        Set(0, 44, "SubNumber5Easy", "Trừ trong phạm vi 5 (Dễ)",    "SubNumberGame", Engine.MathGame, bg: "Background/Counting_DongCo", group: "Trừ");
        Set(0, 45, "SubNumberEasy",  "Trừ trong phạm vi 10 (Dễ)",   "SubNumberGame", Engine.MathGame, bg: "Background/Counting_DongCo", group: "Trừ");
        // Biến thể hiện CHỮ SỐ thay cho hình (controller đọc "Digit" trong tên game) — cùng scene với bản hình.
        Set(0, 19, "AddNumber5Digit", "Cộng trong phạm vi 5\n(chữ số) (Khó)",  "AddNumberGame", Engine.MathGame, bg: "Background/Counting_DongCo", group: "Cộng");
        Set(0, 20, "AddNumberDigit",  "Cộng trong phạm vi 10\n(chữ số) (Khó)", "AddNumberGame", Engine.MathGame, bg: "Background/Counting_DongCo", group: "Cộng");
        Set(0, 21, "SubNumber5Digit", "Trừ trong phạm vi 5\n(chữ số) (Khó)",   "SubNumberGame", Engine.MathGame, bg: "Background/Counting_DongCo", group: "Trừ");
        Set(0, 22, "SubNumberDigit",  "Trừ trong phạm vi 10\n(chữ số) (Khó)",  "SubNumberGame", Engine.MathGame, bg: "Background/Counting_DongCo", group: "Trừ");
        Set(0, 46, "AddNumber5DigitEasy", "Cộng trong phạm vi 5\n(chữ số) (Dễ)",  "AddNumberGame", Engine.MathGame, bg: "Background/Counting_DongCo", group: "Cộng");
        Set(0, 47, "AddNumberDigitEasy",  "Cộng trong phạm vi 10\n(chữ số) (Dễ)", "AddNumberGame", Engine.MathGame, bg: "Background/Counting_DongCo", group: "Cộng");
        Set(0, 48, "SubNumber5DigitEasy", "Trừ trong phạm vi 5\n(chữ số) (Dễ)",   "SubNumberGame", Engine.MathGame, bg: "Background/Counting_DongCo", group: "Trừ");
        Set(0, 49, "SubNumberDigitEasy",  "Trừ trong phạm vi 10\n(chữ số) (Dễ)",  "SubNumberGame", Engine.MathGame, bg: "Background/Counting_DongCo", group: "Trừ");
        Set(0, 4, "SoDem",      "Số đếm",               "SoDemGame",       Engine.ListenGame,  group: "Đếm");
        // DISABLED 2026-10-04 (chưa mở lại, đừng đụng): Set(0, 5, "SoDem2",     "Số đếm - Bóng bay",    "BalloonGame",     Engine.BalloonGame, group: "Đếm");
        Set(0, 6, "Numbers",    "Nhận biết số",         "NumbersGame",     Engine.ListenGame);

        // DISABLED 2026-10-05 (chưa mở lại, đừng đụng): Set(0, 7, "HaiQua",         "Hái quả",                    "HaiQuaGame", Engine.MiniGameKit, group: "Đếm");
        Set(0, 8, "DemQua",        "Đếm quả",                  "DemQuaGame", Engine.MiniGameKit, group: "Đếm");

        // ── Category 1: Tiếng Việt ───────────────────────────────────────────
        // 2026-09-18: soi lại asset/audio thật thì ListenSelect/FamilySpellingJump/WordHuntMaze/
        // SentenceBuilder đều là nội dung TIẾNG ANH (audio "Audio/Letters/A-Z.mp3" kiểu tên chữ
        // cái Anh, CSV "mom/dad/sister", hardcode "MOM/HAPPY/SAD", câu "He is thirsty"...) —
        // trước đó bị gán nhầm category 1, đã chuyển đúng sang category 2 bên dưới. Chỉ ChuCai/
        // ChuCai2 dùng kho âm chữ cái tiếng Việt thật (Dờ/Sờ/Đờ/Ư...) nên mới thực sự ở đây.
        Set(1, 0, "ChuCai",  "Chữ cái",            "ChuCaiGame",  Engine.ListenGame);
        Set(1, 2, "ChuCaiThuong", "Chữ cái (thường)", "ChuCaiGame", Engine.ListenGame); // cùng scene/controller, hiện chữ viết thường
        // DISABLED 2026-10-04 (chưa mở lại, đừng đụng): Set(1, 1, "ChuCai2", "Chữ cái - Bóng bay", "BalloonGame", Engine.BalloonGame);

        // ── Category 2: Tiếng Anh ────────────────────────────────────────────
        // 4 game chuyển từ category 1 sang đây (xem ghi chú ở trên) — SolarQuizEn (category 3)
        // vẫn KHÔNG tính vào đây, chỉ là bản dịch câu hỏi khoa học, không phải nội dung dạy tiếng Anh.
        Set(2, 0, "ListenSelect",       "Nghe và chọn",          "ListenGame",          Engine.ListenGame);
        Set(2, 1, "FamilySpellingJump", "Ghép vần - Nhảy ô",     "FamilySpellingGame",  Engine.MiniGameKit);
        Set(2, 2, "WordHuntMaze",       "Tìm từ - Mê cung",      "WordHuntMazeGame",    Engine.MiniGameKit);
        Set(2, 3, "SentenceBuilder",    "Ghép câu",              "SentenceBuilderGame", Engine.MiniGameKit);

        // ── Category 3: Khoa học (khám phá tự nhiên - xã hội) ────────────────
        Set(3, 0,  "SaveEnvironment",  "Bảo vệ môi trường",         "TestTongHopGame",      Engine.TongHopGame);
        Set(3, 1,  "Fruit",            "Hoa quả",                   "TestTongHopGame",      Engine.TongHopGame);
        Set(3, 2,  "Animal",           "Động vật",                  "TestTongHopGame",      Engine.TongHopGame);
        Set(3, 3,  "WaterAnimal",      "Động vật dưới nước",        "TestTongHopGame",      Engine.TongHopGame);
        Set(3, 4,  "Things",           "Đồ vật",                    "TestTongHopGame",      Engine.TongHopGame);
        Set(3, 5,  "SolarSystem",      "Hệ mặt trời",               "SolarSystemScene",     Engine.ExploreGame, BgmTrack.SolarSystem);
        Set(3, 6,  "SolarSystemVi",    "Hệ mặt trời (Tiếng Việt)",  "SolarSystemVi",        Engine.ExploreGame, BgmTrack.SolarSystem);
        Set(3, 7,  "SolarQuizEn",      "Đố vui vũ trụ (English)",   "TestTongHopGame",      Engine.TongHopGame, BgmTrack.SolarSystem, "SolarSystem/Textures/2k_stars", pts: 10, hideScoreBars: true);
        Set(3, 8,  "SolarQuizVi",      "Đố vui vũ trụ",             "TestTongHopGame",      Engine.TongHopGame, BgmTrack.SolarSystem, "SolarSystem/Textures/2k_stars", pts: 10, hideScoreBars: true);
        Set(3, 9,  "SolarOrder",       "Sắp xếp hành tinh",         "TestTongHopGame",      Engine.TongHopGame, BgmTrack.SolarSystem, "SolarSystem/Textures/2k_stars", pts: 10);
        Set(3, 10, "SolarOrder2",      "Sắp xếp hành tinh (2)",     "TestTongHopGame",      Engine.TongHopGame, BgmTrack.SolarSystem, "SolarSystem/Textures/2k_stars", hideScoreBars: true);
        Set(3, 11, "SaveTheAstronaut", "Giải cứu phi hành gia",     "SaveTheAstronautGame", Engine.MiniGameKit);

        // ── Category 4: Kỹ năng sống ──────────────────────────────────────────
        Set(4, 0, "WhoIsIt",      "Đây là ai?",           "WhoIsItGame",      Engine.MiniGameKit);
        Set(4, 1, "FamilyMember", "Thành viên gia đình",  "FamilyMemberGame", Engine.MiniGameKit);

        // ── Category 5: Tư duy - Logic ────────────────────────────────────────
        // DISABLED 2026-10-04 (chưa mở lại, đừng đụng): Set(5, 0, "PathFinder", "Tìm đường",    "PathFinderGame", Engine.PathGame);
        // DISABLED 2026-10-04 (chưa mở lại, đừng đụng): Set(5, 1, "Monopoly",   "Cờ tỷ phú",     "MonopolyGame",   Engine.MiniGameKit);

        // ── Category 6: Trí nhớ ───────────────────────────────────────────────
        Set(6, 0, "PlanetOrder",    "Thứ tự hành tinh",       "PlanetOrderGame",    Engine.PlanetGame);
        Set(6, 1, "PlanetAlphabet", "Bảng chữ cái hành tinh", "PlanetAlphabetGame", Engine.PlanetGame);
        // DISABLED 2026-10-04 (chưa mở lại, đừng đụng): Set(6, 2, "TrainPath",      "Đường tàu",              "TrainPathGame",      Engine.TrainGame);

        // ── Category 7: Vận động ──────────────────────────────────────────────
        // DISABLED 2026-10-04 (chưa mở lại, đừng đụng): Set(7, 0, "RiverCross", "Vượt sông",       "RiverCrossGame", Engine.ArcadeGame);
        Set(7, 1, "LaneDash",   "Chạy làn đường",  "LaneDashGame",   Engine.ArcadeGame);

        // ── Category 8: Khác (giải trí / chưa rõ mục tiêu giáo dục / công cụ test) ──
        // TongHop, TestTongHop: bộ câu hỏi CSV "tổng hợp" nhiều chủ đề — chưa thuộc hẳn 1 môn.
        // FRTest: màn test nhận diện khuôn mặt (công cụ debug), không phải nội dung học.
        Set(8, 0, "TongHop",     "Tổng hợp",              "TestTongHopGame", Engine.TongHopGame, bg: "Background/Counting_DongCo");
        Set(8, 1, "TestTongHop", "Tổng hợp (thử nghiệm)", "TestTongHopGame", Engine.TongHopGame, bg: "Background/Counting_DongCo");
        Set(8, 2, "FRTest",      "Test nhận diện mặt",    "FRTestGame",      Engine.MiniGameKit);
        Set(8, 3, "PoseTest",    "Test khung xương",      "PoseTestGame",    Engine.MiniGameKit);

        // ── Category 9: Tuyển sinh ──
        Set(9, 0, "TuyenSinhLop1", "Tuyển sinh lớp 1",    "TuyenSinhGame",   Engine.MiniGameKit);

        // ── Game import từ .zip (Tools/GenericGame/Import Zip) — importer tự chèn Set(...) vào ngay phía trên dòng marker, KHÔNG xoá marker ──
        Set(0, 9, "CuaHangKemTruocSau", "cửa hàng kem ( trước , sau)", "CuaHangKemTruocSau", Engine.MiniGameKit, group: "Vị trí, định hướng");
        Set(0, 10, "DongHo", "Đồng hồ", "DongHo", Engine.MiniGameKit, group: "Thời gian");
        Set(0, 11, "SangTruaChieuToi", "sáng trưa chiều tối", "SangTruaChieuToi", Engine.MiniGameKit, group: "Thời gian");
        Set(0, 13, "SoSanhSo", "So sánh số", "SoSanhSo", Engine.MiniGameKit, group: "So sánh");
        Set(0, 14, "GameSangChuaChieuToiCuaBe", "Các buổi trong ngày", "GameSangChuaChieuToiCuaBe", Engine.MiniGameKit, group: "Thời gian");
        Set(0, 15, "TachSo2", "Tách số", "TachSo2", Engine.MiniGameKit, group: "Cộng");
        Set(0, 16, "SoSanhSo2Dau", "So sánh số (>, <, =)", "SoSanhSo2Dau", Engine.MiniGameKit, group: "So sánh");
        Set(5, 2, "GhepAnhConThieu", "Ghép tranh", "GhepAnhConThieu", Engine.MiniGameKit, group: "Ghép hình");
        Set(0, 17, "SoSanhSoChuSo", "So sánh số\n(chữ số)", "SoSanhSoChuSo", Engine.MiniGameKit, group: "So sánh");

        Set(0, 18, "SoSanhSo2DauChuSo", "So sánh số (>, <, =)\n(chữ số)", "SoSanhSo2DauChuSo", Engine.MiniGameKit, group: "So sánh");


        Set(0, 23, "TongHopToan", "Tổng hợp Toán", "TongHopToanGame", Engine.MiniGameKit, bg: "Background/Counting_DongCo", group: "Ôn tập chung");

        // ── FloorStory: mỗi game 1 scene riêng (Tools → FloorStoryGame → Build ALL Scenes), chung FloorStoryController. Tạm xếp hết vào Toán › "Thử nghiệm" ──
        Set(0, 5, "NgayCuaBe", "Một ngày của Bé", "NgayCuaBe", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 7, "HinhHoc", "Xây nhà hình học", "HinhHoc", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 12, "CongHinh", "Cổng hình", "CongHinh", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 24, "BeKhoeManh", "Chăm bạn Bi (khỏe mạnh)", "BeKhoeManh", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 25, "VoBongBay", "Vỡ bóng bay (bé nhỏ)", "VoBongBay", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 26, "SanKyDieu", "Sàn kỳ diệu (bé nhỏ)", "SanKyDieu", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 27, "CauBacQua", "Dài – ngắn, to – bé", "CauBacQua", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 28, "DatDoVaoCho", "Đặt đồ vào chỗ (trên, dưới, trái, phải)", "DatDoVaoCho", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 29, "DongHoKhongLo", "Đồng hồ khổng lồ", "DongHoKhongLo", Engine.MiniGameKit, group: "Thử nghiệm");
        // Bé 3 tuổi
        Set(0, 30, "TrungMauSac", "Trứng màu sắc", "TrungMauSac", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 31, "HinhDonGian", "Nhận biết hình đơn giản", "HinhDonGian", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 32, "NhoChuoiHinh", "Nhớ chuỗi hình", "NhoChuoiHinh", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 33, "LatTheNhoGiong", "Lật thẻ giống nhau", "LatTheNhoGiong", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 34, "NangNhe", "Nặng hay nhẹ", "NangNhe", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 35, "DemKhoiHop", "Đếm khối hộp", "DemKhoiHop", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 37, "BeKhoeManhRound", "Chăm bạn Bi (từng câu)", "BeKhoeManhRound", Engine.MiniGameKit, group: "Thử nghiệm");   // flow viết tay (round); cần Import Pack Zip BeKhoeManhRound
        Set(0, 36, "NhanBietMau", "Nhận biết màu sắc", "NhanBietMau", Engine.MiniGameKit, group: "Thử nghiệm");   // game flow (không có world code tay): cần Import Pack Zip NhanBietMau.zip

        Set(0, 38, "ConNaoNangHon", "Bập bênh nặng nhẹ", "ConNaoNangHon", Engine.MiniGameKit, group: "Thử nghiệm");   // game flow dựng từ web builder v4.5; cần dữ liệu Resources/StoryData/ConNaoNangHon
        Set(0, 39, "NhoChuoiHinh2", "Nhớ chuỗi hình", "NhoChuoiHinh2", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 40, "HinhQuanhBe", "Hình nào đây? ", "HinhQuanhBe", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 41, "LatTheNhoGiong2", "Lật thẻ giống nhau", "LatTheNhoGiong2", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 50, "BongBay", "Bóng bay tách số", "BongBay", Engine.MiniGameKit, group: "Cộng");
        Set(0, 51, "BongBayTru10", "Bóng bay phép trừ (phạm vi 10)", "BongBayTru10", Engine.MiniGameKit, group: "Trừ");
        Set(0, 52, "DoUocLe", "Đo độ dài, dung tích bằng đơn vị ước lệ", "DoUocLe", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 53, "DungHaySai", "Đúng hay Sai (cộng trong phạm vi 10)", "DungHaySai", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 54, "Ngandai", "Đường về nhà bí ngô", "Ngandai", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 55, "SauCongNoiTiep", "Sâu cộng nối tiếp", "SauCongNoiTiep", Engine.MiniGameKit, group: "Cộng");
        Set(0, 56, "SauCongTruNoiTiep", "Sâu cộng trừ nối tiếp", "SauCongTruNoiTiep", Engine.MiniGameKit, group: "Tổng hợp");
        Set(0, 57, "SauTruNoiTiep", "Sâu trừ nối tiếp", "SauTruNoiTiep", Engine.MiniGameKit, group: "Trừ");
        Set(0, 58, "CanThangBang", "Cân thăng bằng", "CanThangBang", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 59, "DuongDuaOTo", "Đường đua ô tô", "DuongDuaOTo", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 60, "GopLaiBangMay", "Gộp lại bằng mấy?", "GopLaiBangMay", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 61, "LatTheAnhEm", "Lật thẻ anh em", "LatTheAnhEm", Engine.MiniGameKit, group: "Cộng");
        Set(0, 62, "LatTheAnhEmBangNhau", "Lật thẻ anh em (chấm bằng nhau)", "LatTheAnhEmBangNhau", Engine.MiniGameKit, group: "Cộng");
        Set(0, 63, "LatTheCongPhamVi10", "Ghép phép cộng bằng hình (phạm vi 10)", "LatTheCongPhamVi10", Engine.MiniGameKit, group: "Cộng");
        Set(0, 64, "LatTheNhoGiong2De", "Lật thẻ giống nhau (dễ)", "LatTheNhoGiong2De", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 65, "GhepBongConVat", "Ghép bóng con vật", "GhepBongConVat", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 66, "BeThayTheNao", "Bé thấy thế nào?", "BeThayTheNao", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 67, "ChoThuAn", "Cho thú ăn đúng món", "ChoThuAn", Engine.MiniGameKit, group: "Thử nghiệm");
        Set(0, 68, "SoSanhDienSo", "So sánh 2 phép tính\n(Điền số)", "SoSanhDienSo", Engine.MiniGameKit, group: "So sánh");
        Set(0, 69, "SoSanhDienDau", "So sánh 2 phép tính\n(Điền dấu)", "SoSanhDienDau", Engine.MiniGameKit, group: "So sánh");
        Set(0, 70, "SoSanhDienDauDe", "So sánh phép tính với số", "SoSanhDienDauDe", Engine.MiniGameKit, group: "So sánh");
        Set(0, 71, "ThamTuSanHinh", "ThamTuSanHinh", "ThamTuSanHinh", Engine.MiniGameKit, group: "Hình học");
        Set(0, 72, "DemHinh", "DemHinh", "DemHinh", Engine.MiniGameKit, group: "Hình học");
        Set(0, 74, "DapChuotHinhMau", "DapChuotHinhMau", "DapChuotHinhMau", Engine.MiniGameKit, group: "Hình học");
        Set(0, 75, "MoCuaKimTuThap", "MoCuaKimTuThap", "MoCuaKimTuThap", Engine.MiniGameKit, group: "Hình học");
        Set(0, 76, "TauChoHangDungToa", "TauChoHangDungToa", "TauChoHangDungToa", Engine.MiniGameKit, group: "Hình học");
        Set(0, 77, "PhaoHoaHinhDocLap", "PhaoHoaHinhDocLap", "PhaoHoaHinhDocLap", Engine.MiniGameKit, group: "Hình học");
        Set(0, 78, "Tangram", "Tangram", "Tangram", Engine.MiniGameKit, group: "Hình học");
        Set(0, 79, "Tangram2", "Tangram2", "Tangram2", Engine.MiniGameKit, group: "Hình học");
        Set(0, 81, "Tangram3", "Tangram3", "Tangram3", Engine.MiniGameKit, group: "Hình học");
        Set(0, 80, "TongHopToan2", "Tổng hợp Toán 2", "TongHopToan2Game", Engine.MiniGameKit, bg: "Background/TongHopToan2", group: "Ôn tập chung");
        // <GENERIC-GAMES>
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    /// <summary>Đăng ký game với đầy đủ visual/audio identity.</summary>
    static void Set(int cat, int idx, string name, string displayName, string scene, Engine engine,
                    BgmTrack bgm = BgmTrack.Gameplay, string bg = "", int pts = 0, bool hideScoreBars = false,
                    string group = "")
    {
        Games[cat, idx] = new GameEntry
        {
            name             = name,
            displayName      = string.IsNullOrEmpty(displayName) ? name : displayName,
            group            = group,
            sceneName        = scene,
            engine           = engine,
            bgmTrack         = bgm,
            backgroundSprite = bg,
            pointsPerCorrect = pts,
            hideScoreBars    = hideScoreBars,
        };
    }
}
