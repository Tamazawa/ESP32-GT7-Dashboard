#pragma once
// A drawing surface in front of the real display. It adds the background
// picture, and on the 480x320 boards it also enlarges the 320x240 themes 4/3
// and centres them: without PSRAM there is no room for an off-screen picture.
//   DISPLAY_PANEL_800X480   native 800x480 themes, 1:1
//   DISPLAY_PANEL_3248S035  320x240 themes, enlarged 4/3
//   other boards            320x240 themes, 1:1
#include <LovyanGFX.hpp>
#include <lgfx/v1/panel/Panel_FlexibleFrameBuffer.hpp>

#if !defined(DISPLAY_PANEL_800X480)
static LGFX panel;
#endif
#include "Background.h"

class Panel_Composed : public lgfx::Panel_FlexibleFrameBuffer
{
public:
#if defined(DISPLAY_PANEL_800X480)
	static constexpr int W = 800, H = 480, OFFSET_X = 0;
	static constexpr int px(int x) { return x; }
	static constexpr int py(int y) { return y; }
#elif defined(DISPLAY_PANEL_3248S035)
	static constexpr int W = 320, H = 240, OFFSET_X = (480 - W * 4 / 3) / 2;
	static constexpr int px(int x) { return OFFSET_X + x * 4 / 3; }
	static constexpr int py(int y) { return y * 4 / 3; }
#else
	static constexpr int W = 320, H = 240, OFFSET_X = 0;
	static constexpr int px(int x) { return x; }
	static constexpr int py(int y) { return y; }
#endif

	Panel_Composed()
	{
		_cfg.panel_width = _cfg.memory_width = W;
		_cfg.panel_height = _cfg.memory_height = H;
		_cfg.readable = false;
		_cfg.bus_shared = false;
	}

	bool init(bool) override { setRotation(0); return true; }
	bool initTouch() override { return true; }
	void setBrightness(uint8_t value) override { panel.setBrightness(value); }
	void setRotation(uint_fast8_t) override { lgfx::Panel_FlexibleFrameBuffer::setRotation(0); }
	void beginTransaction() override { panel.startWrite(); }
	void endTransaction() override { panel.endWrite(); }

	// Coordinates of the real display.
	static void fillDisplay(int x, int y, int w, int h, uint16_t color)
	{
		if (w <= 0 || h <= 0) return;
		if (color || !background.showing()) { panel.fillRect(x, y, w, h, color); return; }
		panel.startWrite();
		panel.setAddrWindow(x, y, w, h);
		for (int i = 0; i < h; ++i)
		{
			memset(line, 0, w * 2);
			background.fill(x, y + i, w, line);
			panel.writePixels(reinterpret_cast<const lgfx::swap565_t *>(line), w);
		}
		panel.endWrite();
	}

	void writeImage(uint_fast16_t x, uint_fast16_t y, uint_fast16_t w, uint_fast16_t h,
		lgfx::pixelcopy_t *param, bool use_dma) override
	{
		if (param->transp != lgfx::pixelcopy_t::NON_TRANSP || _write_bits != 16)
		{
			lgfx::Panel_FlexibleFrameBuffer::writeImage(x, y, w, h, param, use_dma);
			return;
		}
		const int left = px(x), width = px(x + w) - left;
		const bool picture = background.showing();
		const uint32_t sx = param->src_x32;
		panel.startWrite();
		panel.setAddrWindow(left, py(y), width, py(y + h) - py(y));
		for (uint_fast16_t row = 0; row < h; ++row, param->src_y++)
		{
			param->src_x32 = sx;
#if defined(DISPLAY_PANEL_3248S035)
			param->fp_copy(source, 0, w, param);
			for (int k = py(y + row); k < py(y + row + 1); ++k)
			{
				for (uint_fast16_t i = 0; i < w; ++i)
					for (int n = px(x + i); n < px(x + i + 1); ++n) line[n - left] = source[i];
#else
			param->fp_copy(line, 0, w, param);
			{
				const int k = y + row;
#endif
				if (picture) background.fill(left, k, width, line);
				panel.writePixels(reinterpret_cast<const lgfx::swap565_t *>(line), width);
			}
		}
		panel.endWrite();
	}

protected:
	void _draw_pixel_inner(uint_fast16_t x, uint_fast16_t y, uint32_t raw) override
	{
		_fill_rect_inner(x, y, 1, 1, raw);
	}
	void _fill_rect_inner(uint_fast16_t x, uint_fast16_t y, uint_fast16_t w, uint_fast16_t h, uint32_t raw) override
	{
		fillDisplay(px(x), py(y), px(x + w) - px(x), py(y + h) - py(y),
			static_cast<uint16_t>(__builtin_bswap16(static_cast<uint16_t>(raw))));
	}

private:
	// Drawing happens in one task only. writePixels() has copied or sent the
	// data when it returns, so one shared row is enough.
#if defined(DISPLAY_PANEL_3248S035)
	static uint16_t source[W];
	static uint16_t line[480];
#else
	static uint16_t line[W];
#endif
};
uint16_t Panel_Composed::line[];
#if defined(DISPLAY_PANEL_3248S035)
uint16_t Panel_Composed::source[];
#endif

class ComposedDisplay : public lgfx::LGFX_Device
{
	Panel_Composed composed;

public:
	ComposedDisplay() { setPanel(&composed); }

#if !defined(DISPLAY_PANEL_800X480)
	bool init()
	{
		if (!::panel.init()) return false;
		::panel.setRotation(DASHBOARD_DISPLAY_ROTATION);
		::panel.fillScreen(TFT_BLACK);
		return lgfx::LGFX_Device::init();
	}
	// The strips beside an enlarged picture; the shift alert colours them too.
	void fillSides(uint16_t color)
	{
#if defined(DISPLAY_PANEL_3248S035)
		const int right = Panel_Composed::px(Panel_Composed::W);
		Panel_Composed::fillDisplay(0, 0, Panel_Composed::OFFSET_X, 320, color);
		Panel_Composed::fillDisplay(right, 0, 480 - right, 320, color);
#endif
	}
	bool getTouch(uint16_t *x, uint16_t *y)
	{
		uint16_t rawX = 0, rawY = 0;
		if (!::panel.getTouch(&rawX, &rawY)) return false;
#if defined(DISPLAY_PANEL_3248S035)
		*x = constrain((static_cast<int>(rawX) - Panel_Composed::OFFSET_X) * 3 / 4, 0, Panel_Composed::W - 1);
		*y = constrain(static_cast<int>(rawY) * 3 / 4, 0, Panel_Composed::H - 1);
#else
		*x = rawX;
		*y = rawY;
#endif
		return true;
	}
#endif
};

#if !defined(DISPLAY_PANEL_800X480)
static ComposedDisplay tft;
#endif
