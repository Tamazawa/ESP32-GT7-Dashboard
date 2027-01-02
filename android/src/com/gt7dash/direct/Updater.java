package com.gt7dash.direct;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.app.ProgressDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Finds a newer version in the GitHub repository and hands it to the installer of Android. */
public final class Updater extends BroadcastReceiver {
    static String version(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }

    /** quiet: says nothing when there is no newer version or no connection. */
    static void check(final Activity a, final boolean quiet) {
        final String current = version(a);
        if (!quiet) toast(a, Lang.t("Preverjam…", "Checking…"));
        new Thread("update-check") {
            @Override public void run() {
                OtaList found = null;
                String problem = Lang.t("Ni povezave z GitHubom", "No connection to GitHub");
                try {
                    byte[] data = load(OtaList.BASE + (current.contains("-") ? "ota-test/ota.txt" : "installer/ota.txt"), 8192, null);
                    if (data == null) problem = Lang.t("Posodobitev še ni objavljenih", "No updates published yet");
                    else {
                        found = OtaList.read(new String(data, "UTF-8"));
                        problem = Lang.t("Seznam posodobitev ni veljaven", "The update list is not valid");
                    }
                } catch (IOException e) { /* no connection */ }
                final OtaList list = found;
                final String message = problem;
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (a.isFinishing() || a.isDestroyed()) return;
                        if (list != null && OtaList.newer(list.version, current)) offer(a, list, current);
                        else if (!quiet) toast(a, list == null ? message : Lang.t("Imaš najnovejšo verzijo ", "You have the newest version ") + current);
                    }
                });
            }
        }.start();
    }

    private static void offer(final Activity a, final OtaList list, String current) {
        new AlertDialog.Builder(a).setTitle(Lang.t("Nova verzija ", "New version ") + list.version)
            .setMessage(Lang.t("Nameščena je ", "Installed: ") + current + Lang.t(". Nastavitve ostanejo shranjene.", ". Your settings are kept."))
            .setPositiveButton(Lang.t("Prenesi in namesti", "Download and install"), new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) { download(a, list); }
            }).setNegativeButton(Lang.t("Pozneje", "Later"), null).show();
    }

    private static void download(final Activity a, final OtaList list) {
        final ProgressDialog progress = new ProgressDialog(a);
        progress.setMessage(Lang.t("Prenašam ", "Downloading ") + list.version);
        progress.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        progress.setCancelable(false);
        progress.show();
        new Thread("update-download") {
            @Override public void run() {
                String problem = null;
                try {
                    byte[] apk = load(OtaList.BASE + list.path, list.size, progress);
                    if (apk == null || !list.matches(apk)) problem = Lang.t("Datoteka se ne ujema, poskusi pozneje", "The file does not match, try later");
                    else install(a, apk);
                } catch (Exception e) { problem = Lang.t("Posodobitev ni uspela: ", "The update failed: ") + e.getMessage(); }
                final String message = problem;
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (a.isFinishing() || a.isDestroyed()) return;
                        progress.dismiss();
                        if (message != null) toast(a, message);
                    }
                });
            }
        }.start();
    }

    private static void install(Context c, byte[] apk) throws IOException {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        int id = installer.createSession(params);
        PackageInstaller.Session session = installer.openSession(id);
        try {
            OutputStream out = session.openWrite("app", 0, apk.length);
            out.write(apk);
            session.fsync(out);
            out.close();
            int mutable = android.os.Build.VERSION.SDK_INT >= 31 ? 0x02000000 : 0; // Android fills in the result
            session.commit(PendingIntent.getBroadcast(c, id, new Intent(c, Updater.class), PendingIntent.FLAG_UPDATE_CURRENT | mutable).getIntentSender());
        } finally { session.close(); }
    }

    /** Result of the installer; the first one asks the user to confirm. */
    @Override public void onReceive(Context c, Intent result) {
        int status = result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = result.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (status != PackageInstaller.STATUS_SUCCESS && status != PackageInstaller.STATUS_FAILURE_ABORTED)
            toast(c, Lang.t("Posodobitev ni uspela: ", "The update failed: ") + result.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
    }

    private static void toast(Context c, String text) { Toast.makeText(c, text, Toast.LENGTH_LONG).show(); }

    /** Null when the file does not exist. */
    private static byte[] load(String address, int limit, ProgressDialog progress) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(15000);
        c.setUseCaches(false);
        try {
            if (c.getResponseCode() == 404) return null;
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            for (int n; (n = in.read(buffer)) > 0; ) {
                out.write(buffer, 0, n);
                if (out.size() > limit) throw new IOException("size");
                if (progress != null) progress.setProgress((int) (out.size() * 100L / limit));
            }
            return out.toByteArray();
        } finally { c.disconnect(); }
    }
}
