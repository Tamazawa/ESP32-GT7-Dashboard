	/*
	Native 800 x 480 theme for 7" RGB panels (ESP32-8048S070C).
	Left: tyres and pedals. Centre: gear and speed. Right: lap timing.
	Bottom: fuel, laps left, lap, position, driving aids.
	*/

	// One persistent PSRAM sprite serves every field; clipping limits the
	// transfer to the field's own rectangle.
	LGFX_Sprite *wideCanvas()
	{
		static LGFX_Sprite sprite(&panel);
		static bool ready = false;
		if (!ready)
		{
			sprite.setPsram(true);
			sprite.setColorDepth(16);
			ready = sprite.createSprite(260, 224) != nullptr;
		}
		return ready ? &sprite : nullptr;
	}

	lgfx::LovyanGFX *wideTarget = &nativeScreen;

	bool wideChanged(const char *id, const String &key, bool forceUpdate)
	{
		if (!forceUpdate && prevData[id] == key) return false;
		prevData[id] = key;
		return true;
	}

	void widePush(LGFX_Sprite &sprite, int x, int y, int w, int h)
	{
		wideTarget->setClipRect(x, y, w, h);
		sprite.pushSprite(wideTarget, x, y);
		wideTarget->clearClipRect();
	}

	void drawWideField(const char *id, int x, int y, int w, int h,
		const String &value, uint16_t color, uint16_t background,
		const lgfx::IFont *font, bool forceUpdate, bool alignRight = false)
	{
		if (!wideChanged(id, value + ":" + String(color) + ":" +
			String(background), forceUpdate)) return;
		LGFX_Sprite *sprite = wideCanvas();
		if (!sprite)
		{
			wideTarget->fillRect(x, y, w, h, background);
			wideTarget->setFont(font);
			wideTarget->setTextSize(1);
			wideTarget->setTextColor(color);
			wideTarget->setTextDatum(alignRight ? MR_DATUM : MC_DATUM);
			wideTarget->drawString(value, alignRight ? x + w : x + w / 2, y + h / 2);
			wideTarget->setTextDatum(TL_DATUM);
			return;
		}
		sprite->fillRect(0, 0, w, h, background);
		sprite->setFont(font);
		sprite->setTextSize(1);
		sprite->setTextColor(color);
		sprite->setTextDatum(alignRight ? MR_DATUM : MC_DATUM);
		sprite->drawString(value, alignRight ? w : w / 2, h / 2);
		widePush(*sprite, x, y, w, h);
	}

	void wideLabel(const char *text, int x, int y, uint16_t color)
	{
		wideTarget->setFont(&WideLabel);
		wideTarget->setTextSize(1);
		wideTarget->setTextColor(color);
		wideTarget->setTextDatum(TL_DATUM);
		wideTarget->drawString(text, x, y);
	}

	void drawWideRpm(const DashboardState &state, bool forceUpdate)
	{
		static constexpr int COUNT = 25;
		static constexpr int PITCH = 32;
		const int active = constrain(
			(state.rpmPercent * COUNT + 50) / 100, 0, COUNT);
		const int redline = state.rpmAlertRangeValid
			? constrain(state.rpmRedLineSetting * COUNT / 100, 1, COUNT) : 22;
		if (!wideChanged("wideRpm", String(active) + ":" + String(redline), forceUpdate)) return;

		for (int i = 0; i < COUNT; ++i)
		{
			const uint16_t zone = i >= redline ? tft.color565(255, 40, 45)
				: i >= redline * 2 / 3 ? tft.color565(255, 205, 0)
				: tft.color565(0, 215, 110);
			const uint16_t color = i < active
				? zone
				: blendRgb565(zone, TFT_BLACK, 215);
			// Segment cache: redraw only segments whose final colour changed.
			const String id = "wideRpm" + String(i);
			if (!forceUpdate && prevColor.count(id) && prevColor[id] == color) continue;
			prevColor[id] = color;
			wideTarget->fillRect(i * PITCH + 2, 10, PITCH - 4, 44, color);
		}
	}

	void drawWideTyre(int index, int x, int y, float temperature, bool forceUpdate)
	{
		const bool valid = isfinite(temperature) && temperature > 0.0f;
		const uint16_t fill = valid ? tyreTemperatureColor(temperature)
			: tft.color565(44, 47, 48);
		const String text = valid ? String(lroundf(temperature)) : "--";
		const String id = "wideTyre" + String(index);
		if (!wideChanged(id.c_str(), text + ":" + String(fill), forceUpdate)) return;
		LGFX_Sprite *sprite = wideCanvas();
		if (!sprite) return;
		sprite->fillRect(0, 0, 118, 76, wideBg);
		const bool left = index % 2 == 0;
		sprite->fillRoundRect(left ? 86 : 0, 0, 32, 76, 7, fill);
		sprite->setFont(&WideValue);
		sprite->setTextSize(1);
		sprite->setTextColor(valid || shiftAlertRed ? TFT_WHITE : tft.color565(90, 94, 95));
		sprite->setTextDatum(MC_DATUM);
		sprite->drawString(text, left ? 40 : 78, 38);
		widePush(*sprite, x, y, 118, 76);
	}

	void drawWidePedal(const char *id, int y, const String &input,
		const String &applied, uint16_t color, bool forceUpdate)
	{
		if (!wideChanged(id, input + ":" + applied, forceUpdate)) return;
		LGFX_Sprite *sprite = wideCanvas();
		if (!sprite) return;
		const int w = 188;
		const int in = constrain(input.toInt(), 0, 100);
		const int out = constrain(applied.toInt(), 0, 100);
		sprite->fillRect(0, 0, w, 32, tft.color565(28, 31, 33));
		sprite->fillRect(0, 0, w * in / 100, 32, blendRgb565(color, TFT_BLACK, 150));
		sprite->fillRect(0, 0, w * out / 100, 32, color);
		widePush(*sprite, 66, y, w, 32);
	}

	void drawWideDashboard(DashboardState &state, bool forceUpdate)
	{
		if (updateShiftAlert(state)) forceUpdate = true;
		// Coloured backgrounds use one high-contrast text colour throughout.
		const bool tinted = shiftAlertRed;
		const uint16_t fg = TFT_WHITE;
		const uint16_t muted = tinted ? fg : tft.color565(150, 158, 163);
		const uint16_t line = tinted ? fg : tft.color565(52, 57, 60);
		const uint16_t green = tinted ? fg : tft.color565(0, 215, 110);
		const uint16_t red = tinted ? fg : tft.color565(255, 60, 60);
		const uint16_t purple = tinted ? fg : tft.color565(205, 130, 255);

		if (forceUpdate)
		{
			wideTarget->fillScreen(wideBg);
			wideTarget->drawFastVLine(270, 70, 314, line);
			wideTarget->drawFastVLine(530, 70, 314, line);
			wideTarget->drawFastHLine(0, 390, 800, line);
			for (int i = 1; i < 5; ++i) wideTarget->drawFastVLine(i * 160, 390, 90, line);
			wideLabel("TYRE TEMP", 14, 65, muted);
			wideLabel("THR", 14, 290, muted);
			wideLabel("BRK", 14, 342, muted);
			wideLabel("KM/H", 375, 362, muted);
			wideLabel("CURRENT", 548, 65, muted);
			wideLabel("LAST", 548, 145, muted);
			wideLabel("BEST", 548, 225, muted);
			wideLabel("DELTA", 548, 305, muted);
			wideLabel(state.fuelIsEV ? "ENERGY KWH" : "FUEL %", 12, 394, muted);
			wideLabel("LAPS LEFT", 172, 394, muted);
			wideLabel("LAP", 332, 394, muted);
			wideLabel("GRID POS", 492, 394, muted);
		}

		drawWideRpm(state, forceUpdate);

		drawWideField("wideGear", 290, 68, 220, 204, state.gear,
			fg, wideBg, &WideGear, forceUpdate);
		drawWideField("wideSpeed", 290, 270, 220, 88, state.speed,
			fg, wideBg, &WideSpeed, forceUpdate);

		drawWideTyre(0, 14, 98, state.tyreTemperatures[0], forceUpdate);
		drawWideTyre(1, 138, 98, state.tyreTemperatures[1], forceUpdate);
		drawWideTyre(2, 14, 186, state.tyreTemperatures[2], forceUpdate);
		drawWideTyre(3, 138, 186, state.tyreTemperatures[3], forceUpdate);
		drawWidePedal("wideThr", 288, state.tcLevel, state.tcFilteredLevel, tft.color565(0, 215, 110), forceUpdate);
		drawWidePedal("wideBrk", 340, state.absLevel, state.absFilteredLevel, tft.color565(255, 60, 60), forceUpdate);

		drawWideField("wideCur", 546, 90, 240, 50, state.currentLapTime,
			fg, wideBg, &WideValue, forceUpdate, true);
		drawWideField("wideLast", 546, 170, 240, 50, state.lastLapTime,
			fg, wideBg, &WideValue, forceUpdate, true);
		drawWideField("wideBest", 546, 250, 240, 50, state.bestLapTime,
			purple, wideBg, &WideValue, forceUpdate, true);
		const String &delta = state.sessionBestLiveDeltaSeconds;
		drawWideField("wideDelta", 546, 330, 240, 50, delta,
			delta.startsWith("-") ? green : delta.toFloat() > 0 ? red : fg,
			wideBg, &WideValue, forceUpdate, true);

		const uint16_t fuelColor = !state.fuelValueValid ? muted
			: state.fuelProgressPercent <= 10 ? red
			: state.fuelProgressPercent <= 25 ? (tinted ? fg : tft.color565(255, 150, 0)) : fg;
		drawWideField("wideFuel", 8, 422, 146, 50, state.fuelDisplayValue,
			fuelColor, wideBg, &WideValue, forceUpdate);
		drawWideField("wideRem", 168, 422, 146, 50, state.tyrePressureFrontLeft,
			fg, wideBg, &WideValue, forceUpdate);
		drawWideField("wideLap", 328, 422, 146, 50, state.tyrePressureRearLeft,
			fg, wideBg, &WideValue, forceUpdate);
		drawWideField("widePos", 488, 422, 146, 50, state.tyrePressureFrontRight,
			fg, wideBg, &WideValue, forceUpdate);

		const uint16_t off = tft.color565(28, 31, 33);
		const bool abs = isActiveValue(state.absActive);
		const bool tcs = isActiveValue(state.tcActive);
		drawWideField("wideAbs", 650, 404, 66, 62, "ABS", abs ? DASH_INK : tft.color565(150, 158, 163),
			abs ? tft.color565(255, 205, 0) : off, &WideSmall, forceUpdate);
		drawWideField("wideTcs", 724, 404, 66, 62, "TCS", tcs ? DASH_INK : tft.color565(150, 158, 163),
			tcs ? tft.color565(60, 170, 255) : off, &WideSmall, forceUpdate);
	}

	// The selector shows a reduced picture of a native 800 x 480 layout.
	void drawWidePreview(DashboardState &state, DashboardTheme theme)
	{
		tft.fillScreen(TFT_BLACK);
		LGFX_Sprite full(&panel);
		full.setPsram(true);
		full.setColorDepth(16);
		if (!full.createSprite(800, 480)) return;
		wideTarget = &full;
		if (theme == DashboardTheme::Halo) drawHaloDashboard(state, true);
		else if (theme == DashboardTheme::Delta) drawDeltaDashboard(state, true);
		else drawWideDashboard(state, true);
		wideTarget = &nativeScreen;
		const float zoom = previewFullscreen ? 0.4f : 0.329f;
		full.pushRotateZoomWithAA(&tft, 160, previewFullscreen ? 120 : 119, 0, zoom, zoom);
	}
