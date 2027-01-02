package com.gt7dash.direct;

import java.io.ByteArrayOutputStream;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;

/** The signed list of files in the repository, the same one that the ESP32 uses. No Android dependencies. */
final class OtaList {
    static final String BASE = "https://raw.githubusercontent.com/Tamazawa/ESP32-GT7-Dashboard/main/";
    private static final String KEY = "3059301306072a8648ce3d020106082a8648ce3d030107034200046ceb5ce192294d89911a13ee8e32997f7a598e78c4a4199bb7ca25650dbd682bd93cfa86ac87db3c97ab02b5ac906eaec6a34a22fee1a3580ba19ebdd3fb3272";

    String version, path;
    int size;
    private byte[] sha256;

    /** Null when the list is damaged or not signed with the key of this project. */
    static OtaList read(String text) {
        try {
            int end = text.indexOf("\nsig ") + 1;
            if (!text.startsWith("GT7-OTA 1\n") || end <= 0) return null;
            Signature check = Signature.getInstance("SHA256withECDSA");
            check.initVerify(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(hex(KEY))));
            check.update(text.substring(0, end).getBytes("UTF-8"));
            if (!check.verify(hex(text.substring(end + 4).trim()))) return null;
            OtaList list = new OtaList();
            for (String line : text.substring(0, end).split("\n")) {
                String[] part = line.split(" ", 4);
                if (part[0].equals("version")) list.version = part[1];
                else if (part[0].equals("android")) {
                    list.size = Integer.parseInt(part[1]);
                    list.sha256 = hex(part[2]);
                    list.path = part[3];
                }
            }
            return list.version == null || list.path == null ? null : list;
        } catch (Exception e) { return null; }
    }

    boolean matches(byte[] file) {
        try { return file.length == size && MessageDigest.isEqual(MessageDigest.getInstance("SHA-256").digest(file), sha256); }
        catch (Exception e) { return false; }
    }

    /** "2.2.0" is newer than "2.1.3" and "2.2.0-test3"; "2.2.0-test4" is newer than "2.2.0-test3". */
    static boolean newer(String offered, String current) {
        try {
            String[] a = offered.split("-test"), b = current.split("-test"), x = a[0].split("\\."), y = b[0].split("\\.");
            for (int i = 0; i < 3; i++) {
                int p = Integer.parseInt(x[i]), q = Integer.parseInt(y[i]);
                if (p != q) return p > q;
            }
            return b.length > 1 && (a.length == 1 || Integer.parseInt(a[1]) > Integer.parseInt(b[1]));
        } catch (RuntimeException e) { return false; }
    }

    private static byte[] hex(String text) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < text.length(); i += 2) out.write(Integer.parseInt(text.substring(i, i + 2), 16));
        return out.toByteArray();
    }
}
