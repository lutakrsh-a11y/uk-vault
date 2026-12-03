package com.ukvault.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.Animation;
import android.view.animation.TranslateAnimation;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared look: dark, glassy, neon accent. */
final class Ui {
    static final int BG0 = 0xFF03050C, BG1 = 0xFF09112B, BG2 = 0xFF1B0F3F;
    static final int ACC = 0xFF22E6FF, ACC2 = 0xFF8A5CFF;
    static final int TXT = 0xFFFFFFFF, DIM = 0xB3FFFFFF, FAINT = 0x66FFFFFF;
    static final int WARN = 0xFFFF5C7A, GOOD = 0xFF3DFFA5;

    interface Pick { void on(int index); }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Blocks screenshots and screen recording, unless the user turned that off in Settings. */
    static void secure(Context c, android.view.Window w) {
        if (Store.bool(c, "secure", true)) w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    static GradientDrawable bg() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{BG0, BG1, BG2});
    }

    static GradientDrawable glass(Context c, float r, boolean strong) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                strong ? new int[]{0x38FFFFFF, 0x14FFFFFF} : new int[]{0x22FFFFFF, 0x0BFFFFFF});
        g.setCornerRadius(dp(c, r));
        g.setStroke(Math.max(1, dp(c, 1)), 0x40FFFFFF);
        return g;
    }

    static GradientDrawable accent(Context c, float r) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{ACC, ACC2});
        g.setCornerRadius(dp(c, r));
        return g;
    }

    static TextView tv(Context c, String s, float sp, int col, boolean light) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(col);
        t.setTypeface(Typeface.create(light ? "sans-serif-light" : "sans-serif", Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        return t;
    }

    static TextView label(Context c, String s) {
        TextView t = tv(c, s.toUpperCase(), 11, FAINT, false);
        t.setLetterSpacing(0.18f);
        return t;
    }

    static void press(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View x, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) x.setAlpha(0.6f);
                else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) x.setAlpha(1f);
                return false;
            }
        });
    }

    static TextView button(Context c, String s, boolean primary, View.OnClickListener l) {
        TextView t = tv(c, s, 15, primary ? BG0 : TXT, false);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 22), dp(c, 14), dp(c, 22), dp(c, 14));
        t.setBackground(primary ? accent(c, 16) : glass(c, 16, false));
        t.setOnClickListener(l);
        press(t);
        return t;
    }

    static LinearLayout.LayoutParams lp(Context c, int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    static View gap(Context c, int h) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, h)));
        return v;
    }

    /** Header row: back arrow and a title. */
    static LinearLayout header(final Activity a, String title) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(a, 12), dp(a, 14), dp(a, 20), dp(a, 8));
        FrameLayout b = new FrameLayout(a);
        Icon ic = new Icon(a, Icon.BACK, TXT);
        b.addView(ic, new FrameLayout.LayoutParams(dp(a, 24), dp(a, 24), Gravity.CENTER));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { a.finish(); }
        });
        press(b);
        row.addView(b, new LinearLayout.LayoutParams(dp(a, 48), dp(a, 48)));
        TextView t = tv(a, title.toUpperCase(), 15, TXT, false);
        t.setLetterSpacing(0.2f);
        row.addView(t);
        return row;
    }

    /** A row of chips; the selected one glows. */
    static LinearLayout chips(final Context c, final String[] names, int sel, final Pick cb) {
        final LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] ts = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView t = tv(c, names[i], 13, TXT, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(c, 14), dp(c, 9), dp(c, 14), dp(c, 9));
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    paintChips(c, ts, idx);
                    cb.on(idx);
                }
            });
            press(t);
            ts[i] = t;
            row.addView(t, lp(c, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 8, 0));
        }
        paintChips(c, ts, sel);
        return row;
    }

    private static void paintChips(Context c, TextView[] ts, int sel) {
        for (int i = 0; i < ts.length; i++) {
            boolean on = i == sel;
            ts[i].setBackground(on ? accent(c, 14) : glass(c, 14, false));
            ts[i].setTextColor(on ? BG0 : TXT);
        }
    }

    /** A glass row with a title, a hint, and a switch-like state. */
    static TextView toggle(final Context c, final String title, boolean on, final Pick cb) {
        final TextView t = tv(c, "", 14, TXT, false);
        t.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        t.setBackground(glass(c, 16, false));
        final boolean[] st = {on};
        final Runnable paint = new Runnable() {
            @Override
            public void run() {
                t.setText(title + "    " + (st[0] ? "ON" : "OFF"));
                t.setTextColor(st[0] ? ACC : DIM);
            }
        };
        paint.run();
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                st[0] = !st[0];
                paint.run();
                cb.on(st[0] ? 1 : 0);
            }
        });
        press(t);
        return t;
    }

    /** Asks for the camera. If Android will not show the question any more, opens the app permission page. */
    static void askCamera(Activity a) {
        if (a.checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(a, "Camera is already allowed", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean asked = Store.bool(a, "cam_asked", false);
        if (!asked || a.shouldShowRequestPermissionRationale(android.Manifest.permission.CAMERA)) {
            Store.putBool(a, "cam_asked", true);
            Guard.holdLock = true;
            a.requestPermissions(new String[]{android.Manifest.permission.CAMERA}, 5);
        } else {
            Toast.makeText(a, "Open Permissions, then allow Camera", Toast.LENGTH_LONG).show();
            Guard.holdLock = true;
            try {
                a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + a.getPackageName())));
            } catch (Throwable ignored) { }
        }
    }

    /** Asks for the real PIN. A wrong PIN counts toward the decoy; the decoy PIN opens the decoy. */
    static void askPin(final Activity a, String title, final Runnable ok) {
        final Dialog d = new Dialog(a, android.R.style.Theme_Translucent_NoTitleBar);
        secure(a, d.getWindow());
        FrameLayout f = new FrameLayout(a);
        f.setBackgroundColor(0xF2050A18);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        TextView t = label(a, title);
        col.addView(t);
        col.addView(gap(a, 18));
        final PinPad pad = new PinPad(a);
        col.addView(pad);
        f.addView(col, new FrameLayout.LayoutParams(-1, -1));
        final int[] wrong = {0};
        pad.setCb(new PinPad.Cb() {
            @Override
            public void ok(String pin) {
                if (Store.check(a, "pin", pin)) {
                    d.dismiss();
                    ok.run();
                } else if (Store.check(a, "decoy", pin)) {
                    d.dismiss();
                    a.startActivity(new Intent(a, DecoyActivity.class));
                } else {
                    wrong[0]++;
                    pad.clear();
                    pad.shake();
                    Intruder.snap(a);
                    if (wrong[0] >= Store.num(a, "wrong", 3)) {
                        d.dismiss();
                        a.startActivity(new Intent(a, DecoyActivity.class));
                    }
                }
            }
        });
        d.setContentView(f);
        d.show();
    }

    /** Line icons drawn on a 24 by 24 grid. */
    static final class Icon extends View {
        static final int APPS = 0, GALLERY = 1, PLAY = 2, CAM = 3, GEAR = 4, LOCK = 5, SPACE = 6,
                BACK = 7, PLUS = 8, CHECK = 9, BACKSPACE = 10, VIDEO = 11, TRASH = 12, HIDE = 13;
        private final int type;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        Icon(Context c, int type, int color) {
            super(c);
            this.type = type;
            p.setColor(color);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float s = Math.min(getWidth(), getHeight());
            cv.save();
            cv.translate((getWidth() - s) / 2f, (getHeight() - s) / 2f);
            cv.scale(s / 24f, s / 24f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.8f);
            path.reset();
            switch (type) {
                case APPS:
                    p.setStyle(Paint.Style.FILL);
                    for (int i = 0; i < 3; i++)
                        for (int j = 0; j < 3; j++) cv.drawCircle(5 + 7 * i, 5 + 7 * j, 1.9f, p);
                    break;
                case GALLERY:
                    cv.drawRoundRect(new RectF(3, 4, 21, 20), 3, 3, p);
                    cv.drawCircle(9, 10, 1.8f, p);
                    path.moveTo(3, 17);
                    path.lineTo(9, 12.5f);
                    path.lineTo(14, 16.5f);
                    path.lineTo(17, 14);
                    path.lineTo(21, 17.5f);
                    cv.drawPath(path, p);
                    break;
                case PLAY:
                    cv.drawRoundRect(new RectF(3, 4, 21, 20), 3, 3, p);
                    path.moveTo(10, 8.5f);
                    path.lineTo(16, 12);
                    path.lineTo(10, 15.5f);
                    path.close();
                    cv.drawPath(path, p);
                    break;
                case CAM:
                    cv.drawRoundRect(new RectF(3, 7, 21, 20), 3, 3, p);
                    cv.drawCircle(12, 13.5f, 3.4f, p);
                    cv.drawLine(9, 7, 10.2f, 4.5f, p);
                    cv.drawLine(10.2f, 4.5f, 13.8f, 4.5f, p);
                    cv.drawLine(13.8f, 4.5f, 15, 7, p);
                    break;
                case GEAR:
                    cv.drawCircle(12, 12, 3.2f, p);
                    cv.drawCircle(12, 12, 7f, p);
                    for (int k = 0; k < 8; k++) {
                        double a = Math.PI / 4 * k;
                        cv.drawLine(12 + (float) Math.cos(a) * 7f, 12 + (float) Math.sin(a) * 7f,
                                12 + (float) Math.cos(a) * 9.6f, 12 + (float) Math.sin(a) * 9.6f, p);
                    }
                    break;
                case LOCK:
                    cv.drawRoundRect(new RectF(5, 11, 19, 21), 2.5f, 2.5f, p);
                    path.moveTo(8, 11);
                    path.lineTo(8, 8);
                    path.arcTo(new RectF(8, 3, 16, 13), 180, 180);
                    path.lineTo(16, 11);
                    cv.drawPath(path, p);
                    break;
                case SPACE:
                    cv.drawRoundRect(new RectF(3, 3, 15, 15), 3, 3, p);
                    cv.drawRoundRect(new RectF(9, 9, 21, 21), 3, 3, p);
                    break;
                case BACK:
                    path.moveTo(15, 5);
                    path.lineTo(8, 12);
                    path.lineTo(15, 19);
                    cv.drawPath(path, p);
                    break;
                case PLUS:
                    cv.drawLine(12, 5, 12, 19, p);
                    cv.drawLine(5, 12, 19, 12, p);
                    break;
                case CHECK:
                    path.moveTo(5, 12.5f);
                    path.lineTo(10, 17.5f);
                    path.lineTo(19, 7);
                    cv.drawPath(path, p);
                    break;
                case BACKSPACE:
                    path.moveTo(9, 6);
                    path.lineTo(20, 6);
                    path.lineTo(20, 18);
                    path.lineTo(9, 18);
                    path.lineTo(3, 12);
                    path.close();
                    cv.drawPath(path, p);
                    cv.drawLine(11.5f, 9.5f, 16.5f, 14.5f, p);
                    cv.drawLine(16.5f, 9.5f, 11.5f, 14.5f, p);
                    break;
                case VIDEO:
                    cv.drawCircle(12, 12, 9, p);
                    path.moveTo(10, 8.5f);
                    path.lineTo(16, 12);
                    path.lineTo(10, 15.5f);
                    path.close();
                    cv.drawPath(path, p);
                    break;
                case TRASH:
                    cv.drawLine(5, 7, 19, 7, p);
                    cv.drawLine(10, 4, 14, 4, p);
                    path.moveTo(7, 7);
                    path.lineTo(8, 20);
                    path.lineTo(16, 20);
                    path.lineTo(17, 7);
                    cv.drawPath(path, p);
                    break;
                case HIDE:
                    cv.drawCircle(12, 12, 3, p);
                    cv.drawArc(new RectF(2, 5, 22, 19), 200, 140, false, p);
                    cv.drawArc(new RectF(2, 5, 22, 19), 20, 140, false, p);
                    cv.drawLine(4, 20, 20, 4, p);
                    break;
                default:
                    break;
            }
            cv.restore();
        }
    }

    /** PIN pad with normal taps, a dot row, and a confirm key. */
    static final class PinPad extends LinearLayout {
        interface Cb { void ok(String pin); }

        private final StringBuilder sb = new StringBuilder();
        private final LinearLayout dots;
        private final TextView hint;
        private Cb cb;
        private boolean on = true;

        PinPad(final Context c) {
            super(c);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            dots = new LinearLayout(c);
            dots.setGravity(Gravity.CENTER);
            addView(dots, lp(c, ViewGroup.LayoutParams.WRAP_CONTENT, dp(c, 24), 0, 0, 0, 6));
            hint = tv(c, " ", 13, DIM, false);
            addView(hint, lp(c, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0, 0, 0, 14));
            // Key size follows the screen, so all three columns always fit.
            android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
            int side = Math.min(dm.widthPixels, dm.heightPixels);
            int m = dp(c, 8);
            int size = Math.min(dp(c, 76), (side - dp(c, 48)) / 3 - 2 * m);
            size = Math.max(size, dp(c, 52));
            String[][] rows = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"<", "0", ">"}};
            for (String[] r : rows) {
                LinearLayout row = new LinearLayout(c);
                row.setOrientation(HORIZONTAL);
                row.setGravity(Gravity.CENTER);
                for (final String k : r) {
                    FrameLayout key = new FrameLayout(c);
                    key.setBackground(glass(c, 40, false));
                    key.setClickable(true);
                    key.setSoundEffectsEnabled(false);
                    if (k.equals("<") || k.equals(">")) {
                        key.addView(new Icon(c, k.equals("<") ? Icon.BACKSPACE : Icon.CHECK, k.equals(">") ? ACC : TXT),
                                new FrameLayout.LayoutParams(dp(c, 26), dp(c, 26), Gravity.CENTER));
                    } else {
                        TextView t = tv(c, k, 26, TXT, true);
                        t.setGravity(Gravity.CENTER);
                        key.addView(t, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
                    }
                    key.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                            tap(k);
                        }
                    });
                    press(key);
                    LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(size, size);
                    kp.setMargins(m, m * 3 / 4, m, m * 3 / 4);
                    row.addView(key, kp);
                }
                addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            refresh();
        }

        void setCb(Cb c) { cb = c; }

        void setHint(String s, int col) {
            hint.setText(s);
            hint.setTextColor(col);
        }

        void setPadEnabled(boolean e) {
            on = e;
            setAlpha(e ? 1f : 0.4f);
        }

        void clear() {
            sb.setLength(0);
            refresh();
        }

        void shake() {
            Animation a = new TranslateAnimation(-14, 14, 0, 0);
            a.setDuration(55);
            a.setRepeatCount(5);
            a.setRepeatMode(Animation.REVERSE);
            startAnimation(a);
        }

        private void tap(String k) {
            if (!on) return;
            if (k.equals("<")) {
                if (sb.length() > 0) sb.setLength(sb.length() - 1);
            } else if (k.equals(">")) {
                if (sb.length() < 4) {
                    shake();
                } else if (cb != null) {
                    cb.ok(sb.toString());
                }
            } else if (sb.length() < 10) {
                sb.append(k);
            }
            refresh();
        }

        private void refresh() {
            dots.removeAllViews();
            Context c = getContext();
            int n = Math.max(4, sb.length());
            for (int i = 0; i < n; i++) {
                View d = new View(c);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(i < sb.length() ? ACC : 0x33FFFFFF);
                d.setBackground(g);
                dots.addView(d, lp(c, dp(c, 11), dp(c, 11), 6, 0, 6, 0));
            }
        }
    }

    /** Slide to continue. */
    static final class SlideView extends View {
        interface Done { void done(); }

        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private float x;
        private boolean drag;
        private Done cb;

        SlideView(Context c) { super(c); }

        void setDone(Done d) { cb = d; }

        @Override
        protected void onDraw(Canvas cv) {
            float h = getHeight(), w = getWidth(), rad = h / 2f;
            r.set(0, 0, w, h);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x1AFFFFFF);
            cv.drawRoundRect(r, rad, rad, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1, h / 60f));
            p.setColor(0x40FFFFFF);
            cv.drawRoundRect(r, rad, rad, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x5522E6FF);
            r.set(0, 0, x + h, h);
            cv.drawRoundRect(r, rad, rad, p);
            p.setColor(0x99FFFFFF);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(h * 0.26f);
            p.setLetterSpacing(0.15f);
            cv.drawText("SLIDE TO CONTINUE", w / 2f + h / 2f, h / 2f + h * 0.09f, p);
            p.setColor(ACC);
            cv.drawCircle(x + rad, rad, rad - h * 0.08f, p);
            p.setColor(BG0);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(h * 0.07f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            float cx = x + rad;
            cv.drawLine(cx - h * 0.12f, rad - h * 0.14f, cx + h * 0.06f, rad, p);
            cv.drawLine(cx + h * 0.06f, rad, cx - h * 0.12f, rad + h * 0.14f, p);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float h = getHeight(), max = getWidth() - h;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    drag = e.getX() <= x + h;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (drag) {
                        x = Math.max(0, Math.min(max, e.getX() - h / 2f));
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (drag && x >= max * 0.92f && cb != null) {
                        drag = false;
                        cb.done();
                    } else {
                        x = 0;
                        invalidate();
                    }
                    drag = false;
                    return true;
                default:
                    return true;
            }
        }
    }
}
