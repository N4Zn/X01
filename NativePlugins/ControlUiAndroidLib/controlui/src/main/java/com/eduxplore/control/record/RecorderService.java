package com.eduxplore.control.record;

import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import com.eduxplore.control.HeartbeatService;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Ghi video camera IP trong lúc chơi (chỉ hình), chạy ở process riêng ":recorder" để lỗi ghi hình không làm sập game.
 * ControlActivity gọi {@link #start}/{@link #stop}. Mỗi ván 1 file /sdcard/EduXplore/video/yyyy-MM-dd/HHmmss_game_ten.mp4
 * (mất điện giữa ván thì mất video ván đó, còn đuôi .part). Mất kết nối camera rồi nối lại vẫn ghi tiếp vào file cũ.
 * Vượt hạn mức thì xoá file cũ nhất.
 */
public class RecorderService extends Service {
    private static final String TAG = "VideoRecorder";
    private static final String ACTION_STOP = "com.eduxplore.control.record.STOP";
    public static final File VIDEO_DIR = new File("/sdcard/EduXplore/video");
    private static final File STATUS_FILE = new File(VIDEO_DIR, "status.txt");
    private static final File CAMERA_CONFIG = new File("/sdcard/EduXplore/ipcamera.json");

    private static final long MIN_FREE_BYTES = 1000000000L;
    private static final int HARD_LIMIT_SEC = 3600; // chặn quên dừng
    private static final int MAX_FAILURES = 5;

    private final Handler main = new Handler(Looper.getMainLooper());
    private Session current;
    private boolean bound;
    private int lastStartId;

    public static void start(Context c, String label, int quality, int maxSec, int quotaGb) {
        c.startService(new Intent(c, RecorderService.class)
                .putExtra("label", label).putExtra("quality", quality)
                .putExtra("maxSec", maxSec).putExtra("quotaGb", quotaGb));
    }

    public static void stop(Context c) {
        c.startService(new Intent(c, RecorderService.class).setAction(ACTION_STOP));
    }

    /** Dòng trạng thái lần ghi gần nhất (đọc từ file vì service ở process khác). */
    public static String lastStatus() {
        try {
            return STATUS_FILE.canRead() ? read(STATUS_FILE).trim() : "";
        } catch (IOException e) {
            return "";
        }
    }

    public static long usedBytes() {
        long total = 0;
        for (File f : videoFiles()) total += f.length();
        return total;
    }

    // Process chính chết (Unity tự kill) thì dừng ghi.
    private final ServiceConnection mainProcess = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder service) { }
        @Override public void onServiceDisconnected(ComponentName name) {
            if (bound) unbindService(this);
            bound = false;
            stopRecording();
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        bound = bindService(new Intent(this, HeartbeatService.class), mainProcess, Context.BIND_AUTO_CREATE);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        lastStartId = startId;
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopRecording();
        } else {
            Session previous = current;
            if (previous != null) previous.cancel();
            current = new Session(previous, intent);
            current.start();
        }
        return START_NOT_STICKY;
    }

    private void stopRecording() {
        if (current != null) current.cancel(); // luồng ghi tự đóng file rồi stopSelf
        else shutdown();
    }

    private void shutdown() {
        stopSelf(lastStartId);
    }

    @Override
    public void onDestroy() {
        if (bound) unbindService(mainProcess);
        bound = false;
        super.onDestroy();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        stopRecording();
    }

    private final class Session extends Thread implements RtspH264Client.Listener, RtspH264Client.AudioSink {
        private final Session previous;
        private final String label;
        private final int quality, maxSec, quotaGb;
        private volatile boolean cancelled;
        private volatile RtspH264Client client;

        private long deadline;
        private File dir;
        private String baseName;
        private int files, saved;
        private Mp4Segment mp4;
        private byte[] fileSps;
        private long fileStartMs, shiftUs;
        private boolean newConnection; // chờ I-frame đầu của kết nối mới rồi mới ghi
        private int rotate;
        private boolean audioEnabled = true;
        private WavSegment wav;
        private boolean audioSeen;
        private long connectMs, aacAnchorUs = -1, aacTs0;
        private String error;

        Session(Session previous, Intent i) {
            super("video-recorder");
            this.previous = previous;
            label = i.getStringExtra("label");
            quality = i.getIntExtra("quality", 1);
            int sec = i.getIntExtra("maxSec", 0);
            maxSec = sec > 0 ? Math.min(sec, HARD_LIMIT_SEC) : HARD_LIMIT_SEC;
            quotaGb = Math.max(1, i.getIntExtra("quotaGb", 10));
        }

        void cancel() {
            cancelled = true;
            RtspH264Client c = client;
            if (c != null) c.stop();
        }

        @Override
        public void run() {
            try {
                if (previous != null) previous.join();
                if (!cancelled) record();
            } catch (Exception e) {
                error = e.getMessage() != null ? e.getMessage() : e.toString();
                Log.e(TAG, "ghi hình lỗi", e);
            } finally {
                closeFile();
                writeStatus(error != null ? "LỖI: " + error + (saved > 0 ? " (phần đã ghi vẫn được lưu)" : "")
                        : saved > 0 ? "Đã lưu video" : "Không có hình nào được ghi");
                main.post(() -> {
                    if (current == Session.this) {
                        current = null;
                        shutdown();
                    }
                });
            }
        }

        private void record() throws Exception {
            if (!CAMERA_CONFIG.canRead()) throw new IOException("Không có ipcamera.json");
            JSONObject cfg = new JSONObject(read(CAMERA_CONFIG));
            if (!"ip".equalsIgnoreCase(cfg.optString("source"))) throw new IOException("ipcamera.json chưa bật camera IP");
            String localIp = cfg.optString("localIp", "");
            String host = cfg.optString("host", "192.168.2.64");
            String user = cfg.optString("user", "admin");
            String pass = cfg.optString("password", "");
            int timeout = cfg.optInt("timeoutMs", 5000);
            rotate = cfg.optBoolean("rotate180", false) ? 180 : 0;
            audioEnabled = cfg.optBoolean("recordAudio", true); // ipcamera.json: "recordAudio": false để tắt tiếng

            Date now = new Date();
            dir = new File(VIDEO_DIR, new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now));
            baseName = new SimpleDateFormat("HHmmss", Locale.US).format(now) + "_" + safe(label);
            deadline = System.currentTimeMillis() + maxSec * 1000L;
            removeBrokenParts();

            int channel = CameraStreamSetup.QUALITY[Math.max(0, Math.min(CameraStreamSetup.QUALITY.length - 1, quality))][0];
            try {
                if (new CameraStreamSetup(localIp, host, cfg.optInt("port", 80), user, pass, timeout).apply(quality))
                    Thread.sleep(1500);
            } catch (DigestAuth.AuthException e) {
                throw e;
            } catch (IOException e) {
                // Camera không nhận mức này (vd chưa bật luồng thứ ba): vẫn ghi, bằng luồng phụ đang có.
                Log.w(TAG, "không đặt được chất lượng, ghi luồng phụ: " + e.getMessage());
                channel = 102;
            }

            int failures = 0;
            while (!cancelled && System.currentTimeMillis() < deadline) {
                client = new RtspH264Client(localIp, host, cfg.optInt("rtspPort", 554), "/Streaming/Channels/" + channel,
                        user, pass, timeout);
                if (audioEnabled) client.setAudioSink(this);
                if (cancelled) break;
                newConnection = true;
                audioSeen = false;
                aacAnchorUs = -1;
                connectMs = System.currentTimeMillis();
                try {
                    writeStatus("Đang ghi…");
                    client.run(this);
                    break;
                } catch (DigestAuth.AuthException e) {
                    throw e;
                } catch (IOException e) {
                    Log.w(TAG, "mất luồng camera: " + e.getMessage());
                    failures = newConnection ? failures + 1 : 1; // đã nhận được hình thì đếm lại
                    if (failures >= MAX_FAILURES) throw e;
                    Thread.sleep(2000);
                }
            }
        }

        @Override
        public boolean onFrame(byte[] frame, boolean keyFrame, long ptsUs, byte[] sps, byte[] pps) throws IOException {
            if (cancelled || System.currentTimeMillis() >= deadline) return false;
            if (newConnection) {
                if (!keyFrame) return true;
                // AAC: chờ gói tiếng đầu (tối đa 6 s) rồi mới mở file, để track tiếng không rỗng.
                if (audioEnabled && client != null && client.hasAudio() && client.audioIsAac() && !audioSeen
                        && System.currentTimeMillis() - connectMs < 6000) return true;
                // Camera đổi độ phân giải giữa ván thì buộc phải sang file mới.
                if (mp4 != null && !Arrays.equals(sps, fileSps)) closeFile();
                if (mp4 == null) openFile(sps, pps);
                // Giờ của luồng mới bắt đầu lại từ 0: dời cho khớp thời gian đã trôi trong file.
                shiftUs = (System.currentTimeMillis() - fileStartMs) * 1000 - ptsUs;
                newConnection = false;
            }
            mp4.write(frame, keyFrame, ptsUs + shiftUs);
            return true;
        }

        /** PCMU (camera chưa đặt AAC) → file .wav cạnh video. */
        @Override
        public void onPcmu(byte[] buf, int off, int len) {
            audioSeen = true;
            WavSegment w = wav;
            if (w == null || newConnection) return;
            try {
                w.write(buf, off, len);
            } catch (IOException e) {
                Log.w(TAG, "ghi tiếng lỗi, bỏ tiếng: " + e);
                w.close();
                wav = null;
            }
        }

        /** AAC thô của camera → track tiếng trong MP4. Giờ lấy theo RTP, mốc đầu = lúc nhận AU đầu trong file. */
        @Override
        public void onAac(byte[] buf, int off, int len, long rtpTs) {
            audioSeen = true;
            Mp4Segment m = mp4;
            if (m == null || newConnection || !m.hasAudio()) return;
            if (aacAnchorUs < 0) {
                aacAnchorUs = (System.currentTimeMillis() - fileStartMs) * 1000;
                aacTs0 = rtpTs;
            }
            long rate = Math.max(1, client.audioRate());
            m.writeAudio(buf, off, len, aacAnchorUs + (int) (rtpTs - aacTs0) * 1000000L / rate);
        }

        private void openFile(byte[] sps, byte[] pps) throws IOException {
            cleanup(quotaGb * 1000000000L);
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Không tạo được " + dir);
            if (dir.getUsableSpace() < MIN_FREE_BYTES) throw new IllegalStateException("Máy sắp đầy bộ nhớ, không ghi");
            String suffix = ++files > 1 ? "_" + files : "";
            File base = new File(dir, baseName + suffix);
            wav = null;
            boolean audio = audioEnabled && client != null && client.hasAudio();
            if (audio && client.audioIsAac()) {
                mp4 = new Mp4Segment(new File(base.getPath() + ".mp4"), 0, sps, pps, rotate, client.aacConfig(), client.audioRate(), client.audioChannels());
            } else {
                mp4 = new Mp4Segment(new File(base.getPath() + ".mp4"), 0, sps, pps, rotate);
                if (audio) {
                    try {
                        wav = new WavSegment(new File(base.getPath() + ".wav"));
                    } catch (IOException e) {
                        Log.w(TAG, "không tạo được file tiếng: " + e);
                    }
                }
            }
            fileSps = sps;
            fileStartMs = System.currentTimeMillis();
        }

        private void closeFile() {
            if (mp4 == null) return;
            WavSegment w = wav;
            wav = null;
            if (w != null) w.close();
            if (mp4.close()) saved++;
            else Log.e(TAG, "đóng file lỗi");
            mp4 = null;
            cleanup(quotaGb * 1000000000L); // ván dài có thể vừa vượt hạn mức
        }
    }

    private static void writeStatus(String text) {
        try {
            VIDEO_DIR.mkdirs();
            try (FileOutputStream os = new FileOutputStream(STATUS_FILE)) {
                String line = new SimpleDateFormat("HH:mm dd/MM", Locale.US).format(new Date()) + " — " + text;
                os.write(line.getBytes("UTF-8"));
            }
        } catch (IOException e) {
            Log.w(TAG, "ghi status lỗi: " + e);
        }
    }

    private static List<File> videoFiles() {
        List<File> out = new ArrayList<>();
        File[] days = VIDEO_DIR.listFiles();
        if (days == null) return out;
        for (File day : days) {
            File[] files = day.listFiles();
            if (files == null) continue;
            for (File f : files) if (f.getName().endsWith(".mp4")) out.add(f);
        }
        return out;
    }

    /** Xoá file cũ nhất tới khi dưới hạn mức (chừa 100 MB). */
    private static void cleanup(long quotaBytes) {
        List<File> files = videoFiles();
        // Tên thư mục ngày + giờ đầu tên file = thứ tự thời gian.
        Collections.sort(files, new Comparator<File>() {
            @Override public int compare(File a, File b) { return a.getPath().compareTo(b.getPath()); }
        });
        long total = 0;
        for (File f : files) total += f.length();
        for (int i = 0; i < files.size() && total > quotaBytes - 100000000L; i++) {
            long len = files.get(i).length();
            if (files.get(i).delete()) {
                total -= len;
                new File(files.get(i).getPath().replaceAll("\\.mp4$", ".wav")).delete();
                files.get(i).getParentFile().delete(); // chỉ xoá được khi thư mục rỗng
            }
        }
    }

    private static void removeBrokenParts() {
        File[] days = VIDEO_DIR.listFiles();
        if (days == null) return;
        for (File day : days) {
            File[] files = day.listFiles();
            if (files == null) continue;
            for (File f : files) if (f.getName().endsWith(".part")) f.delete();
        }
    }

    private static String safe(String s) {
        String t = s == null ? "" : s.replaceAll("[\\\\/:*?\"<>|\\s]+", "-");
        return t.length() > 60 ? t.substring(0, 60) : t;
    }

    private static String read(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        }
    }
}
