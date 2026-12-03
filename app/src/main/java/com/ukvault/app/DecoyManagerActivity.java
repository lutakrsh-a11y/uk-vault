package com.ukvault.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.FileOutputStream;

/** The custom video section: choose the video that the decoy and wrong PIN screens play. */
public class DecoyManagerActivity extends Guard {
    private TextView state;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (isFinishing()) return;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.header(this, "Decoy video"));
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setPadding(Ui.dp(this, 22), Ui.dp(this, 8), Ui.dp(this, 22), Ui.dp(this, 30));
        in.addView(Ui.tv(this, "This video plays when someone enters the decoy PIN, or a wrong PIN too many times.", 14, Ui.DIM, false));
        in.addView(Ui.gap(this, 16));
        state = Ui.tv(this, "", 16, Ui.TXT, false);
        state.setBackground(Ui.glass(this, 18, false));
        state.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
        in.addView(state);
        in.addView(Ui.gap(this, 16));
        in.addView(Ui.button(this, "Choose a video", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("video/*");
                Guard.holdLock = true;
                startActivityForResult(i, 21);
            }
        }));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.button(this, "Preview", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) { startActivity(new Intent(DecoyManagerActivity.this, DecoyActivity.class)); }
        }));
        in.addView(Ui.gap(this, 10));
        in.addView(Ui.button(this, "Remove video", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Store.decoyFile(DecoyManagerActivity.this).delete();
                refresh();
            }
        }));
        in.addView(Ui.gap(this, 26));
        in.addView(Ui.label(this, "Wrong PIN tries before the decoy"));
        in.addView(Ui.gap(this, 10));
        int w = Store.num(this, "wrong", 3);
        in.addView(Ui.chips(this, new String[]{"2", "3", "5"}, w == 2 ? 0 : w == 5 ? 2 : 1, new Ui.Pick() {
            @Override
            public void on(int i) { Store.putNum(DecoyManagerActivity.this, "wrong", i == 0 ? 2 : i == 2 ? 5 : 3); }
        }));
        col.addView(in);
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setBody(sv);
        refresh();
    }

    private void refresh() {
        File f = Store.decoyFile(this);
        if (f.exists() && f.length() > 0) {
            state.setText("Video ready  " + (f.length() / 1024 / 1024) + " MB");
            state.setTextColor(Ui.GOOD);
        } else {
            state.setText("No video yet. An empty looking vault will show instead.");
            state.setTextColor(Ui.DIM);
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 21 || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri u = data.getData();
        state.setText("Copying...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String msg = "Video ready";
                try {
                    InputStream in = getContentResolver().openInputStream(u);
                    OutputStream out = new FileOutputStream(Store.decoyFile(DecoyManagerActivity.this));
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    out.close();
                    in.close();
                } catch (Throwable t) {
                    Store.decoyFile(DecoyManagerActivity.this).delete();
                    msg = "Could not copy this video";
                }
                final String m = msg;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        refresh();
                        Toast.makeText(DecoyManagerActivity.this, m, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }
}
