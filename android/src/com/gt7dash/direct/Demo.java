package com.gt7dash.direct;

import java.util.Locale;

/** Simulated drive for trying the screen without a console. */
final class Demo {
    private static final float[] TOP = {0, 16, 26, 36, 47, 59, 75};

    static void fill(Telemetry s, long ms) {
        float t = ms / 1000f, k = t % 14f;
        boolean braking = k > 10;
        float v = braking ? 70 - (k - 10) * 12
            : (float) (22 + 48 * (1 - Math.exp(-k / 4)) / (1 - Math.exp(-2.5)));
        int g = 1;
        while (g < 6 && v > TOP[g] * .97f) g++;
        synchronized (s) {
            s.gear = String.valueOf(g);
            s.speed = (int) (v * 3.6f);
            s.rpmPercent = (int) (v / TOP[g] * 100);
            s.rpm = s.rpmPercent * 88;
            s.redline = 89;
            s.rpmValid = true;
            s.revLimit = s.exact = false;
            s.throttle = braking ? 0 : 100;
            s.throttleOut = braking ? 0 : 94;
            s.brake = braking ? 78 : 0;
            s.brakeOut = braking ? 66 : 0;
            s.abs = braking && k < 11.5f;
            s.tcs = g <= 2 && !braking;
            for (int i = 0; i < 4; i++) s.tyre[i] = (i < 2 ? 84 : 77) + 6 * (float) Math.sin(t / 6 + i);
            int lapMs = (int) ((t + 62) % 90 * 1000);
            s.current = String.format(Locale.US, "%02d:%02d.%03d", lapMs / 60000, lapMs % 60000 / 1000, lapMs % 1000);
            s.last = "01:25.104"; s.best = "01:24.382";
            s.liveValid = true; s.liveMs = (int) (ms / 250) * 250 == 0 ? -240 : (int) (-900 * Math.sin(ms / 250 * .25f / 5));
            s.delta = LiveDelta.text(s.liveMs);
            s.fuel = "71"; s.fuelPercent = 71; s.fuelValid = true; s.ev = false;
            s.lapsLeft = "6.4"; s.lap = "3/10"; s.grid = "5";
        }
    }
}
