package com.eduxplore.control;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.Presentation;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.InputType;

import com.eduxplore.control.ui.ActiveClass;
import com.eduxplore.control.ui.CallNames;
import com.eduxplore.control.ui.CallVoice;
import com.eduxplore.control.ui.ClassRepo;
import com.eduxplore.control.ui.LidarConfigStore;
import com.eduxplore.control.ui.ScoreStore;
import com.eduxplore.control.record.RecorderService;
import com.eduxplore.control.ui.SettingsStore;
import com.eduxplore.control.ui.UiUtil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Entry point (HOME/launcher) — thay UnityPlayerActivity.
 *
 * UI dựng bằng Android View thuần (KHÔNG WebView — Chromium không init được GL context trên
 * K02, xem ghi chú cũ). Bố cục 4 vùng cố định (top-left Môn học / top-right Lớp / action-zone
 * trái nhỏ / report-zone phải to) x 3 tiến trình (chọn / đang chơi / hết game) — xem
 * activity_control.xml cho khung, các hàm render* bên dưới dựng nội dung động theo state,
 * cùng ý tưởng với bản mockup HTML đã duyệt với giáo viên.
 *
 * Dữ liệu game/môn học lấy THẬT từ assets/game_registry.json (xuất tay từ GameRegistry.cs).
 * Lớp/học sinh lấy THẬT từ "Quản lý lớp" (ClassRepo — /sdcard/EduXplore/classes.json + enrolled.json).
 * Điểm/lịch sử là kết quả chơi thật (ScoreStore): hết mỗi ván ghi số câu đúng / số câu đã chơi của
 * từng người; điểm 1 học phần = Σ đúng / Σ đã chơi trong học phần đó × 100. Luồng Start/Pause/Stop/Unity 100% thật.
 */
public class ControlActivity extends Activity {

    private static final String TAG = "ControlActivity";
    private static final String UNITY_PLAYER_ACTIVITY_CLASS = "com.unity3d.player.UnityPlayerActivity";

    public static final String EXTRA_SCENE_NAME = "com.eduxplore.control.SCENE_NAME";
    public static final String EXTRA_GAME_NAME = "com.eduxplore.control.GAME_NAME";
    public static final String EXTRA_SETTINGS_JSON = "com.eduxplore.control.SETTINGS_JSON";
    /** Người chơi do máy gọi tên (JSON {"left","right"} = tên thật), cold-boot; ControlBridge.cs đọc — xem OnPlayersAssigned. */
    public static final String EXTRA_PLAYERS_JSON = "com.eduxplore.control.PLAYERS_JSON";

    private static final String GAME_REGISTRY_ASSET = "game_registry.json";
    private static final String UNITY_GAME_OBJECT = "GameControlBridge";

    private static ControlActivity sInstance;

    private static class GameItem {
        final String name, displayName, group, sceneName;
        final int category;
        GameItem(String name, String displayName, String group, String sceneName, int category) {
            this.name = name; this.displayName = displayName; this.group = group;
            this.sceneName = sceneName; this.category = category;
        }
        /** "" (chưa có scene thật) = game placeholder, hiện trong danh sách nhưng không bấm
         *  chạy được — xem GameRegistry.cs's IsImplemented, cùng quy ước "sceneName rỗng". */
        boolean isImplemented() { return sceneName != null && !sceneName.isEmpty(); }
    }

    private String[] categoryNames = new String[0];
    private final List<Integer> categoryOrder = new ArrayList<>(); // thứ tự môn trong danh sách chọn (chỉ số môn)
    private final Map<Integer, List<GameItem>> gamesByCategory = new LinkedHashMap<>();
    private final List<String> allGameNames = new ArrayList<>();
    // name (định danh nội bộ, dùng để chọn/gửi Unity) -> displayName (tiếng Việt hiện lên UI).
    private final Map<String, String> displayNameByName = new java.util.HashMap<>();
    // "Học phần" của 1 game = nhóm chủ đề (group, vd "So sánh số") nếu có, không có group thì lấy tên môn.
    private final Map<String, String> phanByGame = new java.util.HashMap<>();
    private final Map<String, Integer> phanCategory = new java.util.HashMap<>(); // học phần -> chỉ số môn

    /** Tên hiển thị tiếng Việt cho 1 game, theo đúng định danh nội bộ (selectedGameName, ...).
     *  Không tìm thấy (game lạ/JSON thiếu) → hiện tạm chính định danh đó thay vì rỗng. */
    private String displayNameOf(String internalName) {
        if (internalName == null) return null;
        String d = displayNameByName.get(internalName);
        // "\n" trong displayName chỉ để ngắt dòng trên thẻ game; chỗ khác (tiêu đề, bảng) hiện 1 dòng.
        return d != null ? d.replace('\n', ' ') : internalName;
    }

    // ── Views ────────────────────────────────────────────────────────────────
    private TextView categoryTrigger, classTrigger;
    private FrameLayout actionZone;
    private LinearLayout reportTabs, bottomBar, gamesBody;
    private ScrollView panelGames;
    private LinearLayout panelRoster, panelCompetency, panelLive, panelSummary;
    private View panelHistory; // ScrollView trong XML — chỉ cần setVisibility, không cần LinearLayout
    private TextView gamePreviewStrip, notPlayedStrip;
    private LinearLayout rosterHeader, rosterBody, compChips, compScoreList, historyBody;
    private TextView compName, compFlags;
    private LinearLayout liveSideLeft, liveSideRight;
    private LinearLayout summaryCard;
    private ScrollView panelSettings;
    private LinearLayout settingsBody;

    // ── State ────────────────────────────────────────────────────────────────
    private String scene = "select"; // select | playing | ended
    private int domain = 0;
    private String classKey; // tên lớp đang chọn (null = chưa có lớp nào)
    private ClassRepo.Snapshot roster = new ClassRepo.Snapshot();
    // Máy gọi tên vào vị trí: hàng đợi theo tổ + giọng đọc (tải sẵn/lưu file) + người chơi đã chọn cho lần Start sắp tới.
    private final CallNames callNames = new CallNames();
    private CallVoice callVoice;
    private boolean testMode = false; // đã bấm TEST: thanh dưới hiện "CHỌN NGƯỜI CHƠI"; chỉ thoát khi bấm THOÁT TEST
    private String testLeft = null, testRight = null; // chế độ TEST: tên 2 bạn (khoá), giữ qua các game đến khi THOÁT TEST / đổi lớp
    private String pendingPlayersJson = ""; // "" = không gọi tên (Unity quay về nhận diện mặt)
    private ScoreStore scoreStore;
    private SettingsStore settingsStore;
    private String selectedScene = null;      // sceneName Unity thật (Start dùng cái này)
    private String selectedGameName = null;   // tên game/variant đang chọn hoặc vừa chơi
    /** Học phần đang lọc ở cột trái (null = tất cả học phần của môn). Đổi môn thì reset. */
    private String selectedPhan = null;
    /** Lưới game được dựng lại mỗi renderAll() → giữ vị trí cuộn để chọn game ở dưới không bị kéo về đầu.
     *  Đổi môn/học phần thì đặt true để cuộn về đầu. */
    private boolean gamesScrollReset = false;
    private int compStudentIndex = 0;
    private String rosterSortKey = "score";
    /** Ô chọn kiểu điểm ở tab Lớp học (chạm để đổi vòng): 0 = Tất cả các môn, 1 = Môn đang chọn (mặc định),
     *  2 = Phần (học phần) của game đang chọn — kiểu 2 chỉ có khi đã chọn game. */
    private int rosterScope = 1;
    private TextView scopeBtn;
    private long sessionId = 0;               // mốc thời gian lần Start hiện tại — gom các round thành 1 ván
    private String historyStudent;            // học sinh đang xem ở tab Lịch sử (ClassRepo.Student.name)
    private final java.util.Set<Long> openSessions = new java.util.HashSet<>();
    private final java.util.concurrent.ExecutorService scoreExec = java.util.concurrent.Executors.newSingleThreadExecutor();
    private int rosterSortDir = -1;
    private boolean paused = false;
    /** Unity đang chạy màn hướng dẫn lặp (GameControlBridge.PushTutorialRunning) → nút dưới cùng là "VÀO CHƠI". */
    private boolean tutorialRunning = false;
    /** Thời lượng ván cho màn Tổng kết: từ lúc bấm Start đến lúc kết thúc, trừ thời gian Pause. 0 = chưa có. */
    private long gameStartMs = 0, gameEndMs = 0, pausedAtMs = 0, pausedAccumMs = 0;
    private boolean unityStarted = false;

    // Report trực tiếp từ Unity (GameControlBridge.PushReport) — dùng cho panel_live.
    private volatile String liveLeftName = "—", liveRightName = "—", liveLeftScore = "0", liveRightScore = "0", liveTime = "—";

    // Breakdown từng người chơi THẬT trong ván đang chạy (GameControlBridge.PushPlayerBreakdown,
    // cùng nhịp 1s với PushReport) — thay cho roster mock cũ
    // vốn là danh sách CẢ LỚP với số liệu random, không liên quan ván đang chơi.
    private volatile List<LivePlayer> liveLeftPlayers = new ArrayList<>();
    private volatile List<LivePlayer> liveRightPlayers = new ArrayList<>();

    private static class LivePlayer {
        String name = "?";
        String display = "?"; // tên thường gọi đầy đủ để HIỂN THỊ (name = tên thật, dùng làm khoá)
        int correct, answered;
        float avgTime, avgCorrectTime;
    }

    // 2026-09-21: ĐÃ REVERT toàn bộ "xin quyền Camera+Lidar ngay lúc mở app" — thử thêm
    // requestPermissions(CAMERA) làm dòng ĐẦU TIÊN trong onCreate() (trước setContentView())
    // gây màn hình đen hoàn toàn ở CẢ 2 display, xác nhận qua phép thử A/B thực tế (cài lại bản
    // cũ không có đoạn này → hết đen, cài bản có đoạn này → đen lại, cùng 1 máy vừa reboot).
    // Chưa rõ cơ chế chính xác (nghi vấn: request permission quá sớm — trước setContentView(),
    // trước khi window/Presentation display phụ kịp dựng — làm hỏng luồng khởi tạo màn hình kép
    // tuỳ biến của K02), nhưng bằng chứng đủ rõ để revert ngay, không cần hiểu hết nguyên nhân
    // mới được phép an toàn trở lại. Camera vẫn được xin bình thường ở MainActivity
    // (FaceEnrollAndroidLib) như thiết kế gốc — chỉ mất phần "xin sớm ngay lúc mở app".

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sInstance = this;
        setImmersive();
        setContentView(R.layout.activity_control);

        categoryTrigger = findViewById(R.id.category_trigger);
        classTrigger = findViewById(R.id.class_trigger);
        actionZone = findViewById(R.id.action_zone);
        reportTabs = findViewById(R.id.report_tabs);
        bottomBar = findViewById(R.id.bottom_bar);
        panelGames = (ScrollView) findViewById(R.id.panel_games);
        gamesBody = findViewById(R.id.games_body);
        panelRoster = findViewById(R.id.panel_roster);
        panelCompetency = findViewById(R.id.panel_competency);
        panelHistory = findViewById(R.id.panel_history);
        panelLive = findViewById(R.id.panel_live);
        panelSummary = findViewById(R.id.panel_summary);
        panelSettings = (ScrollView) findViewById(R.id.panel_settings);
        settingsBody = (LinearLayout) panelSettings.getChildAt(0);
        gamePreviewStrip = findViewById(R.id.game_preview_strip);
        notPlayedStrip = findViewById(R.id.notplayed_strip);
        rosterHeader = findViewById(R.id.roster_header);
        rosterBody = findViewById(R.id.roster_body);
        compChips = findViewById(R.id.comp_chips);
        compName = findViewById(R.id.comp_name);
        compFlags = findViewById(R.id.comp_flags);
        compScoreList = findViewById(R.id.comp_score_list);
        historyBody = findViewById(R.id.history_body);
        liveSideLeft = findViewById(R.id.live_side_left);
        liveSideRight = findViewById(R.id.live_side_right);
        summaryCard = findViewById(R.id.summary_card);

        loadGameRegistry();
        // Mở lại đúng môn lần trước; chưa chọn lần nào thì môn đầu danh sách
        domain = getSharedPreferences("control_ui", MODE_PRIVATE).getInt("domain", categoryOrder.isEmpty() ? 0 : categoryOrder.get(0));
        if (domain < 0 || domain >= categoryNames.length) domain = 0;
        scoreStore = new ScoreStore(getExternalFilesDir(null));
        settingsStore = new SettingsStore(getExternalFilesDir(null));
        settingsStore.load();
        ((TextView) findViewById(R.id.comp_note)).setText(
                "Điểm học phần = số round đúng / số round đã chơi, tính trên 50 round gần nhất (thang 100). "
                + "Điểm môn = trung bình các học phần đã chơi; môn/học phần chưa chơi không tính vào trung bình.");

        // Ô chọn kiểu điểm của bảng học sinh: chạm 1 lần đổi sang kiểu kế tiếp (Tất cả → Môn → Phần → Tất cả ...).
        scopeBtn = new TextView(this);
        scopeBtn.setTextSize(13f);
        scopeBtn.setTypeface(scopeBtn.getTypeface(), android.graphics.Typeface.BOLD);
        scopeBtn.setTextColor(UiUtil.ContextColor(this, R.color.accent));
        scopeBtn.setGravity(Gravity.CENTER_VERTICAL);
        scopeBtn.setPadding(UiUtil.dp(this, 14), UiUtil.dp(this, 8), UiUtil.dp(this, 14), UiUtil.dp(this, 8));
        scopeBtn.setBackground(UiUtil.pill(UiUtil.ContextColor(this, R.color.accent_dim), UiUtil.ContextColor(this, R.color.accent), 1, this));
        LinearLayout.LayoutParams scopeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scopeLp.setMargins(UiUtil.dp(this, 12), UiUtil.dp(this, 10), UiUtil.dp(this, 12), UiUtil.dp(this, 4)); // cùng lề với các strip/header bên dưới
        scopeBtn.setLayoutParams(scopeLp);
        scopeBtn.setOnClickListener(v -> {
            int next = (rosterScope + 1) % 3;
            if (next == 2 && !phanScopeAvailable()) next = 0;
            rosterScope = next;
            renderRoster();
        });
        panelRoster.addView(scopeBtn, 0);

        buildReportTabs();
        renderAll(); // lớp/điểm nạp ở luồng nền trong onResume() rồi vẽ lại
        // KHÔNG claim display phụ ở đây (từng hiện logo bằng Presentation): lúc chọn lớp/game máy chiếu phải
        // MIRROR tablet — tầng HAL HDMI tự clone khi chưa app nào chiếm display 1 (docs/k02-device.md).

        startService(new Intent(this, TaskRemovedWatcherService.class));
        // WatchdogService — tắt theo yêu cầu user lúc test, xem CLAUDE.md Track A.
        // startService(new Intent(this, WatchdogService.class));
    }

    // ── Đọc game_registry.json (categoryNames + games[{name,sceneName,category}]) ──────────
    private void loadGameRegistry() {
        try (InputStream is = getAssets().open(GAME_REGISTRY_ASSET)) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);

            JSONObject root = new JSONObject(sb.toString());
            JSONArray catArr = root.getJSONArray("categoryNames");
            categoryNames = new String[catArr.length()];
            for (int i = 0; i < catArr.length(); i++) categoryNames[i] = catArr.getString(i);
            JSONArray orderArr = root.optJSONArray("categoryOrder");
            categoryOrder.clear();
            if (orderArr != null)
                for (int i = 0; i < orderArr.length(); i++) {
                    int c = orderArr.getInt(i);
                    if (c >= 0 && c < categoryNames.length && !categoryOrder.contains(c)) categoryOrder.add(c);
                }
            for (int i = 0; i < categoryNames.length; i++)
                if (!categoryOrder.contains(i)) categoryOrder.add(i); // môn thiếu trong categoryOrder xếp cuối

            JSONArray gamesArr = root.getJSONArray("games");
            for (int i = 0; i < gamesArr.length(); i++) {
                JSONObject o = gamesArr.getJSONObject(i);
                String displayName = o.has("displayName") ? o.getString("displayName") : o.getString("name");
                String group = o.has("group") ? o.getString("group") : "";
                GameItem item = new GameItem(o.getString("name"), displayName, group, o.getString("sceneName"), o.getInt("category"));
                List<GameItem> bucket = gamesByCategory.get(item.category);
                if (bucket == null) { bucket = new ArrayList<>(); gamesByCategory.put(item.category, bucket); }
                bucket.add(item);
                allGameNames.add(item.name);
                displayNameByName.put(item.name, item.displayName);
                String phan = !group.isEmpty() ? group
                        : (item.category >= 0 && item.category < categoryNames.length ? categoryNames[item.category] : "Khác");
                phanByGame.put(item.name, phan);
                if (!phanCategory.containsKey(phan)) phanCategory.put(phan, item.category);
            }
            Log.i(TAG, "loadGameRegistry: " + categoryNames.length + " môn, " + allGameNames.size() + " game");
        } catch (Exception e) {
            Log.e(TAG, "loadGameRegistry lỗi: " + e.getMessage(), e);
            categoryNames = new String[]{"Khác"};
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        reloadRosterAsync();
    }

    /** Nạp lại lớp/học sinh + điểm đã lưu (giáo viên có thể vừa sửa lớp ở "Quản lý lớp" rồi quay lại). Đọc file
     *  ở luồng nền (enrolled.json có thể nặng), xong mới vẽ lại — đang chơi thì không vẽ chen vào màn live. */
    private void reloadRosterAsync() {
        new Thread(() -> {
            ClassRepo.Snapshot snap = ClassRepo.load();
            scoreStore.load();
            final String savedClass = ActiveClass.read(); // lớp đang dùng chung với Quản lý lớp + nhận diện trong game
            runOnUiThread(() -> {
                roster = snap;
                if (savedClass != null && roster.classes.contains(savedClass)) classKey = savedClass;
                else if (classKey == null || !roster.classes.contains(classKey))
                    classKey = roster.classes.isEmpty() ? null : roster.classes.get(0);
                ActiveClass.write(classKey);
                callNames.setClass(classKey, roster.inClass(classKey));
                if (settingsStore.callNames == 1 && callNames.hasGroups()) { // tải sẵn giọng ván sắp gọi → lúc chơi không phải chờ mạng
                    CallNames.Pair next = callNames.current();
                    if (next != null) voice().prefetch(CallNames.sentence(next));
                }
                if (!"playing".equals(scene)) renderAll();
            });
        }, "roster-load").start();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) setImmersive();
    }

    private void setImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onBackPressed() {
        Log.i(TAG, "onBackPressed — ignored (ControlActivity is home)");
    }

    // =========================================================================================
    // RENDER — cùng cấu trúc render*() như bản mockup HTML đã duyệt.
    // =========================================================================================

    private void renderAll() {
        renderTopBar();
        renderActionZone();
        renderReportZone();
        renderBottomBar();
    }

    private void renderTopBar() {
        categoryTrigger.setText(categoryNames.length > domain ? categoryNames[domain] : "—");
        categoryTrigger.setOnClickListener(v -> {
            List<String> labels = new ArrayList<>();
            for (int c : categoryOrder) labels.add(categoryNames[c]);
            UiUtil.showDropdown(this, categoryTrigger, labels, categoryOrder.indexOf(domain),
                    UiUtil.ContextColor(this, R.color.accent_dim), idx -> {
                        domain = categoryOrder.get(idx);
                        getSharedPreferences("control_ui", MODE_PRIVATE).edit().putInt("domain", domain).apply(); selectedGameName = null; selectedScene = null;
                        selectedPhan = null; gamesScrollReset = true;
                        renderAll();
                    });
        });

        findViewById(R.id.category_box).setOnClickListener(v -> categoryTrigger.performClick());
        findViewById(R.id.class_box).setOnClickListener(v -> classTrigger.performClick());

        List<String> classLabels = roster.classes;
        int classIdx = classKey == null ? -1 : classLabels.indexOf(classKey);
        if (classIdx < 0) {
            classTrigger.setText("—");
            classTrigger.setOnClickListener(null);
        } else {
            // Trường "Lớp" đã có label riêng rồi nên giá trị chỉ cần tên ngắn (Mầm/Chồi/Lá), không
            // lặp lại chữ "Lớp" trong value.
            String classLabel = classLabels.get(classIdx);
            classTrigger.setText(classLabel.startsWith("Lớp ") ? classLabel.substring(4) : classLabel);
            final int fClassIdx = classIdx;
            classTrigger.setOnClickListener(v -> UiUtil.showDropdown(this, classTrigger, classLabels, fClassIdx,
                    UiUtil.ContextColor(this, R.color.live_dim), idx -> {
                        if (!classLabels.get(idx).equals(classKey)) testLeft = testRight = null; // tên thuộc lớp cũ
                        classKey = classLabels.get(idx); compStudentIndex = 0;
                        ActiveClass.write(classKey);
                        renderAll();
                    }));
        }
        renderTopPlayers();
    }

    /** Giữa dải trên: ở chế độ TEST hiện tên 2 người chơi (ĐỎ VS XANH, cùng thứ tự cột tablet), tối đa 2 dòng. */
    private void renderTopPlayers() {
        LinearLayout strip = findViewById(R.id.top_players);
        strip.removeAllViews();
        if (!testMode) return;
        strip.addView(playerChip(testRight, R.color.bad));
        TextView vs = UiUtil.label(this, "VS", 16f, R.color.text_dim, true);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.leftMargin = vlp.rightMargin = UiUtil.dp(this, 8);
        strip.addView(vs, vlp);
        strip.addView(playerChip(testLeft, R.color.live));
    }

    private TextView playerChip(String name, int colorRes) {
        TextView chip = UiUtil.label(this, name == null ? "Chưa chọn" : displayNameOfStudent(name), 16f, R.color.text, true);
        chip.setTextColor(0xFFFFFFFF);
        chip.setGravity(Gravity.CENTER);
        chip.setMaxLines(2);
        chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        chip.setPadding(UiUtil.dp(this, 10), UiUtil.dp(this, 5), UiUtil.dp(this, 10), UiUtil.dp(this, 5));
        chip.setBackground(UiUtil.roundedRect(UiUtil.ContextColor(this, colorRes), 10, 0, 0, this));
        chip.setAlpha(name == null ? 0.35f : 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        chip.setLayoutParams(lp);
        chip.setMaxWidth(UiUtil.dp(this, 210));
        return chip;
    }

    // ── ACTION ZONE (trái, nhỏ) — nội dung đổi theo scene ───────────────────────────────────
    private void renderActionZone() {
        actionZone.removeAllViews();
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        actionZone.addView(col);

        if ("select".equals(scene)) {
            col.addView(UiUtil.label(this, "HỌC PHẦN", 14f, R.color.text_dim, true));

            ScrollView scroll = new ScrollView(this);
            LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            scrollLp.topMargin = UiUtil.dp(this, 10);
            scroll.setLayoutParams(scrollLp);
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            scroll.addView(list);
            col.addView(scroll);

            List<String> phans = phansOfDomain();
            if (phans.isEmpty()) {
                list.addView(UiUtil.label(this, "Chưa có mini game cho môn này.", 12.5f, R.color.text_faint, false));
            } else {
                list.addView(buildPhanRow("Tất cả", null));
                for (String phan : phans) list.addView(buildPhanRow(phan, phan));
            }
        } else if ("playing".equals(scene)) {
            col.addView(UiUtil.label(this, "ĐANG CHẠY", 10f, R.color.text_faint, true));

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(UiUtil.roundedRect(UiUtil.ContextColor(this, R.color.panel2), 10, UiUtil.ContextColor(this, R.color.border_soft), 1, this));
            card.setPadding(UiUtil.dp(this, 13), UiUtil.dp(this, 12), UiUtil.dp(this, 13), UiUtil.dp(this, 12));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.topMargin = UiUtil.dp(this, 10);
            card.setLayoutParams(cardLp);
            card.addView(UiUtil.label(this, selectedGameName != null ? displayNameOf(selectedGameName) : "—", 16f, R.color.text, true));
            card.addView(UiUtil.label(this, "Đang chơi", 12f, R.color.text_dim, false));
            col.addView(card);
        } else { // ended
            col.addView(UiUtil.label(this, "VỪA XONG", 10f, R.color.text_faint, true));

            LinearLayout banner = new LinearLayout(this);
            banner.setOrientation(LinearLayout.VERTICAL);
            banner.setBackground(UiUtil.roundedRect(UiUtil.ContextColor(this, R.color.panel2), 10, UiUtil.ContextColor(this, R.color.border_soft), 1, this));
            banner.setPadding(UiUtil.dp(this, 13), UiUtil.dp(this, 12), UiUtil.dp(this, 13), UiUtil.dp(this, 12));
            LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bannerLp.topMargin = UiUtil.dp(this, 10);
            banner.setLayoutParams(bannerLp);
            banner.addView(UiUtil.label(this, "Vừa chơi", 10f, R.color.text_faint, true));
            banner.addView(UiUtil.label(this, selectedGameName != null ? displayNameOf(selectedGameName) : "—", 15f, R.color.text, true));
            // "Đội trái/phải" chứ không phải liveLeftName/liveRightName — đó là tên NGƯỜI CUỐI
            // CÙNG được nhận diện, không đại diện được cho cả đội (đã sửa cùng lý do ở
            // renderSummary() — xem breakdown đầy đủ từng người ở nút "TỔNG KẾT" bên dưới).
            banner.addView(UiUtil.label(this, "Đội đỏ " + liveRightScore + " – " + liveLeftScore + " Đội xanh", 11.5f, R.color.text_dim, false));
            col.addView(banner);
        }
    }

    /** Các học phần của môn đang chọn, theo thứ tự xuất hiện đầu tiên trong registry. */
    private List<String> phansOfDomain() {
        List<String> out = new ArrayList<>();
        List<GameItem> items = gamesByCategory.get(domain);
        if (items == null) return out;
        for (GameItem item : items) {
            String phan = phanByGame.get(item.name);
            if (phan != null && !out.contains(phan)) out.add(phan);
        }
        return out;
    }

    /** Game của môn đang chọn, đã lọc theo học phần (selectedPhan == null = hết). */
    private List<GameItem> visibleGames() {
        List<GameItem> out = new ArrayList<>();
        List<GameItem> items = gamesByCategory.get(domain);
        if (items == null) return out;
        for (GameItem item : items)
            if (selectedPhan == null || selectedPhan.equals(phanByGame.get(item.name))) out.add(item);
        return out;
    }

    /** 1 mục học phần ở cột trái; phan == null = "Tất cả". Bấm = lọc lưới game ở giữa. */
    private TextView buildPhanRow(String label, String phan) {
        TextView row = new TextView(this);
        row.setText(label);
        row.setTextSize(18f);
        boolean sel = phan == null ? selectedPhan == null : phan.equals(selectedPhan);
        row.setTypeface(row.getTypeface(), android.graphics.Typeface.BOLD);
        row.setTextColor(UiUtil.ContextColor(this, R.color.text));
        row.setPadding(UiUtil.dp(this, 12), UiUtil.dp(this, 12), UiUtil.dp(this, 12), UiUtil.dp(this, 12));
        row.setBackground(sel
                ? UiUtil.roundedRect(UiUtil.ContextColor(this, R.color.accent_dim), 8, UiUtil.ContextColor(this, R.color.accent), 1, this)
                : UiUtil.roundedRect(android.graphics.Color.TRANSPARENT, 8, 0, 0, this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UiUtil.dp(this, 6);
        row.setLayoutParams(lp);
        row.setOnClickListener(v -> {
            selectedPhan = phan;
            gamesScrollReset = true;
            // Game đang chọn nằm ngoài học phần mới → bỏ chọn, tránh Start nhầm game đang bị ẩn.
            if (selectedGameName != null && phan != null && !phan.equals(phanByGame.get(selectedGameName))) {
                selectedGameName = null; selectedScene = null;
            }
            renderAll();
        });
        return row;
    }

    // ── TAB "TRÒ CHƠI" (tab chính, giữa màn hình): lưới game ──────────────────────────────────
    private int gridColumns() {
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        float mainDp = dm.widthPixels / dm.density - 221f - 28f; // trừ cột học phần (220dp + viền) và lề
        return Math.max(2, Math.min(5, (int) (mainDp / 170f)));
    }

    private void renderGames() {
        final int keepY = gamesScrollReset ? 0 : panelGames.getScrollY();
        gamesScrollReset = false;
        gamesBody.removeAllViews();
        List<GameItem> items = visibleGames();
        if (items.isEmpty()) {
            gamesBody.addView(UiUtil.label(this, "Chưa có mini game cho môn này.", 13f, R.color.text_faint, false));
            return;
        }
        int cols = gridColumns();
        LinearLayout row = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowLp.bottomMargin = UiUtil.dp(this, 10);
                gamesBody.addView(row, rowLp);
            }
            row.addView(buildGameCard(items.get(i)));
        }
        // Hàng cuối thiếu ô → chèn ô trống để các thẻ không bị kéo giãn.
        int rem = items.size() % cols;
        if (rem != 0) {
            for (int k = rem; k < cols; k++) {
                View pad = new View(this);
                pad.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                row.addView(pad);
            }
        }
        panelGames.post(() -> panelGames.scrollTo(0, keepY));
    }

    /** Ảnh nền thẻ game: assets/game_tiles/&lt;name&gt;.jpg (480x288). Cache theo tên; thiếu file → null (thẻ giữ nền màu + chỉ tên). */
    private final Map<String, android.graphics.Bitmap> tileCache = new java.util.HashMap<>();

    private android.graphics.Bitmap tileBitmap(String gameName) {
        if (tileCache.containsKey(gameName)) return tileCache.get(gameName);
        android.graphics.Bitmap bmp = null;
        try (InputStream is = getAssets().open("game_tiles/" + gameName + ".jpg")) {
            bmp = android.graphics.BitmapFactory.decodeStream(is);
        } catch (Exception ignored) { /* không có ảnh cho game này */ }
        tileCache.put(gameName, bmp);
        return bmp;
    }

    /** 1 thẻ game trong lưới. Game chưa có scene thật (isImplemented()==false, placeholder) vẫn chọn/tô sáng
     *  được như thường — chỉ nút BẮT ĐẦU CHƠI bị khoá (xem renderBottomBar) nên bấm không chạy gì. */
    private View buildGameCard(GameItem item) {
        boolean sel = item.name.equals(selectedGameName);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(UiUtil.dp(this, 10), UiUtil.dp(this, 10), UiUtil.dp(this, 10), UiUtil.dp(this, 10));
        card.setBackground(sel
                ? UiUtil.roundedRect(UiUtil.ContextColor(this, R.color.accent_dim), 12, UiUtil.ContextColor(this, R.color.accent), 2, this)
                : UiUtil.roundedRect(UiUtil.ContextColor(this, R.color.panel), 12, UiUtil.ContextColor(this, R.color.border_soft), 1, this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UiUtil.dp(this, 96), 1f);
        lp.leftMargin = lp.rightMargin = UiUtil.dp(this, 5);
        card.setLayoutParams(lp);

        // Tên game: chữ đen viền trắng dày (nổi trên nền ảnh/màu của thẻ).
        com.eduxplore.control.ui.OutlinedTextView name = new com.eduxplore.control.ui.OutlinedTextView(this);
        name.setText(item.displayName);
        name.setTextSize(15f);
        name.setTextColor(0xFF111111);
        name.setTypeface(name.getTypeface(), android.graphics.Typeface.BOLD);
        name.setGravity(Gravity.CENTER);

        android.graphics.Bitmap tile = tileBitmap(item.name);
        if (tile != null) {
            // Có ảnh thẻ (assets/game_tiles/<name>.jpg): ảnh phủ kín, tên game nằm sát đáy. Viền thẻ (chọn/không) giữ nguyên ở lớp ngoài.
            final int border = UiUtil.dp(this, sel ? 3 : 1);
            card.setPadding(border, border, border, border);
            card.setGravity(Gravity.NO_GRAVITY);
            FrameLayout frame = new FrameLayout(this);
            final float radius = UiUtil.dp(this, 10);
            frame.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius); }
            });
            frame.setClipToOutline(true);
            ImageView img = new ImageView(this);
            img.setImageBitmap(tile);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            frame.addView(img, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            nlp.bottomMargin = UiUtil.dp(this, 2);
            frame.addView(name, nlp);
            card.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            card.addView(name);
        }
        // Thẻ chỉ có tên game: học phần đã có cột bên trái để lọc, và danh sách chỉ chứa game chạy được.
        card.setOnClickListener(v -> {
            selectedGameName = item.name;
            selectedScene = item.sceneName;
            renderAll();
        });
        return card;
    }

    // ── BOTTOM BAR (giữa-dưới màn hình): nút điều khiển chính theo scene ─────────────────────
    private void renderBottomBar() {
        bottomBar.removeAllViews();
        if ("select".equals(scene)) {
            // Cỡ START = 1.5x nút cũ (rộng ~192dp→288dp, chữ 13→20sp, đệm dọc 13→20dp).
            boolean hasTest = testLeft != null || testRight != null;
            // Đang ở chế độ TEST: chưa chọn người chơi thì BẮT ĐẦU CHƠI mờ (nút CHỌN NGƯỜI CHƠI sáng).
            boolean canStart = selectedGameName != null && selectedScene != null && !selectedScene.isEmpty() && (!testMode || hasTest);
            TextView startBtn = bigButton("BẮT ĐẦU CHƠI", R.color.good, 0xFF0B1710, 288, 20f, 20);
            startBtn.setEnabled(canStart);
            startBtn.setAlpha(canStart ? 1f : 0.4f);
            startBtn.setOnClickListener(v -> { if (canStart) onStartClicked(); });
            if (!testMode) {
                TextView testBtn = bigButton("TEST", R.color.live, 0xFFFFFFFF, 160, 20f, 20);
                testBtn.setOnClickListener(v -> { testMode = true; renderAll(); openPlayerPicker(); }); // vào TEST → mở luôn danh sách chọn người chơi
                bottomBar.addView(testBtn);
            } else {
                TextView exitBtn = bigButton("THOÁT TEST", R.color.idle, 0xFFFFFFFF, 190, 20f, 20);
                exitBtn.setOnClickListener(v -> { testMode = false; testLeft = testRight = null; renderAll(); });
                TextView pickBtn = bigButton(hasTest ? "CHỌN NGƯỜI CHƠI ✓" : "CHỌN NGƯỜI CHƠI", hasTest ? R.color.good : R.color.live, hasTest ? 0xFF0B1710 : 0xFFFFFFFF, 290, 20f, 20);
                pickBtn.setOnClickListener(v -> openPlayerPicker());
                bottomBar.addView(exitBtn);
                bottomBar.addView(pickBtn);
            }
            bottomBar.addView(startBtn);
        } else if ("playing".equals(scene) && tutorialRunning) {
            // Màn hướng dẫn đang lặp trên máy chiếu → cô bấm để bắt đầu chơi thật.
            // 3 nút: VÀO CHƠI (bỏ qua tutorial như chạm nút BẮT ĐẦU trên sàn), TẠM DỪNG/TIẾP TỤC (đứng hình + tắt âm để cô hướng dẫn),
            // DỪNG HẲN (tắt mini game, về màn chọn game).
            TextView playBtn = bigButton("VÀO CHƠI", R.color.good, 0xFF0B1710, 240, 18f, 20);
            playBtn.setOnClickListener(v -> {
                if (paused) { paused = false; sendToUnity("OnResumeRequested", ""); } // gỡ tạm dừng trước, để game vào chơi có tiếng
                tutorialRunning = false;
                sendToUnity("OnStartPlayRequested", "");
                renderBottomBar();
            });
            TextView pauseBtn = paused
                    ? bigButton("TIẾP TỤC", R.color.good, 0xFF0B1710, 220, 18f, 20)
                    : bigButton("TẠM DỪNG", R.color.accent, 0xFFFFFFFF, 220, 18f, 20);
            pauseBtn.setOnClickListener(v -> onPauseClicked());
            TextView stopBtn = bigButton("DỪNG HẲN", R.color.bad, 0xFFFFFFFF, 220, 18f, 20);
            stopBtn.setOnClickListener(v -> onStopClicked());
            bottomBar.addView(playBtn);
            bottomBar.addView(pauseBtn);
            bottomBar.addView(stopBtn);
        } else if ("playing".equals(scene)) {
            TextView pauseBtn = paused
                    ? bigButton("TIẾP TỤC CHƠI", R.color.good, 0xFF0B1710, 240, 18f, 20)
                    : bigButton("TẠM DỪNG", R.color.accent, 0xFFFFFFFF, 240, 18f, 20);
            TextView stopBtn = bigButton("DỪNG HẲN", R.color.bad, 0xFFFFFFFF, 240, 18f, 20);
            pauseBtn.setOnClickListener(v -> onPauseClicked());
            stopBtn.setOnClickListener(v -> onStopClicked());
            bottomBar.addView(pauseBtn);
            bottomBar.addView(stopBtn);
        } else { // ended
            TextView replayBtn = bigButton("CHƠI LẠI", R.color.good, 0xFF0B1710, 288, 20f, 20);
            replayBtn.setOnClickListener(v -> onStartClicked());
            TextView otherBtn = bigButton("CHỌN GAME KHÁC", R.color.accent, 0xFFFFFFFF, 220, 15f, 20);
            otherBtn.setOnClickListener(v -> {
                scene = "select"; selectedGameName = null; selectedScene = null;
                reportTab = "games"; gamesScrollReset = true;
                renderAll();
            });
            TextView sumBtn = bigButton("TỔNG KẾT", R.color.live, 0xFFFFFFFF, 160, 15f, 20);
            sumBtn.setOnClickListener(v -> showReportView("summary"));
            bottomBar.addView(replayBtn);
            bottomBar.addView(otherBtn);
            bottomBar.addView(sumBtn);
        }
    }

    private TextView bigButton(String text, int bgColorRes, int textColor, int widthDp, float sp, int padV) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(sp);
        btn.setTypeface(btn.getTypeface(), android.graphics.Typeface.BOLD);
        btn.setTextColor(textColor);
        btn.setBackground(UiUtil.roundedRect(UiUtil.ContextColor(this, bgColorRes), 12, 0, 0, this));
        btn.setPadding(0, UiUtil.dp(this, padV), 0, UiUtil.dp(this, padV));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(UiUtil.dp(this, widthDp), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = lp.rightMargin = UiUtil.dp(this, 8);
        btn.setLayoutParams(lp);
        return btn;
    }

    // ── REPORT ZONE (phải, to) ───────────────────────────────────────────────────────────────
    private String reportTab = "games"; // games | roster | competency | history | settings | summary | live

    private void buildReportTabs() {
        String[] tabs = {"games:Trò chơi", "roster:Lớp học", "competency:Năng lực", "history:Lịch sử", "settings:Cài đặt"};
        for (String t : tabs) {
            String[] p = t.split(":");
            TextView tab = new TextView(this);
            tab.setText(p[1]);
            tab.setTextSize(17f);
            tab.setTypeface(tab.getTypeface(), android.graphics.Typeface.BOLD);
            tab.setPadding(UiUtil.dp(this, 14), UiUtil.dp(this, 12), UiUtil.dp(this, 14), UiUtil.dp(this, 12));
            tab.setTag(p[0]);
            tab.setOnClickListener(v -> showReportView((String) v.getTag()));
            reportTabs.addView(tab);
        }
    }

    private void showReportView(String view) {
        reportTab = view;
        reportTabs.setVisibility("playing".equals(scene) ? View.GONE : View.VISIBLE);
        for (int i = 0; i < reportTabs.getChildCount(); i++) {
            TextView tab = (TextView) reportTabs.getChildAt(i);
            boolean active = tab.getTag().equals(view);
            tab.setTextColor(UiUtil.ContextColor(this, active ? R.color.text : R.color.text_dim));
            // Tab "Trò chơi" chỉ có lúc chọn game; sau khi chơi xong muốn đổi game thì bấm CHỌN GAME KHÁC.
            if ("games".equals(tab.getTag())) tab.setVisibility("select".equals(scene) ? View.VISIBLE : View.GONE);
        }
        panelGames.setVisibility("games".equals(view) ? View.VISIBLE : View.GONE);
        panelRoster.setVisibility("roster".equals(view) ? View.VISIBLE : View.GONE);
        panelCompetency.setVisibility("competency".equals(view) ? View.VISIBLE : View.GONE);
        panelHistory.setVisibility("history".equals(view) ? View.VISIBLE : View.GONE);
        panelLive.setVisibility("live".equals(view) ? View.VISIBLE : View.GONE);
        panelSummary.setVisibility("summary".equals(view) ? View.VISIBLE : View.GONE);
        panelSettings.setVisibility("settings".equals(view) ? View.VISIBLE : View.GONE);
        if ("summary".equals(view)) renderSummary();
        if ("settings".equals(view)) renderSettings();
    }

    private void renderReportZone() {
        if ("playing".equals(scene)) { showReportView("live"); renderLive(); return; }
        boolean selecting = "select".equals(scene);
        String view = reportTab;
        if (view.equals("live") || view.equals("summary")) view = selecting ? "games" : "roster";
        else if (view.equals("games") && !selecting) view = "roster";
        showReportView(view);
        renderGames();
        renderRoster();
        renderCompetencyChips();
        renderHistory();
    }

    // ── Số liệu học sinh THẬT (ClassRepo = lớp/học sinh, ScoreStore = kết quả chơi) ───────────
    private static class Row {
        final ClassRepo.Student s;
        final Map<String, int[]> phan; // học phần -> {tổng đúng, tổng đã chơi}
        Row(ClassRepo.Student s, Map<String, int[]> phan) { this.s = s; this.phan = phan; }
        boolean played() {
            for (int[] t : phan.values()) if (t[1] > 0) return true;
            return false;
        }
    }

    private List<Row> classRows() {
        List<Row> out = new ArrayList<>();
        for (ClassRepo.Student s : roster.inClass(classKey)) out.add(new Row(s, scoreStore.phanScores(s.name)));
        return out;
    }

    private List<Row> playedRows() {
        List<Row> out = new ArrayList<>();
        for (Row r : classRows()) if (r.played()) out.add(r);
        return out;
    }

    /** Điểm trung bình các học phần ĐÃ CHƠI thuộc môn `cat` (thang 100); -1 = chưa chơi học phần nào của môn. */
    private int categoryScore(Row r, int cat) {
        int sum = 0, n = 0;
        for (Map.Entry<String, int[]> e : r.phan.entrySet()) {
            Integer c = phanCategory.get(e.getKey());
            int sc = ScoreStore.scorePct(e.getValue()[0], e.getValue()[1]);
            if (c != null && c == cat && sc >= 0) { sum += sc; n++; }
        }
        return n == 0 ? -1 : Math.round(sum / (float) n);
    }

    /** Điểm tổng = trung bình các MÔN đã có điểm (môn chưa chơi không tính); -1 = chưa chơi gì. */
    private int totalScore(Row r) {
        int sum = 0, n = 0;
        for (int c = 0; c < categoryNames.length; c++) {
            int sc = categoryScore(r, c);
            if (sc >= 0) { sum += sc; n++; }
        }
        return n == 0 ? -1 : Math.round(sum / (float) n);
    }

    /** Điểm 1 học phần (50 round gần nhất); -1 = chưa chơi học phần đó. */
    private int phanScore(Row r, String phan) {
        int[] t = phan == null ? null : r.phan.get(phan);
        return t == null ? -1 : ScoreStore.scorePct(t[0], t[1]);
    }

    /** Học phần của game đang chọn (null = chưa chọn game). */
    private String currentPhan() {
        if (selectedGameName == null) return null;
        String p = phanByGame.get(selectedGameName);
        return p != null ? p : selectedGameName;
    }

    private boolean phanScopeAvailable() { return currentPhan() != null; }

    private String scopeLabel() {
        switch (rosterScope) {
            case 0: return "Tất cả các môn";
            case 2: return "Phần " + currentPhan();
            default: return "Môn " + (categoryNames.length > domain ? categoryNames[domain] : "—");
        }
    }

    /** Điểm theo kiểu đang chọn ở ô chọn; -1 = chưa có điểm (nơi hiển thị in "-", KHÔNG đưa vào trung bình). */
    private int scopeScore(Row r) {
        switch (rosterScope) {
            case 0: return totalScore(r);
            case 2: return phanScore(r, currentPhan());
            default: return categoryScore(r, domain);
        }
    }

    /** Môn có điểm thấp nhất trong các môn đã có điểm; -1 nếu chưa có môn nào. */
    private int weakestCategory(Row r) {
        int best = -1, bestScore = Integer.MAX_VALUE;
        for (int c = 0; c < categoryNames.length; c++) {
            int sc = categoryScore(r, c);
            if (sc >= 0 && sc < bestScore) { bestScore = sc; best = c; }
        }
        return best;
    }

    private TextView emptyNote(String text) {
        TextView tv = UiUtil.label(this, text, 12.5f, R.color.text_faint, false);
        tv.setPadding(0, UiUtil.dp(this, 14), 0, 0);
        return tv;
    }

    // ── Tab "Lớp học": Tên + 1 cột Điểm (theo ô chọn Tất cả/Môn/Phần) + [Lượt] ───────────────────
    private void renderRoster() {
        if (rosterScope == 2 && !phanScopeAvailable()) rosterScope = 1;
        scopeBtn.setText("Điểm theo:  " + scopeLabel() + "   ⟳");

        List<Row> all = classRows();
        List<Row> played = new ArrayList<>();
        for (Row r : all) if (r.played()) played.add(r);

        notPlayedStrip.setVisibility(View.GONE); // học sinh chưa chơi giờ vẫn nằm trong bảng (điểm "-")

        boolean showGameCol = "select".equals(scene) && selectedGameName != null;
        gamePreviewStrip.setVisibility(showGameCol ? View.VISIBLE : View.GONE);
        if (showGameCol) gamePreviewStrip.setText("Đang xem số lượt đã chơi " + displayNameOf(selectedGameName) + " — cột \"Lượt\".");

        rosterHeader.removeAllViews();
        rosterHeader.addView(headerCell("Học sinh", "name", new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f)));
        rosterHeader.addView(headerCell("Điểm", "score", new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f)));
        if (showGameCol) rosterHeader.addView(headerCell("Lượt", null, new LinearLayout.LayoutParams(UiUtil.dp(this, 46), ViewGroup.LayoutParams.WRAP_CONTENT)));

        // Hiện CẢ lớp (kể cả bạn chưa chơi gì). Sắp theo điểm thì bạn chưa có điểm (-1) luôn nằm cuối, bất kể chiều sort.
        List<Row> rows = new ArrayList<>(all);
        final int dir = rosterSortDir;
        java.util.Collections.sort(rows, (a, b) -> {
            if ("name".equals(rosterSortKey)) return a.s.display.compareTo(b.s.display) * dir;
            int sa = scopeScore(a), sb = scopeScore(b);
            if ((sa < 0) != (sb < 0)) return sa < 0 ? 1 : -1;
            int cmp = Integer.compare(sa, sb) * dir;
            return cmp != 0 ? cmp : a.s.display.compareTo(b.s.display);
        });

        rosterBody.removeAllViews();
        if (classKey == null) {
            rosterBody.addView(emptyNote("Chưa có lớp nào. Tạo lớp và thêm học sinh ở mục \"Quản lý lớp\"."));
            return;
        }
        if (all.isEmpty()) {
            rosterBody.addView(emptyNote("Lớp này chưa có học sinh. Thêm học sinh ở mục \"Quản lý lớp\"."));
            return;
        }
        for (Row s : rows) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, UiUtil.dp(this, 7), 0, UiUtil.dp(this, 7));
            row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout nameCell = new LinearLayout(this);
            nameCell.setOrientation(LinearLayout.HORIZONTAL);
            nameCell.setGravity(Gravity.CENTER_VERTICAL);
            nameCell.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f));
            TextView av = UiUtil.makeAvatar(this, initialsOf(s.s.display), 26);
            LinearLayout.LayoutParams avLp = (LinearLayout.LayoutParams) av.getLayoutParams();
            avLp.rightMargin = UiUtil.dp(this, 8);
            nameCell.addView(av);
            TextView nm = UiUtil.label(this, s.s.display, 13f, R.color.text, true);
            nameCell.addView(nm);
            row.addView(nameCell);

            // Chưa có điểm ở phạm vi đang chọn (-1) → thanh rỗng + "-" (chưa có điểm, không phải 0).
            int sc = scopeScore(s);
            boolean weakest = rosterScope == 1 && sc >= 0 && weakestCategory(s) == domain;
            View scoreCell = UiUtil.makeBarCell(this, sc, weakest);
            scoreCell.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f));
            row.addView(scoreCell);

            if (showGameCol) {
                int plays = scoreStore.plays(s.s.name, selectedGameName);
                TextView gameCell = UiUtil.label(this, plays > 0 ? String.valueOf(plays) : "—", 12f, R.color.accent, false);
                gameCell.setGravity(Gravity.END);
                gameCell.setLayoutParams(new LinearLayout.LayoutParams(UiUtil.dp(this, 46), ViewGroup.LayoutParams.WRAP_CONTENT));
                row.addView(gameCell);
            }

            final int playedIdx = played.indexOf(s);
            if (playedIdx >= 0) row.setOnClickListener(v -> { // chưa chơi gì → chưa có gì để xem ở tab Năng lực
                compStudentIndex = playedIdx;
                showReportView("competency");
                renderCompetencyChips();
            });
            rosterBody.addView(row);

            View divider = new View(this);
            divider.setBackgroundColor(UiUtil.ContextColor(this, R.color.border_soft));
            divider.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiUtil.dp(this, 1)));
            rosterBody.addView(divider);
        }
    }

    private TextView headerCell(String text, String sortKey, LinearLayout.LayoutParams lp) {
        TextView th = new TextView(this);
        String arrow = sortKey != null && sortKey.equals(rosterSortKey) ? (rosterSortDir == 1 ? " ▴" : " ▾") : "";
        th.setText(text + arrow);
        th.setTextSize(10.5f);
        th.setTypeface(th.getTypeface(), android.graphics.Typeface.BOLD);
        th.setTextColor(UiUtil.ContextColor(this, sortKey != null && sortKey.equals(rosterSortKey) ? R.color.accent : R.color.text_faint));
        th.setLayoutParams(lp);
        if (sortKey != null) {
            th.setOnClickListener(v -> {
                if (sortKey.equals(rosterSortKey)) rosterSortDir *= -1;
                else { rosterSortKey = sortKey; rosterSortDir = "name".equals(sortKey) ? 1 : -1; }
                renderRoster();
            });
        }
        return th;
    }

    // ── Tab "Năng lực": điểm từng HỌC PHẦN đã chơi của 1 học sinh ───────────────────────────
    private void renderCompetencyChips() {
        List<Row> played = playedRows();
        if (compStudentIndex >= played.size()) compStudentIndex = 0;
        compChips.removeAllViews();
        for (int i = 0; i < played.size(); i++) {
            ClassRepo.Student s = played.get(i).s;
            boolean sel = i == compStudentIndex;
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(UiUtil.dp(this, 6), UiUtil.dp(this, 6), UiUtil.dp(this, 10), UiUtil.dp(this, 6));
            chip.setBackground(sel
                    ? UiUtil.pill(UiUtil.ContextColor(this, R.color.accent_dim), UiUtil.ContextColor(this, R.color.accent), 1, this)
                    : UiUtil.pill(UiUtil.ContextColor(this, R.color.panel2), 0, 0, this));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = UiUtil.dp(this, 6);
            chip.setLayoutParams(lp);
            TextView av = UiUtil.makeAvatar(this, initialsOf(s.display), 20);
            LinearLayout.LayoutParams avLp = (LinearLayout.LayoutParams) av.getLayoutParams();
            avLp.rightMargin = UiUtil.dp(this, 8);
            chip.addView(av);
            chip.addView(UiUtil.label(this, s.display, 12f, sel ? R.color.text : R.color.text_dim, true));
            final int idx = i;
            chip.setOnClickListener(v -> { compStudentIndex = idx; renderCompetencyChips(); });
            compChips.addView(chip);
        }
        renderCompetency();
    }

    private void renderCompetency() {
        List<Row> played = playedRows();
        compScoreList.removeAllViews();
        if (played.isEmpty()) { compName.setText("—"); compFlags.setText(""); return; }
        Row r = played.get(Math.min(compStudentIndex, played.size() - 1));
        compName.setText(r.s.display);
        int total = totalScore(r);
        compFlags.setText(total < 0 ? "" : "Điểm trung bình các môn đã chơi: " + total);

        // Chỉ liệt kê học phần ĐÃ CHƠI; học phần điểm thấp nhất tô đỏ (chỉ khi có ≥2 học phần để so).
        List<Map.Entry<String, int[]>> entries = new ArrayList<>();
        for (Map.Entry<String, int[]> e : r.phan.entrySet()) if (e.getValue()[1] > 0) entries.add(e);
        int minScore = Integer.MAX_VALUE;
        for (Map.Entry<String, int[]> e : entries) minScore = Math.min(minScore, ScoreStore.scorePct(e.getValue()[0], e.getValue()[1]));

        for (Map.Entry<String, int[]> e : entries) {
            int sc = ScoreStore.scorePct(e.getValue()[0], e.getValue()[1]);
            boolean isMin = entries.size() > 1 && sc == minScore;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, UiUtil.dp(this, 8), 0, UiUtil.dp(this, 8));

            // "So sánh số · 3/5" = học phần · số câu đúng / số câu đã chơi.
            TextView cname = UiUtil.label(this, e.getKey() + " · " + e.getValue()[0] + "/" + e.getValue()[1], 12.5f,
                    isMin ? R.color.bad : R.color.text_dim, isMin);
            cname.setLayoutParams(new LinearLayout.LayoutParams(UiUtil.dp(this, 170), ViewGroup.LayoutParams.WRAP_CONTENT));
            row.addView(cname);

            LinearLayout barCell = UiUtil.makeBarCell(this, sc, isMin);
            barCell.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(barCell);

            View divider = new View(this);
            divider.setBackgroundColor(UiUtil.ContextColor(this, R.color.border_soft));
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiUtil.dp(this, 1));
            compScoreList.addView(row);
            compScoreList.addView(divider, dLp);
        }
    }

    // ── Tab "Lịch sử": chọn 1 học sinh → các ván theo ngày → bấm 1 ván để xem TỪNG CÂU ────────
    private void renderHistory() {
        historyBody.removeAllViews();
        List<ClassRepo.Student> studs = roster.inClass(classKey);
        if (studs.isEmpty()) { historyBody.addView(emptyNote("Lớp này chưa có học sinh.")); return; }

        ClassRepo.Student picked = null;
        for (ClassRepo.Student st : studs) if (st.name.equals(historyStudent)) picked = st;
        if (picked == null) {
            for (ClassRepo.Student st : studs) if (picked == null && !scoreStore.roundsOf(st.name).isEmpty()) picked = st;
            if (picked == null) picked = studs.get(0);
            historyStudent = picked.name;
        }

        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        for (ClassRepo.Student st : studs) {
            boolean sel = st.name.equals(historyStudent);
            TextView chip = UiUtil.label(this, st.display, 12.5f, sel ? R.color.accent : R.color.text_dim, true);
            chip.setPadding(UiUtil.dp(this, 12), UiUtil.dp(this, 7), UiUtil.dp(this, 12), UiUtil.dp(this, 7));
            chip.setBackground(sel
                    ? UiUtil.pill(UiUtil.ContextColor(this, R.color.accent_dim), UiUtil.ContextColor(this, R.color.accent), 1, this)
                    : UiUtil.pill(UiUtil.ContextColor(this, R.color.panel2), 0, 0, this));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = UiUtil.dp(this, 6);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> { historyStudent = st.name; renderHistory(); });
            chips.addView(chip);
        }
        hs.addView(chips);
        LinearLayout.LayoutParams hsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hsLp.bottomMargin = UiUtil.dp(this, 10);
        historyBody.addView(hs, hsLp);

        List<ScoreStore.Record> rounds = scoreStore.roundsOf(historyStudent); // mới trước
        if (rounds.isEmpty()) { historyBody.addView(emptyNote(picked.display + " chưa có câu nào được ghi lại.")); return; }

        // gom theo ván (session), giữ thứ tự mới → cũ
        Map<Long, List<ScoreStore.Record>> bySession = new LinkedHashMap<>();
        for (ScoreStore.Record r : rounds) {
            List<ScoreStore.Record> l = bySession.get(r.session);
            if (l == null) { l = new ArrayList<>(); bySession.put(r.session, l); }
            l.add(r);
        }
        java.text.SimpleDateFormat dayFmt = new java.text.SimpleDateFormat("EEEE dd/MM/yyyy", new java.util.Locale("vi"));
        java.text.SimpleDateFormat timeFmt = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US);
        String lastDay = null;
        for (Map.Entry<Long, List<ScoreStore.Record>> e : bySession.entrySet()) {
            final long sid = e.getKey();
            List<ScoreStore.Record> sr = e.getValue();               // mới → cũ
            ScoreStore.Record first = sr.get(sr.size() - 1);          // câu đầu tiên của ván
            String day = dayFmt.format(new java.util.Date(first.time));
            if (!day.equals(lastDay)) {
                lastDay = day;
                TextView dh = UiUtil.label(this, day, 12f, R.color.text_faint, true);
                dh.setPadding(0, UiUtil.dp(this, 10), 0, UiUtil.dp(this, 4));
                historyBody.addView(dh);
            }
            int ok = 0; float totalSec = 0;
            for (ScoreStore.Record r : sr) { if (r.correct) ok++; totalSec += r.sec; }
            boolean open = openSessions.contains(sid);

            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(UiUtil.dp(this, 8), UiUtil.dp(this, 9), UiUtil.dp(this, 8), UiUtil.dp(this, 9));
            head.setBackground(UiUtil.pill(UiUtil.ContextColor(this, R.color.panel2), 0, 0, this));
            head.addView(cellText(timeFmt.format(new java.util.Date(first.time)), 48, R.color.text_faint));
            head.addView(cellText(displayNameOf(first.game), 0, R.color.text));
            TextView mark = cellText(ok + "/" + sr.size(), 52, ok * 2 >= sr.size() ? R.color.good : R.color.bad);
            mark.setGravity(Gravity.CENTER);
            head.addView(mark);
            TextView avg = cellText(String.format(java.util.Locale.US, "%.1fs", totalSec / sr.size()), 52, R.color.text_dim);
            avg.setGravity(Gravity.END);
            head.addView(avg);
            head.addView(cellText(open ? "▾" : "▸", 22, R.color.accent));
            head.setOnClickListener(v -> {
                if (!openSessions.remove(sid)) openSessions.add(sid);
                renderHistory();
            });
            LinearLayout.LayoutParams headLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            headLp.bottomMargin = UiUtil.dp(this, 4);
            historyBody.addView(head, headLp);

            if (!open) continue;
            for (int i = sr.size() - 1; i >= 0; i--) {                // cũ → mới = đúng thứ tự câu
                ScoreStore.Record r = sr.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setPadding(UiUtil.dp(this, 14), UiUtil.dp(this, 7), UiUtil.dp(this, 8), UiUtil.dp(this, 7));

                LinearLayout left = new LinearLayout(this);
                left.setOrientation(LinearLayout.VERTICAL);
                left.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                String q = r.question == null || r.question.isEmpty() ? "Câu hỏi media" : r.question;
                left.addView(UiUtil.label(this, "Câu " + r.round + ": " + q, 12.5f, R.color.text, true));
                left.addView(UiUtil.label(this, "Chọn: " + (r.answer == null || r.answer.isEmpty() ? "—" : r.answer),
                        12f, r.correct ? R.color.good : R.color.bad, false));
                if (!r.correct && r.correctAnswer != null && !r.correctAnswer.isEmpty())
                    left.addView(UiUtil.label(this, "Đúng: " + r.correctAnswer, 12f, R.color.text_dim, false));
                row.addView(left);

                LinearLayout right = new LinearLayout(this);
                right.setOrientation(LinearLayout.VERTICAL);
                right.setGravity(Gravity.END);
                right.setLayoutParams(new LinearLayout.LayoutParams(UiUtil.dp(this, 64), ViewGroup.LayoutParams.WRAP_CONTENT));
                right.addView(UiUtil.label(this, r.correct ? "✓ Đúng" : "✗ Sai", 12f, r.correct ? R.color.good : R.color.bad, true));
                right.addView(UiUtil.label(this, String.format(java.util.Locale.US, "%.1fs", r.sec), 11.5f, R.color.text_dim, false));
                row.addView(right);
                historyBody.addView(row);

                View divider = new View(this);
                divider.setBackgroundColor(UiUtil.ContextColor(this, R.color.border_soft));
                historyBody.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiUtil.dp(this, 1)));
            }
        }
    }

    private TextView cellText(String text, int widthDp, int colorRes) {
        TextView tv = UiUtil.label(this, text, 12.5f, colorRes, false);
        tv.setLayoutParams(widthDp > 0
                ? new LinearLayout.LayoutParams(UiUtil.dp(this, widthDp), ViewGroup.LayoutParams.WRAP_CONTENT)
                : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return tv;
    }

    // ── Scene "ended", bấm "Tổng kết": thẻ tóm tắt ván vừa xong ─────────────────────────────
    /** Tab "TỔNG KẾT" (nút riêng ở sidebar lúc "ended") — điểm TỔNG theo bên + breakdown từng
     *  người chơi thật. Trước đây dùng liveLeftName/liveRightName làm nhãn "Điểm X/Y" — SAI logic
     *  đã xác nhận qua báo cáo thực tế: đó là tên NGƯỜI CUỐI CÙNG được nhận diện ở mỗi bên, không
     *  đại diện được cho cả đội (1 bên có thể nhiều bạn thay phiên chơi). Đổi nhãn thành "Đội
     *  trái/phải" trung lập + thêm breakdown thật từng người (liveLeftPlayers/liveRightPlayers,
     *  cùng data với panel_live lúc đang chơi, UpdateLivePlayers() từ Unity) — đây cũng là nơi
     *  DUY NHẤT hiện breakdown chi tiết giờ, thay cho panel tương tự trước đặt nhầm bên màn chiếu
     *  (display phụ, Unity ScoreScene) — đã bỏ bên đó, kéo hết về tablet (display 0) theo đúng
     *  yêu cầu: giáo viên xem chi tiết trên tablet, màn chiếu chỉ cần tổng điểm cho học sinh. */
    private void renderSummary() {
        summaryCard.removeAllViews();
        summaryCard.addView(UiUtil.label(this, selectedGameName != null ? displayNameOf(selectedGameName) : "—", 19f, R.color.text, true));

        String[][] rows = {
                {"Thời lượng", durationText()},
                {"Điểm Đội đỏ / Đội xanh", liveRightScore + " – " + liveLeftScore},
        };
        for (String[] r : rows) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = UiUtil.dp(this, 10);
            row.setLayoutParams(rowLp);
            TextView k = UiUtil.label(this, r[0], 13f, R.color.text_dim, false);
            k.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView v = UiUtil.label(this, r[1], 13f, R.color.text, true);
            row.addView(k);
            row.addView(v);
            summaryCard.addView(row);
            View divider = new View(this);
            divider.setBackgroundColor(UiUtil.ContextColor(this, R.color.border_soft));
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiUtil.dp(this, 1));
            dLp.topMargin = UiUtil.dp(this, 10);
            summaryCard.addView(divider, dLp);
        }

        LinearLayout breakdownRow = new LinearLayout(this);
        breakdownRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams breakdownLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        breakdownLp.topMargin = UiUtil.dp(this, 4);
        breakdownRow.setLayoutParams(breakdownLp);
        breakdownRow.addView(buildSummaryPlayerColumn("Đội đỏ", liveRightPlayers, R.color.bad));
        View colGap = new View(this);
        colGap.setLayoutParams(new LinearLayout.LayoutParams(UiUtil.dp(this, 16), 1));
        breakdownRow.addView(colGap);
        breakdownRow.addView(buildSummaryPlayerColumn("Đội xanh", liveLeftPlayers, R.color.live));
        summaryCard.addView(breakdownRow);
    }

    /** "m:ss" của ván vừa xong; "—" nếu chưa có ván nào. Đang chơi thì tính tới hiện tại. */
    private String durationText() {
        if (gameStartMs <= 0) return "—";
        long end = gameEndMs > 0 ? gameEndMs : System.currentTimeMillis();
        long ms = Math.max(0, end - gameStartMs - pausedAccumMs);
        long sec = ms / 1000;
        return String.format(java.util.Locale.US, "%d:%02d", sec / 60, sec % 60);
    }

    private LinearLayout buildSummaryPlayerColumn(String label, List<LivePlayer> players, int accentColorRes) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView header = UiUtil.label(this, label, 12.5f, accentColorRes, true);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headerLp.bottomMargin = UiUtil.dp(this, 6);
        header.setLayoutParams(headerLp);
        col.addView(header);

        if (players == null || players.isEmpty()) {
            col.addView(UiUtil.label(this, "(chưa nhận diện được ai)", 11.5f, R.color.text_faint, false));
            return col;
        }
        for (int i = 0; i < players.size(); i++) {
            LivePlayer p = players.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = UiUtil.dp(this, i == 0 ? 0 : 8);
            row.setLayoutParams(rowLp);
            // Số CÂU ĐÚNG, không gọi là "điểm": điểm đội = câu đúng x điểm/câu của game (có game >1 điểm/câu) nên tổng
            // câu đúng của các bạn không phải lúc nào cũng bằng điểm đội.
            row.addView(UiUtil.label(this, (i + 1) + ". " + p.name + " — " + p.correct + "/" + p.answered + " câu đúng", 12.5f, R.color.text, true));
            row.addView(UiUtil.label(this, "TB " + String.format(java.util.Locale.US, "%.1f", p.avgTime) + "s/câu"
                    + (p.correct > 0 ? " · đúng TB " + String.format(java.util.Locale.US, "%.1f", p.avgCorrectTime) + "s" : ""), 10.5f, R.color.text_faint, false));
            col.addView(row);
        }
        return col;
    }

    // ── Scene "playing": live team view — tên/điểm/breakdown từng người ĐỀU THẬT, từ
    //    UpdateReport()/UpdateLivePlayers() (GameControlBridge bên Unity, cùng nhịp 1s) ────────
    private void renderLive() {
        // Cùng quy ước với thanh trên: đội đỏ (bên phải trong game) ở cột trái, đội xanh ở cột phải.
        buildLiveSide(liveSideLeft, "Đội đỏ", liveRightName, liveRightScore, liveRightPlayers, R.color.bad);
        buildLiveSide(liveSideRight, "Đội xanh", liveLeftName, liveLeftScore, liveLeftPlayers, R.color.live);
    }

    private void buildLiveSide(LinearLayout side, String teamLabel, String playingName, String scoreText,
                                List<LivePlayer> members, int accentColorRes) {
        side.removeAllViews();
        View topBorder = new View(this);
        topBorder.setBackgroundColor(UiUtil.ContextColor(this, accentColorRes));
        side.addView(topBorder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiUtil.dp(this, 3)));

        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams nameRowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nameRowLp.topMargin = UiUtil.dp(this, 14);
        // Lúc đang chơi cột này rộng rãi: tên người chơi to gấp đôi (14sp → 28sp), nhãn đội nhỏ phía trên.
        LinearLayout nameCol = new LinearLayout(this);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        nameCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nameCol.addView(UiUtil.label(this, teamLabel + "  ·  Đang chơi", 12f, R.color.text_dim, false));
        nameCol.addView(UiUtil.label(this, playingName, 28f, R.color.text, true));
        nameRow.addView(nameCol);
        nameRow.setLayoutParams(nameRowLp);
        side.addView(nameRow);

        TextView score = UiUtil.label(this, scoreText, 36f, R.color.text, true);
        LinearLayout.LayoutParams scoreLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scoreLp.topMargin = UiUtil.dp(this, 10);
        score.setLayoutParams(scoreLp);
        side.addView(score);
        TextView scoreLabel = UiUtil.label(this, "tổng điểm nhóm", 10.5f, R.color.text_faint, false);
        side.addView(scoreLabel);

        android.widget.HorizontalScrollView turnScroll = new android.widget.HorizontalScrollView(this);
        LinearLayout.LayoutParams turnScrollLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        turnScrollLp.topMargin = UiUtil.dp(this, 14);
        turnScroll.setLayoutParams(turnScrollLp);
        LinearLayout turnRow = new LinearLayout(this);
        turnRow.setOrientation(LinearLayout.HORIZONTAL);
        turnScroll.addView(turnRow);
        if (members.isEmpty()) {
            turnRow.addView(UiUtil.label(this, "(chưa nhận diện được ai)", 10.5f, R.color.text_faint, false));
        }
        for (LivePlayer m : members) {
            LinearLayout av = new LinearLayout(this);
            av.setOrientation(LinearLayout.VERTICAL);
            av.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            avLp.rightMargin = UiUtil.dp(this, 16);
            av.setLayoutParams(avLp);
            // Tên thường gọi đầy đủ, cỡ gấp đôi (9.5sp → 19sp), thay cho vòng tròn 2 chữ cái viết tắt.
            TextView tname = UiUtil.label(this, m.display, 19f, R.color.text, true);
            tname.setGravity(Gravity.CENTER);
            av.addView(tname);
            // "3đ · 5c" = 3 điểm / 5 câu đã trả lời — số liệu THẬT từ PlayerRecognitionService,
            // không phải tổng lượt chơi mock cả lớp như trước.
            TextView cnt = UiUtil.label(this, m.correct + "đ · " + m.answered + "c", 11f, R.color.text_faint, false);
            cnt.setGravity(Gravity.CENTER);
            av.addView(cnt);
            turnRow.addView(av);
        }
        side.addView(turnScroll);
    }

    /** 2 chữ cái đầu tên + họ, cùng quy ước với ClassManagementActivity.initialOf() (Kotlin) —
     *  viết riêng ở đây vì 2 file khác module/ngôn ngữ, không share trực tiếp được. */
    private static String initialsOf(String name) {
        if (name == null) return "?";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) return "?";
        String first = parts[0].substring(0, 1).toUpperCase();
        if (parts.length > 1 && !parts[parts.length - 1].isEmpty()) {
            return first + parts[parts.length - 1].substring(0, 1).toUpperCase();
        }
        return first;
    }

    // =========================================================================================
    // Start/Pause/Stop — logic Unity THẬT (không đổi so với trước), chỉ đổi phần cập nhật UI.
    // =========================================================================================
    private Display findSecondaryDisplay() {
        DisplayManager dm = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        if (dm == null) return null;
        for (Display d : dm.getDisplays()) {
            if (d.getDisplayId() == Display.DEFAULT_DISPLAY) continue;
            if ((d.getFlags() & Display.FLAG_PRESENTATION) != 0) return d;
        }
        return null;
    }

    private void onStartClicked() {
        // Chế độ TEST: 2 tên đã nhập ở hộp TEST → dùng luôn (bỏ qua gọi tên theo tổ), GIỮ NGUYÊN qua các game đến khi THOÁT TEST.
        if (testLeft != null || testRight != null) {
            try {
                JSONObject pj = new JSONObject().put("left", testLeft != null ? testLeft : "").put("right", testRight != null ? testRight : "");
                // Chỉ chọn 1 đội → báo "solo": game hỗ trợ sẽ chỉ chạy bên đó, bên kia chỉ hiện nền.
                if (testLeft != null && testRight == null) pj.put("solo", "left");
                else if (testRight != null && testLeft == null) pj.put("solo", "right");
                pj.put("test", true); // Unity: không nhận diện mặt, slot trống = tên mặc định
                if (classKey != null) pj.put("cls", classKey); // lớp của 2 bạn: ghi vào log để trang xem trực tiếp lọc theo lớp
                pendingPlayersJson = pj.toString();
            } catch (org.json.JSONException e) { pendingPlayersJson = ""; }
            startGame(false);
            return;
        }
        // Lớp đã chia tổ + bật "máy gọi tên": hiện hộp gọi tên 2 bạn vào vị trí rồi mới vào game. Lớp chưa chia tổ = như cũ.
        callNames.setClass(classKey, roster.inClass(classKey));
        if (selectedScene != null && settingsStore.callNames == 1 && callNames.hasGroups() && callNames.current() != null) {
            showCallNamesDialog();
            return;
        }
        pendingPlayersJson = "";
        startGame(false);
    }

    /** Sau 1 ván, quyền nhận bàn phím có thể còn nằm ở UnityPlayerActivity (màn chiếu) → showSoftInput bị bỏ qua.
     *  Đưa task của tablet lên đầu để lấy lại focus rồi mới gọi bàn phím. */
    private void showKeyboard(final EditText et) {
        final android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm == null) return;
        Log.i(TAG, "showKeyboard: windowFocus=" + hasWindowFocus() + " imeActive=" + imm.isActive(et));
        try {
            ((android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE)).moveTaskToFront(getTaskId(), 0);
        } catch (SecurityException e) {
            Log.w(TAG, "moveTaskToFront: " + e);
        }
        et.postDelayed(() -> {
            if (!et.isAttachedToWindow() || !et.hasFocus()) return;
            imm.restartInput(et);
            imm.showSoftInput(et, 0);
        }, 150);
    }

    /** CHỌN NGƯỜI CHƠI: mở THẲNG danh sách lớp. Bạn chưa có tên thì bấm "+ Học sinh". */
    private void openPlayerPicker() {
        if (classKey == null) { android.widget.Toast.makeText(this, "Chọn lớp trước khi chọn người chơi", android.widget.Toast.LENGTH_SHORT).show(); return; }
        final String[] before = {testLeft, testRight}; // 0 = XANH, 1 = ĐỎ
        for (int t = 0; t < 2; t++) {
            boolean inClass = false;
            for (ClassRepo.Student st : roster.inClass(classKey)) if (st.name.equals(before[t])) inClass = true;
            if (!inClass) before[t] = null;
        }
        java.util.function.BiConsumer<ClassRepo.Student, ClassRepo.Student> apply = (red, blue) -> {
            // Ô trống: chỉ xoá bạn vừa bỏ chọn trong danh sách, tên ngoài danh sách thì giữ.
            if (blue != null) testLeft = blue.name; else if (before[0] != null) testLeft = null;
            if (red != null) testRight = red.name; else if (before[1] != null) testRight = null;
            renderAll();
        };
        showClassList(before[1], before[0], apply);
    }

    private boolean listByFullName = false, listAscending = true, listFewFirst = false; // nhớ cách sắp giữa các lần mở

    /** So tên tiếng Việt như Quản lý lớp: TÊN trước, rồi tên đệm, rồi họ (so từng tiếng từ cuối lên). */
    private static int compareVnName(String a, String b) {
        java.text.Collator vi = java.text.Collator.getInstance(java.util.Locale.forLanguageTag("vi"));
        vi.setStrength(java.text.Collator.PRIMARY);
        String[] x = a.trim().split("\\s+"), y = b.trim().split("\\s+");
        for (int i = 1; i <= Math.min(x.length, y.length); i++) {
            int r = vi.compare(x[x.length - i], y[y.length - i]);
            if (r != 0) return r;
        }
        return x.length - y.length;
    }

    /** Danh sách học sinh TOÀN MÀN HÌNH, chọn luôn 2 bạn (bạn đầu = ĐỎ, bạn sau = XANH). Đủ 2 bạn mà chạm bạn khác thì
     *  thay người được chọn LÂU NHẤT; chạm lại tên đang chọn = bỏ. OK trả về (đỏ, xanh), ô trống = null. */
    private void showClassList(String redKey, String blueKey, java.util.function.BiConsumer<ClassRepo.Student, ClassRepo.Student> onOk) {
        final ViewGroup content = findViewById(android.R.id.content);
        final LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(UiUtil.ContextColor(this, R.color.bg));
        screen.setClickable(true);
        screen.setElevation(UiUtil.dp(this, 12));
        int pad = UiUtil.dp(this, 14);
        screen.setPadding(pad, UiUtil.dp(this, 10), pad, 0);

        final List<ClassRepo.Student> students = new ArrayList<>(roster.inClass(classKey));
        java.util.Calendar day = java.util.Calendar.getInstance();
        day.set(java.util.Calendar.HOUR_OF_DAY, 0);
        day.set(java.util.Calendar.MINUTE, 0);
        day.set(java.util.Calendar.SECOND, 0);
        day.set(java.util.Calendar.MILLISECOND, 0);
        final java.util.Map<String, Integer> today = scoreStore.playsSince(day.getTimeInMillis());

        final int RED = 0, BLUE = 1;
        final int[] colors = {R.color.bad, R.color.live};
        final String[] picked = {redKey, blueKey};
        final java.util.ArrayList<Integer> order = new java.util.ArrayList<>(); // ô được chọn trước đứng đầu
        for (int k = 0; k < 2; k++) if (picked[k] != null) order.add(k);
        final Runnable[] fill = new Runnable[1];
        final java.util.function.Consumer<String> tap = key -> {
            int slot = key.equals(picked[RED]) ? RED : key.equals(picked[BLUE]) ? BLUE : -1;
            if (slot >= 0) {
                picked[slot] = null;
                order.remove(Integer.valueOf(slot));
            } else {
                int target = picked[RED] == null ? RED : picked[BLUE] == null ? BLUE : order.get(0);
                picked[target] = key;
                order.remove(Integer.valueOf(target));
                order.add(target);
            }
            fill[0].run();
        };

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        final TextView[] chip = {bigButton("", R.color.bad, 0xFFFFFFFF, 150, 15f, 9), bigButton("", R.color.live, 0xFFFFFFFF, 150, 15f, 9)};
        TextView swap = bigButton("⇄", R.color.idle, 0xFFFFFFFF, 44, 15f, 9);
        final TextView few = bigButton("Ít chơi lên trước", R.color.idle, 0xFFFFFFFF, 120, 13f, 10);
        final TextView sortAlias = bigButton("Tên gọi", R.color.idle, 0xFFFFFFFF, 104, 13f, 10);
        final TextView sortFull = bigButton("Tên đầy đủ", R.color.idle, 0xFFFFFFFF, 128, 13f, 10);
        TextView add = bigButton("+ Học sinh", R.color.live, 0xFFFFFFFF, 100, 13f, 10);
        TextView cancel = bigButton("HUỶ", R.color.idle, 0xFFFFFFFF, 54, 13f, 10);
        final TextView ok = bigButton("OK", R.color.good, 0xFF0B1710, 66, 13f, 10);
        View space = new View(this);
        for (View v : new View[]{chip[RED], swap, chip[BLUE], add, space, few, sortAlias, sortFull, cancel, ok}) {
            if (v == space) { header.addView(v, new LinearLayout.LayoutParams(0, 1, 1f)); continue; }
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
            lp.leftMargin = lp.rightMargin = UiUtil.dp(this, 3);
            header.addView(v);
        }
        for (TextView c : chip) {
            c.setSingleLine(true);
            c.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }
        screen.addView(header);

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        final LinearLayout table = new LinearLayout(this);
        table.setOrientation(LinearLayout.HORIZONTAL);
        table.setPadding(0, UiUtil.dp(this, 6), 0, UiUtil.dp(this, 6));
        sv.addView(table);
        screen.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        fill[0] = () -> {
            final boolean full = listByFullName;
            java.util.Collections.sort(students, (x, y) -> {
                if (listFewFirst) {
                    int d = Integer.compare(today.getOrDefault(x.name, 0), today.getOrDefault(y.name, 0));
                    if (d != 0) return d;
                }
                String a = full ? x.full : x.display, b = full ? y.full : y.display;
                int r = compareVnName(ClassRepo.baseName(a), ClassRepo.baseName(b));
                if (r == 0) r = a.compareTo(b);
                return listAscending ? r : -r;
            });
            String dir = listAscending ? " A→Z" : " Z→A";
            sortAlias.setText("Tên gọi" + (full ? "" : dir));
            sortFull.setText("Tên đầy đủ" + (full ? dir : ""));
            sortAlias.setAlpha(full ? 0.5f : 1f);
            sortFull.setAlpha(full ? 1f : 0.5f);
            few.setAlpha(listFewFirst ? 1f : 0.5f);
            for (int k = 0; k < 2; k++) {
                String label = null;
                for (ClassRepo.Student st : students) if (st.name.equals(picked[k])) label = full ? st.full : st.display;
                chip[k].setText(label != null ? label + "  ✕" : (k == RED ? "Đỏ: chưa chọn" : "Xanh: chưa chọn"));
                chip[k].setTextColor(label != null ? 0xFFFFFFFF : UiUtil.ContextColor(this, colors[k]));
                chip[k].setBackground(UiUtil.roundedRect(UiUtil.ContextColor(this, label != null ? colors[k] : R.color.panel), 10,
                        UiUtil.ContextColor(this, colors[k]), 2, this));
            }
            table.removeAllViews();
            if (students.isEmpty()) {
                table.addView(UiUtil.label(this, "Lớp chưa có học sinh — bấm + Học sinh.", 16f, R.color.text_dim, false));
                return;
            }
            // Ô TO cho ngón tay (2 dòng tên), chấp nhận cuộn. Đến 30 bạn: 2 cột; đông hơn: 3 cột. Đầy cột trái mới sang phải.
            int n = students.size();
            int cols = n > 30 ? 3 : 2;
            int perColumn = (n + cols - 1) / cols;
            int margin = UiUtil.dp(this, 3);
            int rowHeight = UiUtil.dp(this, 62);
            LinearLayout[] columns = new LinearLayout[cols];
            for (int c = 0; c < cols; c++) {
                columns[c] = new LinearLayout(this);
                columns[c].setOrientation(LinearLayout.VERTICAL);
                table.addView(columns[c], new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            for (int i = 0; i < n; i++) {
                final ClassRepo.Student st = students.get(i);
                int slot = st.name.equals(picked[RED]) ? RED : st.name.equals(picked[BLUE]) ? BLUE : -1;
                int played = today.getOrDefault(st.name, 0);
                boolean on = slot >= 0;
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.HORIZONTAL);
                cell.setGravity(Gravity.CENTER_VERTICAL);
                cell.setPadding(UiUtil.dp(this, 7), 0, UiUtil.dp(this, 7), 0);
                // Được chọn: nền màu đội; đã chơi hôm nay: nền xám; chưa chơi: nền trắng.
                int bg = on ? UiUtil.ContextColor(this, colors[slot]) : played > 0 ? 0xFFE2DFD8 : UiUtil.ContextColor(this, R.color.panel);
                cell.setBackground(UiUtil.roundedRect(bg, 7, on ? bg : UiUtil.ContextColor(this, R.color.border), 1, this));
                TextView number = UiUtil.label(this, String.valueOf(i + 1), 12f, R.color.text_dim, false);
                // Tên đang sắp xếp theo = tên chính (đứng trước, in đậm), tên còn lại đứng sau và nhạt.
                TextView main = UiUtil.label(this, full ? st.full : st.display, 19f, R.color.text, true);
                TextView sub = UiUtil.label(this, full ? st.display : st.full, 13f, R.color.text_dim, false);
                LinearLayout names = new LinearLayout(this);
                names.setOrientation(LinearLayout.VERTICAL);
                for (TextView t : new TextView[]{main, sub}) {
                    t.setSingleLine(true);
                    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    names.addView(t);
                }
                cell.addView(number, new LinearLayout.LayoutParams(UiUtil.dp(this, 26), ViewGroup.LayoutParams.WRAP_CONTENT));
                cell.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                if (played > 0) cell.addView(UiUtil.label(this, "✓" + played, 15f, R.color.text, true));
                if (on) {
                    for (TextView t : new TextView[]{number, main, sub}) t.setTextColor(0xFFFFFFFF);
                    if (played > 0) ((TextView) cell.getChildAt(cell.getChildCount() - 1)).setTextColor(0xFFFFFFFF);
                }
                cell.setOnClickListener(v -> tap.accept(st.name));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowHeight);
                clp.setMargins(margin + 2, margin, margin + 2, margin);
                columns[i / perColumn].addView(cell, clp);
            }
        };

        for (int k = 0; k < 2; k++) {
            final int slot = k;
            chip[k].setOnClickListener(v -> { if (picked[slot] != null) tap.accept(picked[slot]); });
        }
        swap.setOnClickListener(v -> {
            String red = picked[RED];
            picked[RED] = picked[BLUE];
            picked[BLUE] = red;
            for (int i = 0; i < order.size(); i++) order.set(i, 1 - order.get(i));
            fill[0].run();
        });
        few.setOnClickListener(v -> { listFewFirst = !listFewFirst; fill[0].run(); });
        // Giống Quản lý lớp: bấm lại nút đang chọn thì đảo chiều, bấm sang nút kia thì về A→Z.
        sortAlias.setOnClickListener(v -> { listAscending = listByFullName || !listAscending; listByFullName = false; fill[0].run(); });
        sortFull.setOnClickListener(v -> { listAscending = !listByFullName || !listAscending; listByFullName = true; fill[0].run(); });
        cancel.setOnClickListener(v -> content.removeView(screen));
        ok.setOnClickListener(v -> {
            ClassRepo.Student red = null, blue = null;
            for (ClassRepo.Student st : students) {
                if (st.name.equals(picked[RED])) red = st;
                if (st.name.equals(picked[BLUE])) blue = st;
            }
            content.removeView(screen);
            onOk.accept(red, blue);
        });
        // Thêm xong là chọn luôn: ô đỏ nếu trống, không thì ô xanh; đủ 2 thì thay bạn được chọn lâu nhất.
        add.setOnClickListener(v -> showAddStudent(st -> {
            boolean listed = false;
            for (ClassRepo.Student s : students) if (s.name.equals(st.name)) listed = true;
            if (!listed) students.add(st);
            if (st.name.equals(picked[RED]) || st.name.equals(picked[BLUE])) fill[0].run(); else tap.accept(st.name);
        }));
        content.addView(screen, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        fill[0].run();
    }

    /** Hộp nhỏ "+ Học sinh" phủ trên danh sách (nằm sát trên để bàn phím không che). Trùng tên trong lớp thì hỏi lại. */
    private void showAddStudent(java.util.function.Consumer<ClassRepo.Student> onAdded) {
        final ViewGroup content = findViewById(android.R.id.content);
        final android.widget.FrameLayout overlay = new android.widget.FrameLayout(this);
        overlay.setBackgroundColor(0xAA000000);
        overlay.setClickable(true);
        overlay.setFocusableInTouchMode(true);
        overlay.setElevation(UiUtil.dp(this, 16));
        final android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiUtil.dp(this, 14);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(UiUtil.roundedRect(UiUtil.ContextColor(this, R.color.panel), 16, UiUtil.ContextColor(this, R.color.border), 1, this));
        box.addView(UiUtil.label(this, "Thêm học sinh vào lớp " + classKey, 20f, R.color.text, true));
        final EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        et.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        et.setTextSize(22f);
        et.setHint("Họ và tên");
        et.setTextColor(UiUtil.ContextColor(this, R.color.text));
        et.setHintTextColor(UiUtil.ContextColor(this, R.color.text_dim));
        box.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextView msg = UiUtil.label(this, "", 16f, R.color.text, false);
        box.addView(msg);
        final LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        acts.setGravity(Gravity.END);
        box.addView(acts, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Runnable close = () -> {
            if (imm != null) imm.hideSoftInputFromWindow(overlay.getWindowToken(), 0);
            content.removeView(overlay);
            setImmersive();
        };
        final java.util.function.Consumer<String> create = name -> {
            ClassRepo.Student added = ClassRepo.addStudent(roster, classKey, name);
            if (added == null) { android.widget.Toast.makeText(this, "Không thêm được \"" + name + "\" vào lớp", android.widget.Toast.LENGTH_LONG).show(); return; }
            close.run();
            onAdded.accept(added);
        };
        final Runnable submit = () -> {
            final String name = et.getText().toString().trim();
            if (name.isEmpty()) return;
            final ClassRepo.Student same = ClassRepo.findInClass(roster, classKey, name);
            if (same == null) { create.accept(name); return; }
            msg.setText("Lớp đã có \"" + same.full + "\". Đây là bạn đó hay một bạn khác?");
            TextView existing = bigButton("Chọn bạn đã có", R.color.good, 0xFF0B1710, 170, 14f, 10);
            existing.setOnClickListener(v -> { close.run(); onAdded.accept(same); });
            TextView other = bigButton("Thêm bạn khác", R.color.live, 0xFFFFFFFF, 160, 14f, 10);
            other.setOnClickListener(v -> create.accept(name));
            TextView cancel = bigButton("HUỶ", R.color.idle, 0xFFFFFFFF, 90, 14f, 10);
            cancel.setOnClickListener(v -> close.run());
            acts.removeAllViews();
            for (TextView b : new TextView[]{cancel, existing, other}) acts.addView(b);
        };
        final Runnable form = () -> {
            msg.setText("");
            TextView cancel = bigButton("HUỶ", R.color.idle, 0xFFFFFFFF, 90, 14f, 10);
            cancel.setOnClickListener(v -> close.run());
            TextView ok = bigButton("THÊM", R.color.good, 0xFF0B1710, 130, 14f, 10);
            ok.setOnClickListener(v -> submit.run());
            acts.removeAllViews();
            acts.addView(cancel);
            acts.addView(ok);
        };
        form.run();
        et.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence c, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable e) { form.run(); }
        });
        et.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId != android.view.inputmethod.EditorInfo.IME_ACTION_DONE) return false;
            submit.run();
            return true;
        });
        et.setOnClickListener(v -> showKeyboard(et));
        et.setOnFocusChangeListener((v, has) -> { if (has) showKeyboard(et); });

        android.widget.FrameLayout.LayoutParams blp = new android.widget.FrameLayout.LayoutParams(UiUtil.dp(this, 640), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        blp.topMargin = UiUtil.dp(this, 20);
        overlay.addView(box, blp);
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        content.addView(overlay, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        et.requestFocus();
    }

    private String displayNameOfStudent(String name) {
        for (ClassRepo.Student st : roster.inClass(classKey)) if (st.name.equals(name)) return st.display;
        return name;
    }

    private CallVoice voice() {
        if (callVoice == null) callVoice = new CallVoice(this);
        return callVoice;
    }

    /** Hộp "Gọi tên vào vị trí": cặp kế tiếp (đội xanh / đội đỏ), máy đọc to, cô bấm Vắng nếu bạn không có mặt (bạn kế trong tổ vào thay). */
    private void showCallNamesDialog() {
        final CallNames.Pair p = callNames.current();
        if (p == null) { pendingPlayersJson = ""; startGame(false); return; }
        final android.app.Dialog dlg = new android.app.Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiUtil.dp(this, 24);
        box.setPadding(pad, pad, pad, pad);
        box.setBackground(UiUtil.roundedRect(UiUtil.ContextColor(this, R.color.panel), 16, UiUtil.ContextColor(this, R.color.border), 1, this));

        box.addView(UiUtil.label(this, "Gọi tên vào vị trí", 20f, R.color.text, true));
        box.addView(UiUtil.label(this, "Lượt " + (p.round + 1) + " · Tổ " + p.leftGroup() + " gặp Tổ " + p.rightGroup()
                + " · ván " + (p.index + 1) + "/" + p.total, 13f, R.color.text_dim, false));

        box.addView(callRow("ĐỘI XANH", p.left, R.color.live, () -> { callNames.markAbsent(p.left); dlg.dismiss(); showCallNamesDialog(); }));
        box.addView(callRow("ĐỘI ĐỎ", p.right, R.color.bad, () -> { callNames.markAbsent(p.right); dlg.dismiss(); showCallNamesDialog(); }));

        final TextView status = UiUtil.label(this, "Đang đọc…", 12f, R.color.text_dim, false);
        status.setPadding(0, UiUtil.dp(this, 8), 0, UiUtil.dp(this, 8));
        box.addView(status);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView again = bigButton("GỌI LẠI", R.color.live, 0xFFFFFFFF, 150, 15f, 20);
        TextView skip = bigButton("CHƠI KHÔNG GỌI", R.color.idle, 0xFFFFFFFF, 190, 15f, 20);
        TextView go = bigButton("VÀO CHƠI", R.color.good, 0xFFFFFFFF, 170, 15f, 20);
        TextView reset = bigButton("LÀM LẠI TỪ ĐẦU", R.color.idle, 0xFFFFFFFF, 190, 15f, 20);
        for (TextView b : new TextView[]{again, skip, reset, go}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = UiUtil.dp(this, 10);
            btns.addView(b, lp);
        }
        box.addView(btns);

        final String sentence = CallNames.sentence(p);
        final Runnable speak = () -> {
            status.setText("Đang đọc…");
            voice().speak(sentence, played -> status.setText(played ? "" : "Chưa đọc được (mất mạng và chưa có file đã lưu) — tên vẫn hiện trên màn hình."));
        };
        again.setOnClickListener(v -> speak.run());
        skip.setOnClickListener(v -> { voice().stop(); pendingPlayersJson = ""; dlg.dismiss(); startGame(false); });
        reset.setOnClickListener(v -> { callNames.reset(); dlg.dismiss(); showCallNamesDialog(); });
        go.setOnClickListener(v -> {
            voice().stop();
            pendingPlayersJson = CallNames.playersJson(p);
            callNames.advance();
            dlg.dismiss();
            startGame(false);
            CallNames.Pair next = callNames.current(); // tải sẵn giọng ván sau
            if (next != null) voice().prefetch(CallNames.sentence(next));
        });
        dlg.setOnCancelListener(d -> voice().stop());
        dlg.setContentView(box);
        dlg.show();
        if (dlg.getWindow() != null) dlg.getWindow().setLayout(UiUtil.dp(this, 760), ViewGroup.LayoutParams.WRAP_CONTENT);
        speak.run();
    }

    /** 1 dòng "ĐỘI XANH — Khánh An [Vắng]" trong hộp gọi tên; student null = đội đó không có ai (để nhận diện mặt). */
    private View callRow(String teamLabel, ClassRepo.Student s, int colorRes, final Runnable onAbsent) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, UiUtil.dp(this, 10), 0, UiUtil.dp(this, 10));
        TextView team = UiUtil.label(this, teamLabel, 14f, colorRes, true);
        row.addView(team, new LinearLayout.LayoutParams(UiUtil.dp(this, 120), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView name = UiUtil.label(this, s != null ? s.display : "(không có ai — nhận diện mặt)", s != null ? 28f : 15f, R.color.text, s != null);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (s != null) {
            TextView absent = bigButton("VẮNG", R.color.idle, 0xFFFFFFFF, 100, 14f, 16);
            absent.setOnClickListener(v -> onAbsent.run());
            row.addView(absent);
        }
        return row;
    }

    /** Bắt đầu 1 ván. fromUnity=true: ván do CHÍNH Unity mở (nút "Chơi lại" trên ScoreScene ở máy chiếu) — chỉ đồng bộ
     *  giao diện tablet sang màn đang chơi, KHÔNG gửi lệnh nạp game (Unity đã tự nạp). */
    private void startGame(boolean fromUnity) {
        if (selectedScene == null) return;
        sessionId = System.currentTimeMillis(); // mỗi lần Start = 1 ván mới trong lịch sử
        liveCalibOn = false; // vào game thì Unity tự thoát calib trực tiếp (OnLoadGameRequested)
        gameStartMs = sessionId; gameEndMs = 0; pausedAtMs = 0; pausedAccumMs = 0;

        if (fromUnity) {
            // Unity đã sống và đang nạp lại game: không startUnityOnSecondary, không OnLoadGameRequested.
        } else if (!unityStarted) {
            // Từ đây mới "tách màn": Unity chiếm display phụ (trước đó máy chiếu mirror tablet, lidar tắt).
            Intent intent = new Intent();
            intent.setClassName(getPackageName(), UNITY_PLAYER_ACTIVITY_CLASS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.putExtra(EXTRA_SCENE_NAME, selectedScene);
            intent.putExtra(EXTRA_GAME_NAME, selectedGameName);
            intent.putExtra(EXTRA_PLAYERS_JSON, pendingPlayersJson); // người chơi máy đã gọi tên ("" = nhận diện mặt như cũ)
            try {
                intent.putExtra(EXTRA_SETTINGS_JSON, settingsStore.toJson().toString());
            } catch (Exception ignored) {}
            startUnityOnSecondary(intent);
            unityStarted = true;
        } else {
            sendToUnity("OnPlayersAssigned", pendingPlayersJson); // PHẢI trước OnLoadGameRequested: game đọc tên lúc BeginGameSession
            sendToUnity("OnLoadGameRequested", selectedScene + "|" + (selectedGameName != null ? selectedGameName : ""));
        }

        paused = false;
        tutorialRunning = false;
        // Ván mới: bỏ số liệu người chơi của ván trước (không để lẫn vào bản ghi của ván này).
        liveLeftPlayers = new ArrayList<>();
        liveRightPlayers = new ArrayList<>();
        // Cả tên "Đang chơi" + điểm + giờ cũng phải về trống: nếu không panel live hiện tên/điểm của game
        // trước cho tới khi game mới đẩy UpdateReport đầu tiên (scene Unity load xong mới có).
        liveLeftName = liveRightName = "—";
        liveLeftScore = liveRightScore = "0";
        liveTime = "—";
        scene = "playing";
        startRecording();
        renderAll();
    }

    // ── Ghi video lúc chơi (record/RecorderService, process riêng) ──────────────────────────────
    private boolean recording = false;

    private void startRecording() {
        if (settingsStore.recordVideo != 1 || (testMode && settingsStore.recordInTest != 1)) {
            stopRecording();
            return;
        }
        String label = selectedGameName != null ? selectedGameName : selectedScene;
        try {
            JSONObject p = new JSONObject(pendingPlayersJson);
            String left = p.optString("left"), right = p.optString("right");
            if (!left.isEmpty() || !right.isEmpty()) label += "_" + left + "-" + right;
        } catch (org.json.JSONException ignored) {} // không gọi tên: chỉ có tên game
        try {
            RecorderService.start(this, label, settingsStore.recordQuality,
                    settingsStore.recordMaxMin * 60, settingsStore.recordQuotaGb);
            recording = true;
        } catch (Exception e) {
            Log.e(TAG, "không khởi động được ghi hình: " + e);
        }
    }

    private void stopRecording() {
        if (!recording) return;
        recording = false;
        try { RecorderService.stop(this); }
        catch (Exception e) { Log.e(TAG, "không dừng được ghi hình: " + e); }
    }

    private void onPauseClicked() {
        paused = !paused;
        if (paused) pausedAtMs = System.currentTimeMillis();
        else if (pausedAtMs > 0) { pausedAccumMs += System.currentTimeMillis() - pausedAtMs; pausedAtMs = 0; }
        sendToUnity(paused ? "OnPauseRequested" : "OnResumeRequested", "");
        renderBottomBar();
    }

    private void onStopClicked() {
        if (paused) sendToUnity("OnResumeRequested", "");
        sendToUnity("OnStopRequested", "");
        backToMenu();
        paused = false;
    }

    /** Dùng chung cho Stop (bấm tay), OnGameEnded (game tự hết giờ), và nút "Bắt Đầu" trên
     *  ScoreScene (Unity). */
    private void backToMenu() {
        // ĐÃ BỎ startActivity(new Intent(this, ControlActivity.class)) từng có ở đây — comment
        // cũ ghi "cần cho chế độ 1 màn hình", tức từ TRƯỚC kiến trúc 2 display hiện tại.
        // ControlActivity (display 0) không bao giờ mất focus khi Unity (display 1) đổi trạng
        // thái, nên tự relaunch chính mình là thừa — nghi vấn cao nhất khiến "CHƠI LẠI" không
        // hiện ra được: lệnh này chen ngay giữa lúc renderAll() vừa vẽ xong màn "ended", làm
        // gián đoạn trước khi người dùng kịp thấy (đã xác nhận qua báo cáo thực tế trên K02:
        // hết game tự nhiên không hề thấy nút Chơi lại).
        // Ghi kết quả ván vừa xong (Stop tay / hết giờ tự nhiên đều qua đây) — chỉ khi đang "playing", để
        // OnGameEnded gọi thêm lần nữa (vd bấm nút trên ScoreScene) không ghi trùng.
        if ("playing".equals(scene) && gameStartMs > 0) {
            long now = System.currentTimeMillis();
            if (paused && pausedAtMs > 0) { pausedAccumMs += now - pausedAtMs; pausedAtMs = 0; }
            gameEndMs = now;
        }
        scene = "ended";
        stopRecording();
        // Các round cuối có thể còn nằm trong hàng đợi ghi — vẽ lại thêm 1 lần sau khi hàng đợi xong.
        scoreExec.execute(() -> runOnUiThread(() -> { if (!"playing".equals(scene)) renderReportZone(); }));
        Log.i(TAG, "backToMenu: scene=ended, renderAll()");
        renderAll();
    }

    private void renderSettings() {
        settingsBody.removeAllViews();
        settingsBody.addView(UiUtil.label(this, "CÀI ĐẶT CHUNG", 16f, R.color.text, true));
        
        // 1. Thời gian game: thanh trượt 10–600 + ô nhập số ở cuối (nhập ngoài dải vẫn dùng đúng số nhập, ≥ 1)
        settingsBody.addView(buildGameTimeSetting());

        // 2. Chờ chuyển round
        settingsBody.addView(buildSeekBarSetting("Chờ chuyển round (giây)", 0, 6, Math.max(0, Math.min(6, Math.round(settingsStore.roundEndDelay))), val -> {
            settingsStore.roundEndDelay = (float)val;
            settingsStore.save();
            syncSettingsToUnity();
        }));

        // 2b. Nghỉ giữa 2 lần đọc câu hỏi (đọc xong → nghỉ chừng này → đọc lại)
        settingsBody.addView(buildSeekBarSetting("Nghỉ giữa 2 lần đọc câu hỏi (giây)", 0, 10, Math.max(0, Math.min(10, Math.round(settingsStore.questionAudioRepeat))), val -> {
            settingsStore.questionAudioRepeat = (float)val;
            settingsStore.save();
            syncSettingsToUnity();
        }));

        // 2c. Game Tuyển sinh lớp 1: thời gian cơ bản mỗi câu
        settingsBody.addView(buildSeekBarSetting("Tuyển sinh: giây mỗi câu (đếm đến 10 và mix x2, quy luật x4)", 3, 15, Math.max(3, Math.min(15, settingsStore.testRoundSeconds)), val -> {
            settingsStore.testRoundSeconds = Math.round(val);
            settingsStore.save();
            syncSettingsToUnity();
        }));

        // 3. Tốc độ flow (Slider 0.1 - 5.0, step 0.1 + EditText)
        settingsBody.addView(buildFlowSpeedSetting());

        // 4. Âm lượng nhạc
        settingsBody.addView(buildVolumeSetting("Âm lượng nhạc nền", settingsStore.musicVolume, val -> {
            settingsStore.musicVolume = val;
            settingsStore.save();
            syncSettingsToUnity();
        }));

        // 5. Âm lượng hiệu ứng (SFX)
        settingsBody.addView(buildVolumeSetting("Âm lượng hiệu ứng (SFX)", settingsStore.sfxVolume, val -> {
            settingsStore.sfxVolume = val;
            settingsStore.save();
            syncSettingsToUnity();
        }));

        // 6. Chờ clear mới chuyển round
        settingsBody.addView(buildCheckboxSetting("Chờ clear mới chuyển round", settingsStore.waitForClear == 1, checked -> {
            settingsStore.waitForClear = checked ? 1 : 0;
            settingsStore.save();
            syncSettingsToUnity();
        }));

        // 6b. Hướng dẫn (tutorial) trước khi chơi: mặc định bật; bỏ tick = mọi game vào thẳng "Start in…".
        settingsBody.addView(buildCheckboxSetting("Hiện hướng dẫn (tutorial) trước khi chơi", settingsStore.showTutorial == 1, checked -> {
            settingsStore.showTutorial = checked ? 1 : 0;
            settingsStore.save();
            syncSettingsToUnity();
        }));

        // 6c. Máy gọi tên vào vị trí: bấm Start thì máy đọc "Đội xanh, A. Đội đỏ, B. Mời hai bạn vào vị trí xuất phát." (chỉ khi lớp đã
        // chia tổ 1-4 ở Quản lý lớp; lượt 1 = tổ 1 vs 2, lượt 2 = tổ 3 vs 4). Bỏ tick = vào thẳng game, nhận diện mặt như cũ.
        settingsBody.addView(buildCheckboxSetting("Máy gọi tên 2 bạn vào vị trí khi bấm Start (theo tổ)", settingsStore.callNames == 1, checked -> {
            settingsStore.callNames = checked ? 1 : 0;
            settingsStore.save();
        }));

        // 7. Tên hiển thị trong game: tên thường gọi (mặc định) hay tên thật; cả 2 chỉ hiện 2 tiếng cuối.
        settingsBody.addView(buildCheckboxSetting("Hiện tên thật trong game (bỏ chọn = tên thường gọi)", settingsStore.showRealName == 1, checked -> {
            settingsStore.showRealName = checked ? 1 : 0;
            settingsStore.save();
            syncSettingsToUnity();
        }));

        // 8. Chế độ chơi: tick = chơi theo đội (mặc định), bỏ tick = 1 vs 1 (mỗi bên chỉ 1 người cả ván,
        // tên hiện theo người được nhận diện nhiều lần nhất — xem PlayerRecognitionService).
        settingsBody.addView(buildCheckboxSetting("Chơi theo đội (bỏ chọn = 1 vs 1, mỗi bên 1 người)", settingsStore.teamPlay == 1, checked -> {
            settingsStore.teamPlay = checked ? 1 : 0;
            settingsStore.save();
            syncSettingsToUnity();
        }));

        // 9. Vùng nhận diện khuôn mặt (2 vùng người chơi trong game + vòng tròn "Thêm từ camera").
        // Chỉnh trên hình camera thật ở màn của FaceEnroll (cùng APK); lưu vào /sdcard/EduXplore/face_zones.json,
        // game áp dụng từ vòng chơi sau. Chỉnh khi KHÔNG chơi (camera USB chỉ 1 nơi mở được).
        settingsBody.addView(buildButtonSetting("Vùng nhận diện khuôn mặt (2 vùng chơi + vùng enroll)", "Mở cài đặt vùng", () -> {
            try {
                Intent i = new Intent();
                i.setClassName(getPackageName(), "com.faceattendance.app.MainActivity");
                i.putExtra("mode", "zone_setup");
                startActivity(i);
            } catch (Exception e) {
                Log.e(TAG, "mở cài đặt vùng nhận diện lỗi: " + e);
            }
        }));

        addRecordSection();

        // 10. Calib LiDAR (thu gọn mặc định).
        addLidarSection();
    }

    /** Mục "Ghi video" trong tab Cài đặt. Đổi thì áp từ ván sau. */
    private void addRecordSection() {
        settingsBody.addView(buildCheckboxSetting("Ghi lại video khi vào chơi (camera, không có tiếng)", settingsStore.recordVideo == 1, checked -> {
            settingsStore.recordVideo = checked ? 1 : 0;
            settingsStore.save();
            renderSettings();
        }));
        if (settingsStore.recordVideo != 1) return;
        settingsBody.addView(buildCheckboxSetting("Ghi lại video cả khi chơi thử (TEST)", settingsStore.recordInTest == 1, checked -> {
            settingsStore.recordInTest = checked ? 1 : 0;
            settingsStore.save();
        }));
        addQualityRow();
        addChoiceRow("Thời gian ghi mỗi ván",
                new String[]{"Hết ván", "1 phút", "3 phút", "5 phút", "10 phút"}, new int[]{0, 1, 3, 5, 10},
                settingsStore.recordMaxMin, v -> settingsStore.recordMaxMin = v);
        addChoiceRow("Dung lượng video giữ lại (đầy thì xoá file cũ nhất)",
                new String[]{"5 GB", "10 GB", "20 GB", "40 GB"}, new int[]{5, 10, 20, 40},
                settingsStore.recordQuotaGb, v -> settingsStore.recordQuotaGb = v);
        String status = RecorderService.lastStatus();
        settingsBody.addView(UiUtil.label(this, String.format(java.util.Locale.US, "Đang dùng %.1f GB · Lần ghi gần nhất: %s",
                RecorderService.usedBytes() / 1e9, status.isEmpty() ? "chưa có" : status), 12f, R.color.text_dim, false));
    }

    /** 3 ô tick hàng ngang, luôn đúng 1 ô được chọn. */
    private void addQualityRow() {
        settingsBody.addView(UiUtil.label(this, "Chất lượng video (dung lượng mỗi giờ)", 13f, R.color.text_dim, false));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = {"360p · 230 MB", "720p · 460 MB", "1080p · 920 MB"};
        for (int i = 0; i < labels.length; i++) {
            final int value = i;
            CheckBox box = (CheckBox) buildCheckboxSetting(labels[i], settingsStore.recordQuality == i, checked -> {
                settingsStore.recordQuality = value; // bỏ tick ô đang chọn = vẫn chọn ô đó
                settingsStore.save();
                renderSettings();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = UiUtil.dp(this, 24);
            row.addView(box, lp);
        }
        settingsBody.addView(row);
    }

    private interface IntPick { void pick(int value); } // java.util.function cần API 24, minSdk 22

    private void addChoiceRow(String title, String[] labels, final int[] values, int current,
                              final IntPick onPick) {
        TextView head = UiUtil.label(this, title, 13f, R.color.text_dim, false);
        head.setPadding(0, UiUtil.dp(this, 8), 0, UiUtil.dp(this, 4));
        settingsBody.addView(head);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < labels.length; i++) {
            final int value = values[i];
            boolean on = value == current;
            TextView chip = UiUtil.label(this, labels[i], 13f, on ? R.color.accent : R.color.text, on);
            chip.setPadding(UiUtil.dp(this, 14), UiUtil.dp(this, 8), UiUtil.dp(this, 14), UiUtil.dp(this, 8));
            chip.setBackground(UiUtil.pill(UiUtil.ContextColor(this, on ? R.color.accent_dim : R.color.panel),
                    UiUtil.ContextColor(this, on ? R.color.accent : R.color.text_dim), 1, this));
            chip.setOnClickListener(v -> {
                onPick.pick(value);
                settingsStore.save();
                renderSettings();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = UiUtil.dp(this, 8);
            row.addView(chip, lp);
        }
        settingsBody.addView(row);
    }

    // ── Mục "Calib LiDAR" trong tab Cài đặt (thu gọn mặc định) ─────────────────────────────────
    // Sửa 8 thông số hình học (nháp, chưa áp dụng) → bấm ÁP DỤNG mới ghi lidar_config.json + báo Unity đọc lại sống.
    // "Calib trực tiếp": máy chiếu hiện nền trắng + vòng tròn tại điểm chạm, để chỉnh số rồi nhìn kết quả ngay.
    // 4 bộ lưu = lidar_config_slotN.json (cùng định dạng lidar_config.json).
    private static final String UNITY_LIDAR_OBJECT = "LidarTouchBridge";
    private static final String EXTRA_LIVE_CALIB = "com.eduxplore.control.LIVE_CALIB";

    private boolean lidarExpanded = false;
    private boolean liveCalibOn = false;
    private final Map<String, EditText> lidarEdits = new LinkedHashMap<>();

    /** Thêm mục Calib LiDAR vào cuối tab Cài đặt: tiêu đề bấm để mở/thu gọn, nội dung chỉ dựng khi mở. */
    private void addLidarSection() {
        lidarEdits.clear();
        TextView head = UiUtil.label(this, (lidarExpanded ? "▼  " : "▶  ") + "CALIB LIDAR (đổi góc máy chiếu)", 16f, R.color.text, true);
        head.setPadding(0, UiUtil.dp(this, 22), 0, UiUtil.dp(this, 12));
        head.setOnClickListener(v -> { lidarExpanded = !lidarExpanded; renderSettings(); });
        settingsBody.addView(head);
        if (!lidarExpanded) return;

        TextView hint = UiUtil.label(this, "1) Bấm \"Bật calib trực tiếp\": máy chiếu hiện nền trắng và vòng tròn đỏ tại chỗ chân chạm. "
            + "2) Sửa số (ô nhập hoặc +/−), rồi bấm \"ÁP DỤNG\": máy chiếu đổi theo ngay, không cần khởi động lại. "
            + "3) Ưng ý thì \"Lưu vào bộ N\". Bộ đang dùng nằm ở lidar_config.json.", 12f, R.color.text_dim, false);
        hint.setPadding(0, 0, 0, UiUtil.dp(this, 8));
        settingsBody.addView(hint);

        final android.widget.Button live = new android.widget.Button(this);
        live.setText(liveCalibOn ? "Thoát calib trực tiếp (máy chiếu về màn chờ)" : "Bật calib trực tiếp (máy chiếu nền trắng)");
        live.setTextSize(14f);
        live.setAllCaps(false);
        live.setOnClickListener(v -> { setLiveCalib(!liveCalibOn); renderSettings(); });
        settingsBody.addView(live);

        for (LidarConfigStore.Field f : LidarConfigStore.FIELDS) settingsBody.addView(buildLidarField(f));

        android.widget.Button apply = new android.widget.Button(this);
        apply.setText("ÁP DỤNG");
        apply.setTextSize(16f);
        apply.setTypeface(apply.getTypeface(), android.graphics.Typeface.BOLD);
        apply.setOnClickListener(v -> {
            if (applyLidarAll()) android.widget.Toast.makeText(this, "Đã áp dụng", android.widget.Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = UiUtil.dp(this, 10);
        settingsBody.addView(apply, alp);

        TextView slotsTitle = UiUtil.label(this, "BỘ THÔNG SỐ ĐÃ LƯU", 16f, R.color.text, true);
        slotsTitle.setPadding(0, UiUtil.dp(this, 18), 0, UiUtil.dp(this, 4));
        settingsBody.addView(slotsTitle);
        for (int slot = 1; slot <= LidarConfigStore.SLOTS; slot++) settingsBody.addView(buildLidarSlot(slot));
    }

    private View buildLidarField(final LidarConfigStore.Field f) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, UiUtil.dp(this, 6), 0, UiUtil.dp(this, 6));
        TextView l = UiUtil.label(this, f.label, 13f, R.color.text, false);
        l.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(l);

        final EditText et = new EditText(this);
        et.setText(LidarConfigStore.fmt(LidarConfigStore.get(LidarConfigStore.readActive(), f)));
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED
            | (f.decimal ? InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        et.setTextSize(15f);
        et.setGravity(Gravity.CENTER);
        et.setLayoutParams(new LinearLayout.LayoutParams(UiUtil.dp(this, 96), ViewGroup.LayoutParams.WRAP_CONTENT));
        et.setSingleLine(true);
        lidarEdits.put(f.key, et);

        android.widget.Button minus = lidarStepButton("−");
        minus.setOnClickListener(v -> stepLidar(f, et, -f.step));
        android.widget.Button plus = lidarStepButton("+");
        plus.setOnClickListener(v -> stepLidar(f, et, f.step));
        row.addView(minus);
        row.addView(et);
        row.addView(plus);
        return row;
    }

    private android.widget.Button lidarStepButton(String text) {
        android.widget.Button b = new android.widget.Button(this);
        b.setText(text);
        b.setTextSize(18f);
        b.setAllCaps(false);
        b.setMinWidth(UiUtil.dp(this, 48));
        b.setMinimumWidth(UiUtil.dp(this, 48));
        return b;
    }

    private static double parseLidarNumber(EditText et) {
        try { return Double.parseDouble(et.getText().toString().trim().replace(',', '.')); }
        catch (Exception e) { return Double.NaN; }
    }

    private void stepLidar(LidarConfigStore.Field f, EditText et, double delta) {
        double cur = parseLidarNumber(et);
        if (Double.isNaN(cur)) cur = LidarConfigStore.get(LidarConfigStore.readActive(), f);
        et.setText(LidarConfigStore.fmt(normalizeLidarValue(f, Math.round((cur + delta) * 1000d) / 1000d)));
    }

    private static double normalizeLidarValue(LidarConfigStore.Field f, double v) {
        if ("nums_point_report".equals(f.key)) return Math.max(1, Math.round(v));
        return f.decimal ? v : Math.round(v);
    }

    /** Đọc 8 ô nhập → ghi lidar_config.json (giữ các khoá khác) → báo Unity đọc lại. false nếu có ô sai/ghi lỗi. */
    private boolean applyLidarAll() {
        JSONObject o = LidarConfigStore.readActive();
        for (LidarConfigStore.Field f : LidarConfigStore.FIELDS) {
            EditText et = lidarEdits.get(f.key);
            if (et == null) continue;
            double v = parseLidarNumber(et);
            if (Double.isNaN(v)) {
                android.widget.Toast.makeText(this, "Giá trị không hợp lệ: " + f.key, android.widget.Toast.LENGTH_SHORT).show();
                return false;
            }
            v = normalizeLidarValue(f, v);
            et.setText(LidarConfigStore.fmt(v));
            LidarConfigStore.put(o, f.key, v);
        }
        if (!LidarConfigStore.writeActive(o)) {
            android.widget.Toast.makeText(this, "Không ghi được lidar_config.json", android.widget.Toast.LENGTH_SHORT).show();
            return false;
        }
        notifyLidarConfigChanged();
        return true;
    }

    /** Báo Unity (nếu đang sống) đọc lại lidar_config.json; chưa chạy thì Unity tự đọc lúc khởi động. */
    private void notifyLidarConfigChanged() {
        if (unityStarted) sendToUnity(UNITY_LIDAR_OBJECT, "OnConfigChanged", "");
    }

    /** Bật/tắt "calib trực tiếp": máy chiếu nền trắng + vòng tròn tại điểm chạm. Unity chưa chạy thì mở UnityPlayerActivity
     *  trên display phụ kèm cờ LIVE_CALIB (Unity bật chế độ ngay lúc khởi động). Tắt → máy chiếu về màn chờ như Stop. */
    private void setLiveCalib(boolean on) {
        if (on == liveCalibOn) return;
        if (on && "playing".equals(scene)) return; // đang chơi thì không bật (tab Cài đặt cũng ẩn lúc chơi)
        if (on && !unityStarted) {
            Intent intent = new Intent();
            intent.setClassName(getPackageName(), UNITY_PLAYER_ACTIVITY_CLASS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.putExtra(EXTRA_LIVE_CALIB, "1");
            startUnityOnSecondary(intent);
            unityStarted = true;
        } else {
            sendToUnity("OnLiveCalibRequested", on ? "1" : "0");
        }
        liveCalibOn = on;
    }

    /** Mở UnityPlayerActivity trên display phụ (máy chiếu); không có display phụ thì chạy display 0. */
    private void startUnityOnSecondary(Intent intent) {
        Display secondary = findSecondaryDisplay();
        if (secondary == null) {
            Log.i(TAG, "startUnityOnSecondary: không có display phụ — chạy display 0 (fallback 1-display)");
            startActivity(intent);
            return;
        }
        try {
            Bundle options = ActivityOptions.makeBasic().setLaunchDisplayId(secondary.getDisplayId()).toBundle();
            startActivity(intent, options);
        } catch (SecurityException e) {
            Log.e(TAG, "startUnityOnSecondary: SecurityException khi setLaunchDisplayId — " + e.getMessage(), e);
            startActivity(intent);
        }
    }

    private View buildLidarSlot(final int slot) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, UiUtil.dp(this, 6), 0, UiUtil.dp(this, 6));
        final boolean exists = LidarConfigStore.slotExists(slot);
        TextView l = UiUtil.label(this, "Bộ " + slot + ":  " + LidarConfigStore.summary(slot), 13f,
            exists ? R.color.text : R.color.text_dim, false);
        l.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(l);

        android.widget.Button save = new android.widget.Button(this);
        save.setText("Lưu vào bộ " + slot);
        save.setTextSize(13f);
        save.setAllCaps(false);
        save.setOnClickListener(v -> {
            if (!exists) { saveLidarSlot(slot); return; }
            new android.app.AlertDialog.Builder(this)
                .setMessage("Ghi đè bộ " + slot + " bằng thông số đang dùng?")
                .setPositiveButton("Ghi đè", (d, w) -> saveLidarSlot(slot))
                .setNegativeButton("Huỷ", null).show();
        });
        row.addView(save);

        android.widget.Button load = new android.widget.Button(this);
        load.setText("Nạp bộ " + slot);
        load.setTextSize(13f);
        load.setAllCaps(false);
        load.setEnabled(exists);
        load.setOnClickListener(v -> {
            if (LidarConfigStore.loadFromSlot(slot)) {
                notifyLidarConfigChanged();
                renderSettings();
                android.widget.Toast.makeText(this, "Đã nạp bộ " + slot, android.widget.Toast.LENGTH_SHORT).show();
            } else {
                android.widget.Toast.makeText(this, "Không nạp được bộ " + slot, android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        row.addView(load);
        return row;
    }

    private void saveLidarSlot(int slot) {
        if (!applyLidarAll()) return; // lưu đúng cái đang chỉnh (và đang thấy trên máy chiếu)
        boolean ok = LidarConfigStore.saveToSlot(slot);
        android.widget.Toast.makeText(this, ok ? "Đã lưu vào bộ " + slot : "Không ghi được bộ " + slot,
            android.widget.Toast.LENGTH_SHORT).show();
        renderSettings();
    }

    /** Một dòng cài đặt dạng: nhãn + nút bấm (mở màn khác, không phải giá trị). */
    private View buildButtonSetting(String label, String buttonText, final Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, UiUtil.dp(this, 12), 0, UiUtil.dp(this, 12));
        TextView l = UiUtil.label(this, label, 13f, R.color.text, false);
        l.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(l);
        android.widget.Button b = new android.widget.Button(this);
        b.setText(buttonText);
        b.setTextSize(13f);
        b.setAllCaps(false);
        b.setOnClickListener(v -> onClick.run());
        row.addView(b);
        return row;
    }

    private View buildSeekBarSetting(String label, int min, int max, int current, final UiUtil.OnPick onPick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, UiUtil.dp(this, 12), 0, UiUtil.dp(this, 12));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(UiUtil.label(this, label, 13f, R.color.text_dim, false));
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(spacer);
        TextView valTxt = UiUtil.label(this, String.valueOf(current), 13f, R.color.accent, true);
        top.addView(valTxt);
        row.addView(top);

        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(current - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int val = min + progress;
                valTxt.setText(String.valueOf(val));
                if (fromUser) onPick.onPick(val);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        row.addView(sb);
        return row;
    }

    /** Gắn "chốt giá trị" cho ô nhập: nhấn Xong trên bàn phím hoặc rời ô thì mới áp (không áp từng phím gõ). */
    private void commitOnDoneOrBlur(final EditText et, final Runnable commit) {
        et.setSingleLine(true);
        et.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        et.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) { commit.run(); v.clearFocus(); }
            return false;
        });
        et.setOnFocusChangeListener((v, hasFocus) -> { if (!hasFocus) commit.run(); });
    }

    /** Thời gian game: thanh trượt 10–600s + ô nhập số (≥ 1s, không giới hạn trên) — số nhập được dùng nguyên. */
    private View buildGameTimeSetting() {
        final int sbMin = 10, sbMax = 600;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, UiUtil.dp(this, 12), 0, UiUtil.dp(this, 12));
        row.addView(UiUtil.label(this, "Thời gian game (giây)", 13f, R.color.text_dim, false));

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);

        final SeekBar sb = new SeekBar(this);
        sb.setMax(sbMax - sbMin);
        sb.setProgress(Math.max(0, Math.min(sbMax - sbMin, settingsStore.gameTime - sbMin)));
        sb.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final EditText et = new EditText(this);
        et.setText(String.valueOf(settingsStore.gameTime));
        et.setTextSize(13f);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setGravity(Gravity.CENTER);
        et.setLayoutParams(new LinearLayout.LayoutParams(UiUtil.dp(this, 72), ViewGroup.LayoutParams.WRAP_CONTENT));

        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int val = sbMin + progress;
                et.setText(String.valueOf(val));
                settingsStore.gameTime = val;
                settingsStore.save();
                syncSettingsToUnity();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        commitOnDoneOrBlur(et, () -> {
            int val;
            try { val = Integer.parseInt(et.getText().toString().trim()); } catch (Exception e) { val = -1; }
            if (val < 1) { et.setText(String.valueOf(settingsStore.gameTime)); return; } // rỗng/sai → trả lại giá trị đang dùng
            sb.setProgress(Math.max(0, Math.min(sbMax - sbMin, val - sbMin)));
            if (val != settingsStore.gameTime) {
                settingsStore.gameTime = val;
                settingsStore.save();
                syncSettingsToUnity();
            }
        });
        controls.addView(sb);
        controls.addView(et);
        row.addView(controls);
        return row;
    }

    /** Tốc độ flow: thanh trượt 0.1–5.0 + ô nhập số; nhập ngoài dải vẫn dùng đúng số nhập (> 0). */
    private View buildFlowSpeedSetting() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, UiUtil.dp(this, 12), 0, UiUtil.dp(this, 12));

        row.addView(UiUtil.label(this, "Tốc độ flow (thanh trượt 0.1x - 5.0x, ô số nhập tự do)", 13f, R.color.text_dim, false));

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);

        final SeekBar sb = new SeekBar(this);
        sb.setMax(49); // 0 to 49 -> 0.1 to 5.0
        sb.setProgress(Math.max(0, Math.min(49, Math.round((settingsStore.flowSpeed - 0.1f) * 10f))));
        sb.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final EditText et = new EditText(this);
        et.setText(fmtFlow(settingsStore.flowSpeed));
        et.setTextSize(13f);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        et.setGravity(Gravity.CENTER);
        et.setLayoutParams(new LinearLayout.LayoutParams(UiUtil.dp(this, 72), ViewGroup.LayoutParams.WRAP_CONTENT));

        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float val = 0.1f + progress / 10f;
                et.setText(fmtFlow(val));
                settingsStore.flowSpeed = val;
                settingsStore.save();
                syncSettingsToUnity();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        commitOnDoneOrBlur(et, () -> {
            float val;
            try { val = Float.parseFloat(et.getText().toString().trim().replace(',', '.')); } catch (Exception e) { val = -1f; }
            if (!(val > 0f)) { et.setText(fmtFlow(settingsStore.flowSpeed)); return; }
            sb.setProgress(Math.max(0, Math.min(49, Math.round((val - 0.1f) * 10f))));
            if (Math.abs(val - settingsStore.flowSpeed) > 1e-6f) {
                settingsStore.flowSpeed = val;
                settingsStore.save();
                syncSettingsToUnity();
            }
        });

        controls.addView(sb);
        controls.addView(et);
        row.addView(controls);
        return row;
    }

    private static String fmtFlow(float v) {
        String t = String.format(java.util.Locale.US, "%.2f", v);
        if (t.contains(".")) t = t.replaceAll("0+$", "").replaceAll("[.]$", "");
        return t.isEmpty() ? "0" : (t.indexOf('.') < 0 ? t + ".0" : t);
    }

    private View buildVolumeSetting(String label, float current, final VolumeCallback cb) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, UiUtil.dp(this, 12), 0, UiUtil.dp(this, 12));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(UiUtil.label(this, label, 13f, R.color.text_dim, false));
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(spacer);
        TextView valTxt = UiUtil.label(this, Math.round(current * 100) + "%", 13f, R.color.accent, true);
        top.addView(valTxt);
        row.addView(top);

        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(Math.round(current * 100));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                valTxt.setText(progress + "%");
                if (fromUser) cb.onVolumeChanged(progress / 100f);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        row.addView(sb);
        return row;
    }

    private View buildCheckboxSetting(String label, boolean current, final CheckboxCallback cb) {
        CheckBox cbView = new CheckBox(this);
        cbView.setText(label);
        cbView.setChecked(current);
        cbView.setTextSize(13f);
        cbView.setTextColor(UiUtil.ContextColor(this, R.color.text));
        cbView.setPadding(0, UiUtil.dp(this, 12), 0, UiUtil.dp(this, 12));
        cbView.setOnCheckedChangeListener((buttonView, isChecked) -> cb.onCheckedChanged(isChecked));
        return cbView;
    }

    private interface VolumeCallback { void onVolumeChanged(float val); }
    private interface CheckboxCallback { void onCheckedChanged(boolean checked); }

    private void syncSettingsToUnity() {
        if (!unityStarted) return;
        try {
            String json = settingsStore.toJson().toString();
            sendToUnity("OnSettingsChanged", json);
        } catch (Exception e) {
            Log.e(TAG, "syncSettingsToUnity lỗi: " + e);
        }
    }


    private static void sendToUnity(String method, String message) { sendToUnity(UNITY_GAME_OBJECT, method, message); }

    private static void sendToUnity(String gameObject, String method, String message) {
        try {
            Class<?> unityPlayerClass = Class.forName("com.unity3d.player.UnityPlayer");
            Method m = unityPlayerClass.getMethod("UnitySendMessage", String.class, String.class, String.class);
            m.invoke(null, gameObject, method, message);
        } catch (Exception e) {
            Log.e(TAG, "sendToUnity(" + method + ") failed: " + e);
        }
    }

    /** Gọi từ Unity (GameControlBridge.PushReport) — cập nhật report LIVE thật cho panel_live. */
    public static void UpdateReport(String timeText, String leftName, String leftScoreText,
                                     String rightName, String rightScoreText) {
        ControlActivity activity = sInstance;
        if (activity == null) return;
        activity.liveTime = timeText;
        activity.liveLeftName = leftName;
        activity.liveLeftScore = leftScoreText;
        activity.liveRightName = rightName;
        activity.liveRightScore = rightScoreText;
        activity.runOnUiThread(() -> {
            if ("playing".equals(activity.scene)) activity.renderLive();
            else if ("ended".equals(activity.scene) && activity.panelSummary != null
                    && activity.panelSummary.getVisibility() == View.VISIBLE) activity.renderSummary(); // số liệu về muộn sau Stop
        });
    }

    /** Gọi từ Unity (GameControlBridge.PushPlayerBreakdown, cùng nhịp 1s với UpdateReport) —
     *  điểm/số liệu THẬT từng người chơi đã nhận diện được (PlayerRecognitionService), thay cho
     *  roster mock cũ. JSON dạng {"players":[{"name","correct","answered","avgTime",
     *  "avgCorrectTime"}, ...]} — xem GameControlBridge.PushPlayerBreakdown() phía Unity. */
    public static void UpdateLivePlayers(String leftJson, String rightJson) {
        ControlActivity activity = sInstance;
        if (activity == null) return;
        activity.liveLeftPlayers = parseLivePlayers(leftJson);
        activity.liveRightPlayers = parseLivePlayers(rightJson);
        activity.runOnUiThread(() -> {
            if ("playing".equals(activity.scene)) activity.renderLive();
            else if ("ended".equals(activity.scene) && activity.panelSummary != null
                    && activity.panelSummary.getVisibility() == View.VISIBLE) activity.renderSummary(); // số liệu về muộn sau Stop
        });
    }

    private static List<LivePlayer> parseLivePlayers(String json) {
        List<LivePlayer> out = new ArrayList<>();
        if (json == null || json.isEmpty()) return out;
        try {
            JSONArray arr = new JSONObject(json).optJSONArray("players");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject p = arr.getJSONObject(i);
                    LivePlayer lp = new LivePlayer();
                    lp.name = p.optString("name", "?");
                    lp.display = p.optString("display", lp.name);
                    lp.correct = p.optInt("correct", 0);
                    lp.answered = p.optInt("answered", 0);
                    lp.avgTime = (float) p.optDouble("avgTime", 0);
                    lp.avgCorrectTime = (float) p.optDouble("avgCorrectTime", 0);
                    out.add(lp);
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "parseLivePlayers failed: " + e);
        }
        return out;
    }

    /** Gọi từ Unity (GameControlBridge.PushRound, qua PlayerRecognitionService.LogRound) MỖI KHI 1 học sinh trả
     *  lời xong 1 câu/round. JSON {"name","recognized","game","slot","round","questionId","question","answer",
     *  "correctAnswer","correct","sec"}. Chỉ lưu người đã nhận diện được. Ghi tuần tự ở 1 luồng nền (giữ đúng thứ tự). */
    public static void OnRound(String json) {
        final ControlActivity a = sInstance;
        if (a == null || json == null) return;
        try {
            JSONObject o = new JSONObject(json);
            if (!o.optBoolean("recognized", false)) return;
            String name = o.optString("name", "");
            if (name.isEmpty() || "?".equals(name)) return;
            String game = o.optString("game", "");
            if (!a.phanByGame.containsKey(game) && a.selectedGameName != null) game = a.selectedGameName;
            String phan = a.phanByGame.containsKey(game) ? a.phanByGame.get(game) : game;
            if (a.sessionId == 0) a.sessionId = System.currentTimeMillis();
            final ScoreStore.Record r = new ScoreStore.Record(System.currentTimeMillis(), a.sessionId, name, game, phan,
                    o.optInt("round"), o.optString("questionId"), o.optString("question"), o.optString("answer"),
                    o.optString("correctAnswer"), o.optBoolean("correct"), (float) o.optDouble("sec", 0));
            a.scoreExec.execute(() -> a.scoreStore.addRound(r));
        } catch (Exception e) {
            Log.e(TAG, "OnRound lỗi: " + e);
        }
    }

    /** Gọi từ Unity (GameControlBridge.PushTutorialRunning) khi màn hướng dẫn bắt đầu/kết thúc. */
    public static void SetTutorialRunning(boolean running) {
        ControlActivity activity = sInstance;
        if (activity == null) return;
        activity.runOnUiThread(() -> {
            if (activity.tutorialRunning == running) return; // Unity đẩy lại định kỳ: không vẽ lại thanh nút nếu không đổi
            activity.tutorialRunning = running;
            if ("playing".equals(activity.scene)) activity.renderBottomBar();
        });
    }

    /** Gọi từ Unity (GameControlBridge.PushGameReplayed) khi người chơi bấm "Chơi lại" trên ScoreScene ở máy chiếu:
     *  Unity đã tự nạp lại game → tablet chuyển sang màn đang chơi (báo cáo live, nút VÀO CHƠI nếu đang tutorial,
     *  TẠM DỪNG / DỪNG HẲN) như khi bấm CHƠI LẠI / BẮT ĐẦU trên tablet. scene/game = game vừa chơi (Unity biết chắc;
     *  tablet có thể đã bấm CHỌN GAME KHÁC nên selected* rỗng). */
    public static void OnGameReplayed(String scene, String game) {
        ControlActivity activity = sInstance;
        if (activity == null) return;
        activity.runOnUiThread(() -> {
            if (scene != null && !scene.isEmpty()) activity.selectedScene = scene;
            if (game != null && !game.isEmpty()) activity.selectedGameName = game;
            if (activity.selectedScene == null) return;
            // Unity đẩy 1 lần lúc nạp scene; đang "playing" mà nhận lại (vd game tự nạp lại) cũng coi là ván mới.
            Log.i(TAG, "OnGameReplayed: scene=" + activity.selectedScene + " game=" + activity.selectedGameName);
            activity.startGame(true);
        });
    }

    /** Gọi từ Unity (GameControlBridge.PushGameEnded) lúc hết giờ/hết vòng tự nhiên. */
    public static void OnGameEnded() {
        ControlActivity activity = sInstance;
        if (activity == null) return;
        activity.runOnUiThread(activity::backToMenu);
    }

    @Override
    protected void onDestroy() {
        if (sInstance == this) sInstance = null;
        if (callVoice != null) callVoice.release();
        stopRecording();
        super.onDestroy();
    }
}
