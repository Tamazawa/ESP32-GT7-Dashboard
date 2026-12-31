#pragma once
// 480x320 boards without PSRAM: there is no room for an off-screen picture, so
// every drawing operation of the 320x240 themes is enlarged 4/3 on its way to
// the display and centred. Rows and columns are repeated as needed.
#include <LovyanGFX.hpp>
#include <lgfx/v1/panel/Panel_FlexibleFrameBuffer.hpp>

static LGFX panel;

class Panel_Scaled : public lgfx::Panel_FlexibleFrameBuffer
{
public:
	static constexpr int W = 320, H = 240, OFFSET_X = (480 - W * 4 / 3) / 2;

	Panel_Scaled()
	{
		_cfg.panel_width = _cfg.memory_width = W;
		_cfg.panel_height = _cfg.memory_height = H;
		_cfg.readable = false;
		_cfg.bus_shared = false;
	}
	static int px(int x) { return OFFSET_X + x * 4 / 3; }
	static int py(int y) { return y * 4 / 3; }

	bool init(bool) override { setRotation(0); return true; }
	bool initTouch() override { return true; }
	void setBrightness(uint8_t value) override { panel.setBrightness(value); }
	void setRotation(uint_fast8_t) override { lgfx::Panel_FlexibleFrameBuffer::setRotation(0); }
	void beginTransaction() override { panel.startWrite(); }
	void endTransaction() override { panel.endWrite(); }

	void writeImage(uint_fast16_t x, uint_fast16_t y, uint_fast16_t w, uint_fast16_t h,
		lgfx::pixelcopy_t *param, bool use_dma) override
	{
		if (param->transp != lgfx::pixelcopy_t::NON_TRANSP || _write_bits != 16)
		{
			lgfx::Panel_FlexibleFrameBuffer::writeImage(x, y, w, h, param, use_dma);
			return;
		}
		uint16_t line[W], wide[W * 4 / 3 + 2];
		const int left = px(x), width = px(x + w) - left;
		const uint32_t sx = param->src_x32;
		for (uint_fast16_t row = 0; row < h; ++row, param->src_y++)
		{
			param->src_x32 = sx;
			param->fp_copy(line, 0, w, param);
			for (uint_fast16_t i = 0; i < w; ++i)
				for (int k = px(x + i); k < px(x + i + 1); ++k) wide[k - left] = line[i];
			for (int k = py(y + row); k < py(y + row + 1); ++k)
				panel.pushImage(left, k, width, 1, reinterpret_cast<lgfx::swap565_t *>(wide));
		}
	}

protected:
	void _draw_pixel_inner(uint_fast16_t x, uint_fast16_t y, uint32_t raw) override
	{
		_fill_rect_inner(x, y, 1, 1, raw);
	}
	void _fill_rect_inner(uint_fast16_t x, uint_fast16_t y, uint_fast16_t w, uint_fast16_t h, uint32_t raw) override
	{
		panel.fillRect(px(x), py(y), px(x + w) - px(x), py(y + h) - py(y),
			static_cast<uint16_t>(__builtin_bswap16(static_cast<uint16_t>(raw))));
	}
};

class ScaledDisplay : public lgfx::LGFX_Device
{
	Panel_Scaled scaled;

public:
	ScaledDisplay() { setPanel(&scaled); }
	bool init()
	{
		if (!::panel.init()) return false;
		::panel.setRotation(DASHBOARD_DISPLAY_ROTATION);
		::panel.fillScreen(TFT_BLACK);
		return lgfx::LGFX_Device::init();
	}
	// The strips beside the picture; the shift alert colours them too.
	void fillSides(uint16_t color)
	{
		const int right = Panel_Scaled::px(Panel_Scaled::W);
		::panel.fillRect(0, 0, Panel_Scaled::OFFSET_X, 320, color);
		::panel.fillRect(right, 0, 480 - right, 320, color);
	}
	bool getTouch(uint16_t *x, uint16_t *y)
	{
		uint16_t rawX = 0, rawY = 0;
		if (!::panel.getTouch(&rawX, &rawY)) return false;
		*x = constrain((static_cast<int>(rawX) - Panel_Scaled::OFFSET_X) * 3 / 4, 0, Panel_Scaled::W - 1);
		*y = constrain(static_cast<int>(rawY) * 3 / 4, 0, Panel_Scaled::H - 1);
		return true;
	}
};

static ScaledDisplay tft;
