#pragma once
// Sunton SPI boards that share one pin layout:
//   DISPLAY_PANEL_2432S024  2.4" ILI9341 320x240
//   DISPLAY_PANEL_2432S032  3.2" ST7789  320x240
//   DISPLAY_PANEL_3248S035  3.5" ST7796  480x320
// The capacitive (C) and resistive (R) versions are told apart at start-up.
// Pins: github.com/rzeldent/platformio-espressif32-sunton board definitions.
#define LGFX_USE_V1
#include <LovyanGFX.hpp>

#if defined(DISPLAY_PANEL_2432S032)
static constexpr uint8_t DASHBOARD_DISPLAY_ROTATION = 1;
static constexpr uint8_t DASHBOARD_TOUCH_ROTATION_OFFSET = 2;
#else
static constexpr uint8_t DASHBOARD_DISPLAY_ROTATION = 3;
static constexpr uint8_t DASHBOARD_TOUCH_ROTATION_OFFSET = 6;
#endif

class LGFX : public lgfx::LGFX_Device
{
#if defined(DISPLAY_PANEL_3248S035)
	static constexpr int PANEL_W = 320, PANEL_H = 480;
	lgfx::Panel_ST7796 _panel_instance;
#else
	static constexpr int PANEL_W = 240, PANEL_H = 320;
#if defined(DISPLAY_PANEL_2432S032)
	lgfx::Panel_ST7789 _panel_instance;
#else
	lgfx::Panel_ILI9341 _panel_instance;
#endif
#endif
	lgfx::Bus_SPI _bus_instance;
	lgfx::Light_PWM _light_instance;
	lgfx::Touch_XPT2046 _touch_resistive;
	lgfx::Touch_GT911 _touch_gt911;
	lgfx::Touch_CST816S _touch_cst816;

	static constexpr int TOUCH_SDA = 33, TOUCH_SCL = 32, TOUCH_RST = 25;

	static bool answers(int address)
	{
		const bool found = lgfx::i2c::beginTransaction(0, address, 100000, false).has_value();
		return lgfx::i2c::endTransaction(0).has_value() && found;
	}

	template <class T> void useI2cTouch(T &touch, int address)
	{
		auto cfg = touch.config();
		cfg.x_min = 0;
		cfg.x_max = PANEL_W - 1;
		cfg.y_min = 0;
		cfg.y_max = PANEL_H - 1;
		cfg.pin_int = -1;
		cfg.pin_rst = TOUCH_RST;
		cfg.bus_shared = false;
		cfg.offset_rotation = 0;
		cfg.i2c_port = 0;
		cfg.i2c_addr = address;
		cfg.pin_sda = TOUCH_SDA;
		cfg.pin_scl = TOUCH_SCL;
		cfg.freq = 400000;
		touch.config(cfg);
		_panel_instance.setTouch(&touch);
	}

	void selectTouch()
	{
		lgfx::pinMode(TOUCH_RST, lgfx::pin_mode_t::output);
		lgfx::gpio_lo(TOUCH_RST);
		lgfx::delay(10);
		lgfx::gpio_hi(TOUCH_RST);
		lgfx::delay(60);
		lgfx::i2c::init(0, TOUCH_SDA, TOUCH_SCL);
		const int gt911 = answers(0x5D) ? 0x5D : answers(0x14) ? 0x14 : 0;
		const bool cst816 = !gt911 && answers(0x15);
		lgfx::i2c::release(0);
		if (gt911) useI2cTouch(_touch_gt911, gt911);
		else if (cst816) useI2cTouch(_touch_cst816, 0x15);
		else
		{
			auto cfg = _touch_resistive.config();
			cfg.x_min = 300;
			cfg.x_max = 3900;
			cfg.y_min = 200;
			cfg.y_max = 3700;
			cfg.pin_int = -1;
			cfg.bus_shared = true; // same SPI bus as the display
			cfg.offset_rotation = DASHBOARD_TOUCH_ROTATION_OFFSET;
			cfg.spi_host = SPI2_HOST;
			cfg.freq = 1000000;
			cfg.pin_sclk = 14;
			cfg.pin_mosi = 13;
			cfg.pin_miso = 12;
			cfg.pin_cs = 33;
			_touch_resistive.config(cfg);
			_panel_instance.setTouch(&_touch_resistive);
		}
	}

public:
	LGFX()
	{
		{
			auto cfg = _bus_instance.config();
			cfg.spi_host = SPI2_HOST;
			cfg.spi_mode = 0;
			cfg.freq_write = 40000000;
			cfg.freq_read = 16000000;
			cfg.spi_3wire = false;
			cfg.use_lock = true;
			cfg.dma_channel = 1;
			cfg.pin_sclk = 14;
			cfg.pin_mosi = 13;
			cfg.pin_miso = 12;
			cfg.pin_dc = 2;
			_bus_instance.config(cfg);
			_panel_instance.setBus(&_bus_instance);
		}
		{
			auto cfg = _panel_instance.config();
			cfg.pin_cs = 15;
			cfg.pin_rst = -1;
			cfg.pin_busy = -1;
			cfg.memory_width = cfg.panel_width = PANEL_W;
			cfg.memory_height = cfg.panel_height = PANEL_H;
			cfg.readable = true;
			cfg.invert = false;
			cfg.rgb_order = false;
			cfg.dlen_16bit = false;
			cfg.bus_shared = true;
			_panel_instance.config(cfg);
		}
		{
			auto cfg = _light_instance.config();
			cfg.pin_bl = 27;
			cfg.invert = false;
			cfg.freq = 44100;
			cfg.pwm_channel = 7;
			_light_instance.config(cfg);
			_panel_instance.setLight(&_light_instance);
		}
		setPanel(&_panel_instance);
	}

	bool init()
	{
		selectTouch();
		return lgfx::LGFX_Device::init();
	}
};
