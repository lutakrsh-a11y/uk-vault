package com.ukvault.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.YuvImage;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Collections;

/** Takes a quiet front camera photo after a wrong PIN. The photo is stored encrypted. */
final class Intruder {
    static void snap(Context ctx) {
        if (!Store.bool(ctx, "selfie", true)) return;
        if (ctx.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return;
        try {
            new Intruder(ctx.getApplicationContext()).start();
        } catch (Throwable ignored) { }
    }

    private final Context c;
    private final HandlerThread ht = new HandlerThread("uk-cam");
    private Handler h;
    private CameraDevice dev;
    private ImageReader rd;
    private int frames, rot = 270;
    private boolean done, closed;

    private Intruder(Context c) { this.c = c; }

    private void start() throws CameraAccessException {
        CameraManager m = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
        String id = null;
        Size size = new Size(640, 480);
        for (String s : m.getCameraIdList()) {
            CameraCharacteristics cc = m.getCameraCharacteristics(s);
            Integer f = cc.get(CameraCharacteristics.LENS_FACING);
            if (f != null && f == CameraCharacteristics.LENS_FACING_FRONT) {
                id = s;
                Integer so = cc.get(CameraCharacteristics.SENSOR_ORIENTATION);
                if (so != null) rot = so;
                StreamConfigurationMap map = cc.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                if (map != null && map.getOutputSizes(ImageFormat.YUV_420_888) != null) {
                    long best = Long.MAX_VALUE;
                    for (Size z : map.getOutputSizes(ImageFormat.YUV_420_888)) {
                        long d = Math.abs((long) z.getWidth() * z.getHeight() - 640L * 480L);
                        if (d < best) { best = d; size = z; }
                    }
                }
                break;
            }
        }
        if (id == null) return;
        ht.start();
        h = new Handler(ht.getLooper());
        rd = ImageReader.newInstance(size.getWidth(), size.getHeight(), ImageFormat.YUV_420_888, 2);
        rd.setOnImageAvailableListener(new ImageReader.OnImageAvailableListener() {
            @Override
            public void onImageAvailable(ImageReader r) {
                Image im = r.acquireLatestImage();
                if (im == null) return;
                frames++;
                if (frames < 12 || done) { im.close(); return; }
                done = true;
                try { save(im); } catch (Throwable ignored) { }
                im.close();
                close();
            }
        }, h);
        h.postDelayed(new Runnable() {
            @Override
            public void run() { close(); }
        }, 6000);
        m.openCamera(id, new CameraDevice.StateCallback() {
            @Override
            public void onOpened(CameraDevice d) {
                dev = d;
                begin();
            }

            @Override
            public void onDisconnected(CameraDevice d) { close(); }

            @Override
            public void onError(CameraDevice d, int e) { close(); }
        }, h);
    }

    private void begin() {
        try {
            dev.createCaptureSession(Collections.singletonList(rd.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession s) {
                    try {
                        CaptureRequest.Builder b = dev.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                        b.addTarget(rd.getSurface());
                        b.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                        s.setRepeatingRequest(b.build(), null, h);
                    } catch (Throwable t) {
                        close();
                    }
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession s) { close(); }
            }, h);
        } catch (Throwable t) {
            close();
        }
    }

    private void save(Image im) throws Exception {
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
        new YuvImage(nv, ImageFormat.NV21, w, hh, null).compressToJpeg(new Rect(0, 0, w, hh), 88, jo);
        byte[] jpg = jo.toByteArray();
        Bitmap bm = BitmapFactory.decodeByteArray(jpg, 0, jpg.length);
        Matrix mx = new Matrix();
        mx.postRotate(rot);
        mx.postScale(-1, 1);
        Bitmap out = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), mx, true);
        ByteArrayOutputStream fo = new ByteArrayOutputStream();
        out.compress(Bitmap.CompressFormat.JPEG, 88, fo);
        Crypto.encrypt(new ByteArrayInputStream(fo.toByteArray()), Vfs.newFile(c, 's'));
    }

    private synchronized void close() {
        if (closed) return;
        closed = true;
        try { if (dev != null) dev.close(); } catch (Throwable ignored) { }
        try { if (rd != null) rd.close(); } catch (Throwable ignored) { }
        try { ht.quitSafely(); } catch (Throwable ignored) { }
    }
}
