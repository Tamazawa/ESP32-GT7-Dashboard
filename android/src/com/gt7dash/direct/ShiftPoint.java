package com.gt7dash.direct;

/**
 * Finds the best RPM for each upshift. GT7 sends no power curve, so it is measured from the
 * acceleration on full throttle, corrected for gradient, air drag and the inertia of the engine.
 * The best moment to shift is where the next gear would accelerate the car harder at the same speed.
 *
 * The gear ratios of the telemetry are wrong for cars with two final drives (Scirocco R, TT, Golf GTI ...),
 * so RPM per speed is measured in every gear.
 */
final class ShiftPoint {
    interface Store { float[] load(int car, int gameMax); void save(int car, int gameMax, float[] data); }

    static final int UNKNOWN = 0, TOP_GEAR = -1;
    private static final int BINS = 50, SUMS = 9, GEARS = 9;
    static final int SIZE = 2 * BINS * SUMS + 2 * GEARS;
    private static final int WINDOW = 15, STEP = 5;      // packets, 60 per second
    private static final float G = 9.81f, ROLLING = .15f; // m/s2
    private static final float LEAD = .25f; // seconds to see the flash and react
    private static final double MAX_WEIGHT = 30, DRAG = 4e-4, INERTIA = 1e-6; // typical values until measured

    Store store;
    private final int[] ids = new int[WINDOW + 1];
    private final float[] rpms = new float[WINDOW + 1], speeds = new float[WINDOW + 1], heights = new float[WINDOW + 1];
    private int count, sinceSample, fresh, half, gear, gearId, car, gameMax, limit, lastId;
    private boolean flashing, dirty;
    private long saved;
    /**
     * Two halves, filled in turn: where they disagree the result is not reliable yet. Per RPM bin up to the
     * maximum of the game: weight, y, d, q and the products dd, qq, dq, yd, yq, for y = P - DRAG d - INERTIA q y.
     * On the right y is the mean of the bin: with its own noise in there, inertia would come out too low.
     */
    private double[][][] sums = new double[2][BINS][SUMS];
    private final float[] ratios = new float[GEARS], perSpeed = new float[GEARS]; // RPM per m/s
    private final boolean[] ready = new boolean[GEARS];
    private final int[] points = new int[GEARS], spreads = new int[GEARS];

    /** The limiter used, 0 without a car. */
    int limit() { return limit; }

    /** RPM for the upshift out of this gear, UNKNOWN or TOP_GEAR. */
    int point(int g) { return g >= 1 && g <= 8 ? points[g] : UNKNOWN; }

    /** Measured well enough to be used for the alert. */
    boolean ready(int g) { return g >= 1 && g <= 8 && ready[g]; }

    /** Likely error of the point in RPM. */
    int spread(int g) { return g >= 1 && g <= 8 ? spreads[g] : 0; }

    int gears() { int n = 0; while (n < 8 && ratios[n + 1] > 0) n++; return n; }

    /** How much of the RPM range needed for shift points has been measured. */
    int percent() {
        if (gameMax <= 0 || limit <= 0) return 0;
        int from = (int) (BINS * .55f * limit / gameMax), to = lastNeeded();
        double done = 0;
        for (int i = from; i <= to; i++) done += Math.min(4, sums[0][i][0] + sums[1][i][0]);
        return (int) (done * 100 / (to - from + 1) / 4);
    }

    private int lastNeeded() { return Math.min(BINS - 1, (int) (BINS * .93f * limit / gameMax)); }

    void reset() {
        clear();
        solve();
        dirty = true;
        flush();
    }

    private void clear() {
        sums = new double[2][BINS][SUMS];
        java.util.Arrays.fill(perSpeed, 0);
        java.util.Arrays.fill(ratios, 0);
    }

    /** True when the best shift point will be reached within the reaction time. */
    boolean flash() { return flashing; }

    void flush() {
        if (!dirty || store == null || gameMax == 0) return;
        dirty = false;
        float[] out = new float[SIZE];
        int k = 0;
        for (double[][] h : sums) for (double[] s : h) for (double v : s) out[k++] = (float) v;
        for (int g = 0; g < GEARS; g++) { out[k++] = ratios[g]; out[k++] = perSpeed[g]; }
        store.save(car, gameMax, out);
    }

    private void restore() {
        float[] in = store == null || gameMax == 0 ? null : store.load(car, gameMax);
        if (in == null || in.length != SIZE) return;
        int k = 0;
        for (double[][] h : sums) for (double[] s : h) for (int i = 0; i < SUMS; i++) s[i] = in[k++];
        for (int g = 0; g < GEARS; g++) { ratios[g] = in[k++]; perSpeed[g] = in[k++]; }
    }

    void update(int id, float rpm, int newGear, float[] gearRatios, boolean full, boolean slipping,
                float speed, float height, int newCar, int newMax, int newLimit, long now) {
        if (newCar != car || newMax != gameMax) {
            flush();
            car = newCar; gameMax = newMax;
            clear();
            restore();
            limit = 0;
        }
        boolean changed = limit != newLimit;
        limit = newLimit;
        for (int g = 1; g <= 8; g++) {
            float r = gearRatios[g - 1];
            if (!(r > .05f && r < 30)) r = 0;
            if (Math.abs(ratios[g] - r) > .001f) { ratios[g] = r; perSpeed[g] = 0; changed = true; }
        }
        if (changed) solve();

        if (newGear != gear || id < lastId || id - lastId > 6) { count = 0; gear = newGear; gearId = id; flashing = false; half = 1 - half; }
        lastId = id;
        // The first moments after a shift belong to the clutch.
        if (!full || slipping || speed < 8 || gear < 1 || gear > 8 || id - gearId < 20) count = 0;
        else add(id, rpm, speed, height);
        if (now - saved > 30000) { saved = now; flush(); }

        int point = point(gear);
        if (point <= 0 || !ready(gear)) { flashing = false; return; }
        float rise = 0;
        if (count > 4) {
            int a = Math.max(0, count - 9), b = count - 1;
            if (ids[b] > ids[a]) rise = (rpms[b] - rpms[a]) * 60 / (ids[b] - ids[a]);
        }
        float start = point - Math.max(0, Math.min(limit * .12f, rise * LEAD));
        flashing = rpm >= (flashing ? start - limit * .03f : start);
    }

    private void add(int id, float rpm, float speed, float height) {
        if (count > WINDOW) {
            System.arraycopy(ids, 1, ids, 0, WINDOW); System.arraycopy(rpms, 1, rpms, 0, WINDOW);
            System.arraycopy(speeds, 1, speeds, 0, WINDOW); System.arraycopy(heights, 1, heights, 0, WINDOW);
            count = WINDOW;
        }
        ids[count] = id; rpms[count] = rpm; speeds[count] = speed; heights[count++] = height;
        if (count <= WINDOW || ++sinceSample < STEP) return;
        sinceSample = 0;
        for (int i = 1; i < count; i++) if (rpms[i] < rpms[i - 1] - limit * .002f) return; // limiter or slip
        if (limit <= 0 || rpm > limit * .995f) return;
        float time = (ids[WINDOW] - ids[0]) / 60f, v = 0, r = 0;
        if (time <= 0 || time > .5f) return;
        for (int i = 0; i < count; i++) { v += speeds[i]; r += rpms[i]; }
        v /= count; r /= count;
        // Least squares is calmer than the difference of the two ends.
        double tm = 0, st = 0, sv = 0, sh = 0;
        for (int i = 0; i < count; i++) tm += (ids[i] - ids[0]) / 60.0 / count;
        for (int i = 0; i < count; i++) {
            double t = (ids[i] - ids[0]) / 60.0 - tm;
            st += t * t; sv += t * speeds[i]; sh += t * heights[i];
        }
        double climb = sh / st / v;
        if (Math.abs(climb) > .3) return; // a jump or a kerb
        double y = (sv / st + G * climb + ROLLING) * v, perV = r / v;
        int bin = (int) (r / gameMax * BINS);
        if (y <= 0 || bin < 0 || bin >= BINS) return;
        boolean first = perSpeed[gear] == 0;
        perSpeed[gear] += (first ? 1 : .1f) * ((float) perV - perSpeed[gear]);
        double d = v * v * v, q = perV * perV;
        double[] s = sums[half][bin];
        if (s[0] >= MAX_WEIGHT) for (int i = 0; i < SUMS; i++) s[i] *= (MAX_WEIGHT - 1) / MAX_WEIGHT;
        s[0]++; s[1] += y; s[2] += d; s[3] += q; s[4] += d * d; s[5] += q * q; s[6] += d * q; s[7] += y * d; s[8] += y * q;
        dirty = true;
        if (first || ++fresh >= 6) solve();
    }

    /** Power curve, drag and inertia from one or both halves. */
    private final class Engine {
        final double[] curve = new double[BINS];
        final boolean[] known = new boolean[BINS];
        double drag = DRAG, inertia = INERTIA;
        int last;

        Engine(double[][] a, double[][] b) {
            double[][] sums = new double[BINS][];
            for (int i = 0; i < BINS; i++) {
                sums[i] = a[i].clone();
                if (b != null) for (int j = 0; j < SUMS; j++) sums[i][j] += b[i][j];
            }
            // The same RPM in different gears separates drag and inertia from the power of the engine.
            double dd = 0, qq = 0, dq = 0, yd = 0, yq = 0, level = 0, weight = 0;
            for (double[] s : sums) {
                if (s[0] < 1) continue;
                double n = s[0], m = s[1] / n;
                dd += s[4] - s[2] * s[2] / n; qq += (s[5] - s[3] * s[3] / n) * m * m; dq += (s[6] - s[2] * s[3] / n) * m;
                yd += s[7] - s[1] * s[2] / n; yq += (s[8] - s[1] * s[3] / n) * m;
                level += s[1]; weight += n;
            }
            // Typical values count as much as a few measurements.
            double noise = weight > 0 ? Math.pow(level / weight * .04, 2) : 1;
            double pd = noise / (1.5e-4 * 1.5e-4), pq = noise / (1e-6 * 1e-6);
            double k = dd + pd, l = dq, c = qq + pq, e = -yd + pd * DRAG, f = -yq + pq * INERTIA, det = k * c - l * l;
            if (det > 0) {
                drag = Math.max(5e-5, Math.min(2.5e-3, (e * c - l * f) / det));
                inertia = Math.max(0, Math.min(4e-6, (k * f - l * e) / det));
            }
            for (int i = 0; i < BINS; i++) {
                double w = 0, near = 0, sx = 0, sy = 0, sxx = 0, sxy = 0;
                for (int j = Math.max(0, i - 5); j < Math.min(BINS, i + 6); j++) {
                    double[] s = sums[j];
                    if (s[0] < .5) continue;
                    double x = j - i, g = s[0] * Math.exp(-x * x / 4.5), p = (s[1] + drag * s[2] + inertia * s[3] * s[1] / s[0]) / s[0];
                    if (Math.abs(x) <= 2) near += s[0];
                    w += g; sx += g * x; sy += g * p; sxx += g * x * x; sxy += g * x * p;
                }
                known[i] = near >= 3;
                if (known[i]) last = i;
                double spread = w * sxx - sx * sx;
                curve[i] = w <= 0 ? 0 : spread > w * w * .2 ? (sy * sxx - sx * sxy) / spread : sy / w;
            }
        }

        /** Power at this RPM divided by the mass, or -1 when it was not measured. */
        double power(double rpm) {
            double x = rpm / gameMax * BINS - .5;
            int i = Math.max(0, Math.min(BINS - 2, (int) Math.floor(x)));
            if (last < lastNeeded()) return -1;
            if (i + 1 > last) i = last - 1; // the last few percent before the limiter: continue the line
            if (i < 0 || !known[i] || !known[i + 1]) return -1;
            return curve[i] + (curve[i + 1] - curve[i]) * (x - i);
        }

        double peak() {
            double best = UNKNOWN, top = 0;
            for (double rpm = limit * .6; rpm <= limit * .99; rpm += limit * .0025)
                if (power(rpm) > top) { top = power(rpm); best = rpm; }
            return best;
        }

        /** Where the gain of staying in this gear, added up from the highest power on, is largest. */
        int crossing(int g) {
            double perV = perSpeed(g), next = perSpeed(g + 1), sum = 0, top = 0, best = peak();
            if (best == UNKNOWN) return UNKNOWN;
            double e1 = 1 + inertia * perV * perV, e2 = 1 + inertia * next * next;
            for (double rpm = best; rpm <= limit * .99; rpm += limit * .0025) {
                double v = rpm / perV, air = drag * v * v * v, here = power(rpm), there = power(v * next);
                if (here < 0) return UNKNOWN;
                if (there < 0) { if (sum != 0 || rpm > limit * .9) return UNKNOWN; best = rpm; continue; }
                sum += (here - air) / e1 - (there - air) / e2;
                if (sum >= top) { top = sum; best = rpm; }
            }
            return (int) best;
        }
    }

    /** Measured, or for a gear not driven yet from the telemetry, if that was right for all driven gears. */
    private float perSpeed(int g) {
        if (perSpeed[g] > 0 || ratios[g] <= 0) return perSpeed[g];
        float low = 1e9f, high = 0, near = 0;
        int distance = 99;
        for (int i = 1; i < GEARS; i++) {
            if (perSpeed[i] <= 0 || ratios[i] <= 0) continue;
            float scale = perSpeed[i] / ratios[i];
            low = Math.min(low, scale); high = Math.max(high, scale);
            if (Math.abs(i - g) < distance) { distance = Math.abs(i - g); near = scale; }
        }
        return high > 0 && high < low * 1.05f ? near * ratios[g] : 0;
    }

    private void solve() {
        fresh = 0;
        Engine all = new Engine(sums[0], sums[1]), a = new Engine(sums[0], null), b = new Engine(sums[1], null);
        for (int g = 1; g < GEARS; g++) {
            points[g] = UNKNOWN;
            spreads[g] = 0;
            boolean was = ready[g];
            ready[g] = false;
            if (limit <= 0 || ratios[g] <= 0) continue;
            if (g == GEARS - 1 || ratios[g + 1] <= 0) { points[g] = TOP_GEAR; ready[g] = true; continue; }
            if (perSpeed(g) <= 0 || perSpeed(g + 1) <= 0 || perSpeed(g + 1) >= perSpeed(g)) continue;
            points[g] = all.crossing(g);
            int one = a.crossing(g), two = b.crossing(g);
            if (points[g] == UNKNOWN || one == UNKNOWN || two == UNKNOWN) continue;
            spreads[g] = Math.abs(one - two) / 2;
            ready[g] = spreads[g] <= limit * (was ? .05f : .03f);
        }
    }
}
