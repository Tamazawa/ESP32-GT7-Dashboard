#pragma once
// Selectable picture behind every theme. The themes draw on pure black; while a
// dashboard is being drawn, this layer shows the picture wherever a pixel is
// pure black. Text that must stay black on a coloured field uses DASH_INK.
#if defined(DISPLAY_PANEL_800X480)
#include "backgrounds/Backgrounds800.h"
#else
#include "backgrounds/Backgrounds320.h"
#endif

static constexpr uint16_t DASH_INK = 0x0020;

class DashBackground
{
	struct Picture
	{
		const char *name;
		const uint8_t *data;
#if defined(DISPLAY_PANEL_800X480)
		uint32_t size;
#else
		const uint8_t *palette;
#endif
	};
#if defined(DISPLAY_PANEL_800X480)
#define DASH_PICTURE(label, id) {label, BG_##id, sizeof(BG_##id)}
#else
#define DASH_PICTURE(label, id) {label, BG_##id, BG_##id##_PALETTE}
#endif
	static const Picture &picture(uint8_t index)
	{
		static const Picture pictures[] = {
			{"NO BACKGROUND", nullptr, 0},
			DASH_PICTURE("SUNSET", SUNSET),
			DASH_PICTURE("NIGHT CITY", NIGHT),
			DASH_PICTURE("CARBON", CARBON),
			DASH_PICTURE("HEADLIGHTS", LIGHTS),
			DASH_PICTURE("FLAG", FLAG),
			DASH_PICTURE("TUNNEL", TUNNEL),
		};
		return pictures[index < COUNT ? index : 0];
	}

public:
	// Stored by position: add new pictures at the end.
	static constexpr uint8_t COUNT = 7;
	bool visible = false;

	static const char *name(uint8_t index) { return picture(index).name; }
	uint8_t current() const { return selected; }
	bool showing() const { return visible && loaded; }

	void select(uint8_t index)
	{
		selected = index < COUNT ? index : 0;
		const Picture &p = picture(selected);
		loaded = false;
		if (!p.data) return;
#if defined(DISPLAY_PANEL_800X480)
		if (!image.getBuffer())
		{
			image.setPsram(true);
			image.setColorDepth(16);
			if (!image.createSprite(800, 480)) return;
		}
		loaded = image.drawJpg(p.data, p.size, 0, 0);
#else
		pixels = p.data;
		colors = reinterpret_cast<const uint16_t *>(p.palette);
		loaded = true;
#endif
	}

	// Replaces black in one row of display pixels (RGB565, big-endian).
	void fill(int x, int y, int count, uint16_t *row) const
	{
#if defined(DISPLAY_PANEL_800X480)
		const uint16_t *from = static_cast<const uint16_t *>(
			const_cast<LGFX_Sprite &>(image).getBuffer()) + y * 800 + x;
		for (int i = 0; i < count; ++i) if (!row[i]) row[i] = from[i];
#elif defined(DISPLAY_PANEL_3248S035)
		const uint8_t *from = pixels + (13 + y * 2 / 3) * 320;
		for (int i = 0; i < count; ++i) if (!row[i]) row[i] = colors[from[(x + i) * 2 / 3]];
#else
		const uint8_t *from = pixels + y * 320 + x;
		for (int i = 0; i < count; ++i) if (!row[i]) row[i] = colors[from[i]];
#endif
	}

private:
	uint8_t selected = 0;
	bool loaded = false;
#if defined(DISPLAY_PANEL_800X480)
	LGFX_Sprite image;
#else
	const uint8_t *pixels = nullptr;
	const uint16_t *colors = nullptr;
#endif
};

static DashBackground background;
