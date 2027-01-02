#pragma once
#include <math.h>
#include <stdint.h>

// Live lap delta for GT7. The game sends the position of the car and the current
// lap time, but no delta. The fastest complete lap seen so far is stored as a
// list of positions and times; the current position is projected on that line
// and the two lap times are compared there. Memory use is fixed.
//
// GT7 does not mark invalid laps (track limits in a time trial), but it never makes
// one the best lap. So a lap faster than the best lap of the game only becomes the
// reference once the game takes it as best lap, which can be a moment after the line.
class LiveDelta
{
public:
	void reset()
	{
		referenceCount = 0;
		recordCount = 0;
		recording = active = located = pending = false;
		lap = -1; car = 0; hadBest = false;
	}

	bool valid() const { return located; }
	bool hasReference() const { return referenceCount > 1; }
	int32_t milliseconds() const { return delta; }

	void update(float x, float z, int32_t lapTime, int16_t lapCount,
		int32_t lastLap, int32_t bestLap, int32_t carCode)
	{
		if (!isfinite(x) || !isfinite(z)) return;
		// A new car or a cleared best lap means a new session.
		if (carCode != car || (hadBest && bestLap <= 0))
		{
			reset();
			car = carCode;
		}
		hadBest = bestLap > 0;
		if (lapTime < 0 || lapCount < 1)
		{
			active = located = recording = pending = false;
			lap = lapCount;
			lastBefore = lastLap;
			return;
		}

		if (!active || lapCount != lap || lapTime < previousTime)
		{
			const bool next = active && lapCount == lap + 1;
			pending = false;
			if (next && recording) finishLap(x, z);
			startLap(x, z, lapTime, next || lapTime < 500);
			lap = lapCount;
		}
		else
		{
			// Faster than any car: the player was moved, for example by a retry.
			const float moved = distance(x - previousX, z - previousZ);
			if (moved > 60.0f + 0.15f * (lapTime - previousTime))
				recording = located = searching = false;
		}
		previousX = x; previousZ = z; previousTime = lapTime;
		if (pending) decide(x, z, lapTime, lastLap, bestLap);
		if (!pending) lastBefore = lastLap;
		if (recording) record(x, z, lapTime);
		compare(x, z, lapTime);
	}

private:
	static constexpr int CAPACITY = 600;
	static constexpr float UNIT = 0.5f;         // metres per stored step
	static constexpr float MAX_OFFSET = 30.0f;  // metres from the reference line
	struct Point { int16_t x, z; uint32_t time; };

	// The start of the next lap, while it is not decided what happens to the last one.
	static constexpr int START = 64, DECIDE_MS = 6000;
	struct { float x, z; int32_t time; } start[START];
	bool pending = false, pendingOther = false;
	int startCount = 0, pendingCount = 0;
	int32_t pendingDuration = 0, lastBefore = 0;

	Point buffers[2][CAPACITY];
	int referenceBuffer = 0, referenceCount = 0, recordCount = 0;
	float originX[2] = {}, originZ[2] = {};
	float spacing = 10.0f;
	bool recording = false, active = false, located = false, searching = false;
	bool hadBest = false;
	int16_t lap = -1;
	int32_t car = 0, previousTime = 0, delta = 0, referenceDuration = 0;
	float previousX = 0, previousZ = 0;
	int cursor = 0;
	uint32_t compared = 0, matched = 0;

	static float distance(float x, float z) { return sqrtf(x * x + z * z); }

	void startLap(float x, float z, int32_t, bool complete)
	{
		active = true;
		recording = complete;
		recordCount = startCount = 0;
		spacing = 10.0f;
		if (!pending) { originX[!referenceBuffer] = x; originZ[!referenceBuffer] = z; }
		cursor = 0;
		located = false;
		// Without a known starting point a position could match the wrong part
		// of the lap, or another circuit, so such a lap is not compared.
		searching = complete;
		compared = matched = 0;
	}

	void store(float x, float z, int32_t time)
	{
		const int b = !referenceBuffer;
		const float sx = (x - originX[b]) / UNIT, sz = (z - originZ[b]) / UNIT;
		if (fabsf(sx) > 32000.0f || fabsf(sz) > 32000.0f) { recording = false; return; }
		buffers[b][recordCount++] = {static_cast<int16_t>(lroundf(sx)),
			static_cast<int16_t>(lroundf(sz)), static_cast<uint32_t>(time)};
	}

	void record(float x, float z, int32_t time)
	{
		if (pending)
		{
			if (startCount && distance(x - start[startCount - 1].x, z - start[startCount - 1].z) < spacing) return;
			start[startCount++] = {x, z, time}; // decide() ends this before it is full
			return;
		}
		const int b = !referenceBuffer;
		if (recordCount)
		{
			const Point &p = buffers[b][recordCount - 1];
			if (distance(x - originX[b] - p.x * UNIT, z - originZ[b] - p.z * UNIT) < spacing) return;
		}
		// One place stays free for the finish line.
		if (recordCount >= CAPACITY - 1)
		{
			int n = 0;
			for (int i = 0; i < recordCount; i += 2) buffers[b][n++] = buffers[b][i];
			recordCount = n;
			spacing *= 2;
		}
		store(x, z, time);
	}

	void finishLap(float x, float z)
	{
		pendingDuration = previousTime + 16;
		store(x, z, pendingDuration);
		if (!recording || recordCount < 10) return;
		pending = true;
		pendingCount = recordCount;
		pendingOther = compared > 0 && matched < compared / 2; // another circuit
	}

	void decide(float x, float z, int32_t lapTime, int32_t lastLap, int32_t bestLap)
	{
		const bool late = lapTime > DECIDE_MS || startCount >= START - 1;
		// The time of the finished lap can arrive a few packets after the lap number. Two laps
		// of exactly the same time look like a time that has not arrived, until it is late.
		const int32_t off = lastLap - pendingDuration;
		const bool known = lastLap > 0 && off < 1500 && off > -1500 && (lastLap != lastBefore || late);
		const bool best = known && bestLap == lastLap;
		const bool slower = known && bestLap > 0 && lastLap > bestLap; // no shortcut made it the fastest
		const bool untimed = late && lastLap <= 0 && bestLap <= 0;     // the game gives no lap times
		if (!best && !slower && !untimed && !late) return;
		pending = false;
		if (known) pendingDuration = lastLap;
		const bool same = hasReference() && !pendingOther && pendingDuration == referenceDuration;
		if ((best && !same) || ((slower || untimed) &&
			(!hasReference() || pendingOther || pendingDuration < referenceDuration)))
		{
			buffers[!referenceBuffer][pendingCount - 1].time = pendingDuration;
			referenceBuffer = !referenceBuffer;
			referenceCount = pendingCount;
			referenceDuration = pendingDuration;
			// Continue at the same place on the new line.
			cursor = 0;
			while (cursor < referenceCount - 2 &&
				buffers[referenceBuffer][cursor + 1].time < static_cast<uint32_t>(lapTime)) ++cursor;
		}
		recordCount = 0;
		originX[!referenceBuffer] = startCount ? start[0].x : x;
		originZ[!referenceBuffer] = startCount ? start[0].z : z;
		for (int i = 0; i < startCount && recording; ++i) store(start[i].x, start[i].z, start[i].time);
	}

	void compare(float x, float z, int32_t time)
	{
		located = false;
		if (!hasReference()) return;
		++compared;
		if (!searching) return;
		const Point *p = buffers[referenceBuffer];
		x = (x - originX[referenceBuffer]) / UNIT;
		z = (z - originZ[referenceBuffer]) / UNIT;
		const int from = cursor > 4 ? cursor - 4 : 0;
		const int ahead = referenceCount / 8 + 4;
		float best = MAX_OFFSET / UNIT; best *= best;
		int found = -1; float part = 0;
		for (int i = from; i < referenceCount - 1 && i < cursor + ahead; ++i)
		{
			const float dx = p[i + 1].x - p[i].x, dz = p[i + 1].z - p[i].z;
			const float length = dx * dx + dz * dz;
			if (length < 1.0f) continue;
			float k = ((x - p[i].x) * dx + (z - p[i].z) * dz) / length;
			k = k < 0 ? 0 : k > 1 ? 1 : k;
			const float ox = x - p[i].x - k * dx, oz = z - p[i].z - k * dz;
			const float off = ox * ox + oz * oz;
			if (off < best) { best = off; found = i; part = k; }
		}
		if (found < 0) return;
		cursor = found;
		located = true;
		++matched;
		const float reference = p[found].time + part * (static_cast<float>(p[found + 1].time) - p[found].time);
		delta = time - static_cast<int32_t>(lroundf(reference));
	}
};
