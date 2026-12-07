package com.eduxplore.control.record;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Phần đọc/ghi chung của HTTP và RTSP (cùng dạng "dòng trạng thái + header + body"). */
final class Wire {

    static final class Response {
        int status;
        final Map<String, String> headers = new HashMap<String, String>(); // tên chữ thường
        String body = "";
    }

    /** localIp != "" thì ép socket đi qua giao diện có IP đó (eth0), không đi Wi-Fi. */
    static Socket connect(String localIp, String host, int port, int timeoutMs) throws IOException {
        Socket s = new Socket();
        try {
            if (localIp != null && !localIp.isEmpty()) s.bind(new InetSocketAddress(InetAddress.getByName(localIp), 0));
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            s.setSoTimeout(timeoutMs);
            return s;
        } catch (IOException e) {
            s.close();
            throw e;
        }
    }

    static String readLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') return sb.toString();
            if (b != '\r') sb.append((char) b);
            if (sb.length() > 8192) throw new IOException("Dòng header quá dài");
        }
        if (sb.length() == 0) throw new IOException("Camera đóng kết nối");
        return sb.toString();
    }

    /** firstLine = dòng trạng thái đã đọc (hoặc phần còn lại của nó). */
    static Response readResponse(InputStream in, String firstLine) throws IOException {
        String[] sp = firstLine.split(" ", 3);
        if (sp.length < 2) throw new IOException("Phản hồi lạ: " + firstLine);
        Response r = new Response();
        r.status = Integer.parseInt(sp[1].trim());
        String line;
        while (!(line = readLine(in)).isEmpty()) {
            int c = line.indexOf(':');
            if (c < 0) continue;
            String k = line.substring(0, c).trim().toLowerCase(Locale.US);
            String v = line.substring(c + 1).trim();
            // Nhiều WWW-Authenticate: giữ cái Digest.
            if (k.equals("www-authenticate") && r.headers.containsKey(k) && !v.startsWith("Digest")) continue;
            r.headers.put(k, v);
        }
        String len = r.headers.get("content-length");
        if (len != null) {
            int n = Integer.parseInt(len.trim());
            if (n < 0 || n > 1 << 20) throw new IOException("Body quá lớn: " + n);
            byte[] body = new byte[n];
            readFully(in, body, n);
            r.body = new String(body, "UTF-8");
        }
        return r;
    }

    static void readFully(InputStream in, byte[] buf, int n) throws IOException {
        int off = 0;
        while (off < n) {
            int r = in.read(buf, off, n - off);
            if (r < 0) throw new IOException("Camera đóng kết nối");
            off += r;
        }
    }
}
