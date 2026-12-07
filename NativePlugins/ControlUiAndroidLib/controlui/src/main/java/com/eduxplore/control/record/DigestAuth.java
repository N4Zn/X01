package com.eduxplore.control.record;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Digest/MD5 dùng chung cho HTTP (ISAPI) và RTSP của camera. Java thuần (test được trên PC). */
final class DigestAuth {
    /** Sai tài khoản/mật khẩu: KHÔNG thử lại (Hikvision khoá IP sau vài lần sai). */
    static final class AuthException extends IOException {
        AuthException(String m) { super(m); }
    }

    private static final Pattern PARAM = Pattern.compile("(\\w+)=(?:\"([^\"]*)\"|([^,\\s]*))");

    private final String user, pass;
    private String realm, nonce, opaque;
    private boolean useQop;
    private int nc;

    DigestAuth(String user, String pass) {
        this.user = user;
        this.pass = pass;
    }

    /** Nhận giá trị 1 header WWW-Authenticate. false = không phải thử thách Digest. */
    boolean challenge(String header) throws IOException {
        if (header == null || !header.regionMatches(true, 0, "Digest", 0, 6)) return false;
        String r = null, n = null, o = null, qop = null;
        Matcher m = PARAM.matcher(header.substring(6));
        while (m.find()) {
            String k = m.group(1).toLowerCase(Locale.US);
            String v = m.group(2) != null ? m.group(2) : m.group(3);
            if (k.equals("realm")) r = v;
            else if (k.equals("nonce")) n = v;
            else if (k.equals("opaque")) o = v;
            else if (k.equals("qop")) qop = v;
        }
        if (r == null || n == null) return false;
        if (pass.isEmpty()) throw new AuthException("Chưa có mật khẩu camera trong ipcamera.json");
        realm = r;
        nonce = n;
        opaque = o;
        useQop = qop != null && qop.contains("auth");
        nc = 0;
        return true;
    }

    /** Giá trị header Authorization; null khi chưa nhận thử thách. */
    String header(String method, String uri) throws IOException {
        if (nonce == null) return null;
        String ncStr = String.format(Locale.US, "%08x", ++nc);
        byte[] rnd = new byte[8];
        new SecureRandom().nextBytes(rnd);
        String cnonce = hex(rnd);
        String ha1 = md5(user + ":" + realm + ":" + pass);
        String ha2 = md5(method + ":" + uri);
        String response = useQop
                ? md5(ha1 + ":" + nonce + ":" + ncStr + ":" + cnonce + ":auth:" + ha2)
                : md5(ha1 + ":" + nonce + ":" + ha2);
        StringBuilder sb = new StringBuilder("Digest username=\"").append(user)
                .append("\", realm=\"").append(realm)
                .append("\", nonce=\"").append(nonce)
                .append("\", uri=\"").append(uri)
                .append("\", response=\"").append(response).append('"');
        if (useQop) sb.append(", qop=auth, nc=").append(ncStr).append(", cnonce=\"").append(cnonce).append('"');
        if (opaque != null) sb.append(", opaque=\"").append(opaque).append('"');
        return sb.toString();
    }

    static String md5(String s) throws IOException {
        try {
            return hex(MessageDigest.getInstance("MD5").digest(s.getBytes("UTF-8")));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) sb.append(String.format(Locale.US, "%02x", x & 0xFF));
        return sb.toString();
    }
}
