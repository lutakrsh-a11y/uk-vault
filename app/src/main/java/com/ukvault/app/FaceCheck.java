package com.ukvault.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.graphics.YuvImage;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.FaceDetector;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ShortBuffer;
import java.util.Arrays;

/**
 * Face check with the front camera. It passes when a real face is seen looking at the phone for a moment.
 * It does not know whose face it is: Android gives apps no face matching without a trained model.
 */
final class FaceCheck {
    interface Cb {
        void status(String s);

        /** A real face was seen steadily. embedding is this face's 192-number "fingerprint", or null if it could not be read. */
        void passed(float[] embedding);
    }

    private final Context c;
    private final TextureView view;
    private final Cb cb;
    private final Handler main = new Handler(Looper.getMainLooper());
    private HandlerThread th;
    private Handler h;
    private CameraDevice cam;
    private CameraCaptureSession ses;
    private ImageReader reader;
    private int rot;
    private long last;
    private int hits;
    private float[] lastEmbedding;
    private volatile boolean done;

    FaceCheck(Context c, TextureView view, Cb cb) {
        this.c = c;
        this.view = view;
        this.cb = cb;
    }

    void start() {
        if (view.isAvailable()) open();
        else view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int hh) { open(); }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int hh) { }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { return true; }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture s) { }
        });
    }

    @SuppressLint("MissingPermission")
    private void open() {
        try {
            th = new HandlerThread("face");
            th.start();
            h = new Handler(th.getLooper());
            CameraManager m = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            String id = null;
            for (String x : m.getCameraIdList()) {
                Integer f = m.getCameraCharacteristics(x).get(CameraCharacteristics.LENS_FACING);
                if (f != null && f == CameraCharacteristics.LENS_FACING_FRONT) { id = x; break; }
            }
            if (id == null) { say("No front camera found"); return; }
            CameraCharacteristics ch = m.getCameraCharacteristics(id);
            Integer so = ch.get(CameraCharacteristics.SENSOR_ORIENTATION);
            rot = so == null ? 270 : so;
            StreamConfigurationMap map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size size = pick(map.getOutputSizes(ImageFormat.YUV_420_888));
            reader = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.YUV_420_888, 2);
            reader.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
                @Override
                public void onImageAvailable(ImageReader r) {
                    Image im = null;
                    try {
                        im = r.acquireLatestImage();
                        if (im == null || done) return;
                        long now = SystemClock.uptimeMillis();
                        if (now - last < 250) return;
                        last = now;
                        look(im);
                    } catch (Throwable ignored) {
                    } finally {
                        if (im != null) im.close();
                    }
                }
            }, h);
            SurfaceTexture st = view.getSurfaceTexture();
            st.setDefaultBufferSize(size.getWidth(), size.getHeight());
            final Surface prev = new Surface(st);
            m.openCamera(id, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice d) {
                    cam = d;
                    try {
                        final CaptureRequest.Builder rb = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                        rb.addTarget(prev);
                        rb.addTarget(reader.getSurface());
                        d.createCaptureSession(Arrays.asList(prev, reader.getSurface()), new CameraCaptureSession.StateCallback() {
                            @Override
                            public void onConfigured(CameraCaptureSession s) {
                                ses = s;
                                try {
                                    s.setRepeatingRequest(rb.build(), null, h);
                                    say("Look at the camera");
                                } catch (Throwable t) {
                                    say("Camera could not start");
                                }
                            }

                            @Override
                            public void onConfigureFailed(CameraCaptureSession s) { say("Camera could not start"); }
                        }, h);
                    } catch (Throwable t) {
                        say("Camera could not start");
                    }
                }

                @Override
                public void onDisconnected(CameraDevice d) { d.close(); }

                @Override
                public void onError(CameraDevice d, int e) {
                    d.close();
                    say("Camera is busy. Try again.");
                }
            }, h);
        } catch (Throwable t) {
            say("Camera could not start");
        }
    }

    private static Size pick(Size[] all) {
        Size best = all[0];
        int bestScore = Integer.MAX_VALUE;
        for (Size s : all) {
            int score = Math.abs(s.getWidth() - 640) + Math.abs(s.getHeight() - 480) * 2;
            if (s.getWidth() * 3 != s.getHeight() * 4) score += 400;
            if (score < bestScore) { bestScore = score; best = s; }
        }
        return best;
    }

    /** Makes a small upright grey picture from the camera frame and looks for a face in it. */
    private void look(Image im) {
        int w = im.getWidth(), hh = im.getHeight();
        Image.Plane y = im.getPlanes()[0];
        ByteBuffer yb = y.getBuffer();
        int rs = y.getRowStride(), ps = y.getPixelStride();
        int sw = w / 2, sh = hh / 2; // half size is enough and fast
        boolean turn = rot == 90 || rot == 270;
        int ow = turn ? sh : sw, oh = turn ? sw : sh;
        ow &= ~1; // the detector needs an even width
        short[] px = new short[ow * oh];
        for (int j = 0; j < sh; j++) {
            for (int i = 0; i < sw; i++) {
                int v = yb.get((j * 2) * rs + (i * 2) * ps) & 0xFF;
                int x, z;
                if (rot == 90) { x = sh - 1 - j; z = i; }
                else if (rot == 270) { x = j; z = sw - 1 - i; }
                else if (rot == 180) { x = sw - 1 - i; z = sh - 1 - j; }
                else { x = i; z = j; }
                if (x >= ow || z >= oh) continue;
                px[z * ow + x] = (short) (((v >> 3) << 11) | ((v >> 2) << 5) | (v >> 3));
            }
        }
        Bitmap bm = Bitmap.createBitmap(ow, oh, Bitmap.Config.RGB_565);
        bm.copyPixelsFromBuffer(ShortBuffer.wrap(px));
        FaceDetector.Face[] faces = new FaceDetector.Face[1];
        int n = new FaceDetector(ow, oh, 1).findFaces(bm, faces);
        bm.recycle();
        boolean ok = n > 0 && faces[0] != null && faces[0].confidence() >= 0.4f && faces[0].eyesDistance() > ow * 0.12f;
        if (!ok) {
            hits = 0;
            lastEmbedding = null;
            say("Look at the camera");
            return;
        }
        hits++;
        lastEmbedding = readFace(im); // heavier, color crop; only runs on frames that already look like a steady face
        if (hits >= 3) {
            if (lastEmbedding == null) {
                hits = 2; // try once more for a frame good enough to read
                say("Hold still...");
                return;
            }
            done = true;
            final float[] emb = lastEmbedding;
            main.post(new Runnable() {
                @Override
                public void run() {
                    stop();
                    cb.passed(emb);
                }
            });
        } else {
            say("Hold still...");
        }
    }

    /** Builds a full color, upright picture of this frame and returns a 192-number "fingerprint" of the face in it, or null. */
    private float[] readFace(Image im) {
        try {
            int w = im.getWidth(), hh = im.getHeight();
            byte[] nv = new byte[w * hh * 3 / 2];
            Image.Plane[] p = im.getPlanes();
            ByteBuffer yb = p[0].getBuffer();
            int ys = p[0].getRowStride(), pos = 0;
            for (int r = 0; r < hh; r++) {
                yb.position(r * ys);
                yb.get(nv, pos, w);
                pos += w;
            }
            ByteBuffer ub = p[1].getBuffer(), vb = p[2].getBuffer();
            int urs = p[1].getRowStride(), ups = p[1].getPixelStride();
            int vrs = p[2].getRowStride(), vps = p[2].getPixelStride();
            for (int r = 0; r < hh / 2; r++) {
                for (int col = 0; col < w / 2; col++) {
                    nv[pos++] = vb.get(r * vrs + col * vps);
                    nv[pos++] = ub.get(r * urs + col * ups);
                }
            }
            ByteArrayOutputStream jo = new ByteArrayOutputStream();
            new YuvImage(nv, ImageFormat.NV21, w, hh, null).compressToJpeg(new Rect(0, 0, w, hh), 90, jo);
            byte[] jpg = jo.toByteArray();
            Bitmap raw = BitmapFactory.decodeByteArray(jpg, 0, jpg.length);
            Matrix mx = new Matrix();
            mx.postRotate(rot);
            mx.postScale(-1, 1); // the front camera mirrors the preview; match it here
            Bitmap up = Bitmap.createBitmap(raw, 0, 0, raw.getWidth(), raw.getHeight(), mx, true);
            raw.recycle();

            Bitmap gray = up.copy(Bitmap.Config.RGB_565, false);
            FaceDetector.Face[] faces = new FaceDetector.Face[1];
            int n = new FaceDetector(gray.getWidth(), gray.getHeight(), 1).findFaces(gray, faces);
            gray.recycle();
            if (n == 0 || faces[0] == null) { up.recycle(); return null; }
            android.graphics.PointF mid = new android.graphics.PointF();
            faces[0].getMidPoint(mid);
            float half = faces[0].eyesDistance() * 1.6f;
            int left = (int) (mid.x - half), top = (int) (mid.y - half * 1.15f);
            int side = (int) (half * 2);
            left = Math.max(0, Math.min(left, up.getWidth() - 1));
            top = Math.max(0, Math.min(top, up.getHeight() - 1));
            side = Math.max(8, Math.min(side, Math.min(up.getWidth() - left, up.getHeight() - top)));
            Bitmap crop = Bitmap.createBitmap(up, left, top, side, side);
            up.recycle();
            float[] emb = FaceNet.embed(c, crop);
            crop.recycle();
            return emb;
        } catch (Throwable t) {
            return null;
        }
    }

    private void say(final String s) {
        main.post(new Runnable() {
            @Override
            public void run() { if (!done) cb.status(s); }
        });
    }

    void stop() {
        done = true;
        try { if (ses != null) ses.close(); } catch (Throwable ignored) { }
        try { if (cam != null) cam.close(); } catch (Throwable ignored) { }
        try { if (reader != null) reader.close(); } catch (Throwable ignored) { }
        if (th != null) th.quitSafely();
        ses = null;
        cam = null;
        reader = null;
    }
}
