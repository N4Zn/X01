package com.eduxplore.control.record;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * Tiếng của camera (PCMU 8 kHz) lưu cạnh video: cùng tên, đuôi .wav (PCM 16 bit mono 8000 Hz). Không dùng MediaCodec:
 * K02 thiếu libdirect-coredump.so nên mọi MediaCodec treo, không nhúng AAC vào MP4 được. Đuôi .part tới khi đóng.
 */
final class WavSegment {
    private final File part;
    private final RandomAccessFile file;
    private long bytes;
    private final byte[] buf = new byte[4096];

    WavSegment(File wav) throws IOException {
        part = new File(wav.getPath() + ".part");
        file = new RandomAccessFile(part, "rw");
        file.setLength(0);
        file.write(new byte[44]); // chừa chỗ cho header, điền khi đóng
    }

    /** PCMU → PCM16 little-endian. */
    void write(byte[] mu, int off, int len) throws IOException {
        for (int done = 0; done < len; ) {
            int n = Math.min(len - done, buf.length / 2);
            for (int i = 0; i < n; i++) {
                int u = ~mu[off + done + i] & 0xFF;
                int v = (((u & 0x0F) << 3) + 0x84) << ((u >> 4) & 7);
                v -= 0x84;
                if ((u & 0x80) != 0) v = -v;
                buf[2 * i] = (byte) v;
                buf[2 * i + 1] = (byte) (v >> 8);
            }
            file.write(buf, 0, n * 2);
            bytes += n * 2;
            done += n;
        }
    }

    /** @return true nếu có tiếng và đã lưu. */
    boolean close() {
        try {
            if (bytes == 0) {
                file.close();
                part.delete();
                return false;
            }
            file.seek(0);
            byte[] h = new byte[44];
            put(h, 0, "RIFF");
            le(h, 4, 36 + bytes, 4);
            put(h, 8, "WAVEfmt ");
            le(h, 16, 16, 4);
            le(h, 20, 1, 2);      // PCM
            le(h, 22, 1, 2);      // mono
            le(h, 24, 8000, 4);
            le(h, 28, 16000, 4);
            le(h, 32, 2, 2);
            le(h, 34, 16, 2);
            put(h, 36, "data");
            le(h, 40, bytes, 4);
            file.write(h);
            file.close();
            return part.renameTo(new File(part.getPath().replace(".part", "")));
        } catch (IOException e) {
            part.delete();
            return false;
        }
    }

    private static void put(byte[] h, int at, String s) {
        for (int i = 0; i < s.length(); i++) h[at + i] = (byte) s.charAt(i);
    }

    private static void le(byte[] h, int at, long v, int n) {
        for (int i = 0; i < n; i++) h[at + i] = (byte) (v >> (8 * i));
    }
}
