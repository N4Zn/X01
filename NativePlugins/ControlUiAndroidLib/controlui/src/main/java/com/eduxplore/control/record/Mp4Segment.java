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
    private int audioTrack = -1;
    private long lastPtsUs = -1, lastAudioUs = -1;

    /** @param file đích .mp4; ptsUs = thời điểm I-frame đầu. */
    Mp4Segment(File file, long ptsUs, byte[] sps, byte[] pps, int rotate) throws IOException {
        this(file, ptsUs, sps, pps, rotate, null, 0, 0);
    }

    /** aacConfig != null: thêm track tiếng AAC (AU thô từ camera, không mã hoá). */
    Mp4Segment(File file, long ptsUs, byte[] sps, byte[] pps, int rotate, byte[] aacConfig, int rate, int channels) throws IOException {
        part = new File(file.getPath() + ".part");
        startUs = ptsUs;
        muxer = new MediaMuxer(part.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int[] size = H264Sps.size(sps);
        MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, size[0], size[1]);
        format.setByteBuffer("csd-0", ByteBuffer.wrap(sps));
        format.setByteBuffer("csd-1", ByteBuffer.wrap(pps));
        track = muxer.addTrack(format);
        if (aacConfig != null) {
            MediaFormat af = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, channels);
            af.setByteBuffer("csd-0", ByteBuffer.wrap(aacConfig));
            audioTrack = muxer.addTrack(af);
        }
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

    /** 1 AU AAC thô; ptsUs cùng trục với khung hình (0 = đầu file). */
    void writeAudio(byte[] au, int off, int len, long ptsUs) {
        if (audioTrack < 0) return;
        long pts = Math.max(ptsUs, lastAudioUs + 1);
        lastAudioUs = pts;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        info.set(off, len, pts, 0);
        muxer.writeSampleData(audioTrack, ByteBuffer.wrap(au), info);
    }

    boolean hasAudio() {
        return audioTrack >= 0;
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
