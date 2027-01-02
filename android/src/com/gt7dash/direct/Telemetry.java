package com.gt7dash.direct;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Locale;

/** Decrypts GT7 packets and keeps the values shown on the dashboard. No Android dependencies. */
public final class Telemetry {
    public static final int MAGIC = 0x47375330;
    private static final byte[] KEY = keyBytes();

    // Displayed state
    public String gear = "N", current = "--:--.---", last = "--:--.---", best = "--:--.---";
    /** Live delta as text; "--" until a full lap has been driven. */
    public String delta = "--", fuel = "--", lapsLeft = "--", lap = "--", grid = "--";
    public int speed, rpm, rpmPercent, redline = 90, throttle, brake, throttleOut, brakeOut, fuelPercent = 100;
    /** Alert this many RPM below the rev limit of the car; 0 uses the alert RPM sent by the game. */
    public volatile int alertBefore = 400;
    /** Alert at the best shift point of each gear instead. */
    static final int OPTIMAL = 1;
    final RevLimit revLimiter = new RevLimit();
    final ShiftPoint shift = new ShiftPoint();
    private final float[] ratios = new float[8];
    /** The alert follows revLimit alone, not the percentage of the RPM bar. */
    public boolean exact;
    public boolean rpmValid, revLimit, abs, tcs, ev, fuelValid, onTrack, paused;
    public final float[] tyre = {Float.NaN, Float.NaN, Float.NaN, Float.NaN};
    public long lastPacketTime = -1;
    /** Difference to the fastest lap at this point of the track; valid after one full lap. */
    public boolean liveValid;
    public int liveMs;
    private final LiveDelta live = new LiveDelta();
    private long liveTime = -1000;

    private int lastId = -1;
    private long absTime = -10000;
    private float lapStartFuel = -1, lastFuel = -1, avgFuel = 0, remaining = -1;
    private int fuelLap = -1, fuelSamples = 0;

    private static byte[] keyBytes() {
        String text = "Simulator Interface Packet GT7 ver 0.0";
        byte[] key = new byte[32];
        for (int i = 0; i < 32; i++) key[i] = (byte) text.charAt(i);
        return key;
    }

    public synchronized boolean alive(long now) { return lastPacketTime >= 0 && now - lastPacketTime < 4000; }

    /** Returns false for anything that is not a valid new GT7 packet. */
    public synchronized boolean accept(byte[] data, int length, long now) {
        int mask;
        if (length == 296) mask = 0xDEADBEAF;
        else if (length == 316 || length == 368) mask = 0xDEADBEEF;
        else if (length == 344) mask = 0x55FABB4F;
        else return false;
        ByteBuffer in = ByteBuffer.wrap(data, 0, length).order(ByteOrder.LITTLE_ENDIAN);
        int iv1 = in.getInt(0x40);
        byte[] plain = salsa(data, length, iv1 ^ mask, iv1);
        ByteBuffer b = ByteBuffer.wrap(plain).order(ByteOrder.LITTLE_ENDIAN);
        if (b.getInt(0) != MAGIC) return false;
        int id = b.getInt(112);
        if (id == lastId) { lastPacketTime = now; return false; }
        if (!alive(now)) resetDerived();
        lastId = id;
        lastPacketTime = now;
        read(b, length, now);
        return true;
    }

    private static int id(ByteBuffer b) { return b.getInt(112); }

    private void resetDerived() {
        resetFuel();
    }

    private void read(ByteBuffer b, int length, long now) {
        speed = (int) (b.getFloat(76) * 3.6f);
        int g = b.get(144) & 15;
        gear = g == 0 ? "R" : g == 15 ? "N" : String.valueOf(g);

        float turns = b.getFloat(60), min = b.getShort(136), max = b.getShort(138);
        boolean maxOk = max >= 1000 && max <= 25000;
        float wheels = 0;
        for (int i = 0; i < 4; i++) wheels = Math.max(wheels, Math.abs(b.getFloat(164 + i * 4) * b.getFloat(180 + i * 4)));
        revLimiter.update(turns, g, (b.get(145) & 255) / 255f, b.getFloat(76), wheels,
            b.getFloat(244) > .1f || (b.getShort(142) & 2048) != 0, b.getInt(292), maxOk ? (int) max : 0, now);
        if (maxOk) { max = revLimiter.limit(); min = Math.min(min, max * .97f); }
        for (int i = 0; i < 8; i++) ratios[i] = b.getFloat(260 + i * 4);
        boolean driving = (b.getShort(142) & 7) == 1; // on track, neither paused nor loading
        float yaw = Math.abs(b.getFloat(48) * b.getFloat(76)); // sideways acceleration scrubs off speed
        shift.update(id(b), turns, g, ratios, driving && (b.get(145) & 255) >= 250 && b.get(146) == 0 && b.getFloat(244) < .05f,
            wheels > b.getFloat(76) * 1.08f || yaw > 3 || (b.getShort(142) & 2048) != 0, b.getFloat(76), b.getFloat(8),
            b.getInt(292), maxOk ? b.getShort(138) : 0, maxOk ? (int) max : 0, now);
        int before = alertBefore == OPTIMAL ? 400 : alertBefore;
        exact = alertBefore == OPTIMAL && maxOk && shift.ready(g);
        boolean own = before > 0 && maxOk;
        if (own) min = Math.max(max * .7f, max - before);
        if (exact) min = shift.point(g) > 0 ? shift.point(g) : max * .99f;
        rpmValid = maxOk && min > 0 && min < max;
        rpm = Math.max(0, Math.round(turns));
        rpmPercent = clamp((int) (turns / (maxOk ? max : 10000f) * 100f), 0, 100);
        redline = rpmValid ? clamp((int) (own ? Math.ceil(min / max * 100f) : min / max * 100f), 1, 99) : 90;

        int bestMs = b.getInt(120), lastMs = b.getInt(124);
        current = length >= 368 ? time(b.getInt(348)) : "--:--.---";
        last = time(lastMs);
        best = time(bestMs);
        live.update(b.getFloat(4), b.getFloat(12), length >= 368 ? b.getInt(348) : -1, b.getShort(116), lastMs, bestMs, b.getInt(292));
        // Four changes a second are readable; sixty are not.
        if (live.valid() != liveValid || now - liveTime >= 250) {
            liveTime = now;
            liveValid = live.valid();
            liveMs = liveValid ? live.milliseconds() : 0;
            delta = liveValid ? LiveDelta.text(liveMs) : "--";
        }

        int lapNow = Math.max(0, b.getShort(116)), laps = Math.max(0, b.getShort(118));
        lap = laps > 0 ? lapNow + "/" + laps : String.valueOf(lapNow);
        int start = b.getShort(132);
        grid = start > 0 ? String.valueOf(start) : "--";

        for (int i = 0; i < 4; i++) tyre[i] = b.getFloat(96 + i * 4);
        updateFuel(b.getFloat(68), b.getFloat(72), lapNow);

        throttle = (b.get(145) & 255) * 100 / 255;
        brake = (b.get(146) & 255) * 100 / 255;
        throttleOut = length >= 344 ? (b.get(316) & 255) * 100 / 255 : throttle;
        brakeOut = length >= 344 ? (b.get(317) & 255) * 100 / 255 : brake;

        int flags = b.getShort(142) & 0xFFFF;
        onTrack = (flags & 1) != 0;
        paused = (flags & 2) != 0;
        revLimit = exact ? shift.flash() : own ? turns >= min : (flags & 32) != 0;
        tcs = (flags & 2048) != 0;

        // GT7 has no ABS flag: detect it from wheels turning slower than the car.
        float kmh = b.getFloat(76) * 3.6f, slip = 0;
        if (kmh >= 15 && brake >= 10) {
            for (int i = 0; i < 4; i++)
                slip = Math.max(slip, kmh - Math.abs(b.getFloat(164 + i * 4)) * b.getFloat(180 + i * 4) * 3.6f);
            if (slip > 7) absTime = now;
        }
        abs = now - absTime < 200;
    }

    private void resetFuel() {
        lapStartFuel = lastFuel = remaining = -1;
        fuelLap = -1;
        avgFuel = 0;
        fuelSamples = 0;
    }

    private void updateFuel(float level, float capacity, int lapNow) {
        boolean levelOk = level >= 0 && level < 500, electric = capacity >= 0 && capacity < 0.1f;
        boolean valid = levelOk && (electric ? level > 0 : capacity >= 0.1f);
        if (electric != ev || valid != fuelValid) resetFuel();
        ev = electric;
        fuelValid = valid;
        lapsLeft = "--";
        if (!valid) { fuel = "--"; fuelPercent = 100; return; }
        float percent = electric ? level / 60f * 100f : level / capacity * 100f;
        fuelPercent = clamp(Math.round(percent), 0, 100);
        fuel = String.valueOf(Math.round(electric ? level : Math.min(100, percent)));
        if (electric) return;

        if (fuelLap < 0 || lapNow < fuelLap) {
            resetFuel();
            fuelLap = lapNow;
            lapStartFuel = lastFuel = level;
            return;
        }
        if (level > lastFuel + 0.5f) lapStartFuel = level; // refuelled
        if (lapNow > fuelLap) {
            float used = lapStartFuel - level;
            if (fuelLap >= 1 && lapNow == fuelLap + 1 && used >= 0.2f && used <= 50f) {
                avgFuel = fuelSamples == 0 ? used : avgFuel * 0.7f + used * 0.3f;
                fuelSamples++;
            }
            fuelLap = lapNow;
            lapStartFuel = level;
        }
        lastFuel = level;
        remaining = fuelSamples > 0 && avgFuel >= 0.2f ? level / avgFuel : -1;
        if (remaining >= 0) lapsLeft = String.format(Locale.US, "%.1f", remaining);
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private static String time(int ms) {
        if (ms < 0) return "--:--.---";
        return String.format(Locale.US, "%02d:%02d.%03d", ms / 60000, ms % 60000 / 1000, ms % 1000);
    }

    static byte[] salsa(byte[] in, int length, int n0, int n1) {
        ByteBuffer k = ByteBuffer.wrap(KEY).order(ByteOrder.LITTLE_ENDIAN);
        int[] s = {0x61707865, k.getInt(0), k.getInt(4), k.getInt(8), k.getInt(12), 0x3320646e, n0, n1,
            0, 0, 0x79622d32, k.getInt(16), k.getInt(20), k.getInt(24), k.getInt(28), 0x6b206574};
        byte[] out = new byte[length];
        for (int pos = 0; pos < length; pos += 64) {
            int[] x = s.clone();
            for (int i = 0; i < 10; i++) {
                quarter(x, 0, 4, 8, 12); quarter(x, 5, 9, 13, 1); quarter(x, 10, 14, 2, 6); quarter(x, 15, 3, 7, 11);
                quarter(x, 0, 1, 2, 3); quarter(x, 5, 6, 7, 4); quarter(x, 10, 11, 8, 9); quarter(x, 15, 12, 13, 14);
            }
            for (int i = 0; i < 64 && pos + i < length; i++)
                out[pos + i] = (byte) (in[pos + i] ^ (x[i / 4] + s[i / 4]) >>> (i % 4 * 8));
            s[8]++;
        }
        return out;
    }

    private static void quarter(int[] x, int a, int b, int c, int d) {
        x[b] ^= Integer.rotateLeft(x[a] + x[d], 7);
        x[c] ^= Integer.rotateLeft(x[b] + x[a], 9);
        x[d] ^= Integer.rotateLeft(x[c] + x[b], 13);
        x[a] ^= Integer.rotateLeft(x[d] + x[c], 18);
    }
}
