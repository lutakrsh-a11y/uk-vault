package com.ukvault.app;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;

import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;

/**
 * Turns an aligned 112x112 face photo into a 192-number "fingerprint" of that face (an embedding).
 * Two photos of the same face produce numbers that are close together; different faces produce
 * numbers that are far apart. Runs fully on the device.
 *
 * Model: MobileFaceNet (https://github.com/sirius-ai/MobileFaceNet_TF, Apache License 2.0),
 * converted to TensorFlow Lite. See third_party/MobileFaceNet_license/.
 */
final class FaceNet {
    private static final int SIZE = 112;
    private static final int DIM = 192;
    private static Interpreter interp;

    private FaceNet() { }

    private static synchronized Interpreter get(Context c) {
        if (interp == null) {
            try {
                AssetFileDescriptor fd = c.getAssets().openFd("mobile_face_net.tflite");
                FileInputStream in = new FileInputStream(fd.getFileDescriptor());
                MappedByteBuffer model = in.getChannel().map(FileChannel.MapMode.READ_ONLY, fd.getStartOffset(), fd.getDeclaredLength());
                Interpreter.Options opt = new Interpreter.Options();
                opt.setNumThreads(2); // keep it light on a low-end phone
                interp = new Interpreter(model, opt);
            } catch (Throwable t) {
                interp = null;
            }
        }
        return interp;
    }

    /** bitmap must already be a 112x112 upright crop of just the face. Returns a unit-length vector, or null. */
    static float[] embed(Context c, Bitmap bitmap) {
        Interpreter it = get(c);
        if (it == null) return null;
        try {
            Bitmap in = Bitmap.createScaledBitmap(bitmap, SIZE, SIZE, true);
            ByteBuffer buf = ByteBuffer.allocateDirect(SIZE * SIZE * 3 * 4);
            buf.order(ByteOrder.nativeOrder());
            int[] px = new int[SIZE * SIZE];
            in.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE);
            for (int p : px) {
                buf.putFloat((((p >> 16) & 0xFF) - 127.5f) / 128f);
                buf.putFloat((((p >> 8) & 0xFF) - 127.5f) / 128f);
                buf.putFloat(((p & 0xFF) - 127.5f) / 128f);
            }
            float[][] out = new float[1][DIM];
            it.run(buf, out);
            float[] v = out[0];
            double n = 0;
            for (float x : v) n += x * x;
            n = Math.sqrt(n);
            if (n < 1e-6) return null;
            for (int i = 0; i < v.length; i++) v[i] = (float) (v[i] / n);
            return v;
        } catch (Throwable t) {
            return null;
        }
    }

    static float similarity(float[] a, float[] b) {
        float s = 0;
        for (int i = 0; i < a.length && i < b.length; i++) s += a[i] * b[i];
        return s;
    }
}
