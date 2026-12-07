package com.eduxplore.control.record;

import java.io.IOException;
import java.security.MessageDigest;

/** Chạy client ghi hình thật với camera giả (fake_camera.py). In 1 dòng cho mỗi khung nhận được. */
public class RtspTest {
    public static void main(String[] args) throws Exception {
        int httpPort = Integer.parseInt(args[0]), rtspPort = Integer.parseInt(args[1]);
        CameraStreamSetup setup = new CameraStreamSetup("127.0.0.1", "127.0.0.1", httpPort, "admin", "secret", 3000);
        System.out.println("changed " + setup.apply(1));
        System.out.println("changed " + setup.apply(1));

        try {
            new CameraStreamSetup("", "127.0.0.1", httpPort, "admin", "wrong", 3000).apply(1);
        } catch (DigestAuth.AuthException e) {
            System.out.println("auth-rejected");
        }

        final int[] n = {0};
        new RtspH264Client("127.0.0.1", "127.0.0.1", rtspPort, "/Streaming/Channels/102", "admin", "secret", 3000)
                .run(new RtspH264Client.Listener() {
                    @Override
                    public boolean onFrame(byte[] frame, boolean key, long ptsUs, byte[] sps, byte[] pps) throws IOException {
                        int[] size = H264Sps.size(sps);
                        try {
                            StringBuilder h = new StringBuilder();
                            for (byte b : MessageDigest.getInstance("MD5").digest(frame)) h.append(String.format("%02x", b & 0xFF));
                            System.out.println("frame " + (key ? 1 : 0) + " " + ptsUs + " " + size[0] + "x" + size[1] + " " + h);
                        } catch (java.security.NoSuchAlgorithmException e) {
                            throw new IOException(e);
                        }
                        return ++n[0] < 4;
                    }
                });
        System.out.println("done");
    }
}
