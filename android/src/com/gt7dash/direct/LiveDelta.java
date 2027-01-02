package com.gt7dash.direct;

import java.util.Locale;

/**
 * Live lap delta. GT7 sends the position of the car and the current lap time, but no delta.
 * The fastest full lap seen so far is stored as positions and times; the current position is
 * projected on that line and the two lap times are compared there. Same method as on the ESP32.
 *
 * GT7 does not mark invalid laps (track limits in a time trial), but it never makes one the best lap.
 * So a lap faster than the best lap of the game only becomes the reference once the game takes it as
 * best lap, which can be a moment after the line.
 */
final class LiveDelta {
    private static final int CAPACITY = 1200;
    private static final float MAX_OFFSET = 30;

    private float[] rx = new float[CAPACITY], rz = new float[CAPACITY], nx = new float[CAPACITY], nz = new float[CAPACITY];
    private int[] rt = new int[CAPACITY], nt = new int[CAPACITY];
    private int reference, recorded, referenceDuration, car, previousTime, cursor, compared, matched, delta;
    private int lap = -1;
    private float spacing, previousX, previousZ;
    /** The start of the next lap, while it is not decided what happens to the last one. */
    private static final int START = 64, DECIDE_MS = 6000;
    private final float[] sx = new float[START], sz = new float[START];
    private final int[] st = new int[START];
    private boolean pending, pendingOther;
    private int startCount, pendingCount, pendingDuration, lastBefore;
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
        recording = active = located = searching = hadBest = pending = false;
    }

    void update(float x, float z, int lapTime, int lapCount, int lastLap, int bestLap, int carCode) {
        if (Float.isNaN(x + z) || Float.isInfinite(x + z)) return;
        // A new car or a cleared best lap means a new session.
        if (carCode != car || hadBest && bestLap <= 0) { reset(); car = carCode; }
        hadBest = bestLap > 0;
        if (lapTime < 0 || lapCount < 1) {
            active = located = recording = pending = false;
            lap = lapCount;
            lastBefore = lastLap;
            return;
        }
        if (!active || lapCount != lap || lapTime < previousTime) {
            boolean next = active && lapCount == lap + 1;
            pending = false;
            if (next && recording) finish(x, z);
            boolean complete = next || lapTime < 500;
            active = true;
            // Without a known starting point a position could match the wrong place.
            recording = searching = complete;
            recorded = startCount = cursor = compared = matched = 0;
            spacing = 10;
            lap = lapCount;
        } else if (Math.hypot(x - previousX, z - previousZ) > 60 + .15f * (lapTime - previousTime)) {
            recording = searching = false; // moved faster than any car, for example by a retry
        }
        previousX = x; previousZ = z; previousTime = lapTime;
        if (pending) decide(lapTime, lastLap, bestLap);
        if (!pending) lastBefore = lastLap;
        if (recording) record(x, z, lapTime);
        compare(x, z, lapTime);
    }

    private void store(float x, float z, int time) { nx[recorded] = x; nz[recorded] = z; nt[recorded++] = time; }

    private void record(float x, float z, int time) {
        if (pending) {
            if (startCount > 0 && Math.hypot(x - sx[startCount - 1], z - sz[startCount - 1]) < spacing) return;
            sx[startCount] = x; sz[startCount] = z; st[startCount++] = time; // decide() ends this before it is full
            return;
        }
        if (recorded > 0 && Math.hypot(x - nx[recorded - 1], z - nz[recorded - 1]) < spacing) return;
        if (recorded >= CAPACITY - 1) { // one place stays free for the finish line
            int n = 0;
            for (int i = 0; i < recorded; i += 2, n++) { nx[n] = nx[i]; nz[n] = nz[i]; nt[n] = nt[i]; }
            recorded = n;
            spacing *= 2;
        }
        store(x, z, time);
    }

    private void finish(float x, float z) {
        pendingDuration = previousTime + 16;
        store(x, z, pendingDuration);
        if (recorded < 10) return;
        pending = true;
        pendingCount = recorded;
        pendingOther = compared > 0 && matched < compared / 2; // another circuit
    }

    private void decide(int lapTime, int lastLap, int bestLap) {
        boolean late = lapTime > DECIDE_MS || startCount >= START - 1;
        // The time of the finished lap can arrive a few packets after the lap number. Two laps
        // of exactly the same time look like a time that has not arrived, until it is late.
        boolean known = lastLap > 0 && Math.abs(lastLap - pendingDuration) < 1500 && (lastLap != lastBefore || late);
        boolean best = known && bestLap == lastLap;
        boolean slower = known && bestLap > 0 && lastLap > bestLap; // no shortcut made it the fastest
        boolean untimed = late && lastLap <= 0 && bestLap <= 0;     // the game gives no lap times
        if (!best && !slower && !untimed && !late) return;
        pending = false;
        if (known) pendingDuration = lastLap;
        boolean same = reference > 1 && !pendingOther && pendingDuration == referenceDuration;
        if (best && !same || (slower || untimed) && (reference < 2 || pendingOther || pendingDuration < referenceDuration)) {
            nt[pendingCount - 1] = pendingDuration;
            float[] a = rx, b = rz; int[] c = rt;
            rx = nx; rz = nz; rt = nt;
            nx = a; nz = b; nt = c;
            reference = pendingCount;
            referenceDuration = pendingDuration;
            cursor = 0; // continue at the same place on the new line
            while (cursor < reference - 2 && rt[cursor + 1] < lapTime) cursor++;
        }
        recorded = 0;
        for (int i = 0; i < startCount && recording; i++) store(sx[i], sz[i], st[i]);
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
