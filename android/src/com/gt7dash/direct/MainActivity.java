package com.gt7dash.direct;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final int PICK_PICTURE = 1;
    private final Telemetry state = new Telemetry();
    private SharedPreferences settings;
    private DashView view;
    private Link link;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        settings = getSharedPreferences("gt7dash", MODE_PRIVATE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try { // draw beside the camera cut-out on Android 9 and later
            WindowManager.LayoutParams p = getWindow().getAttributes();
            p.getClass().getField("layoutInDisplayCutoutMode").setInt(p, 1);
            getWindow().setAttributes(p);
        } catch (Exception e) { /* older Android */ }
        Lang.set(settings.getString("lang", ""));
        view = new DashView(this, state);
        state.revLimiter.store = new RevLimit.Store() {
            private String key(int car, int gameMax) { return "rev_" + car + "_" + gameMax; }
            @Override public int load(int car, int gameMax) { return settings.getInt(key(car, gameMax), 0); }
            @Override public void save(int car, int gameMax, int limit) { settings.edit().putInt(key(car, gameMax), limit).apply(); }
        };
        final SharedPreferences curves = getSharedPreferences("power", MODE_PRIVATE);
        state.shift.store = new ShiftPoint.Store() {
            private String key(int car, int gameMax) { return car + "_" + gameMax; }
            @Override public float[] load(int car, int gameMax) {
                String text = curves.getString(key(car, gameMax), null);
                if (text == null) return null;
                java.nio.ByteBuffer in = java.nio.ByteBuffer.wrap(android.util.Base64.decode(text, 0));
                float[] data = new float[in.remaining() / 4];
                in.asFloatBuffer().get(data);
                return data;
            }
            @Override public void save(int car, int gameMax, float[] data) {
                java.nio.ByteBuffer out = java.nio.ByteBuffer.allocate(data.length * 4);
                out.asFloatBuffer().put(data);
                curves.edit().putString(key(car, gameMax), android.util.Base64.encodeToString(out.array(), android.util.Base64.NO_WRAP)).apply();
            }
        };
        applyAlert(settings.getInt("alert", settings.getBoolean("flash", true) ? 400 : -1));
        int theme = settings.getInt("theme", 0);
        view.dash.theme = Dash.place(theme) >= 0 ? theme : 0;
        applyBackground();
        view.themeListener = new DashView.ThemeListener() {
            @Override public void onThemeChanged(int chosen) { settings.edit().putInt("theme", chosen).apply(); }
        };
        view.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMenu(); }
        });
        setContentView(view);
        if (!settings.contains("lang")) askLanguage();
        long day = System.currentTimeMillis() / 86400000L;
        if (settings.getLong("updateDay", 0) != day) {
            settings.edit().putLong("updateDay", day).apply();
            Updater.check(this, true);
        }
    }

    @Override protected void onStart() {
        super.onStart();
        link = new Link(getApplicationContext(), state, settings.getString("ip", ""));
        view.link = link;
        link.start();
    }

    @Override protected void onStop() {
        link.close();
        synchronized (state) { state.shift.flush(); }
        super.onStop();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) view.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override public void onBackPressed() {
        if (view.isPicking()) view.setPicking(false); else super.onBackPressed();
    }

    private void showMenu() {
        String ip = settings.getString("ip", "");
        String[] items = {
            "Dashboard: " + Dash.THEMES[view.dash.theme],
            Lang.t("Revlim utripanje: ", "Revlim flash: ") + alertName(settings.getInt("alert", view.dash.flashEnabled ? 400 : -1)),
            Lang.t("Ozadje: ", "Background: ") + Backgrounds.names()[settings.getInt("background", 0)],
            Lang.t("Jezik / Language: ", "Language: ") + Lang.NAMES[Lang.index()],
            Lang.t("Naslov PS5: ", "PS5 address: ") + (ip.length() == 0 ? Lang.t("Samodejno", "Automatic") : ip),
            Lang.t("O aplikaciji: ", "About: ") + Lang.t("verzija ", "version ") + Updater.version(this),
            Lang.t("Demo vožnja: ", "Demo drive: ") + (view.demo ? Lang.t("Ustavi", "Stop") : Lang.t("Zaženi", "Start"))};
        new AlertDialog.Builder(this).setTitle("GT7 Dashboard").setItems(items, new DialogInterface.OnClickListener() {
            @Override public void onClick(DialogInterface d, int which) {
                if (which == 0) view.setPicking(true);
                else if (which == 1) askAlert();
                else if (which == 2) askBackground();
                else if (which == 3) askLanguage();
                else if (which == 4) askIp();
                else if (which == 5) showAbout();
                else view.setDemo(!view.demo);
            }
        }).setNegativeButton(Lang.t("Zapri", "Close"), null).show();
    }

    private void showAbout() {
        new AlertDialog.Builder(this).setTitle("GT7 Dashboard " + Updater.version(this))
            .setMessage(Lang.t("Brezplačen dashboard za Gran Turismo 7, za telefone Android in zaslone ESP32.\n\ngithub.com/Tamazawa/ESP32-GT7-Dashboard\n\nTemelji na projektu esp32-gt7-dashboard avtorja caa1211.",
                "Free dashboard for Gran Turismo 7, for Android phones and ESP32 screens.\n\ngithub.com/Tamazawa/ESP32-GT7-Dashboard\n\nBased on esp32-gt7-dashboard by caa1211."))
            .setPositiveButton(Lang.t("Preveri posodobitve", "Check for updates"), new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) { Updater.check(MainActivity.this, false); }
            })
            .setNeutralButton("GitHub", new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/Tamazawa/ESP32-GT7-Dashboard"))); }
                    catch (ActivityNotFoundException e) { /* no browser */ }
                }
            }).setNegativeButton(Lang.t("Zapri", "Close"), null).show();
    }

    /** -1 is off, 1 the best shift point, 0 follows the game, otherwise RPM below the rev limit of the car. */
    private static final int[] ALERTS = {-1, Telemetry.OPTIMAL, 0, 200, 300, 400, 500, 600, 800, 1000};

    private static String alertName(int alert) {
        if (alert == Telemetry.OPTIMAL) return Lang.t("Optimalna točka prestavljanja", "Optimal shift point");
        return alert < 0 ? Lang.t("Izklopljeno", "Off") : alert == 0 ? Lang.t("Kot določi igra", "Set by the game")
            : alert + Lang.t(" obratov pred maksimumom", " RPM before the limit");
    }

    private void applyAlert(int alert) {
        view.dash.flashEnabled = alert >= 0;
        state.alertBefore = Math.max(0, alert);
    }

    private void askAlert() {
        final String[] names = new String[ALERTS.length];
        int current = settings.getInt("alert", view.dash.flashEnabled ? 400 : -1), selected = -1;
        for (int i = 0; i < names.length; i++) {
            names[i] = alertName(ALERTS[i]);
            if (ALERTS[i] == current) selected = i;
        }
        int limit = state.revLimiter.limit();
        new AlertDialog.Builder(this).setTitle(Lang.t("Revlim utripanje", "Revlim flash") + (limit == 0 ? "" : Lang.t(" (Omejevalnik ", " (Limiter ") + limit
                + (state.revLimiter.isMeasured() ? Lang.t(", izmerjen)", ", measured)") : Lang.t(", podatek igre)", ", from the game)"))))
            .setSingleChoiceItems(names, selected, new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) {
                    settings.edit().putInt("alert", ALERTS[which]).apply();
                    applyAlert(ALERTS[which]);
                    d.dismiss();
                    if (ALERTS[which] == Telemetry.OPTIMAL) showShiftPoints();
                }
            }).setNeutralButton(Lang.t("Točke prestavljanja", "Shift points"), new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) { showShiftPoints(); }
            }).setNegativeButton(Lang.t("Zapri", "Close"), null).show();
    }

    private void showShiftPoints() {
        StringBuilder text = new StringBuilder();
        synchronized (state) {
            ShiftPoint s = state.shift;
            if (s.limit() == 0) text.append(Lang.t("Zapelji na stezo, da aplikacija zazna avto.", "Drive on the track so the app can see the car."));
            else {
                text.append(Lang.t("Izmerjeno: ", "Measured: ")).append(s.percent()).append(" %\n")
                    .append(Lang.t("Omejevalnik: ", "Limiter: ")).append(s.limit()).append(" RPM\n\n");
                for (int g = 1; g < s.gears(); g++) {
                    int p = s.point(g);
                    text.append(g).append(" → ").append(g + 1).append(":  ")
                        .append(p <= 0 ? Lang.t("še ni izmerjeno", "not measured yet") : s.ready(g) ? p / 10 * 10 + " RPM ± " + Math.max(10, s.spread(g) / 10 * 10)
                            : Lang.t("še meri (približno ", "still measuring (about ") + p / 50 * 50 + ")").append('\n');
                }
                text.append('\n').append(Lang.t("Odpelji dva do tri kroge in vmes v 2., 3. in 4. prestavi na ravnini drži poln plin do omejevalnika. Dokler meri, utripa 400 obratov pred omejevalnikom.",
                    "Drive two or three laps and on the straights hold full throttle up to the limiter in 2nd, 3rd and 4th gear. While measuring, the flash starts 400 RPM before the limiter."));
            }
        }
        new AlertDialog.Builder(this).setTitle(Lang.t("Točke prestavljanja", "Shift points")).setMessage(text)
            .setNeutralButton(Lang.t("Izmeri znova", "Measure again"), new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) { synchronized (state) { state.shift.reset(); } }
            }).setNegativeButton(Lang.t("Zapri", "Close"), null).show();
    }

    private void applyBackground() {
        int index = settings.getInt("background", 0);
        view.setPicture(Backgrounds.load(this, index), Backgrounds.shade(index));
    }

    private void askBackground() {
        new AlertDialog.Builder(this).setTitle(Lang.t("Ozadje", "Background"))
            .setSingleChoiceItems(Backgrounds.names(), settings.getInt("background", 0), new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) {
                    d.dismiss();
                    if (which == Backgrounds.OWN) { pickPicture(); return; }
                    settings.edit().putInt("background", which).apply();
                    applyBackground();
                }
            }).setNegativeButton(Lang.t("Zapri", "Close"), null).show();
    }

    private void pickPicture() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try { startActivityForResult(pick, PICK_PICTURE); } catch (ActivityNotFoundException e) { pictureFailed(); }
    }

    private void pictureFailed() {
        Toast.makeText(this, Lang.t("Slike ni bilo mogoče odpreti", "The picture could not be opened"), Toast.LENGTH_LONG).show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_PICTURE || result != RESULT_OK || data == null || data.getData() == null) return;
        if (!Backgrounds.save(this, data.getData())) { pictureFailed(); return; }
        settings.edit().putInt("background", Backgrounds.OWN).apply();
        applyBackground();
    }

    /** Shown on the first start and from the menu. */
    private void askLanguage() {
        new AlertDialog.Builder(this).setTitle("Jezik / Language")
            .setSingleChoiceItems(Lang.NAMES, Lang.index(), new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) {
                    settings.edit().putString("lang", Lang.CODES[which]).apply();
                    Lang.set(Lang.CODES[which]);
                    d.dismiss();
                }
            }).show();
    }

    private void askIp() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_PHONE);
        input.setSingleLine(true);
        input.setHint(Lang.t("npr. 192.168.1.50", "e.g. 192.168.1.50"));
        input.setText(settings.getString("ip", ""));
        new AlertDialog.Builder(this).setTitle(Lang.t("Naslov IP konzole PS5", "PS5 console IP address"))
            .setMessage(Lang.t("Pusti prazno za samodejno iskanje.", "Leave empty to search automatically.")).setView(input)
            .setPositiveButton(Lang.t("Shrani", "Save"), new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) {
                    String ip = input.getText().toString().trim();
                    if (ip.length() > 0 && Link.parseIp(ip) == null) {
                        Toast.makeText(MainActivity.this, Lang.t("Naslov ni pravilen", "The address is not valid"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    settings.edit().putString("ip", ip).apply();
                    link.setManualIp(ip);
                }
            }).setNegativeButton(Lang.t("Prekliči", "Cancel"), null).show();
    }
}
