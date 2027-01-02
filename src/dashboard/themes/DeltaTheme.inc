	/*
	DELTA: one very large live difference to the fastest lap. The panel behind it
	turns green when you are ahead and red when you are behind. Coordinates are in
	320 x 240 units and share the scaling helpers of HALO.
	*/
#if defined(DISPLAY_PANEL_800X480)
#define DELTA_BIG_FONT DeltaBigWide
#define DELTA_GEAR_FONT WideSpeed
#define DELTA_CAPTION_FONT WideSmall
#else
#define DELTA_BIG_FONT DeltaBig
#define DELTA_GEAR_FONT WideValue
#define DELTA_CAPTION_FONT HaloValue
#endif

	// Two decimals up to 9.99 s, one decimal above, so the width never changes.
	static String formatLiveDelta(int32_t milliseconds)
	{
		const int32_t size = min<int32_t>(abs(milliseconds), 99900);
		char text[12];
		const char sign = milliseconds < 0 ? '-' : '+';
		if (size < 9995) snprintf(text, sizeof(text), "%c%.2f", sign, size / 1000.0);
		else snprintf(text, sizeof(text), "%c%.1f", sign, size / 1000.0);
		return String(text);
	}

	// Large 1-bit field, separate from the small HALO canvas.
	void drawDeltaValue(const String &value, uint16_t background, bool forceUpdate)
	{
		static LGFX_Sprite sprite(&tft);
		static bool created = false;
		const String key = value + ":" + String(background);
		if (!forceUpdate && prevData["deltaBig"] == key) return;
		prevData["deltaBig"] = key;
		const int x = haloX(8), y = haloY(46), w = haloX(304), h = haloY(98);
		lgfx::LovyanGFX &target = haloTarget();
		if (!created)
		{
			sprite.setColorDepth(1);
			created = sprite.createSprite(w, h) != nullptr;
		}
		if (!created)
		{
			target.fillRect(x, y, w, h, background);
			target.setFont(&DELTA_BIG_FONT);
			target.setTextSize(1);
			target.setTextColor(TFT_WHITE, background);
			target.setTextDatum(MC_DATUM);
			target.drawString(value, x + w / 2, y + h / 2);
			target.setTextDatum(TL_DATUM);
			target.setFont(&fonts::Font0);
			return;
		}
		sprite.setPaletteColor(0, background);
		sprite.setPaletteColor(1, static_cast<uint16_t>(TFT_WHITE));
		sprite.fillRect(0, 0, w, h, 0);
		sprite.setFont(&DELTA_BIG_FONT);
		sprite.setTextSize(1);
		sprite.setTextColor(1);
		sprite.setTextDatum(MC_DATUM);
		sprite.drawString(value, w / 2, h / 2);
		sprite.pushSprite(&target, x, y);
		releaseSpriteAfterThemePreview(sprite, created);
	}

	void drawDeltaRpm(const DashboardState &state, bool forceUpdate)
	{
		static constexpr int COUNT = 32;
		static int previousActive = 0, previousLimit = 0;
		const int active = constrain((state.rpmPercent * COUNT + 50) / 100, 0, COUNT);
		const int limit = constrain((state.rpmAlertRangeValid
			? state.rpmRedLineSetting : 90) * COUNT / 100, 1, COUNT);
		const bool all = forceUpdate || limit != previousLimit;
		if (!all && active == previousActive) return;
		const uint16_t off = haloTinted() ? tft.color565(176, 0, 0) : tft.color565(26, 30, 34);
		haloTarget().startWrite();
		for (int i = 0; i < COUNT; ++i)
		{
			const bool lit = i < active;
			if (!all && lit == (i < previousActive)) continue;
			haloTarget().fillRect(haloX(i * 10) + haloY(1), haloY(3),
				haloX(10) - haloY(2), haloY(13),
				!lit ? off : haloTinted() ? TFT_WHITE
				: i >= limit ? tft.color565(255, 42, 42)
				: i >= limit - COUNT / 6 ? tft.color565(255, 184, 0)
				: tft.color565(25, 211, 162));
		}
		haloTarget().endWrite();
		previousActive = active;
		previousLimit = limit;
	}

	// One second to either side of the centre line.
	void drawDeltaBar(int32_t milliseconds, bool valid, uint16_t color,
		uint16_t track, bool forceUpdate)
	{
		static constexpr int X = 10, Y = 150, W = 300, H = 11;
		const int half = haloX(W) / 2;
		const int length = valid
			? half * min<int32_t>(abs(milliseconds), 1000) / 1000 : 0;
		const int offset = milliseconds < 0 ? -length : length;
		const String key = String(offset) + ":" + String(color) + ":" + String(track);
		if (!forceUpdate && prevData["deltaBar"] == key) return;
		prevData["deltaBar"] = key;
		const int left = haloX(X), mid = left + half;
		const int a = mid + min(offset, 0), b = mid + max(offset, 0);
		lgfx::LovyanGFX &target = haloTarget();
		target.startWrite();
		target.fillRect(left, haloY(Y), a - left, haloY(H), track);
		target.fillRect(a, haloY(Y), b - a, haloY(H), color);
		target.fillRect(b, haloY(Y), left + half * 2 - b, haloY(H), track);
		target.fillRect(mid - haloY(1), haloY(Y - 3), haloY(2), haloY(H + 6), TFT_WHITE);
		target.endWrite();
	}

	void drawDeltaDashboard(DashboardState &state, bool forceUpdate)
	{
		static int previousTone = 0;
#if defined(DISPLAY_PANEL_800X480)
		if (updateShiftAlert(state)) forceUpdate = true;
#endif
		const bool tinted = haloTinted();
		const uint16_t bg = haloBackground();
		const uint16_t fg = TFT_WHITE;
		const uint16_t muted = tinted ? fg : tft.color565(150, 160, 168);

		const bool live = state.liveDeltaKind == LiveDeltaKind::Live;
		const bool valid = state.liveDeltaKind != LiveDeltaKind::None;
		const int32_t ms = valid ? state.liveDeltaMs : 0;
		// Keep the colour until the sign has clearly changed: no flicker near zero.
		int tone = 0;
		if (valid) tone = ms <= -30 ? -1 : ms >= 30 ? 1
			: previousTone;
		const bool repaint = forceUpdate || tone != previousTone;
		previousTone = tone;
		const uint16_t panel = tinted ? bg : tone < 0 ? tft.color565(0, 72, 48)
			: tone > 0 ? tft.color565(92, 14, 22) : tft.color565(26, 30, 34);
		const uint16_t track = tinted ? tft.color565(150, 0, 0)
			: tone < 0 ? tft.color565(0, 36, 24)
			: tone > 0 ? tft.color565(46, 6, 10) : tft.color565(12, 14, 16);

		if (forceUpdate)
		{
			haloTarget().fillScreen(bg);
			haloLabel("CURRENT", 10, 174, muted);
			haloLabel("BEST", 10, 208, muted);
			haloLabel("KM/H", 288, 226, muted);
		}
		if (repaint) haloTarget().fillRect(0, haloY(20), haloX(320), haloY(150), panel);

		drawDeltaRpm(state, forceUpdate);
		const char *caption = live
			? tone < 0 ? "FASTER THAN BEST LAP" : tone > 0 ? "SLOWER THAN BEST LAP" : "EVEN WITH BEST LAP"
			: valid ? "LAST LAP VS BEST" : "FINISH A FULL LAP FIRST";
		if (repaint || prevData["deltaCaption"] != caption)
		{
			prevData["deltaCaption"] = caption;
			lgfx::LovyanGFX &target = haloTarget();
			target.fillRect(haloX(10), haloY(23), haloX(300), haloY(21), panel);
			target.setFont(&DELTA_CAPTION_FONT);
			target.setTextSize(1);
			target.setTextColor(fg);
			target.setTextDatum(MC_DATUM);
			target.drawString(caption, haloX(160), haloY(34));
			target.setTextDatum(TL_DATUM);
			target.setFont(&fonts::Font0);
		}
		drawDeltaValue(valid ? formatLiveDelta(ms) : String("-.--"), panel, repaint);
		drawDeltaBar(ms, valid, tinted ? fg : tone < 0 ? tft.color565(25, 211, 162)
			: tone > 0 ? tft.color565(255, 80, 80) : muted, track, repaint);

		drawHaloField("deltaCur", 10, 186, 100, 20, state.currentLapTime, fg, bg,
			&HALO_VALUE_FONT, ML_DATUM, forceUpdate);
		drawHaloField("deltaBest", 10, 218, 100, 20, state.bestLapTime,
			tinted ? fg : tft.color565(205, 150, 255), bg,
			&HALO_VALUE_FONT, ML_DATUM, forceUpdate);
		drawHaloField("deltaGear", 136, 182, 48, 46, state.gear, fg, bg,
			&DELTA_GEAR_FONT, MC_DATUM, forceUpdate);
		drawHaloField("deltaSpeed", 210, 180, 102, 42, state.speed, fg, bg,
			&HALO_SPEED_FONT, MR_DATUM, forceUpdate);
	}
