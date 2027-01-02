// g++ -std=c++11 -Isrc tests/livedelta.cpp -o /tmp/livedelta && /tmp/livedelta
#include "LiveDelta.h"
#include <cstdio>
#include <cstdlib>
#include <vector>
#define CHECK(c) do { if (!(c)) { printf("line %d: %s\n", __LINE__, #c); exit(1); } } while (0)

static LiveDelta d;
struct Track { float size; int shape; };
static void at(const Track &t, double s, double side, float &x, float &z)
{
	auto f = [&](double a, double &px, double &pz) {
		if (t.shape == 0) { px = cos(a) * (1 + .25 * cos(3 * a)); pz = .6 * sin(a) * (1 + .2 * sin(2 * a)); }
		else { px = sin(a); pz = .5 * sin(2 * a); } // figure of eight
		px *= t.size; pz *= t.size; };
	double a = s * 2 * M_PI, x0, z0, x1, z1; f(a, x0, z0); f(a + 1e-4, x1, z1);
	const double l = hypot(x1 - x0, z1 - z0);
	x = x0 - (z1 - z0) / l * side + 300; z = z0 + (x1 - x0) / l * side - 200;
}
// progress along the lap after time u (0..1): speed changes like a real lap
static double along(double u) { return u + .012 * sin(u * 2 * M_PI * 9) / 9 * 5; }
struct Lap { double seconds, shape; };
static double progress(const Lap &l, double t) { const double u = t / l.seconds; return along(u) + l.shape * sin(2 * M_PI * u); }
static double timeAt(const Lap &l, double s) { double a = 0, b = l.seconds; for (int i = 0; i < 50; ++i) { double m = (a + b) / 2; (progress(l, m) < s ? a : b) = m; } return a; }

static double worst; static int shown, total;
static void drive(const Track &t, const Lap &l, int lap, int last, int best, int car, const Lap *ref, double side = 0, double until = 1e9,
	int lastOld = -2, int bestOld = -2, double lastDelay = 0, double bestDelay = 0)
{
	worst = 0; shown = total = 0;
	for (double s = .004; s < l.seconds && s < until; s += 1 / 60.0)
	{
		float x, z; const double p = progress(l, s); at(t, p, side * sin(p * 40), x, z);
		d.update(x, z, (int)(s * 1000), lap,
			lastOld > -2 && s < lastDelay ? lastOld : last, bestOld > -2 && s < bestDelay ? bestOld : best, car); ++total;
		if (!d.valid()) continue;
		++shown;
		if (ref && s >= bestDelay) { const double e = fabs(d.milliseconds() / 1000.0 - (s - timeAt(*ref, p))); if (e > worst) worst = e; }
	}
}
int main()
{
	const Lap slow{92, 0}, fast{90, .004}, mid{91, -.003};
	for (Track t : {Track{800, 0}, Track{3600, 0}, Track{900, 1}})
	{
		d.reset();
		drive(t, slow, 1, -1, -1, 7, nullptr); CHECK(shown == 0);          // nothing to compare yet
		drive(t, fast, 2, 92000, 92000, 7, &slow, 4); CHECK(shown > total * .99);
		printf("size %.0f shape %d: error %.0f ms", t.size, t.shape, worst * 1000); CHECK(worst < .06);
		drive(t, mid, 3, 90000, 90000, 7, &fast, 4); CHECK(shown > total * .99); printf(", %.0f ms", worst * 1000); CHECK(worst < .06);
		drive(t, mid, 4, 91000, 90000, 7, &fast, 0); printf(", %.0f ms\n", worst * 1000); CHECK(worst < .06); // slower lap did not replace it
		// retry in the middle of a lap
		drive(t, slow, 1, 91000, 90000, 7, &fast, 0, 30); CHECK(worst < .06);
		drive(t, slow, 1, 91000, 90000, 7, &fast, 0); CHECK(shown > total * .99 && worst < .06);
		// another circuit with the same car: no delta for a lap, then a new reference
		const Track other{t.size * 1.7f, 1 - t.shape};
		drive(other, slow, 1, 91000, 90000, 7, nullptr); CHECK(shown < total / 4);
		drive(other, mid, 2, 92000, 90000, 7, &slow); CHECK(shown > total * .99 && worst < .06);
		// another car, or a new session
		drive(other, mid, 3, 92000, 90000, 8, nullptr); CHECK(shown == 0);
		drive(other, mid, 4, 91000, 90000, 8, &mid); CHECK(shown > total * .99);
		drive(other, mid, 1, -1, -1, 8, nullptr); CHECK(shown == 0);
	}
	// Time trial. The game gives the time of every lap, but an invalid one never becomes the best lap.
	for (double delay : {0.0, .05, 1.0, 4.0})
	{
		const Track t{800, 0}; const Lap cut{85, .003}, best{89, -.002};
		d.reset();
		drive(t, cut, 1, -1, -1, 7, nullptr);
		drive(t, slow, 2, 85000, -1, 7, nullptr, 0, 1e9, -1, -1, delay, 0); CHECK(shown == 0);           // only an invalid lap so far
		drive(t, cut, 3, 92000, 92000, 7, &slow, 0, 1e9, 85000, -1, delay / 2, delay); CHECK(shown > total * .9 && worst < .06);
		drive(t, mid, 4, 85000, 92000, 7, &slow, 0, 1e9, 92000, 92000, delay, 0); CHECK(shown > total * .99 && worst < .06); // the shortcut is not used
		drive(t, best, 5, 91000, 91000, 7, &mid, 0, 1e9, 85000, 92000, delay / 2, delay); CHECK(shown > total * .99 && worst < .06);
		drive(t, mid, 6, 89000, 89000, 7, &best, 0, 1e9, 91000, 91000, 0, delay); CHECK(shown > total * .99 && worst < .06);
		drive(t, mid, 7, 91000, 89000, 7, &best, 0, 1e9, 89000, 89000, delay, 0); CHECK(shown > total * .99 && worst < .06);
		// a shortcut that is almost as fast as the best lap
		const Lap near{88.9, .003};
		drive(t, near, 8, 91000, 89000, 7, &best); CHECK(worst < .06);
		drive(t, mid, 9, 88900, 89000, 7, &best, 0, 1e9, 91000, 89000, delay, 0); CHECK(shown > total * .99 && worst < .06);
		// the best lap is from before the dashboard was switched on
		d.reset();
		drive(t, mid, 3, 95000, 89000, 7, nullptr);
		drive(t, slow, 4, 91000, 89000, 7, &mid, 0, 1e9, 95000, 89000, delay, 0); CHECK(shown > total * .9);
	}
	d.reset(); d.update(0, 0, -1, 0, -1, -1, 1); CHECK(!d.valid());
	d.update(NAN, 0, 5, 1, -1, -1, 1); CHECK(!d.valid());
	printf("live delta ok, %u bytes\n", (unsigned)sizeof(d));
}
