package com.eduxplore.control.record;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;

/**
 * Ghi thử trên K02 bằng đúng code của RecorderService, không cần APK:
 *   app_process /system/bin com.eduxplore.control.record.RecordCli <ipcamera.json> <giây> <chất lượng 0-2> <ra.mp4> [kênh: chỉ ghi kênh đó, không đổi cấu hình]
 * Lưu cấu hình kênh camera trước khi đổi vào <ra.mp4>.channel.xml.
 */
public class RecordCli {
    public static void main(String[] args) throws Exception {
        JSONObject cfg = new JSONObject(new String(Files.readAllBytes(new File(args[0]).toPath()), "UTF-8"));
        final long limitUs = Long.parseLong(args[1]) * 1000000L;
        int quality = Integer.parseInt(args[2]);
        final File out = new File(args[3]);
        final int rotate = cfg.optBoolean("rotate180", false) ? 180 : 0;
        String localIp = cfg.optString("localIp", ""), host = cfg.optString("host", "192.168.2.64");
        String user = cfg.optString("user", "admin"), pass = cfg.optString("password", "");
        int timeout = cfg.optInt("timeoutMs", 5000);
        int channel = args.length > 4 ? Integer.parseInt(args[4]) : CameraStreamSetup.QUALITY[quality][0];

        CameraStreamSetup setup = new CameraStreamSetup(localIp, host, cfg.optInt("port", 80), user, pass, timeout);
        try (FileOutputStream os = new FileOutputStream(out.getPath() + ".channel.xml")) {
            os.write(setup.read(channel).getBytes("UTF-8"));
        }
        boolean changed = args.length <= 4 && setup.apply(quality);
        System.out.println("kênh " + channel + (changed ? " đã đổi cấu hình" : " giữ nguyên"));
        if (changed) Thread.sleep(1500);

        final Mp4Segment[] seg = {null};
        final long[] t0Frame = {0};
        final long[] stat = {0, 0, 0, 0}; // khung, byte, pts cuối, I-frame
        long t0 = System.currentTimeMillis();
        try {
            final RtspH264Client client = new RtspH264Client(localIp, host, cfg.optInt("rtspPort", 554), "/Streaming/Channels/" + channel, user, pass, timeout);
            final long[] au = {-1, 0, 0}; // mốc µs, rtp đầu, số AU
            client.setAudioSink(new RtspH264Client.AudioSink() {
                @Override public void onPcmu(byte[] b, int off, int len) { }
                @Override public void onAac(byte[] b, int off, int len, long ts) {
                    if (seg[0] == null || !seg[0].hasAudio()) return;
                    if (au[0] < 0) { au[0] = (System.currentTimeMillis() - t0Frame[0]) * 1000; au[1] = ts; }
                    seg[0].writeAudio(b, off, len, au[0] + (int) (ts - au[1]) * 1000000L / client.audioRate());
                    au[2]++;
                }
            });
            client
                    .run(new RtspH264Client.Listener() {
                        @Override
                        public boolean onFrame(byte[] frame, boolean key, long ptsUs, byte[] sps, byte[] pps) throws IOException {
                            if (seg[0] == null) {
                                if (!key) return true;
                                int[] size = H264Sps.size(sps);
                                System.out.println("hình " + size[0] + "x" + size[1]);
                                boolean aac = client.hasAudio() && client.audioIsAac();
                                System.out.println("tiếng: " + (client.hasAudio() ? (aac ? "AAC " + client.audioRate() + "Hz x" + client.audioChannels() : "PCMU") : "không"));
                                seg[0] = aac ? new Mp4Segment(out, ptsUs, sps, pps, rotate, client.aacConfig(), client.audioRate(), client.audioChannels()) : new Mp4Segment(out, ptsUs, sps, pps, rotate);
                                t0Frame[0] = System.currentTimeMillis();
                            }
                            seg[0].write(frame, key, ptsUs);
                            stat[0]++;
                            stat[1] += frame.length;
                            stat[2] = ptsUs - seg[0].startUs;
                            if (key) stat[3]++;
                            return stat[2] < limitUs;
                        }
                    });
        } finally {
            boolean ok = seg[0] != null && seg[0].close();
            double sec = stat[2] / 1e6;
            System.out.printf("lưu=%s khung=%d I=%d video=%.1fs đồng hồ=%.1fs %.1f fps %.0f kbps%n", ok, stat[0], stat[3], sec,
                    (System.currentTimeMillis() - t0) / 1e3, sec > 0 ? stat[0] / sec : 0, sec > 0 ? stat[1] * 8 / sec / 1000 : 0);
        }
    }
}
