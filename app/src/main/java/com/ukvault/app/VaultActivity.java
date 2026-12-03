package com.ukvault.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** The vault home: tiles for everything inside. */
public class VaultActivity extends Guard {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (isFinishing()) return;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(this, 20), Ui.dp(this, 22), Ui.dp(this, 20), Ui.dp(this, 30));
        col.addView(Ui.label(this, "Unlocked"));
        col.addView(Ui.gap(this, 6));
        col.addView(Ui.tv(this, "UK Vault", 34, Ui.TXT, true));
        col.addView(Ui.gap(this, 22));

        Object[][] tiles = {
                {"Gallery", Ui.Icon.GALLERY, GalleryActivity.class, ""},
                {"Intruders", Ui.Icon.CAM, GalleryActivity.class, "intruders"},
                {"Live wallpaper", Ui.Icon.PLAY, WallpaperActivity.class, ""},
                {"Decoy video", Ui.Icon.VIDEO, DecoyManagerActivity.class, ""},
                {"Hide and lock apps", Ui.Icon.HIDE, AppsManageActivity.class, ""},
                {"Settings", Ui.Icon.GEAR, SettingsActivity.class, ""}};
        LinearLayout row = null;
        for (int i = 0; i < tiles.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                col.addView(row, Ui.lp(this, -1, -2, 0, 0, 0, 12));
            }
            final Object[] t = tiles[i];
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setBackground(Ui.glass(this, 24, false));
            tile.setPadding(Ui.dp(this, 18), Ui.dp(this, 20), Ui.dp(this, 18), Ui.dp(this, 20));
            tile.addView(new Ui.Icon(this, (Integer) t[1], Ui.ACC), new LinearLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));
            TextView name = Ui.tv(this, (String) t[0], 15, Ui.TXT, false);
            tile.addView(name, Ui.lp(this, -2, -2, 0, 16, 0, 0));
            final Class<?> target = (Class<?>) t[2];
            final String mode = (String) t[3];
            tile.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent in = new Intent(VaultActivity.this, target);
                    in.putExtra("mode", mode);
                    startActivity(in);
                }
            });
            Ui.press(tile);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(Ui.dp(this, i % 2 == 0 ? 0 : 6), 0, Ui.dp(this, i % 2 == 0 ? 6 : 0), 0);
            row.addView(tile, lp);
        }
        col.addView(Ui.gap(this, 16));
        col.addView(Ui.button(this, "Lock now", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Session.lock(VaultActivity.this);
                finish();
            }
        }));
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setBody(sv);
    }
}
