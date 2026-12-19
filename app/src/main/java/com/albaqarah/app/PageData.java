package com.albaqarah.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/** Madani Mushaf pages of Surat Al-Baqarah (pages 2 to 49) and the verses on each. */
public final class PageData {

    public static final int FIRST_PAGE = 2;
    public static final int LAST_PAGE = 49;
    public static final int PAGE_COUNT = LAST_PAGE - FIRST_PAGE + 1;

    /** First verse on each page, starting with page 2. Must match scripts/fetch_assets.sh. */
    private static final int[] FIRST_VERSE = {
            1, 6, 17, 25, 30, 38, 49, 58, 62, 70,
            77, 84, 89, 94, 102, 106, 113, 120, 127, 135,
            142, 146, 154, 164, 170, 177, 182, 187, 191, 197,
            203, 211, 216, 220, 225, 231, 234, 238, 246, 249,
            253, 257, 260, 265, 270, 275, 282, 283
    };
    private static final int LAST_VERSE = 286;

    private static final Locale AR = new Locale("ar");

    private PageData() {}

    public static int firstVerse(int page) {
        return FIRST_VERSE[page - FIRST_PAGE];
    }

    public static int lastVerse(int page) {
        int i = page - FIRST_PAGE;
        return i + 1 < FIRST_VERSE.length ? FIRST_VERSE[i + 1] - 1 : LAST_VERSE;
    }

    public static String imageAsset(int page) {
        return String.format(Locale.US, "pages/page%03d.png", page);
    }

    public static String audioAsset(int page) {
        return String.format(Locale.US, "audio/page%03d.mp3", page);
    }

    public static String arabicNumber(int n) {
        return String.format(AR, "%d", n);
    }

    public static String title(int page) {
        return "سورة البقرة · صفحة " + arabicNumber(page);
    }

    public static String verses(int page) {
        int a = firstVerse(page);
        int b = lastVerse(page);
        if (a == b) return "الآية " + arabicNumber(a);
        return "الآيات " + arabicNumber(a) + " – " + arabicNumber(b);
    }

    // ---- saved settings ----

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    public static int savedPage(Context c) {
        int p = prefs(c).getInt("page", FIRST_PAGE);
        return (p < FIRST_PAGE || p > LAST_PAGE) ? FIRST_PAGE : p;
    }

    public static void savePage(Context c, int page) {
        prefs(c).edit().putInt("page", page).apply();
    }

    public static boolean savedNight(Context c) {
        return prefs(c).getBoolean("night", false);
    }

    public static void saveNight(Context c, boolean night) {
        prefs(c).edit().putBoolean("night", night).apply();
    }

    // ---- recitation mode ----

    /** Repeat the page you are on forever. */
    public static final int MODE_PAGE = 0;
    /** Play pages A to B in order, each page N times, then start again from A. */
    public static final int MODE_RANGE = 1;

    public static int savedMode(Context c) {
        return prefs(c).getInt("mode", MODE_PAGE);
    }

    public static int savedRangeStart(Context c) {
        return clampPage(prefs(c).getInt("rangeStart", FIRST_PAGE));
    }

    public static int savedRangeEnd(Context c) {
        return clampPage(prefs(c).getInt("rangeEnd", LAST_PAGE));
    }

    public static int savedRepeats(Context c) {
        int r = prefs(c).getInt("repeats", 1);
        return Math.max(1, Math.min(5, r));
    }

    public static void saveMode(Context c, int mode, int start, int end, int repeats) {
        prefs(c).edit()
                .putInt("mode", mode)
                .putInt("rangeStart", start)
                .putInt("rangeEnd", end)
                .putInt("repeats", repeats)
                .apply();
    }

    private static int clampPage(int p) {
        return Math.max(FIRST_PAGE, Math.min(LAST_PAGE, p));
    }

    public static String pageLabel(int page) {
        return "صفحة " + arabicNumber(page);
    }

    public static String versesShort(int page) {
        int a = firstVerse(page);
        int b = lastVerse(page);
        return a == b ? arabicNumber(a) : arabicNumber(a) + "–" + arabicNumber(b);
    }

    public static String repeatsLabel(int r) {
        switch (r) {
            case 1: return "مرة واحدة";
            case 2: return "مرتان";
            default: return arabicNumber(r) + " مرات";
        }
    }

    public static String modeSummary(int mode, int start, int end, int repeats) {
        if (mode != MODE_RANGE) return "تكرار الصفحة";
        String s = "من " + arabicNumber(start) + " إلى " + arabicNumber(end);
        if (repeats > 1) s += " · ×" + arabicNumber(repeats);
        return s;
    }
}
