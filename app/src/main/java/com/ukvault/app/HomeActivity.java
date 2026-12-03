package com.ukvault.app;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.os.UserHandle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** The home screen. It looks like a plain clock launcher. The vault opens with a secret gesture. */
public class HomeActivity extends Activity {
    static final class AppItem {
        String label, pkg;
        Drawable icon;
        LauncherActivityInfo info;
    }

    static List<AppItem> load(Context c, boolean includeHidden) {
        LauncherApps la = c.getSystemService(LauncherApps.class);
        Set<String> hid = Store.set(c, "hidden");
        List<AppItem> out = new ArrayList<>();
        for (LauncherActivityInfo i : la.getActivityList(null, Process.myUserHandle())) {
            String p = i.getApplicationInfo().packageName;
            if (p.equals(c.getPackageName())) continue;
            if (!includeHidden && hid.contains(p)) continue;
            AppItem a = new AppItem();
            a.label = String.valueOf(i.getLabel());
            a.pkg = p;
            a.icon = i.getIcon(0);
            a.info = i;
            out.add(a);
        }
        Collections.sort(out, new Comparator<AppItem>() {
            @Override
            public int compare(AppItem x, AppItem y) { return x.label.compareToIgnoreCase(y.label); }
        });
        return out;
    }

    private final Handler h = new Handler(Looper.getMainLooper());
    private FrameLayout root, drawer;
    private LinearLayout clockBox;
    private TextView setupBtn;
    private EditText search;
    private final List<AppItem> all = new ArrayList<>(), shown = new ArrayList<>();
    private BaseAdapter adapter;
    private LauncherApps la;
    private GestureDetector gd;
    private boolean armed;
    private final float[] sx = new float[3], sy = new float[3];
    private int taps;
    private long lastTap;
    private int slop;

    private final Runnable trig = new Runnable() {
        @Override
        public void run() {
            armed = false;
            buzz();
            openAuth();
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        la = getSystemService(LauncherApps.class);
        slop = Ui.dp(this, 40);
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        root = new FrameLayout(this);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets ins) {
                v.setPadding(0, ins.getSystemWindowInsetTop(), 0, ins.getSystemWindowInsetBottom());
                return ins;
            }
        });

        clockBox = new LinearLayout(this);
        clockBox.setOrientation(LinearLayout.VERTICAL);
        clockBox.setGravity(Gravity.CENTER_HORIZONTAL);
        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("HH:mm");
        time.setTextSize(78);
        time.setTextColor(Ui.TXT);
        time.setTypeface(android.graphics.Typeface.create("sans-serif-thin", android.graphics.Typeface.NORMAL));
        time.setIncludeFontPadding(false);
        time.setShadowLayer(18, 0, 4, 0x66000000);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setTextSize(15);
        date.setTextColor(Ui.DIM);
        date.setLetterSpacing(0.1f);
        date.setShadowLayer(12, 0, 2, 0x66000000);
        clockBox.addView(time);
        clockBox.addView(date);
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        cp.topMargin = Ui.dp(this, 110);
        root.addView(clockBox, cp);

        setupBtn = Ui.button(this, "Set up UK Vault", true, new View.OnClickListener() {
            @Override
            public void onClick(View v) { startActivity(new Intent(HomeActivity.this, SetupActivity.class)); }
        });
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        root.addView(setupBtn, sp);

        root.addView(buildDock(), dockParams());
        buildDrawer();

        gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) { return true; }

            @Override
            public boolean onFling(MotionEvent a, MotionEvent e, float vx, float vy) {
                if (a != null && e != null && vy < -900 && a.getY() - e.getY() > Ui.dp(HomeActivity.this, 80)) {
                    openDrawer();
                    return true;
                }
                return false;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                if (inClock(e.getX(), e.getY())) {
                    long n = SystemClock.uptimeMillis();
                    if (n - lastTap > 900) taps = 0;
                    lastTap = n;
                    if (++taps >= 7) {
                        taps = 0;
                        buzz();
                        openAuth();
                    }
                }
                return true;
            }
        });
        root.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) { return touch(e); }
        });
        setContentView(root);

        la.registerCallback(new LauncherApps.Callback() {
            @Override public void onPackageRemoved(String p, UserHandle u) { reload(); }
            @Override public void onPackageAdded(String p, UserHandle u) { reload(); }
            @Override public void onPackageChanged(String p, UserHandle u) { reload(); }
            @Override public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { reload(); }
            @Override public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { reload(); }
        }, new Handler(Looper.getMainLooper()));
        reload();
    }

    private FrameLayout.LayoutParams dockParams() {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, Ui.dp(this, 74), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.bottomMargin = Ui.dp(this, 20);
        return p;
    }

    private View buildDock() {
        LinearLayout dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER);
        dock.setBackground(Ui.glass(this, 30, true));
        dock.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        Intent[] ints = {
                new Intent(Intent.ACTION_DIAL),
                new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
                null,
                new Intent(MediaStore.ACTION_IMAGE_CAPTURE),
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))};
        PackageManager pm = getPackageManager();
        for (final Intent in : ints) {
            View v;
            if (in == null) {
                FrameLayout f = new FrameLayout(this);
                f.setBackground(Ui.accent(this, 26));
                f.addView(new Ui.Icon(this, Ui.Icon.APPS, Ui.BG0), new FrameLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24), Gravity.CENTER));
                f.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View x) { openDrawer(); }
                });
                Ui.press(f);
                dock.addView(f, Ui.lp(this, Ui.dp(this, 52), Ui.dp(this, 52), 10, 0, 10, 0));
                continue;
            }
            ResolveInfo ri = null;
            try { ri = pm.resolveActivity(in, PackageManager.MATCH_DEFAULT_ONLY); } catch (Throwable ignored) { }
            if (ri == null || ri.activityInfo == null) continue;
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(ri.loadIcon(pm));
            iv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View x) {
                    try { startActivity(in); } catch (Throwable t) { Toast.makeText(HomeActivity.this, "Cannot open", Toast.LENGTH_SHORT).show(); }
                }
            });
            Ui.press(iv);
            dock.addView(iv, Ui.lp(this, Ui.dp(this, 46), Ui.dp(this, 46), 8, 0, 8, 0));
        }
        return dock;
    }

    private void buildDrawer() {
        drawer = new FrameLayout(this);
        drawer.setBackgroundColor(0xF0050A18);
        drawer.setVisibility(View.GONE);
        drawer.setClickable(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        search = new EditText(this);
        search.setHint("Search apps");
        search.setHintTextColor(Ui.FAINT);
        search.setTextColor(Ui.TXT);
        search.setSingleLine(true);
        search.setBackground(Ui.glass(this, 22, false));
        search.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 12));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { filter(); }
            @Override public void afterTextChanged(Editable e) { }
        });
        col.addView(search, Ui.lp(this, -1, -2, 18, 52, 18, 10));
        GridView grid = new GridView(this);
        grid.setNumColumns(4);
        grid.setVerticalSpacing(Ui.dp(this, 14));
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 80));
        grid.setClipToPadding(false);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }

            @Override
            public View getView(int i, View v, ViewGroup p) {
                LinearLayout cell;
                if (v == null) {
                    cell = new LinearLayout(HomeActivity.this);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setGravity(Gravity.CENTER_HORIZONTAL);
                    ImageView iv = new ImageView(HomeActivity.this);
                    cell.addView(iv, new LinearLayout.LayoutParams(Ui.dp(HomeActivity.this, 54), Ui.dp(HomeActivity.this, 54)));
                    TextView t = Ui.tv(HomeActivity.this, "", 11, Ui.TXT, false);
                    t.setSingleLine(true);
                    t.setGravity(Gravity.CENTER);
                    t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    cell.addView(t, Ui.lp(HomeActivity.this, -1, -2, 2, 6, 2, 0));
                } else {
                    cell = (LinearLayout) v;
                }
                AppItem a = shown.get(i);
                ((ImageView) cell.getChildAt(0)).setImageDrawable(a.icon);
                ((TextView) cell.getChildAt(1)).setText(a.label);
                return cell;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> p, View v, int i, long id) { launch(shown.get(i)); }
        });
        grid.setOnItemLongClickListener(new android.widget.AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(android.widget.AdapterView<?> p, View v, int i, long id) {
                AppItem a = shown.get(i);
                try { la.startAppDetailsActivity(a.info.getComponentName(), a.info.getUser(), null, null); } catch (Throwable ignored) { }
                return true;
            }
        });
        col.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));
        drawer.addView(col, new FrameLayout.LayoutParams(-1, -1));
        root.addView(drawer, new FrameLayout.LayoutParams(-1, -1));
    }

    private void launch(final AppItem a) {
        final Runnable go = new Runnable() {
            @Override
            public void run() {
                try {
                    la.startMainActivity(a.info.getComponentName(), a.info.getUser(), null, null);
                    closeDrawer();
                } catch (Throwable t) {
                    Toast.makeText(HomeActivity.this, "Cannot open this app", Toast.LENGTH_SHORT).show();
                }
            }
        };
        if (Store.set(this, "locked").contains(a.pkg)) Ui.askPin(this, "App locked", go);
        else go.run();
    }

    private void reload() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<AppItem> l = load(HomeActivity.this, false);
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        all.clear();
                        all.addAll(l);
                        filter();
                    }
                });
            }
        }).start();
    }

    private void filter() {
        String q = search.getText().toString().trim().toLowerCase();
        shown.clear();
        for (AppItem a : all) if (q.isEmpty() || a.label.toLowerCase().contains(q)) shown.add(a);
        adapter.notifyDataSetChanged();
    }

    private void openDrawer() {
        search.setText("");
        drawer.setAlpha(0f);
        drawer.setVisibility(View.VISIBLE);
        drawer.animate().alpha(1f).setDuration(160).start();
    }

    private void closeDrawer() {
        if (drawer.getVisibility() != View.VISIBLE) return;
        InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null) im.hideSoftInputFromWindow(search.getWindowToken(), 0);
        drawer.setVisibility(View.GONE);
    }

    private boolean inClock(float x, float y) {
        Rect r = new Rect();
        clockBox.getHitRect(r);
        int m = Ui.dp(this, 50);
        r.inset(-m, -m);
        return r.contains((int) x, (int) y);
    }

    private boolean touch(MotionEvent e) {
        gd.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() == 3 && inClock(e.getX(0), e.getY(0)) && inClock(e.getX(1), e.getY(1))
                        && inClock(e.getX(2), e.getY(2))) {
                    for (int i = 0; i < 3; i++) { sx[i] = e.getX(i); sy[i] = e.getY(i); }
                    armed = true;
                    h.removeCallbacks(trig);
                    h.postDelayed(trig, 3000);
                } else {
                    cancel();
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (armed) {
                    if (e.getPointerCount() != 3) {
                        cancel();
                    } else {
                        for (int i = 0; i < 3; i++) {
                            if (Math.abs(e.getX(i) - sx[i]) > slop || Math.abs(e.getY(i) - sy[i]) > slop) {
                                cancel();
                                break;
                            }
                        }
                    }
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                cancel();
                break;
            default:
                break;
        }
        return true;
    }

    private void cancel() {
        armed = false;
        h.removeCallbacks(trig);
    }

    private void buzz() {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) v.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Throwable ignored) { }
    }

    private void openAuth() {
        if (!Store.hasPin(this, "pin")) startActivity(new Intent(this, SetupActivity.class));
        else startActivity(new Intent(this, AuthActivity.class));
    }

    @Override
    protected void onResume() {
        super.onResume();
        setupBtn.setVisibility(Store.hasPin(this, "pin") ? View.GONE : View.VISIBLE);
        if (Session.unlocked && Store.bool(this, "lockhome", true)) Session.lock(this);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        closeDrawer();
    }

    @Override
    protected void onPause() {
        cancel();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        closeDrawer();
    }
}
