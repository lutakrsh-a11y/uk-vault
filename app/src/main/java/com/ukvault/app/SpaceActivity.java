package com.ukvault.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import java.io.InputStream;

/**
 * Runs inside the private space with no screen of its own.
 * It takes orders from the vault on the normal phone.
 */
public class SpaceActivity extends Activity {
    static final String DONE = "com.ukvault.app.SPACE_DONE";
    private static final int PICK_APK = 61;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        String act = i.getAction() == null ? "" : i.getAction();

        // Orders from the vault: only inside the space, and only with the right token
        String tok = Store.str(this, "space_token", "");
        if (!Space.inside(this) || tok.isEmpty() || !tok.equals(i.getStringExtra("token"))) {
            finish();
            return;
        }
        if (DONE.equals(act)) {
            done(i);
            return;
        }
        String cmd = i.getStringExtra("cmd");
        final String pkg = i.getStringExtra("pkg");
        if (cmd == null) cmd = "";
        switch (cmd) {
            case "copy":
                toast("Copying into the vault...");
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final String err = Space.copyIn(SpaceActivity.this, pkg);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (err != null) toast(err.isEmpty() ? "Copied into the vault" : err);
                                finish();
                            }
                        });
                    }
                }).start();
                return;
            case "open":
                Space.hidden(this, pkg, false);
                Intent l = getPackageManager().getLaunchIntentForPackage(pkg);
                if (l != null) {
                    l.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(l);
                } else toast("This app has no screen to open");
                break;
            case "hide":
                Space.markHidden(this, pkg, true);
                break;
            case "show":
                Space.markHidden(this, pkg, false);
                break;
            case "rehide":
                Space.rehide(this);
                break;
            case "store":
                Space.hidden(this, "com.android.vending", false);
                Intent s = getPackageManager().getLaunchIntentForPackage("com.android.vending");
                if (s != null) {
                    s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(s);
                } else toast("Play Store is not available in the vault");
                break;
            case "apk":
                Intent p = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                p.addCategory(Intent.CATEGORY_OPENABLE);
                p.setType("application/vnd.android.package-archive");
                try {
                    startActivityForResult(p, PICK_APK);
                    return;
                } catch (Throwable t) {
                    toast("No file picker found");
                }
                break;
            case "uninstall":
                Intent u = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg));
                u.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(u); } catch (Throwable ignored) { }
                break;
            case "remove":
                try { Space.dpm(this).wipeData(0); } catch (Throwable t) { toast("Could not delete the private space"); }
                break;
            default:
                break;
        }
        finish();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != PICK_APK || res != RESULT_OK || data == null || data.getData() == null) {
            finish();
            return;
        }
        final Uri uri = data.getData();
        toast("Installing in the vault...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                String err = null;
                try {
                    long size = -1;
                    try (android.content.res.AssetFileDescriptor fd = getContentResolver().openAssetFileDescriptor(uri, "r")) {
                        if (fd != null) size = fd.getLength();
                    } catch (Throwable ignored) { }
                    InputStream in = getContentResolver().openInputStream(uri);
                    Space.install(SpaceActivity.this, null, new InputStream[]{in}, new long[]{size});
                } catch (Throwable t) {
                    err = "Could not install: " + t.getMessage();
                }
                final String e = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (e != null) toast(e);
                        finish();
                    }
                });
            }
        }).start();
    }

    /** Android's answer after an install. */
    private void done(Intent i) {
        int st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                try { startActivity(confirm); } catch (Throwable ignored) { }
            }
        } else if (st == PackageInstaller.STATUS_SUCCESS) {
            toast("Installed in the vault");
        } else {
            String m = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            toast("Install failed" + (m == null ? "" : ": " + m));
        }
        finish();
    }

    private void toast(String s) { Toast.makeText(getApplicationContext(), s, Toast.LENGTH_LONG).show(); }
}
