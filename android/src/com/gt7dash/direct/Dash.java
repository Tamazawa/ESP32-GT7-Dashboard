package com.gt7dash.direct;

/** Shift alert, theme selection and the WIDE dashboard. Height is always 480 units; width follows the screen shape. */
final class Dash {
    static final int WHITE = 0xFFFFFFFF, BLACK = 0xFF000000, RED = 0xFFEB0000;
    static final String[] THEMES = {"WIDE", "GT3", "CLASSIC", "RETRO", "RADAR", "MONO", "POCKET", "ENDURANCE", "HALO", "DELTA"};

    /** Shown themes by stable number. Retro (3) and Pocket (6) were removed in 2.1.3. */
    static final int[] ORDER = {0, 1, 2, 4, 5, 7, 8, 9};

    static int place(int theme) {
        for (int i = 0; i < ORDER.length; i++) if (ORDER[i] == theme) return i;
        return -1;
    }
    private static final int HYSTERESIS = 2;
    // Just under 3 flashes per second: faster full-screen red flashing can trigger seizures.
    private static final long FLASH_HALF_MS = 170;

    int theme;
    boolean flashEnabled = true;
    private boolean alert;
    private long alertStart;

    /** Colour for the whole screen, including areas beside a camera cut-out. */
    int background(Telemetry s, long now) {
        boolean power = s.throttle > 20;
        int threshold = s.redline - (alert ? HYSTERESIS : 0);
        boolean active = flashEnabled && power && (s.revLimit || !s.exact && s.rpmValid && s.rpmPercent >= threshold);
        if (active && !alert) alertStart = now;
        alert = active;
        return active && (now - alertStart) / FLASH_HALF_MS % 2 == 0 ? RED : BLACK;
    }

    void draw(Surface2D g, float w, Telemetry s, int background) { drawTheme(theme, g, w, s, background == RED); }

    static void drawTheme(int theme, Surface2D g, float w, Telemetry s, boolean red) {
        switch (theme) {
            case 1: Themes.gt3(g, w, s, red); break;
            case 2: Themes.classic(g, w, s, red); break;
            case 4: Themes.radar(g, w, s, red); break;
            case 5: Themes.mono(g, w, s, red); break;
            case 7: Themes.endurance(g, w, s, red); break;
            case 8: Extra.halo(g, w, s, red); break;
            case 9: Extra.delta(g, w, s, red); break;
            default: wide(g, w, s, red);
        }
    }

    private static void wide(Surface2D g, float w, Telemetry s, boolean red) {
        int muted = red ? WHITE : 0xFF969EA3, line = red ? WHITE : 0xFF34393C;
        float k = w / 800f, left = 270 * k, right = 530 * k, mid = w / 2;

        int zones = 25;
        float pitch = w / zones;
        int active = Math.round(s.rpmPercent * zones / 100f);
        int limit = s.rpmValid ? Math.max(1, s.redline * zones / 100) : 22;
        for (int i = 0; i < zones; i++) {
            int c = i >= limit ? 0xFFFF282D : i >= limit * 2 / 3 ? 0xFFFFCD00 : 0xFF00D76E;
            g.rect(i * pitch + 2, 10, pitch - 4, 44, 0, i < active ? c : mix(c, BLACK, .84f));
        }

        g.rect(left, 70, 1, 314, 0, line);
        g.rect(right, 70, 1, 314, 0, line);
        g.rect(0, 390, w, 1, 0, line);
        for (int i = 1; i < 5; i++) g.rect(i * w / 5, 390, 1, 90, 0, line);

        // Left column, 242 units wide and centred in its space
        float x = left / 2 - 121;
        label(g, "TYRE TEMP", x, 78, muted);
        for (int i = 0; i < 4; i++) {
            float t = s.tyre[i], ty = i < 2 ? 98 : 186;
            boolean ok = t > 0;
            g.rect(x + (i % 2 == 0 ? 86 : 124), ty, 32, 76, 7, ok ? tyreColor(t) : 0xFF2C2F30);
            g.text(ok ? String.valueOf(Math.round(t)) : "--", x + (i % 2 == 0 ? 40 : 202), ty + 38, 35,
                Surface2D.CENTER, ok || red ? WHITE : 0xFF5A5E5F);
        }
        pedal(g, "THR", x, 288, s.throttle, s.throttleOut, 0xFF00D76E, muted);
        pedal(g, "BRK", x, 340, s.brake, s.brakeOut, 0xFFFF3C3C, muted);

        g.text(s.gear, mid, 170, 192, Surface2D.CENTER, WHITE);
        g.text(String.valueOf(s.speed), mid, 314, 77, Surface2D.CENTER, WHITE);
        g.text("KM/H", mid, 373, 17, Surface2D.CENTER, muted);

        float rx = right + 16, re = w - 14;
        int deltaColor = red ? WHITE : !s.liveValid || s.liveMs == 0 ? WHITE : s.liveMs < 0 ? 0xFF00D76E : 0xFFFF3C3C;
        time(g, "CURRENT", s.current, rx, re, 78, WHITE, muted);
        time(g, "LAST", s.last, rx, re, 158, WHITE, muted);
        time(g, "BEST", s.best, rx, re, 238, red ? WHITE : 0xFFCD82FF, muted);
        time(g, "DELTA", s.delta, rx, re, 318, deltaColor, muted);

        int fuelColor = red ? WHITE : !s.fuelValid ? muted : s.fuelPercent <= 10 ? 0xFFFF3C3C
            : s.fuelPercent <= 25 ? 0xFFFF9600 : WHITE;
        cell(g, s.ev ? "ENERGY KWH" : "FUEL %", s.fuel, 0, w, fuelColor, muted);
        cell(g, "LAPS LEFT", s.lapsLeft, 1, w, WHITE, muted);
        cell(g, "LAP", s.lap, 2, w, WHITE, muted);
        cell(g, "GRID POS", s.grid, 3, w, WHITE, muted);
        float ax = w * .9f;
        aid(g, "ABS", ax - 70, s.abs, 0xFFFFCD00);
        aid(g, "TCS", ax + 4, s.tcs, 0xFF3CAAFF);
    }

    private static void label(Surface2D g, String t, float x, float y, int c) { g.text(t, x, y, 17, Surface2D.LEFT, c); }

    private static void time(Surface2D g, String name, String value, float x, float end, float y, int c, int muted) {
        label(g, name, x, y, muted);
        g.text(value, end, y + 38, 35, Surface2D.RIGHT, c);
    }

    private static void cell(Surface2D g, String name, String value, int i, float w, int c, int muted) {
        label(g, name, i * w / 5 + 12, 407, muted);
        g.text(value, (i + .5f) * w / 5, 447, 35, Surface2D.CENTER, c);
    }

    private static void pedal(Surface2D g, String name, float x, float y, int in, int out, int c, int muted) {
        label(g, name, x, y + 16, muted);
        float bx = x + 52, bw = 190;
        g.rect(bx, y, bw, 32, 0, 0xFF1C1F21);
        g.rect(bx, y, bw * in / 100, 32, 0, mix(c, BLACK, .59f));
        g.rect(bx, y, bw * out / 100, 32, 0, c);
    }

    private static void aid(Surface2D g, String t, float x, boolean on, int c) {
        g.rect(x, 404, 66, 62, 0, on ? c : 0xFF1C1F21);
        g.text(t, x + 33, 435, 24, Surface2D.CENTER, on ? BLACK : 0xFF969EA3);
    }

    static int mix(int a, int b, float t) {
        int out = 0xFF;
        for (int s = 16; s >= 0; s -= 8)
            out = out << 8 | Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t);
        return out;
    }

    static int tyreColor(float t) {
        if (t <= 50) return 0xFF001478;
        if (t < 65) return mix(0xFF001478, 0xFF00C8FF, (t - 50) / 15);
        if (t < 85) return mix(0xFF00C8FF, 0xFF00DC3C, (t - 65) / 20);
        if (t < 92.5f) return mix(0xFF00DC3C, 0xFFFFDC00, (t - 85) / 7.5f);
        if (t < 100) return mix(0xFFFFDC00, 0xFFFF0000, (t - 92.5f) / 7.5f);
        return 0xFFFF0000;
    }
}
