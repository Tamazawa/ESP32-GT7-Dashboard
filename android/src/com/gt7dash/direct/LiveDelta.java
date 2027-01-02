package com.gt7dash.direct;

import java.util.Locale;

/**
 * Live lap delta. GT7 sends the position of the car and the current lap time, but no delta.
 * The fastest full lap seen so far is stored as positions and times; the current position is
 * projected on that line and the two lap times are compared there. Same method as on the ESP32.
 */
final class LiveDelta {
    private static final int CAPACITY = 1200;
    private static final float MAX_OFFSET = 30;

    private float[] rx = new float[CAPACITY], rz = new float[CAPACITY], nx = new float[CAPACITY], nz = new float[CAPACITY];
    private int[] rt = new int[CAPACITY], nt = new int[CAPACITY];
    private int reference, recorded, referenceDuration, car, previousTime, cursor, compared, matched, delta;
    private int lap = -1;
    private float spacing, previousX, previousZ;
    private boolean recording, active, located, searching, hadBest;

    /** Two decimals below ten seconds, one above, so the width stays the same. */
    static String text(int ms) {
        int size = Math.min(Math.abs(ms), 99900);
        return (ms < 0 ? "-" : "+") + String.format(Locale.US, size < 9995 ? "%.2f" : "%.1f", size / 1000f);
    }

    boolean valid() { return located; }
    int milliseconds() { return delta; }

    void reset() {
        reference = recorded = car = 0;
        lap = -1;
        recording = active = located = searching = hadBest = false;
    }

    void update(float x, float z, int lapTime, int lapCount, int lastLap, int bestLap, int carCode) {
        if (Float.isNaN(x + z) || Float.isInfinite(x + z)) return;
        // A new car or a cleared best lap means a new session.
        if (carCode != car || hadBest && bestLap <= 0) { reset(); car = carCode; }
        hadBest = bestLap > 0;
        if (lapTime < 0 || lapCount < 1) {
            active = located = recording = false;
            lap = lapCount;
            return;
        }
        if (!active || lapCount != lap || lapTime < previousTime) {
            boolean next = active && lapCount == lap + 1;
            if (next && recording) finish(x, z, lastLap);
            boolean complete = next || lapTime < 500;
            active = true;
            // Without a known starting point a position could match the wrong place.
            recording = searching = complete;
            recorded = cursor = compared = matched = 0;
            spacing = 10;
            lap = lapCount;
        } else if (Math.hypot(x - previousX, z - previousZ) > 60 + .15f * (lapTime - previousTime)) {
            recording = searching = false; // moved faster than any car, for example by a retry
        }
        previousX = x; previousZ = z; previousTime = lapTime;
        if (recording) record(x, z, lapTime);
        compare(x, z, lapTime);
    }

    private void store(float x, float z, int time) { nx[recorded] = x; nz[recorded] = z; nt[recorded++] = time; }

    private void record(float x, float z, int time) {
        if (recorded > 0 && Math.hypot(x - nx[recorded - 1], z - nz[recorded - 1]) < spacing) return;
        if (recorded >= CAPACITY - 1) { // one place stays free for the finish line
            int n = 0;
            for (int i = 0; i < recorded; i += 2, n++) { nx[n] = nx[i]; nz[n] = nz[i]; nt[n] = nt[i]; }
            recorded = n;
            spacing *= 2;
        }
        store(x, z, time);
    }

    private void finish(float x, float z, int lastLap) {
        int duration = previousTime + 16;
        if (lastLap > 0 && Math.abs(lastLap - duration) < 1500) duration = lastLap;
        store(x, z, duration);
        if (recorded < 10) return;
        boolean otherCircuit = compared > 0 && matched < compared / 2;
        if (reference > 1 && !otherCircuit && duration >= referenceDuration) return;
        float[] a = rx, b = rz; int[] c = rt;
        rx = nx; rz = nz; rt = nt;
        nx = a; nz = b; nt = c;
        reference = recorded;
        referenceDuration = duration;
    }

    private void compare(float x, float z, int time) {
        located = false;
        if (reference < 2) return;
        compared++;
        if (!searching) return;
        float best = MAX_OFFSET * MAX_OFFSET, part = 0;
        int found = -1, end = Math.min(reference - 1, cursor + reference / 8 + 4);
        for (int i = Math.max(0, cursor - 4); i < end; i++) {
            float dx = rx[i + 1] - rx[i], dz = rz[i + 1] - rz[i], length = dx * dx + dz * dz;
            if (length < .25f) continue;
            float k = Math.max(0, Math.min(1, ((x - rx[i]) * dx + (z - rz[i]) * dz) / length));
            float ox = x - rx[i] - k * dx, oz = z - rz[i] - k * dz, off = ox * ox + oz * oz;
            if (off < best) { best = off; found = i; part = k; }
        }
        if (found < 0) return;
        cursor = found;
        located = true;
        matched++;
        delta = time - Math.round(rt[found] + part * (rt[found + 1] - rt[found]));
    }
}
