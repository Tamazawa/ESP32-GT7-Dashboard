#pragma once
#include <math.h>
#include <stdint.h>
#include <string.h>

// Finds the best RPM for each upshift; the Android app has the same calculation in ShiftPoint.java.
// GT7 sends no power curve, so it is measured from the acceleration on full throttle, corrected for
// gradient, air drag and the inertia of the engine. The best moment to shift is where the next gear
// would accelerate the car harder at the same speed.
//
// The gear ratios of the telemetry are wrong for cars with two final drives (Scirocco R, TT, Golf
// GTI ...), so RPM per speed is measured in every gear.
class ShiftPoint
{
public:
	static constexpr int UNKNOWN = 0, TOP_GEAR = -1, GEARS = 9, CARS = 24;

	struct Input
	{
		int32_t id;              // packet number, 60 per second
		float rpm;
		int gear;
		const float *ratios;     // 8 values of the telemetry
		bool full, slipping;     // full throttle; wheelspin, cornering or traction control
		float speed, height;     // m/s, m
		int32_t car;
		int gameMax, limit;
	};

	// Finished points per car. The measurements themselves are too large to keep.
	struct Stored
	{
		int32_t car;
		uint16_t gameMax, ratios; // ratios: checksum, other gears need other points
		int16_t points[8];
	};
	Stored stored[CARS] = {};

	int limit() const { return limitRpm; }
	int point(int g) const { return g >= 1 && g <= 8 ? points[g] : UNKNOWN; }
	int spread(int g) const { return g >= 1 && g <= 8 ? spreads[g] : 0; }
	bool ready(int g) const { return g >= 1 && g <= 8 && isReady[g]; }
	int gears() const { int n = 0; while (n < 8 && ratios[n + 1] > 0) ++n; return n; }
	bool flash() const { return flashing; }

	int percent() const
	{
		if (gameMax <= 0 || limitRpm <= 0) return 0;
		const int from = static_cast<int>(BINS * 0.55f * limitRpm / gameMax), to = lastNeeded();
		float done = 0;
		for (int i = from; i <= to; ++i) done += fminf(4, sums[0][i][0] + sums[1][i][0]);
		return static_cast<int>(done * 100 / (to - from + 1) / 4);
	}

	// Measures this car again. Returns true when stored points were removed.
	bool reset()
	{
		clear();
		solve();
		Stored *old = find();
		if (!old) return false;
		memset(old, 0, sizeof(*old));
		recall();
		return true;
	}

	// Returns true when `stored` changed and should be saved.
	bool update(const Input &in, uint32_t now)
	{
		if (in.car != car || in.gameMax != gameMax)
		{
			car = in.car;
			gameMax = in.gameMax;
			clear();
			limitRpm = 0;
		}
		bool changed = limitRpm != in.limit;
		limitRpm = in.limit;
		for (int g = 1; g < GEARS; ++g)
		{
			float r = in.ratios[g - 1];
			if (!(r > 0.05f && r < 30)) r = 0;
			if (fabsf(ratios[g] - r) > 0.001f) { ratios[g] = r; perSpeed[g] = 0; changed = true; }
		}
		if (changed) solve();

		if (in.gear != gear || in.id < lastId || in.id - lastId > 6)
		{
			count = 0;
			gear = in.gear;
			gearId = in.id;
			flashing = false;
			half = 1 - half;
		}
		lastId = in.id;
		// The first moments after a shift belong to the clutch.
		if (!in.full || in.slipping || in.speed < 8 || gear < 1 || gear > 8 || in.id - gearId < 20) count = 0;
		else add(in.id, in.rpm, in.speed, in.height);

		const int target = point(gear);
		if (target <= 0 || !ready(gear)) flashing = false;
		else
		{
			// Seconds to see the flash and react.
			float rise = 0;
			if (count > 4)
			{
				const int a = count > 9 ? count - 9 : 0, b = count - 1;
				if (ids[b] > ids[a]) rise = (rpms[b] - rpms[a]) * 60 / (ids[b] - ids[a]);
			}
			const float start = target - fmaxf(0, fminf(limitRpm * 0.12f, rise * 0.25f));
			flashing = in.rpm >= (flashing ? start - limitRpm * 0.03f : start);
		}
		if (now - storeTime < 30000) return false;
		storeTime = now;
		return store();
	}

private:
	static constexpr int BINS = 50, SUMS = 9, WINDOW = 15, STEP = 5;
	static constexpr float GRAVITY = 9.81f, ROLLING = 0.15f, MAX_WEIGHT = 30;
	static constexpr double DRAG = 4e-4, INERTIA = 1e-6; // typical values until measured

	int32_t ids[WINDOW + 1] = {};
	float rpms[WINDOW + 1] = {}, speeds[WINDOW + 1] = {}, heights[WINDOW + 1] = {};
	int count = 0, sinceSample = 0, fresh = 0, half = 0, gear = 0, gameMax = 0, limitRpm = 0;
	int32_t lastId = 0, gearId = 0, car = 0;
	uint32_t storeTime = 0;
	bool flashing = false;
	// Two halves, filled in turn: where they disagree the result is not reliable yet. Per RPM range:
	// weight, y, d, q and the products dd, qq, dq, yd, yq for y = P - DRAG d - INERTIA q y.
	float sums[2][BINS][SUMS] = {};
	float ratios[GEARS] = {}, perSpeed[GEARS] = {}; // RPM per m/s
	int points[GEARS] = {}, spreads[GEARS] = {};
	bool isReady[GEARS] = {}, live[GEARS] = {};

	int lastNeeded() const
	{
		const int last = static_cast<int>(BINS * 0.93f * limitRpm / gameMax);
		return last < BINS - 1 ? last : BINS - 1;
	}

	void clear()
	{
		memset(sums, 0, sizeof(sums));
		memset(ratios, 0, sizeof(ratios));
		memset(perSpeed, 0, sizeof(perSpeed));
		memset(isReady, 0, sizeof(isReady));
	}

	void add(int32_t id, float rpm, float speed, float height)
	{
		if (count > WINDOW)
		{
			memmove(ids, ids + 1, WINDOW * sizeof(ids[0]));
			memmove(rpms, rpms + 1, WINDOW * sizeof(rpms[0]));
			memmove(speeds, speeds + 1, WINDOW * sizeof(speeds[0]));
			memmove(heights, heights + 1, WINDOW * sizeof(heights[0]));
			count = WINDOW;
		}
		ids[count] = id; rpms[count] = rpm; speeds[count] = speed; heights[count++] = height;
		if (count <= WINDOW || ++sinceSample < STEP) return;
		sinceSample = 0;
		for (int i = 1; i < count; ++i)
			if (rpms[i] < rpms[i - 1] - limitRpm * 0.002f) return; // limiter or slip
		if (limitRpm <= 0 || rpm > limitRpm * 0.995f) return;
		const float time = (ids[WINDOW] - ids[0]) / 60.0f;
		if (time <= 0 || time > 0.5f) return;
		float v = 0, r = 0, tm = 0, h = 0;
		for (int i = 0; i < count; ++i)
		{
			v += speeds[i] / count; r += rpms[i] / count; h += heights[i] / count;
			tm += (ids[i] - ids[0]) / 60.0f / count;
		}
		// Least squares is calmer than the difference of the two ends.
		float st = 0, sv = 0, sh = 0;
		for (int i = 0; i < count; ++i)
		{
			const float t = (ids[i] - ids[0]) / 60.0f - tm;
			st += t * t; sv += t * (speeds[i] - v); sh += t * (heights[i] - h);
		}
		const float climb = sh / st / v;
		if (fabsf(climb) > 0.3f) return; // a jump or a kerb
		const float y = (sv / st + GRAVITY * climb + ROLLING) * v, perV = r / v;
		const int bin = static_cast<int>(r / gameMax * BINS);
		if (!(y > 0) || bin < 0 || bin >= BINS) return;
		const bool first = perSpeed[gear] == 0;
		perSpeed[gear] += (first ? 1 : 0.1f) * (perV - perSpeed[gear]);
		const float d = v * v * v, q = perV * perV;
		float *s = sums[half][bin];
		if (s[0] >= MAX_WEIGHT) for (int i = 0; i < SUMS; ++i) s[i] *= (MAX_WEIGHT - 1) / MAX_WEIGHT;
		const float add[SUMS] = {1, y, d, q, d * d, q * q, d * q, y * d, y * q};
		for (int i = 0; i < SUMS; ++i) s[i] += add[i];
		if (first || ++fresh >= 6) solve();
	}

	// Power curve, drag and inertia from one or both halves.
	struct Engine
	{
		const ShiftPoint &p;
		float curve[BINS];
		bool known[BINS];
		float drag = DRAG, inertia = INERTIA;
		int last = 0;

		Engine(const ShiftPoint &point, const float (*a)[SUMS], const float (*b)[SUMS]) : p(point)
		{
			const auto sum = [&](int i, int j) { return a[i][j] + (b ? b[i][j] : 0.0f); };
			// The same RPM in different gears separates drag and inertia from the power of the engine.
			double dd = 0, qq = 0, dq = 0, yd = 0, yq = 0, level = 0, weight = 0;
			for (int i = 0; i < BINS; ++i)
			{
				const double n = sum(i, 0);
				if (n < 1) continue;
				const double y = sum(i, 1), d = sum(i, 2), q = sum(i, 3), m = y / n;
				dd += sum(i, 4) - d * d / n; qq += (sum(i, 5) - q * q / n) * m * m; dq += (sum(i, 6) - d * q / n) * m;
				yd += sum(i, 7) - y * d / n; yq += (sum(i, 8) - y * q / n) * m;
				level += y; weight += n;
			}
			// Typical values count as much as a few measurements.
			const double deviation = weight > 0 ? level / weight * 0.04 : 1, noise = deviation * deviation;
			const double pd = noise / (1.5e-4 * 1.5e-4), pq = noise / (1e-6 * 1e-6);
			const double k = dd + pd, c = qq + pq, e = -yd + pd * DRAG, f = -yq + pq * INERTIA, det = k * c - dq * dq;
			if (det > 0)
			{
				drag = fmin(2.5e-3, fmax(5e-5, (e * c - dq * f) / det));
				inertia = fmin(4e-6, fmax(0, (k * f - dq * e) / det));
			}
			float power[BINS];
			for (int j = 0; j < BINS; ++j)
			{
				const float n = sum(j, 0);
				power[j] = n < 0.5f ? 0 : (sum(j, 1) + drag * sum(j, 2) + inertia * sum(j, 3) * sum(j, 1) / n) / n;
			}
			static const float bell[6] = {1, 0.8007374f, 0.4111123f, 0.1353353f, 0.0285655f, 0.0038659f};
			for (int i = 0; i < BINS; ++i)
			{
				float w = 0, near = 0, sx = 0, sy = 0, sxx = 0, sxy = 0;
				for (int j = i > 5 ? i - 5 : 0; j < BINS && j < i + 6; ++j)
				{
					const float n = sum(j, 0);
					if (n < 0.5f) continue;
					const int x = j - i, far = x < 0 ? -x : x;
					const float g = n * bell[far];
					if (far <= 2) near += n;
					w += g; sx += g * x; sy += g * power[j]; sxx += g * x * x; sxy += g * x * power[j];
				}
				known[i] = near >= 3;
				if (known[i]) last = i;
				const float spread = w * sxx - sx * sx;
				curve[i] = w <= 0 ? 0 : spread > w * w * 0.2f ? (sy * sxx - sx * sxy) / spread : sy / w;
			}
		}

		// Power at this RPM divided by the mass, or -1 when it was not measured.
		float at(float rpm) const
		{
			const float x = rpm / p.gameMax * BINS - 0.5f;
			int i = static_cast<int>(floorf(x));
			if (i < 0) i = 0;
			if (i > BINS - 2) i = BINS - 2;
			if (last < p.lastNeeded()) return -1;
			if (i + 1 > last) i = last - 1; // the last few percent before the limiter: continue the line
			if (i < 0 || !known[i] || !known[i + 1]) return -1;
			return curve[i] + (curve[i + 1] - curve[i]) * (x - i);
		}

		// Where the gain of staying in this gear, added up from the highest power on, is largest.
		int crossing(int g) const
		{
			const float limit = p.limitRpm, step = limit * 0.0025f, end = limit * 0.99f;
			float best = 0, top = 0;
			for (float rpm = limit * 0.6f; rpm <= end; rpm += step)
			{
				const float power = at(rpm);
				if (power > top) { top = power; best = rpm; }
			}
			if (best == 0) return UNKNOWN;
			const float perV = p.rpmPerSpeed(g), next = p.rpmPerSpeed(g + 1);
			const float e1 = 1 + inertia * perV * perV, e2 = 1 + inertia * next * next;
			float sum = 0;
			top = 0;
			for (float rpm = best; rpm <= end; rpm += step)
			{
				const float v = rpm / perV, air = drag * v * v * v, here = at(rpm), there = at(v * next);
				if (here < 0) return UNKNOWN;
				if (there < 0)
				{
					if (sum != 0 || rpm > limit * 0.9f) return UNKNOWN;
					best = rpm;
					continue;
				}
				sum += (here - air) / e1 - (there - air) / e2;
				if (sum >= top) { top = sum; best = rpm; }
			}
			return static_cast<int>(best);
		}
	};

	// Measured, or for a gear not driven yet from the telemetry, if that was right for all driven gears.
	float rpmPerSpeed(int g) const
	{
		if (perSpeed[g] > 0 || ratios[g] <= 0) return perSpeed[g];
		float low = 1e9f, high = 0, near = 0;
		int distance = 99;
		for (int i = 1; i < GEARS; ++i)
		{
			if (perSpeed[i] <= 0 || ratios[i] <= 0) continue;
			const float scale = perSpeed[i] / ratios[i];
			low = fminf(low, scale); high = fmaxf(high, scale);
			const int far = i > g ? i - g : g - i;
			if (far < distance) { distance = far; near = scale; }
		}
		return high > 0 && high < low * 1.05f ? near * ratios[g] : 0;
	}

	void solve()
	{
		fresh = 0;
		int result[3][GEARS] = {};
		// One after the other, because each needs memory on the stack.
		for (int part = 0; part < 3 && limitRpm > 0 && gameMax > 0; ++part)
		{
			const Engine engine(*this, sums[part == 2 ? 1 : 0], part == 0 ? sums[1] : nullptr);
			for (int g = 1; g < GEARS - 1; ++g)
			{
				if (ratios[g] <= 0 || ratios[g + 1] <= 0) continue;
				const float here = rpmPerSpeed(g), next = rpmPerSpeed(g + 1);
				if (here > 0 && next > 0 && next < here) result[part][g] = engine.crossing(g);
			}
		}
		for (int g = 1; g < GEARS; ++g)
		{
			const bool was = live[g];
			points[g] = result[0][g];
			spreads[g] = 0;
			isReady[g] = live[g] = false;
			if (limitRpm <= 0 || ratios[g] <= 0) continue;
			if (g == GEARS - 1 || ratios[g + 1] <= 0) { points[g] = TOP_GEAR; isReady[g] = true; continue; }
			if (!result[0][g] || !result[1][g] || !result[2][g]) continue;
			const int difference = result[1][g] - result[2][g];
			spreads[g] = (difference < 0 ? -difference : difference) / 2;
			isReady[g] = live[g] = spreads[g] <= limitRpm * (was ? 0.05f : 0.03f);
		}
		recall();
	}

	uint16_t checksum() const
	{
		uint32_t sum = 7;
		for (int g = 1; g < GEARS; ++g) sum = sum * 31 + static_cast<uint32_t>(lroundf(ratios[g] * 1000));
		return static_cast<uint16_t>(sum ^ (sum >> 16));
	}

	Stored *find()
	{
		for (Stored &entry : stored)
			if (gameMax > 0 && entry.gameMax == gameMax && entry.car == car && entry.ratios == checksum()) return &entry;
		return nullptr;
	}

	// Until the car is measured again, the points of an earlier drive are used.
	void recall()
	{
		const Stored *old = find();
		if (!old) return;
		for (int g = 1; g < GEARS; ++g)
			if (!isReady[g] && old->points[g - 1] > 0 && old->points[g - 1] <= limitRpm)
			{
				points[g] = old->points[g - 1];
				isReady[g] = true;
			}
	}

	bool store()
	{
		bool any = false;
		for (int g = 1; g < GEARS; ++g) any = any || live[g];
		if (!any) return false;
		Stored *entry = find();
		if (!entry)
		{
			// The most recent car comes first; the oldest one leaves.
			memmove(stored + 1, stored, sizeof(stored) - sizeof(stored[0]));
			entry = stored;
			*entry = {car, static_cast<uint16_t>(gameMax), checksum(), {}};
		}
		bool changed = false;
		for (int g = 1; g < GEARS; ++g)
		{
			const int difference = points[g] - entry->points[g - 1];
			if (!live[g] || (difference > -30 && difference < 30)) continue;
			entry->points[g - 1] = points[g];
			changed = true;
		}
		return changed;
	}
};
