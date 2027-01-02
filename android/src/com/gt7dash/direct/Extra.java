package com.gt7dash.direct;

/** HALO and DELTA, the two themes added in 2.1.1. */
final class Extra {
    private static final int L = Surface2D.LEFT, C = Surface2D.CENTER, R = Surface2D.RIGHT;
    private static final int WHITE = Dash.WHITE, BLACK = Dash.BLACK;
    private Extra() { }

    private static int ink(boolean red, int c) { return red ? WHITE : c; }
    private static float limit(Telemetry s) { return (s.rpmValid ? s.redline : 90) / 100f; }

    private static void tyres(Surface2D g, Telemetry s, float x, float y, float bw, float bh, float gap, boolean red) {
        for (int i = 0; i < 4; i++) {
            float bx = x + (i % 2) * (bw + gap), by = y + i / 2 * (bh + gap);
            g.rect(bx, by, bw, bh, 6, s.tyre[i] > 0 ? Dash.tyreColor(s.tyre[i]) : 0xFF3A3F44);
            g.text(s.tyre[i] > 0 ? "" + Math.round(s.tyre[i]) : "--", bx + bw / 2, by + bh / 2, Math.min(18, bh * .5f), C, BLACK);
        }
    }

    static void halo(Surface2D g, float w, Telemetry s, boolean red) {
        float mid = w / 2, t = 26, m = 6, half = mid - m - t / 2, high = 480 - 2 * m - t, all = half * 2 + high;
        int n = 36, on = haloSegments(s, n), muted = ink(red, 0xFF87929B);
        // both sides climb from the bottom centre and meet at the top on the rev limit
        for (int i = 0; i < n; i++) {
            float a = (i + .08f) * all / n, b = (i + .9f) * all / n;
            boolean hot = i >= n * 7 / 8, near = i >= n * 5 / 8;
            int c = i >= on ? red ? 0xFFB40000 : 0xFF171B1F : red ? WHITE : hot ? 0xFFFF2A2A : near ? 0xFFFFB800 : 0xFF19D3A2;
            for (int side = -1; side <= 1; side += 2) span(g, mid, side, a, b, half, high, t, m, c);
        }
        g.text("" + s.rpm / 10 * 10, mid, 53, 24, C, WHITE);
        g.text(s.gear, mid, 182, 190, C, WHITE);
        slider(g, "BRK", mid - 134, s.brake, s.brakeOut, ink(red, 0xFFFF5050), muted, red);
        slider(g, "THR", mid + 98, s.throttle, s.throttleOut, ink(red, 0xFF00D76E), muted, red);
        g.text("" + s.speed, mid, 340, 66, C, WHITE);
        g.text("KM/H", mid, 394, 14, C, muted);
        float x = 58, e = w - 58;
        g.text("CURRENT", x, 74, 14, L, muted); g.text(s.current, x, 106, 29, L, WHITE);
        g.text("LAST", x, 158, 14, L, muted); g.text(s.last, x, 190, 29, L, WHITE);
        g.text("BEST", x, 242, 14, L, muted); g.text(s.best, x, 274, 29, L, ink(red, 0xFFC79BFF));
        g.text("DELTA", x, 334, 14, L, muted); g.text(s.liveValid ? LiveDelta.text(s.liveMs) : "--", x, 376, 40, L,
            ink(red, !s.liveValid || s.liveMs == 0 ? WHITE : s.liveMs < 0 ? 0xFF19D3A2 : 0xFFFF5050));
        g.text("LAP", e, 74, 14, R, muted); g.text(s.lap, e, 106, 29, R, WHITE);
        g.text("POS", e - 110, 74, 14, R, muted); g.text(s.grid, e - 110, 106, 29, R, WHITE);
        g.text(s.ev ? "ENERGY" : "FUEL", e, 158, 14, R, muted); g.text(s.fuel + (s.ev ? "" : "%"), e, 190, 29, R, WHITE);
        g.text("LEFT", e - 110, 158, 14, R, muted); g.text(s.lapsLeft, e - 110, 190, 29, R, WHITE);
        tyres(g, s, e - 158, 232, 75, 48, 8, red);
        for (int i = 0; i < 2; i++) {
            boolean active = i == 0 ? s.abs : s.tcs; float bx = e - 158 + i * 83;
            g.rect(bx, 360, 75, 34, 6, active ? i == 0 ? 0xFFFFB800 : 0xFF3CAAFF : red ? 0xFFB40000 : 0xFF171B1F);
            g.text(i == 0 ? "ABS" : "TCS", bx + 37.5f, 377, 15, C, active ? BLACK : muted);
        }
    }
    /** Most segments cover the upper third of the rev range, where a car is driven. Full at the shift alert. */
    static int haloSegments(Telemetry s, int n) {
        int low = n / 8;
        float limit = Math.max(20, s.rpmValid ? s.redline : 90), start = limit * .65f, rpm = Math.min(s.rpmPercent, limit);
        return rpm <= start ? (int) (rpm * low / start) : low + Math.round((rpm - start) * (n - low) / (limit - start));
    }
    /** Bright: applied after ABS or TCS. Darker: the rest of the driver's pedal travel. */
    private static void slider(Surface2D g, String name, float x, int in, int out, int c, int muted, boolean red) {
        float top = 72, h = 206, wide = 36, bottom = top + h;
        out = Math.min(in, out);
        g.text(name, x + wide / 2, 54, 14, C, muted);
        g.rect(x, top, wide, h, 0, red ? 0xFF960000 : 0xFF24282C);
        if (in > 0) g.rect(x, bottom - h * in / 100, wide, h * in / 100, 0, Dash.mix(c, BLACK, .59f));
        if (out > 0) g.rect(x, bottom - h * out / 100, wide, h * out / 100, 0, c);
        g.text(in + "%", x + wide / 2, 296, 19, C, WHITE);
    }
    private static void span(Surface2D g, float mid, int side, float a, float b, float half, float high, float t, float m, int c) {
        float[] cut = {0, half, half + high, half * 2 + high};
        for (int k = 0; k < 3; k++) {
            float p = Math.max(a, cut[k]), q = Math.min(b, cut[k + 1]);
            if (q <= p) continue;
            float e0 = p == cut[k] && k > 0 ? t / 2 : 0, e1 = q == cut[k + 1] && k < 2 ? t / 2 : 0;
            if (k == 1) {
                float x = mid + side * half - t / 2, bottom = 480 - m - t / 2;
                g.rect(x, bottom - (q - half) - e1, t, q - p + e0 + e1, 0, c);
            } else {
                float y = k == 0 ? 480 - m - t : m, d0 = k == 0 ? p : half - (p - cut[2]) + e0, d1 = k == 0 ? q + e1 : half - (q - cut[2]);
                float x0 = mid + side * d0, x1 = mid + side * d1;
                g.rect(Math.min(x0, x1), y, Math.abs(x1 - x0), t, 0, c);
            }
        }
    }


    static void delta(Surface2D g, float w, Telemetry s, boolean red) {
        float mid = w / 2;
        int muted = ink(red, 0xFF96A0A8), n = 32, on = Math.round(s.rpmPercent * n / 100f);
        for (int i = 0; i < n; i++) {
            float k = (i + 1f) / n;
            int c = i >= on ? red ? 0xFFB40000 : 0xFF1A1E22 : red ? WHITE
                : k > limit(s) ? 0xFFFF2A2A : k > limit(s) - .17f ? 0xFFFFB800 : 0xFF19D3A2;
            g.rect(i * w / n + 2, 8, w / n - 4, 24, 0, c);
        }
        // Within 0.03 s counts as even.
        int ms = s.liveValid ? s.liveMs : 0, tone = ms <= -30 ? -1 : ms >= 30 ? 1 : 0;
        if (!red) g.rect(0, 40, w, 300, 0, tone < 0 ? 0xFF004830 : tone > 0 ? 0xFF5C0E16 : 0xFF1A1E22);
        g.text(!s.liveValid ? "FINISH A FULL LAP FIRST" : tone < 0 ? "FASTER THAN BEST LAP"
            : tone > 0 ? "SLOWER THAN BEST LAP" : "EVEN WITH BEST LAP", mid, 66, 25, C, WHITE);
        g.text(s.liveValid ? LiveDelta.text(ms) : "-.--", mid, 190, 186, C, WHITE);

        float half = mid - 26, len = half * Math.min(1, Math.abs(ms) / 1000f);
        g.rect(mid - half, 302, half * 2, 22, 0, red ? 0xFF960000 : tone < 0 ? 0xFF002418 : tone > 0 ? 0xFF2E060A : 0xFF0C0E10);
        if (len > 0) g.rect(ms < 0 ? mid - len : mid, 302, len, 22, 0, red ? WHITE : tone < 0 ? 0xFF19D3A2 : tone > 0 ? 0xFFFF5050 : muted);
        g.rect(mid - 2, 296, 4, 34, 0, WHITE);

        g.text("CURRENT", 26, 358, 14, L, muted);
        g.text(s.current, 26, 387, 31, L, WHITE);
        g.text("BEST", 26, 424, 14, L, muted);
        g.text(s.best, 26, 453, 31, L, ink(red, 0xFFCD96FF));
        g.text(s.gear, mid, 410, 96, C, WHITE);
        g.text("" + s.speed, w - 26, 398, 72, R, WHITE);
        g.text("KM/H", w - 26, 458, 15, R, muted);
    }
}
