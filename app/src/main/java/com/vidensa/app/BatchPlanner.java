package com.vidensa.app;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Pure planning logic for folder compression (no Android types → unit-tested). */
public final class BatchPlanner {
    private BatchPlanner() {}

    /** Containers the engine can re-encode (same list as single-video mode). */
    public static final List<String> VIDEO_EXTS = Arrays.asList("mp4", "mkv", "ts", "avi", "mov", "mpeg", "webm", "3gp", "m4v", "wmv");
    /** Quality presets offered for a whole folder (keys of Options.build). */
    public static final String[] KEYS = {"Original Resolution", "Recommended", "Medium Resolution", "Small Resolution"};

    public static String ext(String name) {
        if (name == null) return "";
        int d = name.lastIndexOf('.');
        return d < 0 || d == name.length() - 1 ? "" : name.substring(d + 1).toLowerCase(Locale.US);
    }

    public static boolean isVideo(String name, String mime) {
        String e = ext(name);
        if (VIDEO_EXTS.contains(e)) return true;
        return mime != null && mime.startsWith("video/") && e.isEmpty();
    }

    /** Output container: same as input when supported, else mp4 (matches VideoRepo.extFromMime). */
    public static String outExt(String name) {
        String e = ext(name);
        return VIDEO_EXTS.contains(e) ? e : "mp4";
    }

    public static String mimeFor(String ext) {
        switch (ext) {
            case "webm": return "video/webm";
            case "mkv": return "video/x-matroska";
            case "mov": return "video/quicktime";
            case "3gp": return "video/3gpp";
            case "avi": return "video/x-msvideo";
            case "ts": return "video/mp2t";
            case "mpeg": return "video/mpeg";
            case "wmv": return "video/x-ms-wmv";
            case "m4v": return "video/x-m4v";
            default: return "video/mp4";
        }
    }

    /** Hidden entries and our own previous outputs are not scanned. */
    public static boolean skipEntry(String name, boolean dir) {
        if (name == null || name.isEmpty() || name.startsWith(".")) return true;
        return dir && name.endsWith("(" + Brand.NAME + ")");
    }

    /** "Trip" → "Trip (Vidensa)", then "Trip (Vidensa 2)", … avoiding existing names. */
    public static String rootFolderName(String src, Set<String> existing) {
        String base = (src == null || src.trim().isEmpty() ? "Folder" : src.trim());
        String n = base + " (" + Brand.NAME + ")";
        for (int k = 2; existing.contains(n); k++) n = base + " (" + Brand.NAME + " " + k + ")";
        return n;
    }

    /** "a.mp4" → "a (1).mp4" … unique within one directory. */
    public static String uniqueName(String name, Set<String> taken) {
        if (!taken.contains(name)) return name;
        int d = name.lastIndexOf('.');
        String stem = d > 0 ? name.substring(0, d) : name, e = d > 0 ? name.substring(d) : "";
        for (int k = 1; ; k++) { String n = stem + " (" + k + ")" + e; if (!taken.contains(n)) return n; }
    }

    /**
     * The quality used for one video of the folder: the option with {@code key} from the exact single-video option list
     * (Options.build on rotation-corrected W×H). Small videos have no Recommended/Medium/Small → Original.
     */
    public static Quality qualityFor(String key, int W, int H, long sizeKb) {
        List<Quality> l = Options.build(W, H, sizeKb);
        Quality pick = l.get(0);
        for (Quality q : l) if (key.equals(q.key) && !q.H && !q.F && !q.B) { pick = q; break; }
        Quality q = pick.copy();
        q.w = "folder";
        q.D = false;
        return q;
    }

    public static String keyLabel(String key) {
        switch (key) {
            case "Recommended": return "Recommended";
            case "Medium Resolution": return "Medium";
            case "Small Resolution": return "Small";
            default: return "Original resolution";
        }
    }

    public static String keyDesc(String key) {
        switch (key) {
            case "Recommended": return "1080p → 720p, 4K → 1080p · best balance";
            case "Medium Resolution": return "60% of the resolution · much smaller";
            case "Small Resolution": return "40% of the resolution · smallest files";
            default: return "Same resolution · smart compression";
        }
    }
}
