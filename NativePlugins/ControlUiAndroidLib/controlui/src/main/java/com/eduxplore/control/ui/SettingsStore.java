package com.eduxplore.control.ui;

import android.util.Log;
import org.json.JSONObject;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Lưu trữ cài đặt game dưới dạng JSON.
 *  Lưu ở /sdcard/EduXplore/game_settings.json; fallback về thư mục riêng của app. */
public final class SettingsStore {
    private static final String TAG = "SettingsStore";
    private static final String FILE_NAME = "game_settings.json";

    public float musicVolume = 0.5f; // mặc định ban đầu 50% (khi chưa có game_settings.json)
    public float sfxVolume = 1.0f;
    public int gameTime = 100;
    public float roundEndDelay = 2.0f;
    public float questionAudioRepeat = 4.0f; // nghỉ giữa 2 lần đọc câu hỏi (giây, 0–10)
    public float flowSpeed = 1.0f;
    public int testRoundSeconds = 5; // game Tuyển sinh: giây cơ bản mỗi câu (đếm đến 10 và mix x2, quy luật x4)
    public int waitForClear = 1; // 1: bật, 0: tắt, -1: không đổi
    public int showTutorial = 1; // 1: chạy hướng dẫn trước khi chơi (mặc định), 0: vào thẳng game
    public int showRealName = 0; // 0: tên thường gọi (mặc định), 1: tên thật (cả 2 chỉ hiện 2 tiếng cuối)
    public int callNames = 1;    // 1: bấm Start thì máy gọi tên 2 bạn vào vị trí theo tổ (chỉ khi lớp đã chia tổ); 0: tắt, vào thẳng game
    public int teamPlay = 1;    // 1: chơi theo đội (mặc định), 0: 1 vs 1 (mỗi bên 1 người cả ván, tên theo số lần nhận diện)
    public int recordVideo = 1;    // 1: ghi video camera trong lúc chơi
    public int recordInTest = 0;   // 1: ghi cả khi chơi thử (chế độ TEST)
    public int recordQuality = 1;  // 0: 360p, 1: 720p, 2: 1080p (record/CameraStreamSetup.QUALITY)
    public int recordMaxMin = 0;   // phút ghi tối đa mỗi ván, 0 = hết ván
    public int recordQuotaGb = 10; // tổng dung lượng video giữ lại

    private final File primary;
    private final File fallback;

    public SettingsStore(File fallbackDir) {
        this.primary = new File("/sdcard/EduXplore", FILE_NAME);
        this.fallback = fallbackDir != null ? new File(fallbackDir, FILE_NAME) : null;
    }

    public synchronized void load() {
        File f = primary.exists() ? primary : (fallback != null && fallback.exists() ? fallback : null);
        if (f == null) return;
        try (FileInputStream is = new FileInputStream(f)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            JSONObject o = new JSONObject(bos.toString("UTF-8"));
            
            musicVolume = (float) o.optDouble("musicVolume", musicVolume);
            sfxVolume = (float) o.optDouble("sfxVolume", sfxVolume);
            gameTime = o.optInt("gameTime", gameTime);
            roundEndDelay = (float) o.optDouble("roundEndDelay", roundEndDelay);
            questionAudioRepeat = (float) o.optDouble("questionAudioRepeat", questionAudioRepeat);
            flowSpeed = (float) o.optDouble("flowSpeed", flowSpeed);
            testRoundSeconds = o.optInt("testRoundSeconds", testRoundSeconds);
            waitForClear = o.optInt("waitForClear", waitForClear);
            showTutorial = o.optInt("showTutorial", showTutorial);
            showRealName = o.optInt("showRealName", showRealName);
            teamPlay = o.optInt("teamPlay", teamPlay);
            callNames = o.optInt("callNames", callNames);
            recordVideo = o.optInt("recordVideo", recordVideo);
            recordInTest = o.optInt("recordInTest", recordInTest);
            recordQuality = o.optInt("recordQuality", recordQuality);
            recordMaxMin = o.optInt("recordMaxMin", recordMaxMin);
            recordQuotaGb = o.optInt("recordQuotaGb", recordQuotaGb);
        } catch (Exception e) {
            Log.e(TAG, "đọc " + f + " lỗi: " + e);
        }
    }

    public synchronized void save() {
        try {
            JSONObject o = toJson();
            byte[] bytes = o.toString().getBytes(StandardCharsets.UTF_8);
            if (!writeAtomic(primary, bytes) && (fallback == null || !writeAtomic(fallback, bytes))) {
                Log.e(TAG, "không ghi được game_settings.json ở đâu cả");
            }
        } catch (Exception e) {
            Log.e(TAG, "save lỗi: " + e);
        }
    }

    public JSONObject toJson() throws org.json.JSONException {
        JSONObject o = new JSONObject();
        o.put("musicVolume", musicVolume);
        o.put("sfxVolume", sfxVolume);
        o.put("gameTime", gameTime);
        o.put("roundEndDelay", roundEndDelay);
        o.put("questionAudioRepeat", questionAudioRepeat);
        o.put("flowSpeed", flowSpeed);
        o.put("testRoundSeconds", testRoundSeconds);
        o.put("waitForClear", waitForClear);
        o.put("showTutorial", showTutorial);
        o.put("showRealName", showRealName);
        o.put("teamPlay", teamPlay);
        o.put("callNames", callNames);
        o.put("recordVideo", recordVideo);
        o.put("recordInTest", recordInTest);
        o.put("recordQuality", recordQuality);
        o.put("recordMaxMin", recordMaxMin);
        o.put("recordQuotaGb", recordQuotaGb);
        return o;
    }

    private static boolean writeAtomic(File target, byte[] bytes) {
        try {
            File dir = target.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) return false;
            File tmp = new File(dir, target.getName() + ".tmp");
            try (FileOutputStream os = new FileOutputStream(tmp)) { os.write(bytes); }
            if (target.exists() && !target.delete()) return false;
            return tmp.renameTo(target);
        } catch (Exception e) {
            return false;
        }
    }
}
