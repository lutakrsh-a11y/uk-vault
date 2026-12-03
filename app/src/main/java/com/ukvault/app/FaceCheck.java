package com.ukvault.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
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

        void passed();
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
        if (ok) {
            hits++;
            if (hits >= 3) {
                done = true;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        stop();
                        cb.passed();
                    }
                });
            } else say("Hold still...");
        } else {
            hits = 0;
            say("Look at the camera");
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
