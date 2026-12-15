package com.eduxplore.control.record;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.file.Files;

/**
 * Thử mic của camera IP trên K02: kéo track audio RTSP (PCMU/8000) N giây, in mức tiếng, lưu WAV.
 *   app_process /system/bin com.eduxplore.control.record.AudioProbe <ipcamera.json> <giây> <ra.wav>
 */
public class AudioProbe {
    static int cseq;
    static DigestAuth auth;
    static String session;
    static InputStream in;
    static OutputStream out;

    public static void main(String[] a) throws Exception {
        JSONObject cfg = new JSONObject(new String(Files.readAllBytes(new File(a[0]).toPath()), "UTF-8"));
        int sec = Integer.parseInt(a[1]);
        String host = cfg.optString("host", "192.168.2.64");
        auth = new DigestAuth(cfg.optString("user", "admin"), cfg.optString("password", ""));
        Socket s = Wire.connect(cfg.optString("localIp", ""), host, cfg.optInt("rtspPort", 554), 5000);
        in = new BufferedInputStream(s.getInputStream(), 65536);
        out = s.getOutputStream();
        String url = "rtsp://" + host + ":" + cfg.optInt("rtspPort", 554) + "/Streaming/Channels/101";
        Wire.Response d = call("DESCRIBE", url, "Accept: application/sdp\r\n");
        System.out.println("--- SDP ---\n" + d.body);
        String base = d.headers.containsKey("content-base") ? d.headers.get("content-base") : url + "/";
        String control = null;
        boolean audio = false;
        for (String raw : d.body.split("\n")) {
            String l = raw.trim();
            if (l.startsWith("m=")) audio = l.startsWith("m=audio");
            if (audio && l.startsWith("a=control:")) control = l.substring(10);
        }
        if (control == null) { System.out.println("KHONG CO TRACK AUDIO trong SDP"); return; }
        String track = control.startsWith("rtsp://") ? control : (base.endsWith("/") ? base : base + "/") + control;
        Wire.Response st = call("SETUP", track, "Transport: RTP/AVP/TCP;unicast;interleaved=0-1\r\n");
        session = st.headers.get("session").split(";")[0].trim();
        call("PLAY", base, "Range: npt=0.000-\r\n");
        ByteArrayOutputStream mu = new ByteArrayOutputStream();
        byte[] pk = new byte[65536];
        long end = System.currentTimeMillis() + sec * 1000L;
        int packets = 0;
        while (System.currentTimeMillis() < end) {
            int f = in.read();
            if (f < 0) break;
            if (f != '$') { Wire.readResponse(in, (char) f + Wire.readLine(in)); continue; }
            int ch = in.read(), len = (in.read() << 8) | in.read();
            Wire.readFully(in, pk, len);
            if (ch != 0 || len < 13) continue;
            int off = 12 + (pk[0] & 0x0F) * 4;
            mu.write(pk, off, len - off);
            packets++;
        }
        s.close();
        byte[] m = mu.toByteArray();
        System.out.println("packets=" + packets + " samples=" + m.length + " (~" + (m.length / 8000.0) + " s)");
        ByteArrayOutputStream wav = new ByteArrayOutputStream();
        int peak = 0;
        for (int sIdx = 0; sIdx * 8000 < m.length; sIdx++) {
            double sum = 0; int n = 0, pk1 = 0;
            for (int i = sIdx * 8000; i < Math.min(m.length, (sIdx + 1) * 8000); i++) {
                short v = ulaw(m[i]);
                sum += (double) v * v; n++; pk1 = Math.max(pk1, Math.abs((int) v));
                wav.write(v & 0xFF); wav.write((v >> 8) & 0xFF);
            }
            peak = Math.max(peak, pk1);
            System.out.printf("giay %d: RMS %.1f dBFS, dinh %.1f dBFS%n", sIdx + 1,
                    20 * Math.log10(Math.sqrt(sum / Math.max(1, n)) / 32768.0 + 1e-9), 20 * Math.log10(pk1 / 32768.0 + 1e-9));
        }
        byte[] pcm = wav.toByteArray();
        try (FileOutputStream fo = new FileOutputStream(a[2])) {
            java.nio.ByteBuffer h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            h.put("RIFF".getBytes()).putInt(36 + pcm.length).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1)
                    .putShort((short) 1).putInt(8000).putInt(16000).putShort((short) 2).putShort((short) 16)
                    .put("data".getBytes()).putInt(pcm.length);
            fo.write(h.array());
            fo.write(pcm);
        }
        System.out.println("peak " + peak);
    }

    static short ulaw(byte b) {
        int u = ~b & 0xFF, sign = u & 0x80, exp = (u >> 4) & 7, man = u & 0x0F;
        int v = ((man << 3) + 0x84) << exp;
        v -= 0x84;
        return (short) (sign != 0 ? -v : v);
    }

    static Wire.Response call(String method, String uri, String extra) throws Exception {
        send(method, uri, extra);
        Wire.Response r = Wire.readResponse(in, Wire.readLine(in));
        if (r.status == 401) {
            auth.challenge(r.headers.get("www-authenticate"));
            send(method, uri, extra);
            r = Wire.readResponse(in, Wire.readLine(in));
        }
        if (r.status != 200) throw new Exception("RTSP " + method + " " + r.status);
        return r;
    }

    static void send(String method, String uri, String extra) throws Exception {
        StringBuilder sb = new StringBuilder(method + " " + uri + " RTSP/1.0\r\nCSeq: " + (++cseq) + "\r\n");
        String h = auth.header(method, uri);
        if (h != null) sb.append("Authorization: ").append(h).append("\r\n");
        if (session != null) sb.append("Session: ").append(session).append("\r\n");
        sb.append(extra).append("\r\n");
        out.write(sb.toString().getBytes("US-ASCII"));
        out.flush();
    }
}
