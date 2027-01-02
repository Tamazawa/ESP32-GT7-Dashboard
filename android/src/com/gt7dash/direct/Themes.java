package com.gt7dash.direct;

/** Five themes of the original project, redrawn as vectors for sharp phone screens. */
final class Themes {
    private static final int L = Surface2D.LEFT, C = Surface2D.CENTER, R = Surface2D.RIGHT;
    private static final int WHITE = Dash.WHITE, BLACK = Dash.BLACK;

    private Themes() { }

    // ---- shared helpers -----------------------------------------------------
    private static String num(float t) { return t > 0 ? String.valueOf(Math.round(t)) : "--"; }
    private static int ink(boolean red, int color) { return red ? WHITE : color; }
    private static int deltaColor(Telemetry s, int minus, int plus, int zero) {
        return !s.liveValid || s.liveMs == 0 ? zero : s.liveMs < 0 ? minus : plus;
    }
    private static int tyre(float t, int none) { return t > 0 ? Dash.tyreColor(t) : none; }
    private static int limit(Telemetry s, int count) {
        return Math.max(1, Math.min(count, (s.rpmValid ? s.redline : 90) * count / 100));
    }
    private static int lit(Telemetry s, int count) { return Math.round(s.rpmPercent * count / 100f); }
    private static void triangle(Surface2D g, float x, float y, float size, boolean down, int c) {
        float d = down ? -size : size;
        g.poly(new float[] {x, y, x - size * .6f, y + d, x + size * .6f, y + d}, c);
    }
    private static int spectrum(float t) {
        int[] c = {0xFF006EFF, 0xFF00D2FF, 0xFF23C85A, 0xFFB4E628, 0xFFFFD700, 0xFFFF8C00, 0xFFFF2828};
        float p = Math.max(0, Math.min(.9999f, t)) * (c.length - 1);
        return Dash.mix(c[(int) p], c[(int) p + 1], p - (int) p);
    }
    private static void arc(Surface2D g, float cx, float cy, float r0, float r1, double a0, double a1, int c) {
        float[] p = new float[16];
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(a0 + (a1 - a0) * i / 3);
            p[i * 2] = cx + r1 * (float) Math.cos(a);
            p[i * 2 + 1] = cy - r1 * (float) Math.sin(a);
            p[14 - i * 2] = cx + r0 * (float) Math.cos(a);
            p[15 - i * 2] = cy - r0 * (float) Math.sin(a);
        }
        g.poly(p, c);
    }

    /** Seven-segment digits, centred on x and y. */
    private static void seven(Surface2D g, String text, float x, float y, float h, int c) {
        float w = h * .5f, step = h * .66f, t = h * .11f, gap = t * .18f;
        x -= (text.length() * step - (step - w)) / 2;
        for (int i = 0; i < text.length(); i++, x += step) {
            char ch = text.charAt(i);
            int[] map = {0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F};
            int bits = ch >= '0' && ch <= '9' ? map[ch - '0'] : ch == 'N' ? 0x54 : ch == 'R' ? 0x50 : 0x40;
            float top = y - h / 2 + t / 2, mid = y, low = y + h / 2 - t / 2, a = x + t / 2, b = x + w - t / 2;
            if ((bits & 1) != 0) bar(g, a, top, b, top, t, gap, c);
            if ((bits & 2) != 0) bar(g, b, top, b, mid, t, gap, c);
            if ((bits & 4) != 0) bar(g, b, mid, b, low, t, gap, c);
            if ((bits & 8) != 0) bar(g, a, low, b, low, t, gap, c);
            if ((bits & 16) != 0) bar(g, a, mid, a, low, t, gap, c);
            if ((bits & 32) != 0) bar(g, a, top, a, mid, t, gap, c);
            if ((bits & 64) != 0) bar(g, a, mid, b, mid, t, gap, c);
        }
    }
    private static void bar(Surface2D g, float x0, float y0, float x1, float y1, float t, float gap, int c) {
        float k = t / 2;
        if (y0 == y1) g.poly(new float[] {x0 + gap, y0, x0 + gap + k, y0 - k, x1 - gap - k, y0 - k,
            x1 - gap, y0, x1 - gap - k, y0 + k, x0 + gap + k, y0 + k}, c);
        else g.poly(new float[] {x0, y0 + gap, x0 + k, y0 + gap + k, x0 + k, y1 - gap - k,
            x0, y1 - gap, x0 - k, y1 - gap - k, x0 - k, y0 + gap + k}, c);
    }

    private static void meter(Surface2D g, float x, float y, float w, float h, int in, int out, int dim, int c, int edge) {
        g.frame(x, y, w, h, 0, 1.5f, edge);
        g.rect(x + 2, y + 2, (w - 4) * in / 100, h - 4, 0, dim);
        g.rect(x + 2, y + 2, (w - 4) * out / 100, h - 4, 0, c);
    }
    private static void pump(Surface2D g, float x, float y, float h, int c, int hole) {
        g.rect(x, y - h / 2, h * .55f, h, h * .07f, c);
        g.rect(x + h * .1f, y - h * .38f, h * .35f, h * .28f, 0, hole);
        g.rect(x + h * .55f, y - h * .1f, h * .14f, h * .09f, 0, c);
        g.rect(x + h * .62f, y - h * .1f, h * .08f, h * .5f, 0, c);
        g.rect(x + h * .62f, y + h * .34f, h * .22f, h * .08f, 0, c);
        g.rect(x + h * .77f, y - h * .3f, h * .08f, h * .7f, 0, c);
    }

    // ---- GT3 ----------------------------------------------------------------
    static void gt3(Surface2D g, float w, Telemetry s, boolean red) {
        int line = ink(red, 0xFF555A60), label = ink(red, 0xFFA5A8B0), off = red ? 0xFF5A0A0A : 0xFF2C3438;
        float mid = w / 2, side = mid - 126;
        int count = 36, on = lit(s, count), mark = limit(s, count);
        float pitch = (w - 40) / count;
        for (int i = 0; i < count; i++) {
            float x = 20 + i * pitch, k = (x + pitch / 2 - mid) / (w / 2 - 20), y = 28 + 22 * k * k;
            g.rect(x + 1.5f, y, pitch - 3, 36, 2, i < on ? spectrum(i / (float) count) : off);
            if (i == mark) {
                g.rect(x - 1, y - 10, 2.5f, 48, 0, ink(red, 0xFFFFD25A));
                triangle(g, x, y - 6, 12, true, ink(red, 0xFFFFD25A));
            }
        }
        g.text(s.rpm + " RPM", mid, 82, 14, C, label);

        g.frame(3, 100, side - 3, 284, 7, 1.5f, line);
        g.text("SPEED", 14, 120, 18, L, label);
        g.text(String.valueOf(s.speed), side / 2, 178, 64, C, WHITE);
        g.text("KM/H", side - 14, 238, 14, R, label);
        g.rect(12, 254, side - 21, 1.5f, 0, line);
        g.text("DELTA", 14, 276, 18, L, label);
        g.text(s.delta, side / 2, 334, 46, C, red ? WHITE : deltaColor(s, 0xFF00F03C, 0xFFFF4646, WHITE));

        float rx = w - side;
        g.frame(rx, 100, side - 3, 284, 7, 1.5f, line);
        String[] names = {"BEST", "LAST", "CURRENT"}, values = {s.best, s.last, s.current};
        for (int i = 0; i < 3; i++) {
            if (i > 0) g.rect(rx + 9, 100 + i * 94.7f, side - 21, 1.5f, 0, line);
            g.text(names[i], rx + 11, 120 + i * 94.7f, 18, L, label);
            g.text(values[i], rx + (side - 3) / 2, 162 + i * 94.7f, 32, C, WHITE);
        }

        for (int i = 0; i < 9; i++) {
            double a = -43 + i * 9.8;
            int c = ink(red, i < 2 || i > 6 ? 0xFF6A6E74 : 0xFFD8DAE4);
            arc(g, mid, 212, 103, 109, a, a + 7.5, c);
            arc(g, mid, 212, 103, 109, 180 - a - 7.5, 180 - a, c);
        }
        g.text(s.gear, mid, 212, 138, C, WHITE);
        for (int i = 0; i < 4; i++)
            g.rect(mid - 70 + i % 2 * 71, 328 + i / 2 * 26, 69, 24, 4, tyre(s.tyre[i], off));
        int[] pedal = {s.brake, s.throttle}, out = {s.brakeOut, s.throttleOut};
        for (int i = 0; i < 2; i++) {
            float x = mid + (i == 0 ? -106 : 84);
            g.frame(x, 328, 22, 50, 3, 1.5f, line);
            g.rect(x + 2, 376 - 46f * pedal[i] / 100, 18, 46f * pedal[i] / 100, 0, 0xFFC03C46);
            g.rect(x + 2, 376 - 46f * out[i] / 100, 18, 46f * out[i] / 100, 0, 0xFFE1E1F0);
        }

        g.frame(3, 390, w - 6, 86, 7, 1.5f, line);
        String[] n = {s.ev ? "ENERGY" : "FUEL", "LEFT", "LAP", "POS", "ABS", "TCS"}, v = {s.fuel, s.lapsLeft, s.lap, s.grid};
        for (int i = 0; i < 6; i++) {
            float x = (i + .5f) * w / 6;
            if (i > 0) g.rect(i * w / 6, 396, 1.5f, 74, 0, line);
            g.text(n[i], x, 410, 17, C, label);
            if (i < 4) g.text(v[i], x, 447, 30, C, red ? WHITE : i == 3 ? 0xFFB46EFF : i == 0 && s.fuelValid && s.fuelPercent <= 10 ? 0xFFFF4646 : WHITE);
            else {
                int c = i == 4 ? 0xFF5AF01E : 0xFF28AAFF;
                g.ring(x, 446, 14, 2.5f, ink(red, c));
                if (i == 4 ? s.abs : s.tcs) g.disc(x, 446, 9, ink(red, c));
            }
        }
    }

    // ---- Classic ------------------------------------------------------------
    private static void box(Surface2D g, float x, float y, float w, float h, String name, String value, float cap, int c) {
        g.frame(x + 2, y + 2, w - 4, h - 4, 7, 2, c);
        g.text(name, x + 11, y + 20, 16, L, c);
        g.text(value, x + w / 2, y + h * .65f, cap, C, c);
    }
    static void classic(Surface2D g, float w, Telemetry s, boolean red) {
        float u = w / 640;
        int count = 30, on = lit(s, count), mark = limit(s, count);
        float pitch = (w - 8) / count;
        for (int i = 0; i < on; i++)
            g.rect(5 + i * pitch, 5, pitch - 3, 36, 0, i >= mark ? 0xFFFF1E1E : i >= mark - 3 ? 0xFFFFA000 : 0xFF00FF00);
        g.frame(1, 1, w - 2, 44, 0, 2, WHITE);
        float mx = 5 + mark * pitch;
        g.rect(mx - 1, 2, 2.5f, 60, 0, ink(red, 0xFFFF2D2D));
        triangle(g, mx, 46, 20, false, ink(red, 0xFFFF2D2D));

        box(g, 0, 95, 256 * u, 95, "BEST LAP", s.best, 34, WHITE);
        box(g, 0, 191, 256 * u, 95, "LAST LAP", s.last, 34, WHITE);
        box(g, 0, 287, 256 * u, 95, "CURRENT LAP", s.current, 34, WHITE);
        g.text(s.gear, 320 * u, 166, 118, C, red ? WHITE : 0xFFFFFF00);
        for (int i = 0; i < 4; i++)
            g.rect(259 * u + i % 2 * 64 * u, 243 + i / 2 * 20, 58 * u, 17, 5, tyre(s.tyre[i], 0xFF3C3C3C));

        int dc = red ? WHITE : deltaColor(s, 0xFF00FF00, 0xFFFF3C3C, WHITE);
        g.frame(386 * u + 2, 97, 254 * u - 4, 91, 7, 2, dc);
        g.text("DELTA", w - 12, 115, 16, R, dc);
        g.text(s.delta, w - 12, 156, 36, R, dc);
        meter(g, 387 * u, 194, 251 * u, 40, s.throttle, s.throttleOut, 0xFFFFFFA0, 0xFFFFF000, ink(red, 0xFF808080));
        meter(g, 387 * u, 241, 251 * u, 40, s.brake, s.brakeOut, 0xFF6EAAFF, 0xFF0A14FF, ink(red, 0xFF808080));

        int cyan = ink(red, 0xFF00FFFF), pink = ink(red, 0xFFFF28FF);
        box(g, 256 * u, 287, 128 * u, 95, "SPEED", String.valueOf(s.speed), 36, WHITE);
        box(g, 384 * u, 287, 128 * u, 95, "REM", s.lapsLeft, 36, cyan);
        box(g, 512 * u, 287, 128 * u, 95, "POS", s.grid, 36, cyan);
        for (int i = 0; i < 2; i++) {
            float x = i * 128 * u;
            g.frame(x + 2, 385, 128 * u - 4, 91, 7, 2, ink(red, 0xFF808080));
            g.text(i == 0 ? "ABS" : "TCS", x + 64 * u, 406, 18, C, WHITE);
            g.disc(x + 64 * u, 446, 17, (i == 0 ? s.abs : s.tcs) ? red ? WHITE : 0xFFFF0A0A : 0xFF808080);
        }
        box(g, 256 * u, 383, 128 * u, 95, s.ev ? "ENERGY" : "FUEL", s.fuel, 36, pink);
        box(g, 384 * u, 383, 128 * u, 95, "LAP", s.lap, 34, cyan);
        box(g, 512 * u, 383, 128 * u, 95, "RPM", String.valueOf(s.rpm), 34, cyan);
    }

    // ---- Retro (paper; dark ink stays dark on red) ----------------------------
    static void radar(Surface2D g, float w, Telemetry s, boolean red) {
        int line = ink(red, 0xFF3C4146), label = ink(red, 0xFFB4B9BE), off = red ? 0xFF5A0A0A : 0xFF2D3034;
        float mid = w / 2, cy = 210, side = mid - 192;
        int count = 44, on = lit(s, count), mark = limit(s, count);
        double from = 215, sweep = 250;
        for (int i = 0; i < 50; i++) arc(g, mid, cy, 181, 183, from + 5 - (sweep + 10) * i / 50, from + 5 - (sweep + 10) * (i + 1) / 50, line);
        for (int i = 0; i < count; i++) {
            double a = from - sweep * i / count;
            float t = i / (float) count;
            int c = t < .4f ? Dash.mix(0xFF50D22D, 0xFFB4E628, t / .4f) : t < .65f ? Dash.mix(0xFFB4E628, 0xFFFFDC1E, (t - .4f) / .25f)
                : Dash.mix(0xFFFFDC1E, 0xFFFF3C14, (t - .65f) / .35f);
            arc(g, mid, cy, 142, 174, a, a - sweep / count * .74, i < on ? c : off);
        }
        double ma = from - sweep * mark / count;
        arc(g, mid, cy, 128, 180, ma + .7, ma - .7, ink(red, 0xFFFF5028));
        for (int i = 0; i <= 8; i++) {
            double a = from - sweep * i / 8;
            arc(g, mid, cy, i % 2 == 0 ? 120 : 128, 136, a + .4, a - .4, ink(red, 0xFFE0E0E0));
        }
        g.text("GEAR", mid, 112, 15, C, label);
        seven(g, s.gear, mid, 176, 84, WHITE);
        seven(g, String.valueOf(s.speed), mid, 274, 66, WHITE);
        g.text("KM/H", mid, 328, 14, C, label);
        g.text("RPM", mid, 354, 14, C, label);
        g.text(String.valueOf(s.rpm), mid, 381, 21, C, ink(red, 0xFFFF7828));

        String[] n = {"LAP", "POS", "BEST", "LAST"}, v = {s.lap, s.grid, s.best, s.last};
        String[] n2 = {s.ev ? "ENERGY" : "FUEL", "REM", "CURRENT", "PEDALS"}, v2 = {s.fuel, s.lapsLeft, s.current, ""};
        float rx = w - 5 - side;
        g.frame(5, 30, side, 366, 6, 1.5f, line);
        g.frame(rx, 30, side, 366, 6, 1.5f, line);
        for (int i = 0; i < 4; i++) {
            float y = 30 + i * 91.5f;
            if (i > 0) { g.rect(5, y, side, 1.5f, 0, line); g.rect(rx, y, side, 1.5f, 0, line); }
            g.text(n[i], 15, y + 20, 15, L, label);
            g.text(v[i], 15, y + 57, i < 2 ? 28 : Math.min(28, side / 5.2f), L, WHITE);
            g.text(n2[i], rx + 10, y + 20, 15, L, label);
            g.text(v2[i], w - 15, y + 57, i < 2 ? 28 : Math.min(28, side / 5.2f), R, WHITE);
        }
        g.text("B", rx + 12, 352, 14, L, label);
        g.text("T", rx + 12, 378, 14, L, label);
        meter(g, rx + 30, 345, side - 40, 14, s.brake, s.brakeOut, 0xFF787D87, 0xFFC8CDDC, ink(red, 0xFFA0A5AA));
        meter(g, rx + 30, 371, side - 40, 14, s.throttle, s.throttleOut, 0xFF787D87, 0xFFC8CDDC, ink(red, 0xFFA0A5AA));

        g.frame(5, 404, w - 10, 72, 6, 1.5f, line);
        float a = w * .32f, b = w * .68f;
        g.rect(a, 405, 1.5f, 70, 0, line);
        g.rect(b, 405, 1.5f, 70, 0, line);
        for (int i = 0; i < 2; i++) {
            float x = a * (i == 0 ? .28f : .72f);
            boolean active = i == 0 ? s.abs : s.tcs;
            g.text(i == 0 ? "ABS" : "TCS", x, 422, 15, C, label);
            if (active) g.disc(x, 453, 12, ink(red, 0xFFFFDC1E)); else g.ring(x, 453, 10, 2, label);
        }
        g.text("DELTA", a + 14, 422, 15, L, label);
        g.text(s.delta, mid, 452, 26, C, red ? WHITE : deltaColor(s, 0xFF50E650, 0xFFFF5028, WHITE));
        g.text("TYRE TEMP", b + 14, 422, 15, L, label);
        for (int i = 0; i < 4; i++) {
            float x = b + (w - 5 - b) * (i + .5f) / 4;
            g.text(num(s.tyre[i]), x, 447, 18, C, WHITE);
            g.rect(x - 14, 463, 28, 5, 0, tyre(s.tyre[i], off));
        }
    }

    // ---- Mono ---------------------------------------------------------------
    static void mono(Surface2D g, float w, Telemetry s, boolean red) {
        float u = w / 640, a = 205 * u, b = 435 * u;
        int line = ink(red, 0xFF5A5F64), label = ink(red, 0xFFA5AAAF), pale = 0xFFEBE8E4, off = red ? 0xFF5A0A0A : 0xFF3C4147;
        int count = 32, on = lit(s, count), mark = limit(s, count);
        float pitch = (w - 40) / count;
        for (int i = 0; i < 5; i++) g.rect(20 + (w - 42) * i / 4, 10, 2, 12, 0, label);
        for (int i = 0; i < count; i++) g.rect(20 + i * pitch, 32, pitch - 4, 36, 0, i < on ? i >= mark ? WHITE : pale : off);
        triangle(g, 20 + mark * pitch, 72, 14, false, WHITE);
        g.rect(a, 94, 2, 280, 0, line);
        g.rect(b, 94, 2, 280, 0, line);
        String[] n = {"LAP", "BEST", "DELTA"}, v = {s.lap, s.best, s.delta};
        String[] n2 = {"POSITION", "CURRENT", "LAST"}, v2 = {s.grid, s.current, s.last};
        for (int i = 0; i < 3; i++) {
            float y = 94 + i * 94;
            if (i > 0) { g.rect(10, y, a - 22, 1.5f, 0, line); g.rect(b + 12, y, w - 22 - b, 1.5f, 0, line); }
            g.text(n[i], 12, y + 18, 15, L, label);
            g.text(v[i], a / 2, y + 58, 28, C, pale);
            g.text(n2[i], b + 14, y + 18, 15, L, label);
            g.text(v2[i], (b + w) / 2, y + 58, 28, C, pale);
        }
        seven(g, s.gear, 320 * u, 194, 142, pale);
        g.text(String.valueOf(s.speed), 320 * u, 312, 40, C, pale);
        g.text("KM/H", 320 * u, 354, 14, C, label);

        g.rect(0, 380, w, 1.5f, 0, line);
        for (int i = 0; i < 2; i++) {
            float x = (10 + i * 92) * u;
            g.text(i == 0 ? "ABS" : "TCS", x, 405, 16, L, label);
            if (i == 0 ? s.abs : s.tcs) g.rect(x + 48, 397, 26, 16, 4, WHITE); else g.frame(x + 48, 397, 26, 16, 4, 2, label);
        }
        pump(g, 222 * u, 405, 30, label, red ? Dash.RED : BLACK);
        int cells = 14, full = s.fuelValid ? Math.round(s.fuelPercent * cells / 100f) : 0;
        for (int i = 0; i < cells; i++) g.rect((264 + i * 10.5f) * u, 397, 8 * u, 16, 0, i < full ? pale : off);
        g.text((s.ev ? "ENERGY " : "FUEL ") + s.fuel, 438 * u, 405, 17, L, pale);
        g.text("REM " + s.lapsLeft, 546 * u, 405, 17, L, pale);
        g.rect(0, 430, w, 1.5f, 0, line);
        g.text("TYRE", 10, 456, 16, L, label);
        String[] t = {"FL ", "FR ", "RL ", "RR "};
        for (int i = 0; i < 4; i++) g.text(t[i] + num(s.tyre[i]), (82 + i * 68) * u, 456, 17, L, pale);
        g.text("B", 370 * u, 446, 13, C, label);
        g.text("T", 370 * u, 466, 13, C, label);
        meter(g, 385 * u, 439, 245 * u, 14, s.brake, s.brakeOut, 0xFF6E7378, pale, ink(red, 0xFFC8C8C8));
        meter(g, 385 * u, 459, 245 * u, 14, s.throttle, s.throttleOut, 0xFF6E7378, pale, ink(red, 0xFFC8C8C8));
    }

    // ---- Pocket -------------------------------------------------------------
    private static void titled(Surface2D g, float x, float y, float w, float h, String name, int c, int background) {
        g.frame(x, y, w, h, 7, 2.5f, c);
        float half = name.length() * 5 + 5;
        g.rect(x + w / 2 - half, y - 3, half * 2, 8, 0, background);
        g.text(name, x + w / 2, y + 2, 14, C, c);
    }
    static void endurance(Surface2D g, float w, Telemetry s, boolean red) {
        float u = w / 640;
        int back = red ? Dash.RED : BLACK, grey = ink(red, 0xFF5A5F62), label = ink(red, 0xFFB4B9BC);
        int cyan = ink(red, 0xFF1EB4FF), pink = ink(red, 0xFFE628E6), yellow = ink(red, 0xFFFFDC00), green = 0xFF00E273, hot = 0xFFFF2B32;
        int count = 16, on = lit(s, count), mark = limit(s, count);
        for (int i = 0; i < count; i++) {
            float x = w / 2 + (i - (count - 1) / 2f) * 28;
            int c = i >= mark ? hot : i >= mark * 2 / 5 ? 0xFFFFE100 : green;
            g.disc(x, 22, 11.5f, i < on ? c : Dash.mix(c, BLACK, .78f));
            if (i == mark) g.ring(x, 22, 13, 2, 0xFFFFF4B2);
        }
        titled(g, 8, 50, 82 * u, 62, "GRID", cyan, back);
        g.text(s.grid, 8 + 41 * u, 84, 29, C, WHITE);
        titled(g, 101 * u, 50, 82 * u, 62, "LAP", pink, back);
        int slash = s.lap.indexOf('/');
        g.text(slash < 0 ? s.lap : s.lap.substring(0, slash), 142 * u, 84, 29, C, WHITE);
        titled(g, 8, 126, 183 * u - 8, 164, "TYRES", WHITE, back);
        for (int i = 0; i < 4; i++) {
            float cx = 95 * u, y = 172 + i / 2 * 66, k = i % 2 == 0 ? -1 : 1;
            g.rect(cx + k * 18 - 11, y - 22, 22, 44, 8, tyre(s.tyre[i], 0xFF2C2F30));
            g.text(num(s.tyre[i]), cx + k * (34 + 20 * u), y, 21, C, WHITE);
        }
        for (int i = 0; i < 2; i++) {
            float x = i == 0 ? 8 : 101 * u, bw = 82 * u;
            int c = i == 0 ? hot : green, in = i == 0 ? s.brake : s.throttle, out = i == 0 ? s.brakeOut : s.throttleOut;
            titled(g, x, 304, bw, 52, i == 0 ? "BRK" : "THR", ink(red, c), back);
            g.text(String.valueOf(in), x + bw / 2, 329, 19, C, WHITE);
            g.rect(x + 7, 345, bw - 14, 5, 0, 0xFF26282A);
            g.rect(x + 7, 345, (bw - 14) * out / 100, 5, 0, c);
        }
        g.rect(194 * u, 47, 190 * u, 208, 8, red ? 0xFFA00000 : 0xFF141C1C);
        g.frame(194 * u, 47, 190 * u, 208, 8, 1.5f, grey);
        g.text("GEAR", 289 * u, 63, 14, C, label);
        g.text(s.gear, 289 * u, 162, 134, C, WHITE);
        g.rect(194 * u, 262, 190 * u, 54, 8, WHITE);
        g.text(String.valueOf(s.speed), 268 * u, 289, 36, C, BLACK);
        g.text("KM/H", 376 * u, 289, 14, R, 0xFF3C3C3C);
        g.frame(194 * u, 324, 190 * u, 32, 7, 1.5f, grey);
        g.text(s.rpm + " RPM", 289 * u, 340, 17, C, label);

        float x = 396 * u, bw = w - 8 - x;
        titled(g, x, 50, bw, 306, "LAP TIMES", ink(red, 0xFF1EB4FF), back);
        String[] n = {"CURRENT", "LAST", "BEST"}, v = {s.current, s.last, s.best};
        for (int i = 0; i < 3; i++) {
            float y = 100 + i * 98;
            g.text(v[i], x + bw / 2, y, 34, C, WHITE);
            g.text(n[i], x + bw - 12, y + 38, 14, R, label);
            if (i < 2) g.rect(x + 10, y + 53, bw - 20, 1.5f, 0, ink(red, 0xFF145A78));
        }

        titled(g, 8, 368, 235 * u, 104, s.ev ? "ENERGY" : "FUEL", yellow, back);
        g.text(s.fuel + (s.ev ? " kWh" : " %"), 8 + 70 * u, 414, 26, C, WHITE);
        g.text(s.lapsLeft, 8 + 180 * u, 406, 24, C, WHITE);
        g.text("LAPS", 8 + 180 * u, 434, 14, C, label);
        g.rect(20, 454, 235 * u - 24, 8, 4, 0xFF26282A);
        if (s.fuelValid) g.rect(20, 454, (235 * u - 24) * s.fuelPercent / 100, 8, 4, s.fuelPercent <= 10 && !red ? hot : yellow);
        g.frame(255 * u, 368, 180 * u, 104, 8, 1.5f, grey);
        g.text("LIVE DELTA", 345 * u, 384, 15, C, label);
        g.text(s.delta, 345 * u, 426, 32, C, red ? WHITE : deltaColor(s, green, hot, WHITE));
        for (int i = 0; i < 2; i++) {
            float ax = (447 + i * 96) * u, aw = i == 0 ? 86 * u : w - 8 - ax;
            boolean active = i == 0 ? s.abs : s.tcs;
            int c = active ? yellow : grey;
            g.frame(ax, 368, aw, 104, 8, 2, c);
            g.text(i == 0 ? "ABS" : "TCS", ax + aw / 2, 384, 15, C, c);
            if (active) g.rect(ax + aw / 2 - 28, 404, 56, 46, 6, yellow); else g.frame(ax + aw / 2 - 28, 404, 56, 46, 6, 1.5f, grey);
            g.text(active ? "ON" : "OFF", ax + aw / 2, 427, 20, C, active ? BLACK : grey);
        }
    }
}
