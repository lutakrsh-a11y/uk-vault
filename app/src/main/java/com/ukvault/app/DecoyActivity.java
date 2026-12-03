package com.ukvault.app;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.io.File;

/** What a wrong or decoy PIN opens: your own video, or an empty looking vault. */
public class DecoyActivity extends Activity {
    private BroadcastReceiver off;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (Build.VERSION.SDK_INT >= 33) {
            try { setRecentsScreenshotEnabled(false); } catch (Throwable ignored) { }
        }
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        File f = Store.decoyFile(this);
        if (f.exists() && f.length() > 0) {
            FrameLayout fl = new FrameLayout(this);
            fl.setBackgroundColor(0xFF000000);
            VideoView vv = new VideoView(this);
            vv.setVideoPath(f.getAbsolutePath());
            vv.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    mp.setLooping(true);
                    mp.start();
                }
            });
            fl.addView(vv, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            setContentView(fl);
        } else {
            setContentView(fakeVault());
        }
        off = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) { finish(); }
        };
        IntentFilter fi = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(off, fi, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(off, fi);
    }

    private View fakeVault() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackground(Ui.bg());
        col.setPadding(Ui.dp(this, 20), Ui.dp(this, 60), Ui.dp(this, 20), Ui.dp(this, 30));
        col.addView(Ui.label(this, "Unlocked"));
        col.addView(Ui.gap(this, 6));
        col.addView(Ui.tv(this, "UK Vault", 34, Ui.TXT, true));
        col.addView(Ui.gap(this, 22));
        String[] names = {"Gallery", "Intruders", "Live wallpaper", "Settings"};
        for (String n : names) {
            TextView t = Ui.tv(this, n + "    Empty", 15, Ui.TXT, false);
            t.setBackground(Ui.glass(this, 20, false));
            t.setPadding(Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 18));
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { Toast.makeText(DecoyActivity.this, "Nothing here yet", Toast.LENGTH_SHORT).show(); }
            });
            col.addView(t, Ui.lp(this, ViewGroup.LayoutParams.MATCH_PARENT, -2, 0, 0, 0, 12));
        }
        return col;
    }

    @Override
    protected void onStop() {
        super.onStop();
        finish();
    }

    @Override
    protected void onDestroy() {
        if (off != null) { try { unregisterReceiver(off); } catch (Throwable ignored) { } }
        super.onDestroy();
    }
}
