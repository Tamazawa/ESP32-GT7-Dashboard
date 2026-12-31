#pragma once
// 800x480 panels: the 320x240 themes and menus draw into an off-screen canvas,
// which is enlarged 2x (Scale2x edge smoothing) and centred on the panel. Only
// changed rows are transferred. The Wide theme bypasses this and draws natively.
#include <LovyanGFX.hpp>
#include <new>

// Built in init(), not as a static object: the driver's constructor uses the
// FPU, which is not guaranteed to be enabled while global constructors run.
alignas(LGFX) static uint8_t panelStorage[sizeof(LGFX)];
static LGFX &panel = *reinterpret_cast<LGFX *>(panelStorage);

enum class ScreenTint : uint8_t { None, RedOnDark, RedOnLight };

class DashCanvas : public lgfx::LGFX_Sprite
{
public:
	static constexpr int W = 320, H = 240, SCALE = 2;
	static constexpr int OFFSET_X = (800 - W * SCALE) / 2;

	bool init()
	{
		new (panelStorage) LGFX();
		panel.init();
		panel.setRotation(0);
		panel.fillScreen(TFT_BLACK);
		setPsram(true);
		setColorDepth(16);
		shadow = static_cast<uint16_t *>(ps_malloc(W * H * 2));
		return createSprite(W, H) != nullptr && shadow != nullptr;
	}
	void setRotation(uint8_t) {}
	void setBrightness(uint8_t value) { panel.setBrightness(value); }

	bool getTouch(uint16_t *x, uint16_t *y)
	{
		uint16_t px = 0, py = 0;
		if (!panel.getTouch(&px, &py)) return false;
		*x = constrain((static_cast<int>(px) - OFFSET_X) / SCALE, 0, W - 1);
		*y = constrain(static_cast<int>(py) / SCALE, 0, H - 1);
		return true;
	}

	// Side bars use the theme background so the picture fills the panel.
	void present(bool force, ScreenTint tint, uint16_t background)
	{
		const uint16_t *source = static_cast<const uint16_t *>(getBuffer());
		if (!source || !shadow) return;
		if (tint != lastTint || background != lastBackground) force = true;
		lastTint = tint;
		lastBackground = background;

		bool changed[H];
		for (int y = 0; y < H; ++y)
		{
			changed[y] = force || memcmp(source + y * W, shadow + y * W, W * 2) != 0;
			if (changed[y]) memcpy(shadow + y * W, source + y * W, W * 2);
		}
		if (force)
		{
			const uint16_t bar = tinted(background, tint);
			panel.fillRect(0, 0, OFFSET_X, 480, bar);
			panel.fillRect(800 - OFFSET_X, 0, OFFSET_X, 480, bar);
		}

		static uint16_t rows[3][W];
		static uint16_t out[2][W * SCALE];
		int loaded[3] = {-1, -1, -1};
		for (int y = 0; y < H; ++y)
		{
			// Smoothing reads the neighbouring rows, so they refresh as well.
			if (!(changed[y] || (y > 0 && changed[y - 1]) ||
				(y < H - 1 && changed[y + 1]))) continue;
			const uint16_t *line[3];
			for (int k = 0; k < 3; ++k)
			{
				const int sy = constrain(y + k - 1, 0, H - 1), slot = sy % 3;
				if (loaded[slot] != sy)
				{
					loadRow(rows[slot], shadow + sy * W, tint);
					loaded[slot] = sy;
				}
				line[k] = rows[slot];
			}
			for (int x = 0; x < W; ++x)
			{
				const uint16_t p = line[1][x], up = line[0][x], down = line[2][x];
				const uint16_t left = x ? line[1][x - 1] : p;
				const uint16_t right = x < W - 1 ? line[1][x + 1] : p;
				const bool smooth = up != down && left != right;
				out[0][x * 2] = smooth && left == up ? left : p;
				out[0][x * 2 + 1] = smooth && up == right ? right : p;
				out[1][x * 2] = smooth && left == down ? left : p;
				out[1][x * 2 + 1] = smooth && down == right ? right : p;
			}
			panel.pushImage(OFFSET_X, y * SCALE, W * SCALE, SCALE,
				reinterpret_cast<const lgfx::swap565_t *>(out));
		}
	}

private:
	uint16_t *shadow = nullptr;
	ScreenTint lastTint = ScreenTint::None;
	uint16_t lastBackground = 0;

	static uint16_t tinted(uint16_t c, ScreenTint tint)
	{
		if (tint == ScreenTint::RedOnDark) // black becomes red, text stays bright
			return c | 0xE800;
		if (tint == ScreenTint::RedOnLight) // paper becomes red, ink stays dark
		{
			const int r = c >> 11;
			return (min(31, r * r / 12) << 11) | (((c >> 5) & 63) >> 3 << 5) | ((c & 31) >> 3);
		}
		return c;
	}
	static void loadRow(uint16_t *to, const uint16_t *from, ScreenTint tint)
	{
		memcpy(to, from, W * 2);
		if (tint == ScreenTint::None) return;
		for (int x = 0; x < W; ++x)
			to[x] = __builtin_bswap16(tinted(__builtin_bswap16(to[x]), tint));
	}
};

static DashCanvas tft;
