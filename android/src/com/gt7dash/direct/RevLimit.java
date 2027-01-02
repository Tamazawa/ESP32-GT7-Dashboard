package com.gt7dash.direct;

/**
 * Finds the real rev limiter of a car, because the maximum sent by GT7 is too high for some.
 * On full throttle in one gear the RPM climb quickly and then stop from one moment to the next;
 * at top speed they level off slowly instead. Same method as on the ESP32.
 */
final class RevLimit {
    /** Remembers measured values between drives. */
    interface Store { int load(int car, int gameMax); void save(int car, int gameMax, int limit); }

    private static final int STEPS = 16;
    Store store;
    private final long[] times = new long[STEPS];
    private final float[] values = new float[STEPS];
    private int steps, above, gear, measured, gameMax, car;
    private float start, peak;
    private long previous;

    /** Measured when known, otherwise the value of the game. */
    int limit() { return measured > 0 ? measured : gameMax; }
    boolean isMeasured() { return measured > 0; }

    void update(float rpm, int newGear, float throttle, float speed, float wheelSpeed, boolean slipping, int newCar, int newMax, long now) {
        if (newCar != car || newMax != gameMax) {
            car = newCar;
            gameMax = newMax; // also changes after an engine swap
            measured = store == null || gameMax == 0 ? 0 : store.load(car, gameMax);
            gear = 0;
        }
        // Wheelspin, a slipping clutch and traction control also stop the RPM.
        boolean pulling = gameMax > 0 && newGear >= 1 && newGear <= 8 && throttle >= .9f && !slipping && speed > 5 && wheelSpeed < speed * 1.12f;
        if (!pulling || newGear != gear || now - previous > 400) {
            gear = pulling ? newGear : 0;
            start = peak = rpm;
            steps = above = 0;
            previous = now;
            if (gear > 0) addStep(now, rpm);
            return;
        }
        previous = now;
        peak = Math.max(peak, rpm);
        if (rpm > value(0) + gameMax * .004f) addStep(now, rpm);
        if (peak - start < gameMax * .05f || peak < gameMax * .6f) return;
        // Above the stored value and still climbing: it was too low.
        above = measured > 0 && rpm > measured * 1.01f ? above + 1 : 0;
        if (above >= 3) { save(); return; }
        boolean stopped = now - time(0) >= 220 && rpm >= peak * .95f;
        if (stopped && climb() >= gameMax * .04f && peak > measured + 20) save();
    }

    private void save() {
        measured = Math.round(peak);
        if (store != null) store.save(car, gameMax, measured);
    }

    private long time(int back) { return times[(steps - 1 - back) % STEPS]; }
    private float value(int back) { return values[(steps - 1 - back) % STEPS]; }
    private void addStep(long time, float rpm) { times[steps % STEPS] = time; values[steps++ % STEPS] = rpm; }

    /** RPM per second between about 95% and 98.5% of the peak; the very last steps can be stray RPM. */
    private float climb() {
        int count = Math.min(steps, STEPS), last = 0;
        while (last < count - 2 && value(last) > peak * .985f) last++;
        int first = last + 1;
        while (first < count - 1 && value(first) > peak * .95f) first++;
        if (first >= count) return 0;
        long time = time(last) - time(first);
        return time > 0 ? (value(last) - value(first)) * 1000f / time : 0;
    }
}
