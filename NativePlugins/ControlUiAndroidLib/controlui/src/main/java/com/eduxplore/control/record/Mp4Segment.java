package com.eduxplore.control.record;

import android.media.MediaCodec;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/** 1 file MP4 đang ghi (đuôi .part, đổi thành .mp4 khi đóng xong). Dùng chung cho service và lệnh thử trên máy. */
final class Mp4Segment {
    final long startUs;
    private final File part;
    private final MediaMuxer muxer;
    private final int track;
    private long lastPtsUs = -1;

    /** @param file đích .mp4; ptsUs = thời điểm I-frame đầu. */
    Mp4Segment(File file, long ptsUs, byte[] sps, byte[] pps, int rotate) throws IOException {
        part = new File(file.getPath() + ".part");
        startUs = ptsUs;
        muxer = new MediaMuxer(part.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int[] size = H264Sps.size(sps);
        MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, size[0], size[1]);
        format.setByteBuffer("csd-0", ByteBuffer.wrap(sps));
        format.setByteBuffer("csd-1", ByteBuffer.wrap(pps));
        track = muxer.addTrack(format);
        muxer.setOrientationHint(rotate);
        muxer.start();
    }

    void write(byte[] frame, boolean keyFrame, long ptsUs) {
        long pts = Math.max(ptsUs - startUs, lastPtsUs + 1);
        lastPtsUs = pts;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        info.set(0, frame.length, pts, keyFrame ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
        muxer.writeSampleData(track, ByteBuffer.wrap(frame), info);
    }

    /** @return true nếu file đã lưu được. */
    boolean close() {
        try {
            muxer.stop();
            muxer.release();
            return part.renameTo(new File(part.getPath().replace(".part", "")));
        } catch (RuntimeException e) {
            muxer.release();
            part.delete();
            return false;
        }
    }
}
