package com.gt7dash.direct;

/** Grid of live theme previews. */
final class Picker {
    private static final float GAP = 14, TOP = 56, ROW = 208;
    private static final int COLUMNS = 4;
    private Picker() { }

    private static float cell(float w) { return (w - GAP * (COLUMNS + 1)) / COLUMNS; }

    static void draw(Surface2D g, float w, Telemetry demo, int selected) {
        g.text(Lang.t("IZBERI DASHBOARD", "CHOOSE DASHBOARD"), w / 2, 28, 22, Surface2D.CENTER, Dash.WHITE);
        float cw = cell(w);
        for (int i = 0; i < Dash.ORDER.length; i++) {
            int theme = Dash.ORDER[i];
            float x = GAP + i % COLUMNS * (cw + GAP), y = TOP + i / COLUMNS * ROW, ph = 166;
            float virtual = Math.max(theme == 0 || theme > 7 ? 800 : 640, cw / ph * 480), scale = cw / virtual;
            g.rect(x, y, cw, ph, 0, Dash.BLACK);
            g.push(x, y + (ph - 480 * scale) / 2, scale);
            Dash.drawTheme(theme, g, virtual, demo, false);
            g.pop();
            boolean on = theme == selected;
            g.frame(x - 3, y - 3, cw + 6, ph + 6, 4, on ? 4 : 1.5f, on ? 0xFF00D76E : 0xFF555A60);
            g.text(Dash.THEMES[theme], x + cw / 2, y + ph + 19, 16, Surface2D.CENTER, on ? 0xFF00D76E : Dash.WHITE);
        }
    }

    /** Theme under the point, or -1. */
    static int hit(float w, float px, float py) {
        float cw = cell(w);
        for (int i = 0; i < Dash.ORDER.length; i++) {
            float x = GAP + i % COLUMNS * (cw + GAP), y = TOP + i / COLUMNS * ROW;
            if (px >= x && px < x + cw && py >= y && py < y + ROW - 8) return Dash.ORDER[i];
        }
        return -1;
    }
}
