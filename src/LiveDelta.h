#pragma once
#include <math.h>
#include <stdint.h>

// Live lap delta for GT7. The game sends the position of the car and the current
// lap time, but no delta. The fastest complete lap seen so far is stored as a
// list of positions and times; the current position is projected on that line
// and the two lap times are compared there. Memory use is fixed.
class LiveDelta
{
public:
	void reset()
	{
		referenceCount = 0;
		recordCount = 0;
		recording = active = located = false;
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
			active = located = recording = false;
			lap = lapCount;
			return;
		}

		if (!active || lapCount != lap || lapTime < previousTime)
		{
			const bool next = active && lapCount == lap + 1;
			if (next && recording) finishLap(x, z, lastLap);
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
		if (recording) record(x, z, lapTime);
		compare(x, z, lapTime);
	}

private:
	static constexpr int CAPACITY = 600;
	static constexpr float UNIT = 0.5f;         // metres per stored step
	static constexpr float MAX_OFFSET = 30.0f;  // metres from the reference line
	struct Point { int16_t x, z; uint32_t time; };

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
		recordCount = 0;
		spacing = 10.0f;
		originX[!referenceBuffer] = x;
		originZ[!referenceBuffer] = z;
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

	void finishLap(float x, float z, int32_t lastLap)
	{
		// The official time can arrive a few packets late, so check it first.
		int32_t duration = previousTime + 16;
		if (lastLap > 0 && lastLap - duration < 1500 && duration - lastLap < 1500) duration = lastLap;
		store(x, z, duration);
		if (!recording || recordCount < 10) return;
		const bool otherCircuit = compared > 0 && matched < compared / 2;
		if (hasReference() && !otherCircuit && duration >= referenceDuration) return;
		referenceBuffer = !referenceBuffer;
		referenceCount = recordCount;
		referenceDuration = duration;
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
