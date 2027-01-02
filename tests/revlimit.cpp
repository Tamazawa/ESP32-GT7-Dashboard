// g++ -std=c++11 -Isrc tests/revlimit.cpp -o /tmp/revlimit && /tmp/revlimit
#include "RevLimit.h"
#include <cmath>
#include <initializer_list>
#include <cstdio>
#include <cstdlib>
#define CHECK(c) do { if (!(c)) { printf("line %d: %s (limit %d)\n", __LINE__, #c, r.limit()); exit(1); } } while (0)
static RevLimit r;
static uint32_t now = 1000;
static float noise() { return (rand() % 21) - 10; }
// One pull in a gear: rate in RPM/s, limiter that cuts and recovers.
static bool pull(int car, int gameMax, float from, float rate, float limiter, float seconds,
	int period = 17, float dip = 120, int gear = 2, float slip = 1, float throttle = 1, float shiftAt = 1e9)
{
	bool stored = false; float rpm = from; bool cut = false;
	RevLimit::Input off{from, gear == 2 ? 3 : 2, 0, 20, 20, false, false, car, gameMax}; r.update(off, now);
	for (float t = 0; t < seconds; t += period / 1000.0f)
	{
		now += period;
		if (cut) { rpm -= dip * period / 40; if (rpm < limiter - dip) cut = false; }
		else { rpm += rate * period / 1000; if (rpm >= limiter) { rpm = limiter; cut = true; } }
		if (rpm > shiftAt) break;
		stored |= r.update({rpm + noise(), gear, throttle, 20 + t, (20 + t) * slip, false, false, car, gameMax}, now);
	}
	return stored;
}
int main()
{
	// Limiter below the value of the game, at different packet rates and cut depths.
	int car = 1;
	for (int seed = 0; seed < 300; ++seed) { srand(seed); r = RevLimit(); CHECK(pull(1, 8000, 4500, 600 + seed * 10, 7200, 7, 17 + seed % 40, 10 + seed)); CHECK(abs(r.limit() - 7200) < 60); }
	r = RevLimit();
	for (int period : {17, 34, 50}) for (float dip : {20.f, 120.f, 300.f}) for (float rate : {700.f, 1500.f, 4000.f})
	{
		CHECK(!(pull(car, 8000, 4500, rate, 99999, 8, period, dip, 2, 1, 1, 7000) ));  // upshift before the limiter
		CHECK(r.limit() == 8000);
		CHECK(pull(car, 8000, 4500, rate, 7200, 7, period, dip));
		CHECK(abs(r.limit() - 7200) < 60);
		++car;
	}
	// Known again after other cars; an engine swap starts over.
	pull(1, 8000, 4500, 1500, 99999, 1); CHECK(abs(r.limit() - 7200) < 60);
	pull(1, 9000, 4500, 1500, 99999, 1); CHECK(r.limit() == 9000);
	// Levelling off at top speed is not a limiter.
	r = RevLimit();
	RevLimit::Input in{5000, 6, 1, 60, 60, false, false, 5, 8000};
	for (float t = 0; t < 60; t += .017f) { now += 17; in.rpm = 7000 - 2000 * exp(-t / 6) + noise(); CHECK(!r.update(in, now)); }
	// Wheelspin, part throttle and braking neither.
	CHECK(!pull(5, 8000, 4500, 3000, 6000, 3, 17, 100, 1, 1.3f));
	CHECK(!pull(5, 8000, 4500, 1500, 6000, 3, 17, 100, 2, 1, .6f)); CHECK(r.limit() == 8000);
	// Too low a value corrects itself upwards.
	CHECK(pull(5, 8000, 4500, 1500, 6500, 3)); CHECK(r.limit() < 6600);
	pull(5, 8000, 4500, 1500, 7800, 4); CHECK(abs(r.limit() - 7800) < 60);
	// Over-revving on a downshift does not raise it.
	for (int i = 0; i < 40; ++i) { now += 17; r.update({9000.f - i * 30, 3, 1, 40, 40, false, false, 5, 8000}, now); }
	CHECK(abs(r.limit() - 7800) < 60);
	for (int c = 100; c < 200; ++c) CHECK(pull(c, 8000, 4500, 2000, 7300, 3)); // table stays bounded
	pull(199, 8000, 4500, 1000, 99999, .5); CHECK(r.isMeasured()); pull(100, 8000, 4500, 1000, 99999, .5); CHECK(!r.isMeasured());
	printf("rev limit ok, %u bytes\n", (unsigned)sizeof(r));
}
