	/*
	HALO: the RPM bar runs around the edge of the whole screen. Both sides climb
	from the bottom centre and meet at the top centre, so RPM can be read with
	peripheral vision. Most of the bar is used for the upper third of the rev
	range, where a car is actually driven, and it is full exactly at the shift
	alert. Coordinates are in 320 x 240 units; 800 x 480 panels
	multiply them and draw natively.
	*/
	static constexpr int HALO_ROW = 10;    // segments in each half of the top and bottom edge
	static constexpr int HALO_COLUMN = 12; // segments in each side edge
	static constexpr int HALO_COUNT = HALO_ROW * 2 + HALO_COLUMN;

#if defined(DISPLAY_PANEL_800X480)
	static constexpr int haloX(int value) { return value * 5 / 2; }
	static constexpr int haloY(int value) { return value * 2; }
	lgfx::LovyanGFX &haloTarget() { return *wideTarget; }
	uint16_t haloBackground() const { return wideBg; }
	bool haloTinted() const { return shiftAlertRed; }
#define HALO_GEAR_FONT WideGear
#define HALO_SPEED_FONT WideSpeed
#define HALO_DELTA_FONT WideValue
#define HALO_VALUE_FONT WideValue
#define HALO_SMALL_FONT WideSmall
#define HALO_TIME_FONT WideValue
#define HALO_RPM_FONT WideSmall
#define HALO_LABEL_FONT WideLabel
#else
	static constexpr int haloX(int value) { return value; }
	static constexpr int haloY(int value) { return value; }
	lgfx::LovyanGFX &haloTarget() { return tft; }
	uint16_t haloBackground() const { return TFT_BLACK; }
	bool haloTinted() const { return false; }
#define HALO_GEAR_FONT HaloGear
#define HALO_SPEED_FONT WideValue
#define HALO_DELTA_FONT WideSmall
#define HALO_VALUE_FONT HaloValue
#define HALO_SMALL_FONT HaloSmall
#define HALO_TIME_FONT HaloTime
#define HALO_RPM_FONT HaloTime
#define HALO_LABEL_FONT fonts::Font0
#endif

	// Text and background are the only two colours of a field, so a 1-bit
	// sprite is enough: under 2 KB instead of over 20 KB for the gear.
	LGFX_Sprite *haloCanvas(bool *&created)
	{
		static LGFX_Sprite sprite(&tft);
		static bool ready = false;
		created = &ready;
		if (!ready)
		{
			sprite.setColorDepth(1);
			ready = sprite.createSprite(haloX(104), haloY(106)) != nullptr;
		}
		return ready ? &sprite : nullptr;
	}

	void drawHaloField(const char *id, int x, int y, int w, int h,
		const String &value, uint16_t color, uint16_t background,
		const lgfx::IFont *font, textdatum_t datum, bool forceUpdate)
	{
		const String key = value + ":" + String(color) + ":" + String(background);
		if (!forceUpdate && prevData[id] == key) return;
		prevData[id] = key;
		lgfx::LovyanGFX &target = haloTarget();
		x = haloX(x); y = haloY(y); w = haloX(w); h = haloY(h);
		const int textX = datum == ML_DATUM ? 0 : datum == MR_DATUM ? w : w / 2;
		bool *created = nullptr;
		LGFX_Sprite *sprite = haloCanvas(created);
		if (!sprite)
		{
			target.fillRect(x, y, w, h, background);
			target.setFont(font);
			target.setTextSize(1);
			target.setTextColor(color, background);
			target.setTextDatum(datum);
			target.drawString(value, x + textX, y + h / 2);
			target.setTextDatum(TL_DATUM);
			target.setFont(&fonts::Font0);
			return;
		}
		sprite->setPaletteColor(0, background);
		sprite->setPaletteColor(1, color);
		sprite->fillRect(0, 0, w, h, 0);
		sprite->setFont(font);
		sprite->setTextSize(1);
		sprite->setTextColor(1);
		sprite->setTextDatum(datum);
		sprite->drawString(value, textX, h / 2);
		target.setClipRect(x, y, w, h);
		sprite->pushSprite(&target, x, y);
		target.clearClipRect();
		releaseSpriteAfterThemePreview(*sprite, *created);
	}

	void haloLabel(const char *text, int x, int y, uint16_t color)
	{
		lgfx::LovyanGFX &target = haloTarget();
		target.setFont(&HALO_LABEL_FONT);
		target.setTextSize(1);
		target.setTextColor(color);
		target.setTextDatum(TL_DATUM);
		target.drawString(text, haloX(x), haloY(y));
		target.setFont(&fonts::Font0);
	}

	// Segment 0 is beside the bottom centre, the last one beside the top centre.
	void drawHaloSegment(int index, uint16_t color)
	{
		static constexpr int THICK = 12, PITCH_X = 16, PITCH_Y = 18;
		for (int side = 0; side < 2; ++side)
		{
			int x, y, w, h;
			if (index >= HALO_ROW && index < HALO_ROW + HALO_COLUMN)
			{
				x = side ? 320 - THICK : 0;
				y = 240 - THICK - (index - HALO_ROW + 1) * PITCH_Y;
				w = THICK; h = PITCH_Y;
			}
			else
			{
				const bool bottom = index < HALO_ROW;
				const int step = bottom ? index : HALO_COUNT - 1 - index;
				x = side ? 160 + step * PITCH_X : 160 - (step + 1) * PITCH_X;
				y = bottom ? 240 - THICK : 0;
				w = PITCH_X; h = THICK;
			}
			static constexpr int GAP = haloY(1);
			haloTarget().fillRect(haloX(x) + GAP, haloY(y) + GAP,
				haloX(w) - 2 * GAP, haloY(h) - 2 * GAP, color);
		}
	}

	void drawHaloRpm(const DashboardState &state, bool forceUpdate)
	{
		static int previousActive = 0;
		const int limit = constrain(state.rpmAlertRangeValid
			? state.rpmRedLineSetting : 90, 20, 100);
		// The first segments cover everything up to 65% of the alert RPM.
		static constexpr int LOW_SEGMENTS = 4;
		const int start = limit * 65 / 100;
		const int rpm = constrain(state.rpmPercent, 0, limit);
		const int active = rpm <= start ? rpm * LOW_SEGMENTS / start
			: LOW_SEGMENTS + ((rpm - start) * (HALO_COUNT - LOW_SEGMENTS)
				+ (limit - start) / 2) / (limit - start);
		if (!forceUpdate && active == previousActive) return;
		const uint16_t off = haloTinted() ? tft.color565(176, 0, 0)
			: tft.color565(26, 30, 34);
		haloTarget().startWrite();
		for (int i = 0; i < HALO_COUNT; ++i)
		{
			const bool lit = i < active;
			if (!forceUpdate && lit == (i < previousActive)) continue;
			drawHaloSegment(i, !lit ? off : haloTinted() ? TFT_WHITE
				: i >= HALO_COUNT * 7 / 8 ? tft.color565(255, 42, 42)
				: i >= HALO_COUNT * 5 / 8 ? tft.color565(255, 184, 0)
				: tft.color565(25, 211, 162));
		}
		haloTarget().endWrite();
		previousActive = active;
	}

	// Vertical slider: bright is what the car applies after ABS or TCS, the
	// darker part above it is the extra pedal travel of the driver.
	void drawHaloPedal(const char *id, int x, const String &input,
		const String &applied, uint16_t color, bool forceUpdate)
	{
		static constexpr int Y = 29, W = 16, H = 101;
		const String key = input + ":" + applied + ":" + String(color);
		if (!forceUpdate && prevData[id] == key) return;
		prevData[id] = key;
		const int left = haloX(x), w = haloX(W), h = haloY(H), bottom = haloY(Y + H);
		const int in = h * constrain(input.toInt(), 0, 100) / 100;
		const int out = min(in, static_cast<int>(
			h * constrain(applied.toInt(), 0, 100) / 100));
		lgfx::LovyanGFX &target = haloTarget();
		target.startWrite();
		target.fillRect(left, bottom - h, w, h - in,
			haloTinted() ? tft.color565(150, 0, 0) : tft.color565(36, 40, 44));
		target.fillRect(left, bottom - in, w, in - out,
			blendRgb565(color, TFT_BLACK, 150));
		target.fillRect(left, bottom - out, w, out, color);
		target.endWrite();
	}

	void drawHaloDashboard(DashboardState &state, bool forceUpdate)
	{
#if defined(DISPLAY_PANEL_800X480)
		if (updateShiftAlert(state)) forceUpdate = true;
#endif
		const bool tinted = haloTinted();
		const uint16_t bg = haloBackground();
		const uint16_t fg = TFT_WHITE;
		const uint16_t muted = tinted ? fg : tft.color565(150, 160, 168);
		const uint16_t green = tinted ? fg : tft.color565(25, 211, 162);
		const uint16_t red = tinted ? fg : tft.color565(255, 80, 80);
		const uint16_t purple = tinted ? fg : tft.color565(205, 150, 255);

		if (forceUpdate)
		{
			haloTarget().fillScreen(bg);
			haloLabel("CURRENT", 18, 19, muted);
			haloLabel("LAST", 18, 55, muted);
			haloLabel("BEST", 18, 91, muted);
			haloLabel("DELTA", 18, 129, muted);
			haloLabel("BRK", 104, 18, muted);
			haloLabel("THR", 198, 18, muted);
			haloLabel("KM/H", 148, 202, muted);
			haloLabel("LAP", 220, 26, muted);
			haloLabel("POS", 220, 50, muted);
			haloLabel(state.fuelIsEV ? "KWH" : "FUEL", 220, 74, muted);
			haloLabel("LEFT", 220, 98, muted);
		}

		drawHaloRpm(state, forceUpdate);
		// Steps of 10: the last digit would only be a blur.
		drawHaloField("haloRpm", 123, 13, 74, 17, state.engineRpm < 0
			? String("--") : String(state.engineRpm / 10 * 10), fg, bg,
			&HALO_RPM_FONT, MC_DATUM, forceUpdate);
		drawHaloField("haloGear", 123, 32, 74, 101, state.gear, fg, bg,
			&HALO_GEAR_FONT, MC_DATUM, forceUpdate);
		drawHaloField("haloSpeed", 118, 152, 84, 42, state.speed, fg, bg,
			&HALO_SPEED_FONT, MC_DATUM, forceUpdate);

		drawHaloField("haloCur", 18, 31, 86, 20, state.currentLapTime, fg, bg,
			&HALO_TIME_FONT, ML_DATUM, forceUpdate);
		drawHaloField("haloLast", 18, 67, 86, 20, state.lastLapTime, fg, bg,
			&HALO_TIME_FONT, ML_DATUM, forceUpdate);
		drawHaloField("haloBest", 18, 103, 86, 20, state.bestLapTime, purple, bg,
			&HALO_TIME_FONT, ML_DATUM, forceUpdate);
		const String delta = state.liveDeltaKind == LiveDeltaKind::None
			? String("--") : formatLiveDelta(state.liveDeltaMs);
		drawHaloField("haloDelta", 18, 141, 82, 28, delta,
			state.liveDeltaKind == LiveDeltaKind::None ? muted
				: delta.startsWith("-") ? green : delta.toFloat() > 0 ? red : fg,
			bg, &HALO_DELTA_FONT, ML_DATUM, forceUpdate);
		const uint16_t brake = tinted ? fg : tft.color565(255, 80, 80);
		const uint16_t throttle = tinted ? fg : tft.color565(0, 215, 110);
		drawHaloPedal("haloBrk", 105, state.absLevel, state.absFilteredLevel, brake, forceUpdate);
		drawHaloPedal("haloThr", 199, state.tcLevel, state.tcFilteredLevel, throttle, forceUpdate);
		drawHaloField("haloBrkV", 102, 133, 38, 16, state.absLevel + "%", fg, bg,
			&HALO_SMALL_FONT, MC_DATUM, forceUpdate);
		drawHaloField("haloThrV", 180, 133, 38, 16, state.tcLevel + "%", fg, bg,
			&HALO_SMALL_FONT, MC_DATUM, forceUpdate);

		const uint16_t fuelColor = !state.fuelValueValid ? muted
			: state.fuelProgressPercent <= 10 ? red
			: state.fuelProgressPercent <= 25
				? (tinted ? fg : tft.color565(255, 184, 0)) : fg;
		drawHaloField("haloLap", 244, 20, 58, 20, state.tyrePressureRearLeft,
			fg, bg, &HALO_TIME_FONT, MR_DATUM, forceUpdate);
		drawHaloField("haloPos", 244, 44, 58, 20, state.tyrePressureFrontRight,
			fg, bg, &HALO_TIME_FONT, MR_DATUM, forceUpdate);
		drawHaloField("haloFuel", 244, 68, 58, 20, state.fuelDisplayValue,
			fuelColor, bg, &HALO_TIME_FONT, MR_DATUM, forceUpdate);
		drawHaloField("haloLeft", 244, 92, 58, 20, state.tyrePressureFrontLeft,
			fg, bg, &HALO_TIME_FONT, MR_DATUM, forceUpdate);

		const uint16_t off = tinted ? tft.color565(176, 0, 0) : tft.color565(36, 40, 44);
		static const char *const tyreIds[] = {"haloT0", "haloT1", "haloT2", "haloT3"};
		for (int i = 0; i < 4; ++i)
		{
			const float t = state.tyreTemperatures[i];
			const bool valid = isfinite(t) && t > 0.0f;
			drawHaloField(tyreIds[i], 220 + i % 2 * 42, 120 + i / 2 * 46, 40, 44,
				valid ? String(lroundf(t)) : String("--"),
				valid ? DASH_INK : muted, valid ? tyreTemperatureColor(t) : off,
				&HALO_SMALL_FONT, MC_DATUM, forceUpdate);
		}
		const bool abs = isActiveValue(state.absActive);
		const bool tcs = isActiveValue(state.tcActive);
		drawHaloField("haloAbs", 18, 186, 39, 24, "ABS", abs ? DASH_INK : muted,
			abs ? tft.color565(255, 205, 0) : off, &HALO_SMALL_FONT, MC_DATUM, forceUpdate);
		drawHaloField("haloTcs", 60, 186, 39, 24, "TCS", tcs ? DASH_INK : muted,
			tcs ? tft.color565(60, 170, 255) : off, &HALO_SMALL_FONT, MC_DATUM, forceUpdate);
	}
