package com.gt7dash.direct;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;

final class DashView extends View implements Surface2D {
    private static final float CAP_HEIGHT = 0.711f; // Roboto Condensed
    final Dash dash = new Dash();
    final Telemetry live;
    private final String version;
    private final Telemetry demoState = new Telemetry();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private Canvas canvas;
    private int cutLeft, cutTop, cutRight, cutBottom;
    Link link;
    boolean demo;
    private long demoStart;
    private boolean picking;
    private long nameUntil;
    private float downX, downY;
    private final Path path = new Path();
    private Bitmap picture;
    private int pictureShade;
    private final Rect crop = new Rect(), whole = new Rect();

    /** Picture behind the dashboard, darkened by the given alpha; null for plain black. */
    void setPicture(Bitmap bitmap, int shade) { picture = bitmap; pictureShade = shade; }

    private void drawPicture(Canvas c) {
        int w = getWidth(), h = getHeight(), pw = picture.getWidth(), ph = picture.getHeight();
        if (w * ph > h * pw) { int keep = pw * h / w; crop.set(0, (ph - keep) / 2, pw, (ph + keep) / 2); }
        else { int keep = ph * w / h; crop.set((pw - keep) / 2, 0, (pw + keep) / 2, ph); }
        whole.set(0, 0, w, h);
        paint.setColor(0xFF000000);
        paint.setFilterBitmap(true);
        c.drawBitmap(picture, crop, whole, paint);
        c.drawColor(pictureShade << 24);
    }

    interface ThemeListener { void onThemeChanged(int theme); }
    ThemeListener themeListener;

    void setPicking(boolean on) { picking = on; demoStart = SystemClock.elapsedRealtime(); }
    boolean isPicking() { return picking; }

    private void selectTheme(int theme) {
        dash.theme = theme;
        nameUntil = SystemClock.elapsedRealtime() + 1300;
        if (themeListener != null) themeListener.onThemeChanged(theme);
    }

    private float scale() {
        return Math.min((getHeight() - cutTop - cutBottom) / 480f, (getWidth() - cutLeft - cutRight) / 800f);
    }

    /** Tap opens the menu (or picks a theme); a sideways swipe changes the theme. */
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { downX = e.getX(); downY = e.getY(); return true; }
        if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
        float dx = e.getX() - downX, dy = e.getY() - downY, scale = scale();
        int slop = ViewConfiguration.get(getContext()).getScaledTouchSlop() * 2;
        if (scale <= 0) return true;
        if (Math.abs(dx) < slop && Math.abs(dy) < slop) {
            if (!picking) { performClick(); return true; }
            float w = getWidth() - cutLeft - cutRight, h = getHeight() - cutTop - cutBottom;
            int hit = Picker.hit(w / scale, (e.getX() - cutLeft) / scale, (e.getY() - cutTop - (h - 480 * scale) / 2) / scale);
            if (hit >= 0) { picking = false; selectTheme(hit); }
        } else if (!picking && Math.abs(dx) > 90 * scale && Math.abs(dx) > 2 * Math.abs(dy)) {
            int n = Dash.ORDER.length;
            selectTheme(Dash.ORDER[(Dash.place(dash.theme) + (dx < 0 ? 1 : n - 1)) % n]);
        }
        return true;
    }

    DashView(Context context, Telemetry live) {
        super(context);
        this.live = live;
        version = Updater.version(context);
        paint.setTypeface(Typeface.createFromAsset(context.getAssets(), "dash.ttf"));
    }

    void setDemo(boolean on) { demo = on; demoStart = SystemClock.elapsedRealtime(); }

    @Override public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        // Camera cut-outs exist from Android 9; reflection keeps older phones working.
        cutLeft = cutTop = cutRight = cutBottom = 0;
        try {
            Object cut = WindowInsets.class.getMethod("getDisplayCutout").invoke(insets);
            if (cut != null) {
                cutLeft = inset(cut, "getSafeInsetLeft");
                cutTop = inset(cut, "getSafeInsetTop");
                cutRight = inset(cut, "getSafeInsetRight");
                cutBottom = inset(cut, "getSafeInsetBottom");
            }
        } catch (Exception e) { /* no cut-out support */ }
        return insets;
    }

    private static int inset(Object cut, String name) throws Exception {
        return (Integer) cut.getClass().getMethod(name).invoke(cut);
    }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.elapsedRealtime();
        canvas = c;
        float w = getWidth() - cutLeft - cutRight, h = getHeight() - cutTop - cutBottom;
        float scale = scale();
        if (scale <= 0) return;
        Telemetry s = demo || picking ? demoState : live;
        if (demo || picking) Demo.fill(demoState, now - demoStart);
        synchronized (s) {
            boolean show = demo || picking || live.alive(now) && live.onTrack;
            int background = show && !picking ? dash.background(s, now) : 0xFF000000;
            c.drawColor(background);
            if (picture != null && !picking && background == Dash.BLACK) drawPicture(c);
            c.save();
            c.translate(cutLeft, cutTop + (h - 480 * scale) / 2);
            c.scale(scale, scale);
            if (picking) Picker.draw(this, w / scale, s, dash.theme);
            else if (show) dash.draw(this, w / scale, s, background);
            else drawWaiting(w / scale, now);
            if (!picking && now < nameUntil) {
                rect(w / scale / 2 - 110, 210, 220, 60, 10, 0xE6101417);
                text(Dash.THEMES[dash.theme], w / scale / 2, 240, 24, CENTER, 0xFFFFFFFF);
            }
            c.restore();
        }
        if (picking) postInvalidateDelayed(100); else postInvalidateOnAnimation();
    }

    private void drawWaiting(float w, long now) {
        int muted = 0xFFA9B2B8;
        boolean connected = live.alive(now);
        text("GT7 DASHBOARD", w / 2, 110, 40, CENTER, 0xFFFFFFFF);
        text(connected ? Lang.t("Povezano s PS5", "Connected to PS5") : Lang.t("Iščem PS5", "Searching for PS5"), w / 2, 205, 26, CENTER, connected ? 0xFF00D76E : 0xFFFFCD00);
        text(connected ? Lang.t("Zapelji na progo", "Drive onto the track") : Lang.t("Zaženi Gran Turismo 7 na istem omrežju", "Start Gran Turismo 7 on the same network"), w / 2, 252, 20, CENTER, 0xFFFFFFFF);
        int step = (int) (now / 200 % 10);
        for (int i = 0; i < 10; i++)
            rect(w / 2 - 150 + i * 30, 292, 26, 12, 0, connected || i <= step ? 0xFF00D76E : 0xFF1C1F21);
        Link l = link;
        String info = l == null ? "" : l.problem == Link.NO_NETWORK ? Lang.t("Omrežje ni na voljo, poskušam znova", "Network unavailable, retrying")
            : l.problem == Link.NO_WIFI ? Lang.t("Telefon ni povezan na Wi-Fi", "Phone is not connected to Wi-Fi")
            : connected ? "PS5: " + l.consoleIp : l.localIp.length() > 0 ? Lang.t("Telefon: ", "Phone: ") + l.localIp : "";
        text(info, w / 2, 350, 18, CENTER, muted);
        text(Lang.t("Tapni za izbiro dashboarda, nastavitve in demo", "Tap to choose a dashboard, settings and demo"), w / 2, 405, 18, CENTER, muted);
        text("v" + version, 24, 456, 15, LEFT, muted);
        text("github.com/Tamazawa/ESP32-GT7-Dashboard", w - 24, 456, 15, RIGHT, muted);
    }

    @Override public void rect(float x, float y, float w, float h, float radius, int color) {
        paint.setColor(color);
        if (radius == 0) { canvas.drawRect(x, y, x + w, y + h, paint); return; }
        box.set(x, y, x + w, y + h);
        canvas.drawRoundRect(box, radius, radius, paint);
    }

    @Override public void frame(float x, float y, float w, float h, float radius, float stroke, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        rect(x, y, w, h, radius, color);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override public void poly(float[] p, int color) {
        path.rewind();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        path.close();
        paint.setColor(color);
        canvas.drawPath(path, paint);
    }

    @Override public void disc(float x, float y, float radius, int color) {
        paint.setColor(color);
        canvas.drawCircle(x, y, radius, paint);
    }

    @Override public void ring(float x, float y, float radius, float stroke, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        disc(x, y, radius, color);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override public void push(float x, float y, float scale) {
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(scale, scale);
    }

    @Override public void pop() { canvas.restore(); }

    @Override public void text(String text, float x, float y, float capHeight, int align, int color) {
        paint.setColor(color);
        paint.setTextSize(capHeight / CAP_HEIGHT);
        paint.setTextAlign(align == LEFT ? Paint.Align.LEFT : align == CENTER ? Paint.Align.CENTER : Paint.Align.RIGHT);
        canvas.drawText(text, x, y + capHeight / 2, paint);
    }
}
