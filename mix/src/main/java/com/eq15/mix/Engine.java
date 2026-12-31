package com.eq15.mix;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;

/** Mengolah suara dari tangkapan (YMusic) atau dari file. */
class Engine {
    static volatile int version;
    static volatile String status = "Siap";
    private static volatile boolean stop;
    private static Thread thread;

    static synchronized void stop() {
        stop = true;
        if (thread != null) {
            try { thread.join(1500); } catch (InterruptedException ignored) {}
            thread = null;
        }
        java.util.Arrays.fill(peak, 0);
        status = "Berhenti";
    }

    private static AudioTrack track(int rate, int usage) {
        int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack t = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(min * 2).build();
        t.play();
        return t;
    }

    /** Untuk meter: 16 band lalu keluaran L dan R. */
    static final float[] peak = new float[18];

    private static final class Chain {
        final Context c;
        final Dsp dsp;
        int seen = -1;
        Chain(Context c, int rate) { this.c = c; dsp = new Dsp(rate); }
        void run(short[] data, int frames) {
            if (seen != version) {
                seen = version;
                dsp.set(Store.load(c));
            }
            float left = 0, right = 0;
            java.util.Arrays.fill(dsp.bandPeak, 0);
            for (int i = 0; i < frames; i++) {
                double[] y = dsp.process(data[i * 2] / 32768.0, data[i * 2 + 1] / 32768.0);
                data[i * 2] = (short) (Math.max(-1, Math.min(1, y[0])) * 32767);
                data[i * 2 + 1] = (short) (Math.max(-1, Math.min(1, y[1])) * 32767);
                left = Math.max(left, (float) Math.abs(y[0]));
                right = Math.max(right, (float) Math.abs(y[1]));
            }
            System.arraycopy(dsp.bandPeak, 0, peak, 0, 16);
            peak[16] = left;
            peak[17] = right;
        }
    }

    /** record sudah mulai merekam; dilepas saat selesai. */
    static synchronized void capture(Context context, AudioRecord record) {
        stop();
        stop = false;
        Context c = context.getApplicationContext();
        thread = new Thread(() -> {
            AudioTrack out = null;
            try {
                // usage ALARM: tidak ikut tertangkap dan tidak ikut volume media
                out = track(48000, AudioAttributes.USAGE_ALARM);
                Chain chain = new Chain(c, 48000);
                short[] data = new short[960];
                long silent = 0;
                status = "Menunggu suara. Putar lagu di YMusic.";
                while (!stop) {
                    int n = record.read(data, 0, data.length);
                    if (n <= 0) continue;
                    boolean any = false;
                    for (int i = 0; i < n && !any; i++) any = data[i] != 0;
                    silent = any ? 0 : silent + n / 2;
                    if (any) status = "Berjalan: suara diolah dengan delay";
                    else if (silent > 48000 * 8)
                        status = "Tidak ada suara tertangkap. Kalau lagu sedang diputar, aplikasi itu atau HP ini memblokir tangkapan.";
                    chain.run(data, n / 2);
                    out.write(data, 0, n);
                }
            } catch (Exception e) {
                status = "Gagal: " + e.getMessage();
            } finally {
                if (out != null) out.release();
                record.release();
            }
        });
        thread.start();
    }

    static synchronized void file(Context context, Uri uri) {
        stop();
        stop = false;
        Context c = context.getApplicationContext();
        thread = new Thread(() -> {
            MediaExtractor ex = new MediaExtractor();
            MediaCodec codec = null;
            AudioTrack out = null;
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
                Chain chain = null;
                int channels = 2;
                boolean end = false;
                status = "Memutar file";
                while (!stop) {
                    if (!end) {
                        int in = codec.dequeueInputBuffer(10000);
                        if (in >= 0) {
                            int size = ex.readSampleData(codec.getInputBuffer(in), 0);
                            if (size < 0) {
                                codec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                end = true;
                            } else {
                                codec.queueInputBuffer(in, 0, size, ex.getSampleTime(), 0);
                                ex.advance();
                            }
                        }
                    }
                    int index = codec.dequeueOutputBuffer(info, 10000);
                    if (index < 0) continue;
                    if (chain == null) {
                        MediaFormat f = codec.getOutputFormat();
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                        int rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        chain = new Chain(c, rate);
                        out = track(rate, AudioAttributes.USAGE_MEDIA);
                    }
                    ShortBuffer pcm = codec.getOutputBuffer(index).order(ByteOrder.nativeOrder()).asShortBuffer();
                    int frames = info.size / 2 / channels;
                    short[] data = new short[frames * 2];
                    for (int i = 0; i < frames; i++) {
                        data[i * 2] = pcm.get(i * channels);
                        data[i * 2 + 1] = pcm.get(i * channels + (channels > 1 ? 1 : 0));
                    }
                    codec.releaseOutputBuffer(index, false);
                    chain.run(data, frames);
                    out.write(data, 0, data.length);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) { status = "Selesai"; break; }
                }
            } catch (Exception e) {
                status = "File tidak bisa diputar";
            } finally {
                if (out != null) out.release();
                if (codec != null) codec.release();
                ex.release();
            }
        });
        thread.start();
    }
}
