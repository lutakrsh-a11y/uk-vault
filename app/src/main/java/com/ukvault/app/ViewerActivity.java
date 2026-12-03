package com.ukvault.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;

/** Full screen viewer for decrypted photos and videos. Nothing is written to disk in plain form. */
public class ViewerActivity extends Guard implements SurfaceHolder.Callback {
    private String[] paths;
    private int idx;
    private FrameLayout stage;
    private ImageView iv;
    private SurfaceView sv;
    private LinearLayout ctrl;
    private TextView play, time;
    private SeekBar seek;
    private MediaPlayer mp;
    private Crypto.Src src;
    private boolean surfaceReady, prepared;
    private int vw, vh, loadToken;
    private float scale = 1f, tx, ty;
    private final Handler h = new Handler(Looper.getMainLooper());
    private GestureDetector gd;
    private ScaleGestureDetector sgd;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (mp != null && prepared) {
                try {
                    seek.setProgress(mp.getCurrentPosition());
                    time.setText(fmt(mp.getCurrentPosition()) + " / " + fmt(mp.getDuration()));
                } catch (Throwable ignored) { }
            }
            h.postDelayed(this, 400);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (isFinishing()) return;
        paths = getIntent().getStringArrayExtra("paths");
        idx = getIntent().getIntExtra("idx", 0);
        if (paths == null || paths.length == 0) { finish(); return; }

        stage = new FrameLayout(this);
        stage.setBackgroundColor(0xFF000000);
        iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        stage.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        sv = new SurfaceView(this);
        sv.getHolder().addCallback(this);
        sv.setVisibility(View.GONE);
        stage.addView(sv, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

        ctrl = new LinearLayout(this);
        ctrl.setOrientation(LinearLayout.HORIZONTAL);
        ctrl.setGravity(Gravity.CENTER_VERTICAL);
        ctrl.setBackground(Ui.glass(this, 24, true));
        ctrl.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        play = Ui.tv(this, "Pause", 14, Ui.ACC, false);
        play.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { togglePlay(); }
        });
        ctrl.addView(play);
        seek = new SeekBar(this);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user && mp != null && prepared) mp.seekTo(p);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        ctrl.addView(seek, new LinearLayout.LayoutParams(0, -2, 1f));
        time = Ui.tv(this, "0:00", 12, Ui.DIM, false);
        ctrl.addView(time);
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        cp.setMargins(Ui.dp(this, 14), 0, Ui.dp(this, 14), Ui.dp(this, 26));
        ctrl.setVisibility(View.GONE);
        stage.addView(ctrl, cp);

        gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }

            @Override
            public boolean onScroll(MotionEvent a, MotionEvent e, float dx, float dy) {
                if (scale > 1.02f) {
                    tx -= dx;
                    ty -= dy;
                    applyZoom();
                }
                return true;
            }

            @Override
            public boolean onFling(MotionEvent a, MotionEvent e, float vx, float vy) {
                if (scale <= 1.05f && Math.abs(vx) > 1200 && Math.abs(vx) > Math.abs(vy)) {
                    go(vx < 0 ? 1 : -1);
                    return true;
                }
                return false;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                scale = 1f; tx = 0; ty = 0;
                applyZoom();
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (isVideo()) ctrl.setVisibility(ctrl.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                return true;
            }
        });
        sgd = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                scale = Math.max(1f, Math.min(5f, scale * d.getScaleFactor()));
                applyZoom();
                return true;
            }
        });
        stage.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (!isVideo()) sgd.onTouchEvent(e);
                gd.onTouchEvent(e);
                return true;
            }
        });
        stage.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int l, int t, int r, int bo, int ol, int ot, int or, int ob) { fit(); }
        });
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        setContentView(stage);
        h.post(tick);
        showCurrent();
    }

    private boolean isVideo() { return Vfs.isVideo(new File(paths[idx])); }

    private void applyZoom() {
        iv.setScaleX(scale);
        iv.setScaleY(scale);
        iv.setTranslationX(tx);
        iv.setTranslationY(ty);
    }

    private void go(int d) {
        int n = idx + d;
        if (n < 0 || n >= paths.length) return;
        idx = n;
        showCurrent();
    }

    private void showCurrent() {
        releasePlayer();
        scale = 1f; tx = 0; ty = 0;
        applyZoom();
        final File f = new File(paths[idx]);
        final int token = ++loadToken;
        if (Vfs.isVideo(f)) {
            iv.setImageDrawable(null);
            iv.setVisibility(View.GONE);
            sv.setVisibility(View.VISIBLE);
            ctrl.setVisibility(View.VISIBLE);
            if (surfaceReady) startVideo(f);
        } else {
            sv.setVisibility(View.GONE);
            ctrl.setVisibility(View.GONE);
            iv.setVisibility(View.VISIBLE);
            iv.setImageDrawable(null);
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        byte[] d = Crypto.readAll(f);
                        BitmapFactory.Options o = new BitmapFactory.Options();
                        o.inJustDecodeBounds = true;
                        BitmapFactory.decodeByteArray(d, 0, d.length, o);
                        int max = Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
                        int ss = 1;
                        while (Math.max(o.outWidth, o.outHeight) / (ss * 2) >= max) ss *= 2;
                        o = new BitmapFactory.Options();
                        o.inSampleSize = ss;
                        final Bitmap bm = BitmapFactory.decodeByteArray(d, 0, d.length, o);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() { if (token == loadToken) iv.setImageBitmap(bm); }
                        });
                    } catch (Throwable ignored) { }
                }
            }).start();
        }
    }

    private void startVideo(File f) {
        try {
            src = new Crypto.Src(f);
            mp = new MediaPlayer();
            mp.setDataSource(src);
            mp.setDisplay(sv.getHolder());
            mp.setOnVideoSizeChangedListener(new MediaPlayer.OnVideoSizeChangedListener() {
                @Override
                public void onVideoSizeChanged(MediaPlayer m, int w, int hh) {
                    vw = w; vh = hh;
                    fit();
                }
            });
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer m) {
                    prepared = true;
                    seek.setMax(m.getDuration());
                    m.start();
                    play.setText("Pause");
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer m) { play.setText("Play"); }
            });
            mp.prepareAsync();
        } catch (Throwable t) {
            releasePlayer();
        }
    }

    private void togglePlay() {
        if (mp == null || !prepared) return;
        try {
            if (mp.isPlaying()) { mp.pause(); play.setText("Play"); }
            else { mp.start(); play.setText("Pause"); }
        } catch (Throwable ignored) { }
    }

    private void fit() {
        if (vw == 0 || vh == 0 || stage.getWidth() == 0) return;
        float k = Math.min(stage.getWidth() / (float) vw, stage.getHeight() / (float) vh);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(vw * k), Math.round(vh * k), Gravity.CENTER);
        sv.setLayoutParams(lp);
    }

    private void releasePlayer() {
        prepared = false;
        vw = 0; vh = 0;
        if (mp != null) {
            try { mp.release(); } catch (Throwable ignored) { }
            mp = null;
        }
        if (src != null) {
            src.close();
            src = null;
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
        if (isVideo() && mp == null) startVideo(new File(paths[idx]));
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int f, int w, int hh) { }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
        releasePlayer();
    }

    @Override
    protected void onPause() {
        if (mp != null && prepared) { try { mp.pause(); } catch (Throwable ignored) { } }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacks(tick);
        releasePlayer();
        super.onDestroy();
    }

    private static String fmt(int ms) {
        int s = ms / 1000;
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }
}
