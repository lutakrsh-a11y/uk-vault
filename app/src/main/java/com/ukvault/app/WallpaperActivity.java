package com.ukvault.app;

import android.app.WallpaperManager;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** The live wallpaper library: import many videos, pick one, choose the quality. */
public class WallpaperActivity extends Guard {
    private LinearLayout list;
    private TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (isFinishing()) return;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.header(this, "Live wallpaper"));
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setPadding(Ui.dp(this, 20), Ui.dp(this, 4), Ui.dp(this, 20), Ui.dp(this, 40));
        in.addView(Ui.button(this, "Import videos", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("video/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                Guard.holdLock = true;
                startActivityForResult(i, 31);
            }
        }));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.button(this, "Set as live wallpaper", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { setWallpaper(); }
        }));
        status = Ui.tv(this, "", 12, Ui.DIM, false);
        in.addView(status, Ui.lp(this, -2, -2, 2, 10, 0, 0));

        in.addView(Ui.gap(this, 22));
        in.addView(Ui.label(this, "Quality"));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.chips(this, new String[]{"Low 480p", "Medium 720p", "High full"}, Store.num(this, "wp_q", 1), new Ui.Pick() {
            @Override
            public void on(int i) { Store.putNum(WallpaperActivity.this, "wp_q", i); }
        }));
        in.addView(Ui.gap(this, 6));
        in.addView(Ui.tv(this, "Low draws a smaller picture, so a slow phone does less work. Use Low if the phone gets warm or slow.", 11, Ui.FAINT, false));
        in.addView(Ui.gap(this, 14));
        in.addView(Ui.toggle(this, "Play all videos one after another", Store.bool(this, "wp_pl", false), new Ui.Pick() {
            @Override
            public void on(int i) { Store.putBool(WallpaperActivity.this, "wp_pl", i == 1); }
        }));

        in.addView(Ui.gap(this, 22));
        in.addView(Ui.label(this, "Your videos"));
        in.addView(Ui.gap(this, 10));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        in.addView(list);
        col.addView(in);
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setBody(sv);
        refresh();
    }

    private void setWallpaper() {
        if (VideoWallpaperService.library(this).isEmpty()) {
            Toast.makeText(this, "Import a video first", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Intent i = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
            i.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, new ComponentName(this, VideoWallpaperService.class));
            startActivity(i);
        } catch (Throwable t) {
            try { startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)); } catch (Throwable t2) {
                Toast.makeText(this, "Open phone Settings, Wallpaper, Live wallpapers", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void refresh() {
        list.removeAllViews();
        final List<String[]> lib = VideoWallpaperService.library(this);
        if (lib.isEmpty()) {
            list.addView(Ui.tv(this, "No videos yet", 14, Ui.FAINT, false));
            return;
        }
        String act = Store.str(this, "wp_active", "");
        boolean found = false;
        for (String[] p : lib) if (p[0].equals(act)) found = true;
        if (!found) act = lib.get(0)[0];
        for (final String[] p : lib) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.glass(this, 18, p[0].equals(act)));
            row.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14));
            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            TextView name = Ui.tv(this, p[1], 14, p[0].equals(act) ? Ui.ACC : Ui.TXT, false);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            txt.addView(name);
            final TextView info = Ui.tv(this, "Checking...", 11, Ui.DIM, false);
            txt.addView(info, Ui.lp(this, -2, -2, 0, 4, 0, 0));
            row.addView(txt, new LinearLayout.LayoutParams(0, -2, 1f));
            FrameLayout del = new FrameLayout(this);
            del.addView(new Ui.Icon(this, Ui.Icon.TRASH, Ui.DIM), new FrameLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22), Gravity.CENTER));
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new File(p[0]).delete();
                    List<String[]> l = VideoWallpaperService.library(WallpaperActivity.this);
                    List<String[]> keep = new ArrayList<>();
                    for (String[] q : l) if (!q[0].equals(p[0])) keep.add(q);
                    VideoWallpaperService.saveLibrary(WallpaperActivity.this, keep);
                    refresh();
                }
            });
            row.addView(del, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44)));
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Store.putStr(WallpaperActivity.this, "wp_active", p[0]);
                    refresh();
                }
            });
            Ui.press(row);
            list.addView(row, Ui.lp(this, -1, -2, 0, 0, 0, 10));
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final String s = probe(p[0]);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() { info.setText(s); }
                    });
                }
            }).start();
        }
    }

    /** Tells you if the phone can play this video smoothly with its hardware decoder. */
    static String probe(String path) {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(path);
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String m = f.getString(MediaFormat.KEY_MIME);
                if (m == null || !m.startsWith("video/")) continue;
                int w = f.getInteger(MediaFormat.KEY_WIDTH), h = f.getInteger(MediaFormat.KEY_HEIGHT);
                int fps = 30;
                try {
                    if (f.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        try { fps = f.getInteger(MediaFormat.KEY_FRAME_RATE); }
                        catch (ClassCastException e) { fps = Math.round(f.getFloat(MediaFormat.KEY_FRAME_RATE)); }
                    }
                } catch (Throwable ignored) { }
                if (fps <= 0) fps = 30;
                boolean ok = false, hw = false;
                for (MediaCodecInfo ci : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
                    if (ci.isEncoder()) continue;
                    boolean sup = false;
                    for (String t : ci.getSupportedTypes()) if (t.equalsIgnoreCase(m)) sup = true;
                    if (!sup) continue;
                    MediaCodecInfo.VideoCapabilities vc = ci.getCapabilitiesForType(m).getVideoCapabilities();
                    if (vc != null && vc.areSizeAndRateSupported(w, h, fps)) {
                        ok = true;
                        if (Build.VERSION.SDK_INT >= 29 && ci.isHardwareAccelerated()) hw = true;
                        else if (Build.VERSION.SDK_INT < 29 && !ci.getName().toLowerCase().startsWith("omx.google.")
                                && !ci.getName().toLowerCase().startsWith("c2.android.")) hw = true;
                    }
                }
                String codec = m.equals("video/avc") ? "H.264" : m.equals("video/hevc") ? "H.265"
                        : m.equals("video/x-vnd.on2.vp9") ? "VP9" : m.equals("video/av01") ? "AV1" : m.substring(6);
                String verdict = !ok ? "This phone cannot play it" : hw ? "Smooth, hardware decoding" : "Software decoding, may lag";
                return w + "x" + h + "  " + codec + "  " + fps + " fps  -  " + verdict;
            }
            return "No video track found";
        } catch (Throwable t) {
            return "Could not read this file";
        } finally {
            ex.release();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 31 || res != RESULT_OK || data == null) return;
        final List<Uri> uris = new ArrayList<>();
        ClipData cd = data.getClipData();
        if (cd != null) for (int i = 0; i < cd.getItemCount(); i++) uris.add(cd.getItemAt(i).getUri());
        else if (data.getData() != null) uris.add(data.getData());
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<String[]> lib = VideoWallpaperService.library(WallpaperActivity.this);
                int ok = 0;
                for (int i = 0; i < uris.size(); i++) {
                    final int n = i + 1;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() { status.setText("Copying " + n + " of " + uris.size() + "..."); }
                    });
                    Uri u = uris.get(i);
                    File out = new File(Store.wallDir(WallpaperActivity.this), System.currentTimeMillis() + "_" + i + ".vid");
                    try {
                        String name = "Video " + (lib.size() + 1);
                        Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
                        if (c != null) {
                            if (c.moveToFirst() && c.getString(0) != null) name = c.getString(0);
                            c.close();
                        }
                        InputStream in = getContentResolver().openInputStream(u);
                        OutputStream os = new FileOutputStream(out);
                        byte[] buf = new byte[64 * 1024];
                        int r;
                        while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
                        os.close();
                        in.close();
                        lib.add(new String[]{out.getAbsolutePath(), name.replace('\t', ' ').replace('\n', ' ')});
                        ok++;
                    } catch (Throwable t) {
                        out.delete();
                    }
                }
                VideoWallpaperService.saveLibrary(WallpaperActivity.this, lib);
                final String m = "Added " + ok + " of " + uris.size();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        status.setText(m);
                        refresh();
                    }
                });
            }
        }).start();
    }
}
