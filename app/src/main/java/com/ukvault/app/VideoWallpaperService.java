package com.ukvault.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.service.wallpaper.WallpaperService;
import android.util.DisplayMetrics;
import android.view.SurfaceHolder;
import android.graphics.Canvas;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Plays your videos as a live wallpaper. It pauses when the wallpaper is not visible. */
public class VideoWallpaperService extends WallpaperService {
    /** Library entries are stored as lines: path TAB name. */
    static List<String[]> library(Context c) {
        List<String[]> out = new ArrayList<>();
        String s = Store.str(c, "wp_list", "");
        for (String line : s.split("\n")) {
            if (line.isEmpty()) continue;
            String[] p = line.split("\t", 2);
            if (p.length == 2 && new File(p[0]).exists()) out.add(p);
        }
        return out;
    }

    static void saveLibrary(Context c, List<String[]> l) {
        StringBuilder sb = new StringBuilder();
        for (String[] p : l) sb.append(p[0]).append('\t').append(p[1]).append('\n');
        Store.putStr(c, "wp_list", sb.toString());
    }

    @Override
    public Engine onCreateEngine() { return new Eng(); }

    private final class Eng extends Engine implements SharedPreferences.OnSharedPreferenceChangeListener {
        private MediaPlayer mp;
        private SurfaceHolder sh;
        private boolean visible, surfaceOk;
        private int index;

        @Override
        public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            Store.sp(VideoWallpaperService.this).registerOnSharedPreferenceChangeListener(this);
        }

        @Override
        public void onDestroy() {
            Store.sp(VideoWallpaperService.this).unregisterOnSharedPreferenceChangeListener(this);
            release();
            super.onDestroy();
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences p, String key) {
            if (key == null) return;
            if (key.startsWith("wp_")) {
                applyQuality();
                release();
                if (visible && surfaceOk) start();
            }
        }

        @Override
        public void onSurfaceCreated(SurfaceHolder holder) {
            super.onSurfaceCreated(holder);
            sh = holder;
            surfaceOk = true;
            applyQuality();
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int w, int h) {
            super.onSurfaceChanged(holder, format, w, h);
            sh = holder;
            if (mp == null && visible) start();
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            surfaceOk = false;
            release();
            super.onSurfaceDestroyed(holder);
        }

        @Override
        public void onVisibilityChanged(boolean v) {
            visible = v;
            if (v) {
                if (mp == null) {
                    if (surfaceOk) start();
                } else {
                    try { mp.start(); } catch (Throwable ignored) { release(); }
                }
            } else if (mp != null) {
                try { if (mp.isPlaying()) mp.pause(); } catch (Throwable ignored) { }
            }
        }

        /** Lower qualities draw into a smaller surface, so the phone does less work. */
        private void applyQuality() {
            if (sh == null) return;
            int q = Store.num(VideoWallpaperService.this, "wp_q", 1);
            DisplayMetrics dm = getResources().getDisplayMetrics();
            int shortSide = Math.min(dm.widthPixels, dm.heightPixels);
            int target = q == 0 ? 480 : 720;
            try {
                if (q < 2 && shortSide > target) {
                    float k = target / (float) shortSide;
                    sh.setFixedSize(Math.round(dm.widthPixels * k), Math.round(dm.heightPixels * k));
                } else {
                    sh.setSizeFromLayout();
                }
            } catch (Throwable ignored) { }
        }

        private String current() {
            List<String[]> l = library(VideoWallpaperService.this);
            if (l.isEmpty()) return null;
            if (Store.bool(VideoWallpaperService.this, "wp_pl", false) && l.size() > 1) {
                index = index % l.size();
                return l.get(index)[0];
            }
            String act = Store.str(VideoWallpaperService.this, "wp_active", "");
            for (String[] p : l) if (p[0].equals(act)) return p[0];
            return l.get(0)[0];
        }

        private void start() {
            release();
            if (sh == null || !surfaceOk) return;
            String path = current();
            if (path == null) {
                try {
                    Canvas c = sh.lockCanvas();
                    if (c != null) {
                        c.drawColor(0xFF000000);
                        sh.unlockCanvasAndPost(c);
                    }
                } catch (Throwable ignored) { }
                return;
            }
            final boolean pl = Store.bool(VideoWallpaperService.this, "wp_pl", false)
                    && library(VideoWallpaperService.this).size() > 1;
            try {
                mp = new MediaPlayer();
                mp.setSurface(sh.getSurface());
                mp.setDataSource(path);
                mp.setVolume(0f, 0f);
                mp.setLooping(!pl);
                mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                    @Override
                    public void onCompletion(MediaPlayer m) {
                        if (pl) {
                            index++;
                            start();
                        }
                    }
                });
                mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                    @Override
                    public boolean onError(MediaPlayer m, int what, int extra) {
                        release();
                        return true;
                    }
                });
                mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                    @Override
                    public void onPrepared(MediaPlayer m) {
                        try {
                            m.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);
                            if (visible) m.start();
                        } catch (Throwable ignored) { }
                    }
                });
                mp.prepareAsync();
            } catch (Throwable t) {
                release();
            }
        }

        private void release() {
            if (mp != null) {
                try { mp.release(); } catch (Throwable ignored) { }
                mp = null;
            }
        }
    }
}
