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

    static synchronized void stop() {
        stop = true;
        if (thread != null) {
            try { thread.join(1500); } catch (InterruptedException ignored) {}
            thread = null;
        }
    }

    /** uri null = bunyi tes: klik (click true) atau noise. */
    static synchronized void play(Context context, Uri uri, boolean click, Runnable onError) {
        stop();
        stop = false;
        Context c = context.getApplicationContext();
        thread = new Thread(() -> {
            try { if (uri == null) test(c, click); else file(c, uri); }
            catch (Exception e) { onError.run(); }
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
                dsp.set(DlmsActivity.settings(c));
            }
            short[] pcm = new short[frames * 2];
            for (int i = 0; i < frames; i++) {
                dsp.process(in[i * 2], in[i * 2 + 1], frame);
                pcm[i * 2] = (short) (frame[0] * 32767);
                pcm[i * 2 + 1] = (short) (frame[1] * 32767);
            }
            track.write(pcm, 0, pcm.length);
        }
    }

    private static void test(Context c, boolean click) {
        Out out = new Out(c, 48000);
        try {
            float[] in = new float[1024];
            Random random = new Random();
            long n = 0;
            while (!stop) {
                for (int i = 0; i < 512; i++, n++) {
                    float x = click ? (n % 24000 < 24 ? 0.7f : 0) : (random.nextFloat() - 0.5f) * 0.3f;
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
