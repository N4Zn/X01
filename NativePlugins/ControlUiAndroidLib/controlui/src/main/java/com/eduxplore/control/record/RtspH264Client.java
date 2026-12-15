package com.eduxplore.control.record;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

/**
 * RTSP tối giản: chỉ lấy track video H.264, RTP đi chung kết nối TCP (interleaved). Không giải mã — trả từng khung
 * Annex-B để đóng thẳng vào MP4. Java thuần (test được trên PC: Tools/rtsp_record_test).
 */
final class RtspH264Client {

    interface Listener {
        /** @param frame NAL có start code 00 00 00 01; sps/pps cũng có start code. false = dừng. */
        boolean onFrame(byte[] frame, boolean keyFrame, long ptsUs, byte[] sps, byte[] pps) throws IOException;
    }

    /** Tiếng của camera. PCMU: payload RTP thô. AAC (RFC 3640 AAC-hbr): từng AU thô, rtpTs = giờ RTP (tần số audioRate()) của AU đó. */
    interface AudioSink {
        void onPcmu(byte[] buf, int off, int len) throws IOException;

        void onAac(byte[] buf, int off, int len, long rtpTs) throws IOException;
    }

    private static final byte[] START = {0, 0, 0, 1};

    private final String localIp, host, url;
    private final int port, timeoutMs;
    private final DigestAuth auth;

    private AudioSink audioSink;
    private String audioControl;
    private boolean audioOk;
    private boolean audioAac;
    private byte[] aacConfig;
    private int audioRate = 8000, audioChannels = 1, sizeLen = 13, indexLen = 3;
    private volatile boolean stopped;
    private volatile Socket socket;
    private InputStream in;
    private OutputStream out;
    private int cseq;
    private String session;

    // Gom khung
    private final ByteArrayOutputStream frame = new ByteArrayOutputStream(256 * 1024);
    private final ByteArrayOutputStream fu = new ByteArrayOutputStream(256 * 1024);
    private byte[] sps, pps;
    private boolean key, broken, fuOpen;
    private int expectedSeq = -1;
    private long lastTs = -1, ticks;

    RtspH264Client(String localIp, String host, int port, String path, String user, String pass, int timeoutMs) {
        this.localIp = localIp;
        this.host = host;
        this.port = port;
        this.url = "rtsp://" + host + ":" + port + path;
        this.timeoutMs = timeoutMs;
        this.auth = new DigestAuth(user, pass);
    }

    /** Đặt trước run(): có thì kéo thêm track tiếng (nếu camera có PCMU). */
    void setAudioSink(AudioSink sink) {
        audioSink = sink;
    }

    /** Sau khi PLAY: kết nối này có nhận tiếng không. */
    boolean hasAudio() {
        return audioOk;
    }

    /** true = AAC (ghi thẳng vào MP4), false = PCMU (ghi .wav). */
    boolean audioIsAac() {
        return audioAac;
    }

    byte[] aacConfig() {
        return aacConfig;
    }

    int audioRate() {
        return audioRate;
    }

    int audioChannels() {
        return audioChannels;
    }

    /** Gọi được từ luồng khác. */
    void stop() {
        stopped = true;
    }

    /** Chạy tới khi stop() / listener trả false; ném IOException khi mất kết nối. */
    void run(Listener listener) throws IOException {
        socket = Wire.connect(localIp, host, port, timeoutMs);
        try {
            in = new BufferedInputStream(socket.getInputStream(), 64 * 1024);
            out = socket.getOutputStream();
            Wire.Response d = call("DESCRIBE", url, "Accept: application/sdp\r\n");
            String base = d.headers.containsKey("content-base") ? d.headers.get("content-base") : url + "/";
            String control = parseSdp(d.body);
            String track = control.startsWith("rtsp://") ? control : (base.endsWith("/") ? base : base + "/") + control;
            Wire.Response s = call("SETUP", track, "Transport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n");
            String sess = s.headers.get("session");
            if (sess == null) throw new IOException("SETUP không trả Session");
            session = sess.split(";")[0].trim();
            audioOk = false;
            if (audioSink != null && audioControl != null) {
                try {
                    call("SETUP", audioControl.startsWith("rtsp://") ? audioControl : (base.endsWith("/") ? base : base + "/") + audioControl,
                            "Transport: RTP/AVP/TCP;unicast;interleaved=2-3\r\n");
                    audioOk = true;
                } catch (IOException e) {
                    audioOk = false; // không có tiếng thì vẫn ghi hình
                }
            }
            call("PLAY", base, "Range: npt=0.000-\r\n");
            receive(listener, base);
            try { send("TEARDOWN", base, ""); } catch (IOException ignored) { }
        } finally {
            socket.close();
        }
    }

    private void receive(Listener listener, String base) throws IOException {
        byte[] packet = new byte[65536];
        long lastPing = System.currentTimeMillis();
        while (!stopped) {
            int first = in.read();
            if (first < 0) throw new IOException("Camera đóng kết nối");
            if (first == '$') {
                int channel = in.read();
                int len = (in.read() << 8) | in.read();
                if (channel < 0 || len < 0) throw new IOException("Camera đóng kết nối");
                Wire.readFully(in, packet, len);
                if (channel == 0 && !rtp(packet, len, listener)) return;
                if (channel == 2 && audioOk) audio(packet, len);
            } else {
                // Phản hồi keepalive xen giữa luồng RTP.
                Wire.readResponse(in, (char) first + Wire.readLine(in));
            }
            if (System.currentTimeMillis() - lastPing > 20000) {
                lastPing = System.currentTimeMillis();
                send("GET_PARAMETER", base, "");
            }
        }
    }

    private void audio(byte[] p, int len) throws IOException {
        if (len < 12) return;
        int off = 12 + (p[0] & 0x0F) * 4;
        if ((p[0] & 0x10) != 0 && off + 4 <= len) off += 4 + (((p[off + 2] & 0xFF) << 8) | (p[off + 3] & 0xFF)) * 4;
        if ((p[0] & 0x20) != 0) len -= p[len - 1] & 0xFF;
        if (off >= len) return;
        if (!audioAac) {
            audioSink.onPcmu(p, off, len - off);
            return;
        }
        // AAC-hbr: [AU-headers-length 16 bit][mỗi AU: sizeLen bit kích thước + indexLen bit][dữ liệu các AU nối nhau]
        if (off + 2 > len) return;
        int headerBits = ((p[off] & 0xFF) << 8) | (p[off + 1] & 0xFF);
        int perAu = sizeLen + indexLen, n = headerBits / perAu;
        int data = off + 2 + (headerBits + 7) / 8;
        long ts = ((p[4] & 0xFFL) << 24) | ((p[5] & 0xFF) << 16) | ((p[6] & 0xFF) << 8) | (p[7] & 0xFF);
        int bit = (off + 2) * 8;
        for (int i = 0; i < n; i++) {
            int size = 0;
            for (int b = 0; b < sizeLen; b++, bit++) size = (size << 1) | ((p[bit >> 3] >> (7 - (bit & 7))) & 1);
            bit += indexLen;
            if (size <= 0 || data + size > len) return; // AU bị cắt qua nhiều gói: bỏ
            audioSink.onAac(p, data, size, ts + (long) i * 1024);
            data += size;
        }
    }

    private boolean rtp(byte[] p, int len, Listener listener) throws IOException {
        if (len < 12) return true;
        int off = 12 + (p[0] & 0x0F) * 4;
        if ((p[0] & 0x10) != 0 && off + 4 <= len) off += 4 + (((p[off + 2] & 0xFF) << 8) | (p[off + 3] & 0xFF)) * 4;
        if ((p[0] & 0x20) != 0) len -= p[len - 1] & 0xFF; // padding
        if (off >= len) return true;
        boolean marker = (p[1] & 0x80) != 0;
        int seq = ((p[2] & 0xFF) << 8) | (p[3] & 0xFF);
        long ts = ((p[4] & 0xFFL) << 24) | ((p[5] & 0xFF) << 16) | ((p[6] & 0xFF) << 8) | (p[7] & 0xFF);
        if (expectedSeq >= 0 && seq != expectedSeq) broken = true; // mất gói: bỏ tới I-frame sau
        expectedSeq = (seq + 1) & 0xFFFF;

        // Timestamp đổi mà khung trước chưa có marker → đẩy khung trước.
        if (lastTs >= 0 && ts != lastTs) {
            if (frame.size() > 0 && !emit(listener)) return false;
            ticks += (int) (ts - lastTs); // hiệu 32-bit có dấu: chịu được quay vòng
        }
        lastTs = ts;

        int type = p[off] & 0x1F;
        if (type >= 1 && type <= 23) {
            nal(p, off, len - off);
        } else if (type == 24) { // STAP-A
            int i = off + 1;
            while (i + 2 <= len) {
                int n = ((p[i] & 0xFF) << 8) | (p[i + 1] & 0xFF);
                i += 2;
                if (n == 0 || i + n > len) break;
                nal(p, i, n);
                i += n;
            }
        } else if (type == 28 && off + 2 <= len) { // FU-A
            int h = p[off + 1] & 0xFF;
            if ((h & 0x80) != 0) {
                fu.reset();
                fu.write((p[off] & 0xE0) | (h & 0x1F));
                fuOpen = true;
            }
            if (fuOpen) {
                fu.write(p, off + 2, len - off - 2);
                if ((h & 0x40) != 0) {
                    byte[] whole = fu.toByteArray();
                    nal(whole, 0, whole.length);
                    fuOpen = false;
                }
            }
        }
        return !(marker && frame.size() > 0) || emit(listener);
    }

    private void nal(byte[] b, int off, int len) {
        int type = b[off] & 0x1F;
        if (type == 7 || type == 8) {
            byte[] set = new byte[len + 4];
            System.arraycopy(START, 0, set, 0, 4);
            System.arraycopy(b, off, set, 4, len);
            if (type == 7) sps = set;
            else pps = set;
            return;
        }
        if (type == 9) return; // access unit delimiter
        if (type == 5) key = true;
        frame.write(START, 0, 4);
        frame.write(b, off, len);
    }

    private boolean emit(Listener listener) throws IOException {
        byte[] data = frame.toByteArray();
        boolean isKey = key;
        frame.reset();
        key = false;
        if (broken) {
            if (!isKey) return true;
            broken = false;
        }
        if (sps == null || pps == null) return true;
        return listener.onFrame(data, isKey, ticks * 100 / 9, sps, pps);
    }

    /** Lấy a=control của track video và SPS/PPS (sprop-parameter-sets). */
    private String parseSdp(String sdp) throws IOException {
        boolean video = false, audio = false, pcmu = false, aac = false;
        String control = null, codec = "", aControl = null;
        audioControl = null;
        audioAac = false;
        aacConfig = null;
        for (String raw : sdp.split("\n")) {
            String line = raw.trim();
            if (line.startsWith("m=")) {
                video = line.startsWith("m=video");
                audio = line.startsWith("m=audio");
            }
            if (audio) {
                if (line.startsWith("a=control:")) aControl = line.substring(10);
                String low = line.toLowerCase(java.util.Locale.US);
                if (low.startsWith("a=rtpmap:") && line.contains("PCMU/8000")) pcmu = true;
                if (low.startsWith("a=rtpmap:") && low.contains("mpeg4-generic/")) {
                    aac = true;
                    String[] f = line.substring(line.indexOf(' ') + 1).split("/");
                    try {
                        audioRate = Integer.parseInt(f[1].trim());
                        audioChannels = f.length > 2 ? Integer.parseInt(f[2].trim()) : 1;
                    } catch (NumberFormatException ignored) { }
                }
                if (low.startsWith("a=fmtp:")) {
                    for (String kv : line.substring(line.indexOf(' ') + 1).split(";")) {
                        String[] t = kv.trim().split("=", 2);
                        if (t.length < 2) continue;
                        String k = t[0].toLowerCase(java.util.Locale.US), v = t[1].trim();
                        if (k.equals("config")) aacConfig = hex(v);
                        else if (k.equals("sizelength")) sizeLen = Integer.parseInt(v);
                        else if (k.equals("indexlength")) indexLen = Integer.parseInt(v);
                    }
                }
                continue;
            }
            if (!video) continue;
            if (line.startsWith("a=control:")) control = line.substring(10);
            if (line.startsWith("a=rtpmap:")) codec = line.substring(line.indexOf(' ') + 1);
            int i = line.indexOf("sprop-parameter-sets=");
            if (i >= 0) {
                String[] sets = line.substring(i + 21).split(";")[0].split(",");
                for (String s : sets) {
                    byte[] n = base64(s.trim());
                    if (n.length > 0) nal(n, 0, n.length);
                }
            }
        }
        if (aac && aacConfig != null && aControl != null) {
            audioControl = aControl;
            audioAac = true;
        } else if (pcmu) {
            audioControl = aControl;
            audioRate = 8000;
            audioChannels = 1;
        }
        if (control == null) throw new IOException("Camera không có track video");
        if (!codec.startsWith("H264")) throw new IOException("Luồng không phải H.264 (" + codec + "), đổi trong web camera");
        return control;
    }

    private static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return out;
    }

    private static byte[] base64(String s) {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        int acc = 0, bits = 0;
        for (int i = 0; i < s.length(); i++) {
            int v = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".indexOf(s.charAt(i));
            if (v < 0) continue;
            acc = (acc << 6) | v;
            bits += 6;
            if (bits >= 8) {
                bits -= 8;
                bo.write((acc >> bits) & 0xFF);
            }
        }
        return bo.toByteArray();
    }

    private Wire.Response call(String method, String uri, String extra) throws IOException {
        send(method, uri, extra);
        Wire.Response r = Wire.readResponse(in, Wire.readLine(in));
        if (r.status == 401) {
            if (!auth.challenge(r.headers.get("www-authenticate"))) throw new IOException("Camera không dùng Digest");
            send(method, uri, extra);
            r = Wire.readResponse(in, Wire.readLine(in));
            if (r.status == 401) throw new DigestAuth.AuthException("Sai tài khoản/mật khẩu camera");
        }
        if (r.status != 200) throw new IOException("RTSP " + method + ": " + r.status);
        return r;
    }

    private void send(String method, String uri, String extra) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append(method).append(' ').append(uri).append(" RTSP/1.0\r\nCSeq: ").append(++cseq).append("\r\n");
        String a = auth.header(method, uri);
        if (a != null) sb.append("Authorization: ").append(a).append("\r\n");
        if (session != null) sb.append("Session: ").append(session).append("\r\n");
        sb.append(extra).append("\r\n");
        out.write(sb.toString().getBytes("US-ASCII"));
        out.flush();
    }
}
