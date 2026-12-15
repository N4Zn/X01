package com.eduxplore.control.record;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Đặt luồng video của camera Hikvision theo mức chất lượng đã chọn (ISAPI GET rồi PUT cấu hình kênh).
 * Chỉ đổi đúng kênh dùng để ghi: 102 (luồng phụ, tối đa 640x480) hoặc 101 (luồng chính, 720p/1080p; ảnh chụp JPEG của
 * FaceEnroll lấy từ kênh này nên có thể đổi độ phân giải theo). Kênh 103 trên camera này ngắt kết nối ngay sau PLAY.
 */
final class CameraStreamSetup {

    /** Mức chất lượng — thứ tự phải khớp nhãn trong tab Cài đặt. */
    static final int[][] QUALITY = {
            // kênh, rộng, cao, kbps
            {102, 640, 360, 512},
            {101, 1280, 720, 1024},
            {101, 1920, 1080, 2048},
    };

    private final String localIp, host;
    private final int port, timeoutMs;
    private final DigestAuth auth;

    CameraStreamSetup(String localIp, String host, int port, String user, String pass, int timeoutMs) {
        this.localIp = localIp;
        this.host = host;
        this.port = port;
        this.timeoutMs = timeoutMs;
        this.auth = new DigestAuth(user, pass);
    }

    /** Cấu hình hiện tại của kênh (XML ISAPI). */
    String read(int channel) throws IOException {
        Wire.Response got = request("GET", "/ISAPI/Streaming/channels/" + channel, null);
        if (got.status != 200) throw new IOException("Đọc cấu hình kênh " + channel + ": HTTP " + got.status);
        return got.body;
    }

    /** @return true nếu đã phải đổi cấu hình (camera cần chút thời gian khởi động lại luồng). */
    boolean apply(int quality) throws IOException {
        int[] q = QUALITY[Math.max(0, Math.min(QUALITY.length - 1, quality))];
        String path = "/ISAPI/Streaming/channels/" + q[0];
        String old = read(q[0]);
        String xml = patch(old, q[1], q[2], q[3]);
        if (xml.equals(old)) return false;
        Wire.Response put = request("PUT", path, xml);
        if (put.status != 200) throw new IOException("Đặt chất lượng kênh " + q[0] + ": HTTP " + put.status);
        return true;
    }

    static String patch(String xml, int w, int h, int kbps) {
        xml = set(xml, "videoCodecType", "H.264");
        xml = set(xml, "videoResolutionWidth", String.valueOf(w));
        xml = set(xml, "videoResolutionHeight", String.valueOf(h));
        xml = set(xml, "audioCompressionType", "AAC"); // tiếng AAC: chép thẳng vào MP4, K02 không có codec để đổi G.711
        xml = set(xml, "constantBitRate", String.valueOf(kbps));
        xml = set(xml, "vbrUpperCap", String.valueOf(kbps));
        // I-frame mỗi 2 giây (maxFrameRate tính theo 1/100 hình/giây).
        Matcher fps = Pattern.compile("<maxFrameRate>(\\d+)</maxFrameRate>").matcher(xml);
        if (fps.find() && Integer.parseInt(fps.group(1)) >= 100) {
            xml = set(xml, "GovLength", String.valueOf(Integer.parseInt(fps.group(1)) / 50));
            xml = set(xml, "keyFrameInterval", "2000");
        }
        // Tắt H.264+ (SmartCodec): làm I-frame rất thưa.
        return xml.replaceAll("(<SmartCodec>\\s*<enabled>)true(</enabled>)", "$1false$2");
    }

    /** Chỉ thay giá trị thẻ đang có, không thêm thẻ mới. */
    private static String set(String xml, String tag, String value) {
        return xml.replaceAll("<" + tag + ">[^<]*</" + tag + ">", "<" + tag + ">" + value + "</" + tag + ">");
    }

    private Wire.Response request(String method, String path, String body) throws IOException {
        Wire.Response r = send(method, path, body);
        if (r.status == 401) {
            if (!auth.challenge(r.headers.get("www-authenticate"))) throw new IOException("Camera không dùng Digest");
            r = send(method, path, body);
            if (r.status == 401) throw new DigestAuth.AuthException("Sai tài khoản/mật khẩu camera");
        }
        return r;
    }

    private Wire.Response send(String method, String path, String body) throws IOException {
        Socket s = Wire.connect(localIp, host, port, timeoutMs);
        try {
            byte[] bytes = body == null ? new byte[0] : body.getBytes("UTF-8");
            StringBuilder sb = new StringBuilder();
            sb.append(method).append(' ').append(path).append(" HTTP/1.1\r\n")
              .append("Host: ").append(host).append("\r\nConnection: close\r\n");
            String a = auth.header(method, path);
            if (a != null) sb.append("Authorization: ").append(a).append("\r\n");
            if (body != null) sb.append("Content-Type: application/xml\r\n");
            sb.append("Content-Length: ").append(bytes.length).append("\r\n\r\n");
            OutputStream out = s.getOutputStream();
            out.write(sb.toString().getBytes("US-ASCII"));
            out.write(bytes);
            out.flush();
            InputStream in = new BufferedInputStream(s.getInputStream());
            return Wire.readResponse(in, Wire.readLine(in));
        } finally {
            s.close();
        }
    }
}
