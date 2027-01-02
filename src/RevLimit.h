#pragma once
#include <stdint.h>

// Finds the real rev limiter of a car. The maximum RPM that GT7 sends is right
// for many cars, but some hit the limiter well below it. The limiter is easy to
// recognise: on full throttle in one gear the RPM climb quickly and then stop
// from one moment to the next. At top speed they level off slowly instead.
// The value is stored per car, so it has to be measured only once.
class RevLimit
{
public:
	static constexpr int CARS = 64;
	struct Entry { int32_t car; uint16_t gameMax, limit; };
	Entry entries[CARS] = {};

	struct Input
	{
		float rpm;
		int gear;            // 1 to 8; anything else is not driving forward
		float throttle;      // 0 to 1
		float speed;         // m/s
		float wheelSpeed;    // m/s, fastest wheel
		bool clutch, tcs;
		int32_t car;
		int gameMax;
	};

	// Limit for this car: measured when known, otherwise the value of the game.
	int limit() const { return measured ? measured : gameMax; }
	bool isMeasured() const { return measured > 0; }

	// Returns true when a new value was stored.
	bool update(const Input &in, uint32_t now)
	{
		if (in.car != car || in.gameMax != gameMax)
		{
			car = in.car;
			gameMax = in.gameMax; // also changes after an engine swap
			measured = find();
			gear = 0;
		}
		// Wheelspin, a slipping clutch and traction control also stop the RPM.
		const bool pulling = gameMax > 0 && in.gear >= 1 && in.gear <= 8 &&
			in.throttle >= 0.9f && !in.clutch && !in.tcs && in.speed > 5.0f &&
			in.wheelSpeed < in.speed * 1.12f;
		if (!pulling || in.gear != gear || now - previous > 400)
		{
			gear = pulling ? in.gear : 0;
			start = peak = in.rpm;
			steps = above = 0;
			previous = now;
			if (gear) addStep(now, in.rpm);
			return false;
		}
		previous = now;
		if (in.rpm > peak) peak = in.rpm;
		if (in.rpm > step(0).rpm + gameMax * 0.004f) addStep(now, in.rpm);
		if (peak - start < gameMax * 0.05f || peak < gameMax * 0.6f) return false;

		// Above the stored value and still climbing: it was too low.
		above = measured && in.rpm > measured * 1.01f ? above + 1 : 0;
		if (above >= 3) return store(peak);

		const bool stopped = now - step(0).time >= 220 && in.rpm >= peak * 0.95f;
		if (!stopped || climb() < gameMax * 0.04f) return false;
		return peak > measured + 20 ? store(peak) : false;
	}

private:
	static constexpr int STEPS = 16;
	struct Step { uint32_t time; float rpm; };
	Step ring[STEPS] = {};
	int steps = 0, above = 0, gear = 0, measured = 0, gameMax = 0;
	int32_t car = 0;
	float start = 0, peak = 0;
	uint32_t previous = 0;

	const Step &step(int back) const { return ring[(steps - 1 - back + STEPS * 2) % STEPS]; }
	void addStep(uint32_t time, float rpm)
	{
		ring[steps % STEPS] = {time, rpm};
		if (++steps >= STEPS * 2) steps -= STEPS;
	}

	// RPM per second between about 95% and 98.5% of the peak. The last steps do
	// not count: near the limiter they can be a few stray RPM far apart in time.
	float climb() const
	{
		const int count = steps < STEPS ? steps : STEPS;
		int last = 0;
		while (last < count - 2 && step(last).rpm > peak * 0.985f) ++last;
		int first = last + 1;
		while (first < count - 1 && step(first).rpm > peak * 0.95f) ++first;
		if (first >= count) return 0;
		const uint32_t time = step(last).time - step(first).time;
		return time ? (step(last).rpm - step(first).rpm) * 1000.0f / time : 0;
	}

	int find() const
	{
		for (const Entry &e : entries)
			if (e.limit && e.car == car && e.gameMax == gameMax) return e.limit;
		return 0;
	}

	// The most recent car comes first; the oldest one drops out.
	bool store(float rpm)
	{
		measured = static_cast<int>(rpm + 0.5f);
		int i = 0;
		while (i < CARS - 1 && entries[i].limit &&
			!(entries[i].car == car && entries[i].gameMax == gameMax)) ++i;
		for (; i > 0; --i) entries[i] = entries[i - 1];
		entries[0] = {car, static_cast<uint16_t>(gameMax), static_cast<uint16_t>(measured)};
		return true;
	}
};
