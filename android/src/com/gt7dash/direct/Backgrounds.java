package com.gt7dash.direct;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Pictures behind the dashboard: six built in, plus one of the user's own. */
final class Backgrounds {
    /** Stored by position: add new pictures before OWN only together with a migration. */
    static final int OWN = 7;
    private static final String[] FILES = {null, "sunset", "night", "carbon", "lights", "flag", "tunnel"};
    /** How much black lies over each picture, so the numbers stay readable. */
    private static final int[] SHADES = {0, 155, 155, 64, 135, 190, 158, 150};
    private Backgrounds() { }

    static String[] names() {
        return new String[] {Lang.t("Brez ozadja", "No background"), Lang.t("Sončni zahod", "Sunset"), Lang.t("Nočno mesto", "Night city"),
            Lang.t("Karbon", "Carbon"), Lang.t("Žarometi", "Headlights"), Lang.t("Zastava", "Flag"), Lang.t("Tunel", "Tunnel"),
            Lang.t("Moja slika…", "My picture…")};
    }

    static int shade(int index) { return SHADES[index]; }

    /** Null when nothing is chosen or the picture cannot be read. */
    static Bitmap load(Context context, int index) {
        if (index <= 0 || index > OWN) return null;
        if (index == OWN) return BitmapFactory.decodeFile(own(context).getPath());
        try (InputStream in = context.getAssets().open("backgrounds/" + FILES[index] + ".jpg")) {
            return BitmapFactory.decodeStream(in);
        } catch (IOException e) { return null; }
    }

    private static File own(Context context) { return new File(context.getFilesDir(), "background.jpg"); }

    /** Keeps a reduced copy inside the app, so the original may be moved or deleted. */
    static boolean save(Context context, Uri uri) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
            if (o.outWidth <= 0) return false;
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 2600) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            Bitmap b;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) { b = BitmapFactory.decodeStream(in, null, o); }
            if (b == null) return false;
            try (FileOutputStream out = new FileOutputStream(own(context))) { return b.compress(Bitmap.CompressFormat.JPEG, 90, out); }
        } catch (IOException | RuntimeException | OutOfMemoryError e) { return false; }
    }
}
