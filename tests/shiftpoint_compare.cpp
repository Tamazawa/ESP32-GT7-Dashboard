// Runs recorded inputs (see the Android tests) through ShiftPoint.h and prints the points.
#include <stdio.h>
#include <chrono>
#include "../src/ShiftPoint.h"
static bool word(FILE *f, void *out) { unsigned char b[4]; if (fread(b, 1, 4, f) != 4) return false; unsigned v = b[0] << 24 | b[1] << 16 | b[2] << 8 | b[3]; memcpy(out, &v, 4); return true; }
int main(int n, char **a)
{
	for (int k = 1; k < n; ++k)
	{
		FILE *f = fopen(a[k], "rb");
		static ShiftPoint p; p = ShiftPoint();
		ShiftPoint::Input in; float r[8]; int flags, now, saves = 0; in.ratios = r;
		while (word(f, &in.id))
		{
			word(f, &in.rpm); word(f, &in.gear); for (float &x : r) word(f, &x);
			word(f, &flags); word(f, &in.speed); word(f, &in.height); word(f, &in.car); word(f, &in.gameMax); word(f, &in.limit); word(f, &now);
			in.full = flags & 1; in.slipping = flags & 2;
			saves += p.update(in, now);
		}
		fclose(f);
		printf("%s", a[k]);
		for (int g = 1; g < p.gears(); ++g) printf(" %d:%d", p.point(g), p.ready(g));
		// A restart: only the stored points are left.
		static ShiftPoint q; q = ShiftPoint(); memcpy(q.stored, p.stored, sizeof(p.stored));
		in.id = 1; in.ratios = r; q.update(in, 0);
		printf(" | saves %d restart", saves);
		for (int g = 1; g < q.gears(); ++g) printf(" %d:%d", q.point(g), q.ready(g));
		puts("");
	}
	printf("size %zu\n", sizeof(ShiftPoint));
}
