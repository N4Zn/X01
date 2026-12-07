package com.eduxplore.control.record;

/** Đọc rộng × cao từ SPS H.264 (để khai cho MediaMuxer). */
final class H264Sps {
    private final byte[] d;
    private int bit;

    private H264Sps(byte[] d) { this.d = d; }

    /** @param sps có start code 4 byte ở đầu. */
    static int[] size(byte[] sps) {
        // Bỏ start code + byte header NAL, gỡ emulation prevention (00 00 03).
        byte[] b = new byte[sps.length];
        int n = 0, zeros = 0;
        for (int i = 5; i < sps.length; i++) {
            if (zeros >= 2 && sps[i] == 3) { zeros = 0; continue; }
            zeros = sps[i] == 0 ? zeros + 1 : 0;
            b[n++] = sps[i];
        }
        H264Sps r = new H264Sps(b);
        int profile = r.bits(8);
        r.bits(16); // constraint + level
        r.ue(); // sps id
        int chroma = 1;
        if (profile >= 100) {
            chroma = r.ue();
            if (chroma == 3) r.bits(1);
            r.ue();
            r.ue();
            r.bits(1);
            if (r.bits(1) == 1) { // scaling matrix
                for (int i = 0; i < (chroma == 3 ? 12 : 8); i++) {
                    if (r.bits(1) == 0) continue;
                    int last = 8, next = 8;
                    for (int j = 0; j < (i < 6 ? 16 : 64); j++) {
                        if (next != 0) next = (last + r.se() + 256) % 256;
                        if (next != 0) last = next;
                    }
                }
            }
        }
        r.ue(); // log2_max_frame_num
        int pocType = r.ue();
        if (pocType == 0) {
            r.ue();
        } else if (pocType == 1) {
            r.bits(1);
            r.se();
            r.se();
            int cycle = r.ue();
            for (int i = 0; i < cycle; i++) r.se();
        }
        r.ue(); // ref frames
        r.bits(1);
        int w = (r.ue() + 1) * 16;
        int hMap = r.ue() + 1;
        int frameOnly = r.bits(1);
        int h = (2 - frameOnly) * hMap * 16;
        if (frameOnly == 0) r.bits(1);
        r.bits(1);
        if (r.bits(1) == 1) { // cropping
            int left = r.ue(), right = r.ue(), top = r.ue(), bottom = r.ue();
            int ux = chroma == 0 || chroma == 3 ? 1 : 2;
            int uy = (chroma == 1 ? 2 : 1) * (2 - frameOnly);
            w -= (left + right) * ux;
            h -= (top + bottom) * uy;
        }
        return new int[]{w, h};
    }

    private int bits(int n) {
        int v = 0;
        for (int i = 0; i < n; i++, bit++) {
            int x = bit / 8 < d.length ? (d[bit / 8] >> (7 - bit % 8)) & 1 : 0;
            v = (v << 1) | x;
        }
        return v;
    }

    private int ue() {
        int zeros = 0;
        while (bits(1) == 0 && zeros < 31) zeros++;
        return (1 << zeros) - 1 + bits(zeros);
    }

    private int se() {
        int v = ue();
        return (v & 1) == 1 ? (v + 1) / 2 : -(v / 2);
    }
}
