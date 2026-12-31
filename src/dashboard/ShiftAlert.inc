	// ---- Full-screen shift alert -------------------------------------------
	// The whole screen flashes red from the car's alert RPM until the upshift.
	static constexpr int SHIFT_ALERT_HYSTERESIS = 2;
	// 170 ms on + 170 ms off = just under 3 flashes per second. Faster
	// full-screen red flashing is a known photosensitive-seizure trigger.
	static constexpr uint32_t SHIFT_FLASH_HALF_MS = 170;
	uint16_t wideBg = TFT_BLACK;
	bool shiftAlertActive = false;
	bool shiftAlertRed = false;
	uint32_t shiftAlertStarted = 0;

	bool updateShiftAlert(const DashboardState &state)
	{
		// No alert under braking or coasting; "--" means pedal data is missing.
		const bool power = state.tcLevel == "--" || state.tcLevel.toInt() > 20;
		const int threshold = state.rpmRedLineSetting -
			(shiftAlertActive ? SHIFT_ALERT_HYSTERESIS : 0);
		const bool active = power && (state.revLimitAlertActive ||
			(state.rpmAlertRangeValid && state.rpmPercent >= threshold));
		if (active && !shiftAlertActive) shiftAlertStarted = millis();
		shiftAlertActive = active;

		const bool red = active &&
			((millis() - shiftAlertStarted) / SHIFT_FLASH_HALF_MS) % 2 == 0;
		if (red == shiftAlertRed) return false;
		shiftAlertRed = red;
		wideBg = red ? tft.color565(235, 0, 0) : TFT_BLACK;
		return true;
	}

	void clearShiftAlert()
	{
		shiftAlertActive = shiftAlertRed = false;
		wideBg = TFT_BLACK;
	}

#if defined(DISPLAY_PANEL_800X480)
	bool canvasShown = false;
	uint32_t lastPresent = 0;

	// Runs after every loop pass and moves the canvas onto the panel.
	void presentDisplay()
	{
		if (screenSleeping) return;
		const bool dashboard = settingsScreen == SettingsScreen::Closed &&
			previousGameRunning && currentPage == 1;
		if (dashboard && activeDashboardTheme == DashboardTheme::Wide)
		{
			canvasShown = false;
			return;
		}
		if (dashboard) updateShiftAlert(static_cast<DashboardState &>(*this));
		else clearShiftAlert();

		if (canvasShown && millis() - lastPresent < 30) return;
		lastPresent = millis();
		const bool light = dashboard && (activeDashboardTheme == DashboardTheme::Retro ||
			activeDashboardTheme == DashboardTheme::Pocket);
		const uint16_t background = !light ? TFT_BLACK
			: tft.color565(tft.readPixelRGB(0, 239).r, tft.readPixelRGB(0, 239).g,
				tft.readPixelRGB(0, 239).b);
		tft.present(!canvasShown, !shiftAlertRed ? ScreenTint::None
			: light ? ScreenTint::RedOnLight : ScreenTint::RedOnDark, background);
		canvasShown = true;
	}
#else
	// SPI boards have no frame buffer to recolour, so during the alert the
	// whole screen becomes a flashing panel with a huge gear and the speed.
	bool compactAlertShown = false;
	String compactGear, compactSpeed;

	bool drawCompactAlert(bool forceUpdate)
	{
		const DashboardState &state = static_cast<DashboardState &>(*this);
		const bool phaseChanged = updateShiftAlert(state);
		if (!shiftAlertActive)
		{
			if (compactAlertShown)
			{
				compactAlertShown = false;
#if defined(DISPLAY_PANEL_3248S035)
				tft.fillSides(TFT_BLACK);
#endif
				invalidateDashboardRenderer();
			}
			return false;
		}
		const bool full = phaseChanged || forceUpdate || !compactAlertShown ||
			compactGear != state.gear;
		compactAlertShown = true;
		if (!full && compactSpeed == state.speed) return true;

		tft.startWrite();
		tft.setTextSize(1);
		tft.setTextDatum(MC_DATUM);
		tft.setTextColor(TFT_WHITE, wideBg);
		if (full)
		{
			tft.fillScreen(wideBg);
#if defined(DISPLAY_PANEL_3248S035)
			tft.fillSides(wideBg);
#endif
			tft.setTextPadding(0);
			tft.setFont(&WideGear);
			tft.drawString(state.gear, 76, 120);
			tft.setFont(&WideLabel);
			tft.drawString("KM/H", 232, 180);
		}
		// Opaque text with fixed-width digits updates without a visible clear.
		tft.setFont(&WideSpeed);
		tft.setTextPadding(168);
		tft.drawString(state.speed, 232, 112);
		tft.setTextPadding(0);
		tft.setTextDatum(TL_DATUM);
		tft.setFont(&fonts::Font0);
		tft.endWrite();
		compactGear = state.gear;
		compactSpeed = state.speed;
		return true;
	}
#endif
