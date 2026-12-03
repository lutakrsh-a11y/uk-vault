package com.ukvault.app;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Encrypted photos and videos. The same screen also lists the intruder photos. */
public class GalleryActivity extends Guard {
    private boolean intr;
    private final List<File> files = new ArrayList<>();
    private BaseAdapter ad;
    private TextView status, empty;
    private final ExecutorService ex = Executors.newFixedThreadPool(2);
    private LruCache<String, Bitmap> cache;
    private int cell;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (isFinishing()) return;
        intr = "intruders".equals(getIntent().getStringExtra("mode"));
        cache = new LruCache<String, Bitmap>((int) (Runtime.getRuntime().maxMemory() / 10)) {
            @Override
            protected int sizeOf(String k, Bitmap v) { return v.getByteCount(); }
        };
        int w = getResources().getDisplayMetrics().widthPixels;
        cell = (w - Ui.dp(this, 16) - Ui.dp(this, 8)) / 3;

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.header(this, intr ? "Intruders" : "Gallery"));
        status = Ui.tv(this, "", 12, Ui.DIM, false);
        status.setPadding(Ui.dp(this, 22), 0, Ui.dp(this, 22), Ui.dp(this, 6));
        if (!intr) {
            LinearLayout bar = new LinearLayout(this);
            bar.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), Ui.dp(this, 8));
            bar.addView(Ui.button(this, "Import photos and videos", true, new View.OnClickListener() {
                @Override
                public void onClick(View v) { pick(); }
            }));
            col.addView(bar);
            TextView t = Ui.toggle(this, "Delete originals after import", Store.bool(this, "delorig", true), new Ui.Pick() {
                @Override
                public void on(int i) { Store.putBool(GalleryActivity.this, "delorig", i == 1); }
            });
            col.addView(t, Ui.lp(this, -1, -2, 18, 0, 18, 8));
        } else {
            TextView t = Ui.tv(this, "A photo is saved here after a wrong PIN. It is stored encrypted.", 12, Ui.DIM, false);
            t.setPadding(Ui.dp(this, 22), 0, Ui.dp(this, 22), Ui.dp(this, 8));
            col.addView(t);
        }
        col.addView(status);
        empty = Ui.tv(this, intr ? "No intruder photos" : "Nothing here yet", 15, Ui.FAINT, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(0, Ui.dp(this, 40), 0, 0);
        col.addView(empty);

        GridView grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setHorizontalSpacing(Ui.dp(this, 4));
        grid.setVerticalSpacing(Ui.dp(this, 4));
        grid.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), Ui.dp(this, 20));
        grid.setClipToPadding(false);
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        ad = new BaseAdapter() {
            @Override public int getCount() { return files.size(); }
            @Override public Object getItem(int i) { return files.get(i); }
            @Override public long getItemId(int i) { return i; }

            @Override
            public View getView(int i, View v, ViewGroup p) {
                FrameLayout f;
                if (v == null) {
                    f = new FrameLayout(GalleryActivity.this);
                    f.setBackground(Ui.glass(GalleryActivity.this, 8, false));
                    ImageView iv = new ImageView(GalleryActivity.this);
                    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
                    Ui.Icon ic = new Ui.Icon(GalleryActivity.this, Ui.Icon.VIDEO, Ui.TXT);
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.dp(GalleryActivity.this, 22), Ui.dp(GalleryActivity.this, 22), Gravity.BOTTOM | Gravity.START);
                    lp.setMargins(Ui.dp(GalleryActivity.this, 6), 0, 0, Ui.dp(GalleryActivity.this, 6));
                    f.addView(ic, lp);
                    f.setLayoutParams(new AbsListViewLP(cell));
                } else {
                    f = (FrameLayout) v;
                }
                final File file = files.get(i);
                final ImageView iv = (ImageView) f.getChildAt(0);
                f.getChildAt(1).setVisibility(Vfs.isVideo(file) ? View.VISIBLE : View.GONE);
                iv.setTag(file.getName());
                Bitmap c = cache.get(file.getName());
                if (c != null) {
                    iv.setImageBitmap(c);
                } else {
                    iv.setImageDrawable(null);
                    ex.submit(new Runnable() {
                        @Override
                        public void run() {
                            final Bitmap t = thumb(file);
                            if (t == null) return;
                            cache.put(file.getName(), t);
                            runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    if (file.getName().equals(iv.getTag())) iv.setImageBitmap(t);
                                }
                            });
                        }
                    });
                }
                return f;
            }
        };
        grid.setAdapter(ad);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int i, long id) {
                String[] paths = new String[files.size()];
                for (int k = 0; k < paths.length; k++) paths[k] = files.get(k).getAbsolutePath();
                Intent in = new Intent(GalleryActivity.this, ViewerActivity.class);
                in.putExtra("paths", paths);
                in.putExtra("idx", i);
                startActivity(in);
            }
        });
        grid.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> p, View v, int i, long id) {
                menu(files.get(i));
                return true;
            }
        });
        col.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));
        setBody(col);
    }

    private static final class AbsListViewLP extends android.widget.AbsListView.LayoutParams {
        AbsListViewLP(int s) { super(s, s); }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        files.clear();
        files.addAll(Vfs.list(this, intr ? "s" : "iv"));
        empty.setVisibility(files.isEmpty() ? View.VISIBLE : View.GONE);
        ad.notifyDataSetChanged();
    }

    @Override
    protected void onDestroy() {
        ex.shutdownNow();
        super.onDestroy();
    }

    private Bitmap thumb(File f) {
        try {
            if (Vfs.isVideo(f)) {
                MediaMetadataRetriever m = new MediaMetadataRetriever();
                Crypto.Src s = new Crypto.Src(f);
                try {
                    m.setDataSource(s);
                    Bitmap b = m.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    if (b == null) return null;
                    if (b.getWidth() > 480) {
                        float k = 480f / b.getWidth();
                        b = Bitmap.createScaledBitmap(b, 480, Math.max(1, Math.round(b.getHeight() * k)), true);
                    }
                    return b;
                } finally {
                    m.release();
                    s.close();
                }
            }
            byte[] d = Crypto.readAll(f);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(d, 0, d.length, o);
            int ss = 1;
            while (o.outWidth / ss > 600) ss *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = ss;
            return BitmapFactory.decodeByteArray(d, 0, d.length, o);
        } catch (Throwable t) {
            return null;
        }
    }

    private void menu(final File f) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setItems(new CharSequence[]{"Save a copy to the phone gallery", "Delete from vault"},
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int which) {
                                if (which == 0) export(f);
                                else confirmDelete(f);
                            }
                        }).show();
    }

    private void confirmDelete(final File f) {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setMessage("Delete this item for good?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        f.delete();
                        cache.remove(f.getName());
                        files.remove(f);
                        empty.setVisibility(files.isEmpty() ? View.VISIBLE : View.GONE);
                        ad.notifyDataSetChanged();
                    }
                }).show();
    }

    private void export(final File f) {
        if (Build.VERSION.SDK_INT < 29) {
            Toast.makeText(this, "Needs Android 10 or newer", Toast.LENGTH_SHORT).show();
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                String msg;
                try {
                    boolean vid = Vfs.isVideo(f);
                    byte[] hd = Crypto.head(f, 16);
                    String mime, ext;
                    if (vid) {
                        if (hd.length >= 8 && hd[4] == 'f' && hd[5] == 't' && hd[6] == 'y' && hd[7] == 'p') { mime = "video/mp4"; ext = ".mp4"; }
                        else if (hd.length >= 4 && (hd[0] & 0xff) == 0x1A && (hd[1] & 0xff) == 0x45) { mime = "video/x-matroska"; ext = ".mkv"; }
                        else { mime = "video/mp4"; ext = ".mp4"; }
                    } else if (hd.length >= 4 && (hd[0] & 0xff) == 0x89 && hd[1] == 'P') { mime = "image/png"; ext = ".png"; }
                    else if (hd.length >= 12 && hd[0] == 'R' && hd[1] == 'I' && hd[8] == 'W') { mime = "image/webp"; ext = ".webp"; }
                    else { mime = "image/jpeg"; ext = ".jpg"; }
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, "UKV_" + System.currentTimeMillis() + ext);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH,
                            (vid ? Environment.DIRECTORY_MOVIES : Environment.DIRECTORY_PICTURES) + "/UK Vault");
                    Uri u = getContentResolver().insert(vid ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                    OutputStream o = getContentResolver().openOutputStream(u);
                    try { Crypto.decryptTo(f, o); } finally { o.close(); }
                    msg = "Saved to " + (vid ? "Movies" : "Pictures") + "/UK Vault";
                } catch (Throwable t) {
                    msg = "Could not save this item";
                }
                final String m = msg;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() { Toast.makeText(GalleryActivity.this, m, Toast.LENGTH_LONG).show(); }
                });
            }
        }).start();
    }

    private void pick() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        Guard.holdLock = true;
        startActivityForResult(i, 11);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 11 || res != RESULT_OK || data == null) return;
        final List<Uri> uris = new ArrayList<>();
        ClipData cd = data.getClipData();
        if (cd != null) for (int i = 0; i < cd.getItemCount(); i++) uris.add(cd.getItemAt(i).getUri());
        else if (data.getData() != null) uris.add(data.getData());
        final boolean del = Store.bool(this, "delorig", true);
        new Thread(new Runnable() {
            @Override
            public void run() {
                int ok = 0, gone = 0;
                for (int i = 0; i < uris.size(); i++) {
                    final int n = i + 1;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() { status.setText("Encrypting " + n + " of " + uris.size() + "..."); }
                    });
                    try {
                        Uri u = uris.get(i);
                        String t = getContentResolver().getType(u);
                        char ty = t != null && t.startsWith("video") ? 'v' : 'i';
                        InputStream in = getContentResolver().openInputStream(u);
                        Crypto.encrypt(in, Vfs.newFile(GalleryActivity.this, ty));
                        ok++;
                        if (del) {
                            try { if (DocumentsContract.deleteDocument(getContentResolver(), u)) gone++; } catch (Throwable ignored) { }
                        }
                    } catch (Throwable t) { /* skip this one */ }
                }
                final String msg = "Imported " + ok + " of " + uris.size()
                        + (del ? ". Originals removed: " + gone + (gone < ok ? ". Delete the rest in your Gallery app." : "") : "");
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        status.setText(msg);
                        onResume();
                    }
                });
            }
        }).start();
    }
}
