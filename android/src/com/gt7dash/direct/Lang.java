package com.gt7dash.direct;

import java.util.Locale;

/** Menu language. The dashboards themselves keep their original labels. */
final class Lang {
    static final String[] NAMES = {"Slovenščina", "English"};
    static final String[] CODES = {"sl", "en"};
    static volatile boolean english;
    private Lang() { }

    /** An empty code means nothing was chosen yet: follow the phone. */
    static void set(String code) {
        english = !"sl".equals(code.length() > 0 ? code : Locale.getDefault().getLanguage());
    }

    static int index() { return english ? 1 : 0; }

    static String t(String slovenian, String inEnglish) { return english ? inEnglish : slovenian; }
}
