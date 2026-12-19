package com.vidensa.app;

import android.os.Environment;
import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Mirror of Proton's kt utilities. */
public final class Fmt {
    private Fmt() {}
    public static final List<String> EXTS = Arrays.asList("mp4", "mkv", "ts", "avi", "mov", "mpeg", "webm", "3gp", "m4v", "wmv");

    /** kt.a(space, bytes): decimal units, no decimals ("57 MB", "850 KB"). */
    public static String size(boolean space, long bytes) {
        String sep = space ? " " : "";
        if (bytes < 0) return "";
        double kb = bytes / 1000.0;
        if (kb < 1000) return String.format(Locale.US, "%.0f", kb) + sep + "KB";
        double mb = kb / 1000.0;
        if (mb < 1000) return String.format(Locale.US, "%.0f", mb) + sep + "MB";
        return String.format(Locale.US, "%.0f", kb / 1000000.0) + sep + "GB";
    }

    public static File outDir() {
        File d = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), Brand.FOLDER);
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    public static String relativeOutDir() { return Environment.DIRECTORY_MOVIES + "/" + Brand.FOLDER; }

    /** kt.c(name): extension from file name if supported, else mp4. */
    public static String extFromName(String name) {
        if (name == null) return "mp4";
        int i = name.lastIndexOf('.');
        if (i < 0) return "mp4";
        String e = name.substring(i + 1).toLowerCase(Locale.ROOT);
        return EXTS.contains(e) ? e : "mp4";
    }

    public static String hms(long sec) {
        if (sec < 0) return "-:-:-";
        return String.format(Locale.US, "%02d:%02d:%02d", sec / 3600, (sec % 3600) / 60, sec % 60);
    }

    public static String mmss(long sec) {
        if (sec >= 3600) return String.format(Locale.US, "%d:%02d:%02d", sec / 3600, (sec % 3600) / 60, sec % 60);
        return String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60);
    }

    public static String wxh(int w, int h) { return String.format(Locale.US, "%d x %d", w, h); }
}
