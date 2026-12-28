package com.eq15.app;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.Random;

/** Memutar file audio atau bunyi tes melalui Dsp. */
class Player {
    private static Thread thread;
    private static volatile boolean stop;
    static volatile int version; // dinaikkan setiap pengaturan berubah
    static volatile boolean paused, repeat;
    static volatile float sineHz = 1000;
    /** Puncak sinyal untuk VU meter: masuk L, masuk R, LOW, HIGH; lalu kerja limiter (dB). */
    static final float[] peak = new float[4], limit = new float[2];
    static final int NOISE = 0, CLICK = 1, SINE = 2;

    static synchronized void stop() {
        stop = true;
        paused = false;
        if (thread != null) {
            try { thread.join(1500); } catch (InterruptedException ignored) {}
            thread = null;
        }
    }

    /** uri null = bunyi tes sesuai kind. */
    static synchronized void play(Context context, Uri uri, int kind, Runnable onError) {
        stop();
        stop = false;
        Context c = context.getApplicationContext();
        thread = new Thread(() -> {
            try {
                if (uri == null) test(c, kind);
                else do file(c, uri); while (repeat && !stop);
            } catch (Exception e) { onError.run(); }
            java.util.Arrays.fill(peak, 0);
            java.util.Arrays.fill(limit, 0);
        });
        thread.start();
    }

    private static class Out {
        final Context c;
        final Dsp dsp;
        final AudioTrack track;
        private final double[] frame = new double[2];
        private int seen = -1;

        Out(Context c, int rate) {
            this.c = c;
            dsp = new Dsp(rate);
            int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(min * 2).build();
            track.play();
        }

        /** in berisi pasangan kiri-kanan bernilai -1..1. */
        void write(float[] in, int frames) {
            if (seen != version) {
                seen = version;
                dsp.set(Store.load(c));
            }
            short[] pcm = new short[frames * 2];
            while (paused && !stop) {
                track.pause();
                java.util.Arrays.fill(peak, 0);
                try { Thread.sleep(50); } catch (InterruptedException ignored) {}
            }
            if (track.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) track.play();
            float[] max = new float[4];
            for (int i = 0; i < frames; i++) {
                dsp.process(in[i * 2], in[i * 2 + 1], frame);
                pcm[i * 2] = (short) (frame[0] * 32767);
                pcm[i * 2 + 1] = (short) (frame[1] * 32767);
                max[0] = Math.max(max[0], Math.abs(in[i * 2]));
                max[1] = Math.max(max[1], Math.abs(in[i * 2 + 1]));
                max[2] = Math.max(max[2], (float) Math.abs(frame[0]));
                max[3] = Math.max(max[3], (float) Math.abs(frame[1]));
            }
            System.arraycopy(max, 0, peak, 0, 4);
            limit[0] = (float) dsp.limiting(0);
            limit[1] = (float) dsp.limiting(1);
            track.write(pcm, 0, pcm.length);
        }
    }

    private static void test(Context c, int kind) {
        Out out = new Out(c, 48000);
        try {
            float[] in = new float[1024];
            Random random = new Random();
            long n = 0;
            double phase = 0, b0 = 0, b1 = 0, b2 = 0;
            while (!stop) {
                for (int i = 0; i < 512; i++, n++) {
                    float x;
                    if (kind == CLICK) x = n % 24000 < 24 ? 0.7f : 0;
                    else if (kind == SINE) {
                        phase += 2 * Math.PI * sineHz / 48000;
                        x = (float) (0.2 * Math.sin(phase));
                    } else { // pink noise
                        double w = random.nextDouble() * 2 - 1;
                        b0 = 0.99765 * b0 + w * 0.099046;
                        b1 = 0.963 * b1 + w * 0.2965164;
                        b2 = 0.57 * b2 + w * 1.0526913;
                        x = (float) ((b0 + b1 + b2 + w * 0.1848) * 0.08);
                    }
                    in[i * 2] = in[i * 2 + 1] = x;
                }
                out.write(in, 512);
            }
        } finally { out.track.release(); }
    }

    private static void file(Context c, Uri uri) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec codec = null;
        Out out = null;
        try {
            ex.setDataSource(c, uri, null);
            MediaFormat format = null;
            for (int i = 0; i < ex.getTrackCount() && format == null; i++) {
                MediaFormat f = ex.getTrackFormat(i);
                if (f.getString(MediaFormat.KEY_MIME).startsWith("audio/")) { format = f; ex.selectTrack(i); }
            }
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            codec.configure(format, null, null, 0);
            codec.start();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            int channels = 2;
            boolean inputDone = false;
            while (!stop) {
                if (!inputDone) {
                    int in = codec.dequeueInputBuffer(10000);
                    if (in >= 0) {
                        int size = ex.readSampleData(codec.getInputBuffer(in), 0);
                        if (size < 0) {
                            codec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(in, 0, size, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                }
                int index = codec.dequeueOutputBuffer(info, 10000);
                if (index < 0) continue;
                if (out == null) {
                    MediaFormat f = codec.getOutputFormat();
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    out = new Out(c, f.getInteger(MediaFormat.KEY_SAMPLE_RATE));
                }
                ShortBuffer pcm = codec.getOutputBuffer(index).order(ByteOrder.nativeOrder()).asShortBuffer();
                int frames = info.size / 2 / channels;
                float[] data = new float[frames * 2];
                for (int i = 0; i < frames; i++) {
                    data[i * 2] = pcm.get(i * channels) / 32768f;
                    data[i * 2 + 1] = pcm.get(i * channels + (channels > 1 ? 1 : 0)) / 32768f;
                }
                codec.releaseOutputBuffer(index, false);
                out.write(data, frames);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            }
        } finally {
            if (out != null) out.track.release();
            if (codec != null) codec.release();
            ex.release();
        }
    }
}
