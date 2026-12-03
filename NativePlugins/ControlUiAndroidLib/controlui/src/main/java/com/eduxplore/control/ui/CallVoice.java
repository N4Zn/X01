package com.eduxplore.control.ui;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Giọng máy gọi tên: Google Translate TTS (cùng đường dẫn không chính thức mà GreetingTts của FaceEnroll đang dùng) đọc CẢ CÂU,
 *  lưu mp3 vào /sdcard/EduXplore/call_audio/ theo hash câu → lần sau (kể cả mất mạng) phát lại từ file. Phát bằng MediaPlayer
 *  tăng tốc ×1,2 giữ nguyên cao độ (đã nghe thử: ×1,2 ổn, ×1,5 mất tự nhiên). Lỗi mạng chỉ log, không crash — màn hình vẫn hiện tên. */
public final class CallVoice {
    private static final String TAG = "CallVoice";
    private static final float SPEED = 1.2f;

    private final Context ctx;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final File dir;
    private MediaPlayer player;
    private volatile long gen; // mỗi lần speak/stop tăng: kết quả tải về của lần cũ bị bỏ

    public CallVoice(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        File d = new File("/sdcard/EduXplore/call_audio");
        if (!d.exists() && !d.mkdirs()) {
            File ext = ctx.getExternalFilesDir("call_audio");
            d = ext != null ? ext : new File(ctx.getCacheDir(), "call_audio");
            d.mkdirs();
        }
        dir = d;
    }

    /** Tải sẵn (nếu chưa có) để lần phát sau chạy offline. Gọi ở luồng nào cũng được. */
    public void prefetch(final String text) {
        io.execute(() -> ensureFile(text));
    }

    /** Đọc câu: dùng file đã lưu nếu có, không thì tải rồi phát. onResult(true) khi đã bắt đầu phát, false khi không có tiếng (mất mạng...). */
    public interface Result { void done(boolean played); }

    public void speak(final String text, final Result onResult) {
        final long my = ++gen;
        main.post(this::stopPlayer);
        io.execute(() -> {
            File f = ensureFile(text);
            main.post(() -> {
                if (my != gen) return; // đã có lần đọc/dừng mới hơn
                boolean ok = f != null && play(f);
                if (onResult != null) onResult.done(ok);
            });
        });
    }

    public void stop() { gen++; main.post(this::stopPlayer); }

    public void release() { gen++; stopPlayer(); io.shutdown(); }

    // ---- nội bộ ----

    private boolean play(File f) {
        stopPlayer();
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            mp.setDataSource(f.getAbsolutePath());
            mp.prepare();
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                try { mp.setPlaybackParams(new PlaybackParams().setSpeed(SPEED).setPitch(1f)); }
                catch (Exception e) { Log.w(TAG, "không chỉnh được tốc độ: " + e); } // thiết bị không hỗ trợ: phát tốc độ gốc
            }
            mp.setOnCompletionListener(m -> { if (player == m) stopPlayer(); });
            mp.start();
            player = mp;
            return true;
        } catch (Exception e) {
            Log.e(TAG, "phát lỗi: " + e);
            return false;
        }
    }

    private void stopPlayer() {
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            try { player.release(); } catch (Exception ignored) {}
            player = null;
        }
    }

    private File fileFor(String text) {
        try {
            byte[] h = MessageDigest.getInstance("MD5").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format("%02x", b));
            return new File(dir, sb + ".mp3");
        } catch (Exception e) {
            return new File(dir, Integer.toHexString(text.hashCode()) + ".mp3");
        }
    }

    /** File mp3 của câu (có sẵn hoặc vừa tải); null nếu không tải được. Chạy ở luồng io. */
    private File ensureFile(String text) {
        File f = fileFor(text);
        if (f.exists() && f.length() > 1000) return f;
        // translate_tts đọc được tối đa ~200 ký tự mỗi lần; câu gọi tên ngắn hơn nhiều.
        if (text.length() > 200) { Log.w(TAG, "câu quá dài (" + text.length() + ")"); return null; }
        HttpURLConnection c = null;
        try {
            String q = URLEncoder.encode(text, "UTF-8");
            c = (HttpURLConnection) new URL("https://translate.googleapis.com/translate_tts?ie=UTF-8&q=" + q + "&tl=vi&client=tw-ob").openConnection();
            c.setRequestProperty("User-Agent", "Mozilla/5.0");
            c.setConnectTimeout(6000);
            c.setReadTimeout(10000);
            if (c.getResponseCode() != 200) { Log.e(TAG, "HTTP " + c.getResponseCode()); return null; }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[8192]; int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            }
            if (bos.size() < 1000) { Log.e(TAG, "mp3 quá nhỏ: " + bos.size()); return null; }
            File tmp = new File(dir, f.getName() + ".tmp");
            try (FileOutputStream os = new FileOutputStream(tmp)) { bos.writeTo(os); }
            if (f.exists()) f.delete();
            return tmp.renameTo(f) ? f : null;
        } catch (Exception e) {
            Log.e(TAG, "tải giọng lỗi (offline?): " + e);
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
