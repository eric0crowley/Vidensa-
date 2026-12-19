package com.vidensa.app;

import java.util.Locale;

/**
 * Proton 3.4.1 service decisions, ported from smali (sv.smali / CompressionService.a,c,e,g,i).
 * Offline Remote-Config values are applied (automatic_retry_enabled=false, automatic_retry_limit=0 → Q=2,
 * optimal_cancel_ratio_pct=97).
 */
public final class Policy {
    private Policy() {}
    public static final int RETRY_LIMIT = 2;           // Q
    public static final long CANCEL_RATIO_PCT = 97;
    public static final int KILL_RETRY_LIMIT = 4;

    public enum Err { FILE_NOT_FOUND, NO_SPACE, INCORRECT_PARAMS, INVALID_FILE, UNABLE_TO_READ, UNKNOWN }

    /** CompressionService.a(log) → fx1 subclass. First match wins. */
    public static Err classify(String log) {
        if (log == null) log = "";
        if (log.contains("No such file or directory")) return Err.FILE_NOT_FOUND;
        if (log.contains("No space left on device")) return Err.NO_SPACE;
        if (log.contains("incorrect parameters such as bit_rate, rate, width or height")) return Err.INCORRECT_PARAMS;
        if (log.contains("Invalid data found when processing input")) return Err.INVALID_FILE;
        if (log.contains("Bad file descriptor")) return Err.UNABLE_TO_READ;
        return Err.UNKNOWN;
    }

    public static String message(Err e, String ext) {
        switch (e) {
            case FILE_NOT_FOUND: return "File not found or unreadable.\nMake sure the filename doesn't have any invalid characters";
            case NO_SPACE: return "Not enough space left on device";
            case INCORRECT_PARAMS: return "The video file has some incorrect parameters like bitrate, framerate, etc";
            case INVALID_FILE: return "Invalid, unsupported, corrupted or damaged video file";
            case UNABLE_TO_READ: return "Unable to read file. Retrying may fix this.";
            default:
                if ("bin".equals(ext)) return "This video format is not supported.\nPlease try another video.";
                return "An unknown error occurred. The problem may be with the video or our system.\nPlease try again, or try a different option.";
        }
    }

    static String lc(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT); }

    /** c(log) */
    public static boolean needsDownmix(String log) {
        String l = lc(log);
        return l.contains("rematrix is needed") || l.contains("unsupported channel layout");
    }

    /** e(log) */
    public static boolean outputPermission(String log, int sdk) {
        if (sdk < 30) return false;
        String l = lc(log);
        return (l.contains("error opening output") && l.contains("permission denied")) || l.contains("operation not permitted");
    }

    /** i(log): is this failure retriable? (offline config) */
    public static boolean retriable(String log, Quality q, int attempts, int sdk) {
        if (attempts >= RETRY_LIMIT) return false;
        if (needsDownmix(log) && !q.N) return true;
        if (lc(log).contains("not divisible by 2") && !q.O) return true;
        if (outputPermission(log, sdk) && !q.J) return true;
        // automatic_retry_enabled is false offline → the token list ("Operation not permitted") is not consulted
        return false;
    }

    /** sv.a retry branch: mutate q for the next attempt. Returns analytics event name or null. */
    public static String applyRetry(String log, Quality q, int sdk, int rand) {
        if (outputPermission(log, sdk)) { q.J = true; return "output_permission_uri_retry"; }
        if (log != null && log.contains("File exists")) { q.v = "(" + rand + ") " + q.v; return null; }
        if (log != null && (log.contains("Guessed Channel Layout for Input") || log.contains("Channel layout change is not supported"))) {
            q.L = true; return null;
        }
        if (needsDownmix(log)) { q.N = true; return "audio_channel_downmix_retry"; }
        if (lc(log).contains("not divisible by 2")) { q.O = true; return "odd_dimension_retry"; }
        return null;
    }

    /**
     * g(): auto-cancel when the output written so far already reached 97% of the original.
     * outKb/originalKb in decimal KB. Gate: !allow_size_increase AND (!B OR original ≥ C/8).
     */
    public static boolean shouldAutoCancel(long outKb, long originalKb, Quality q, boolean allowSizeIncrease) {
        if (originalKb <= 0 || allowSizeIncrease) return false;
        if (q.B && originalKb < q.C / 8) return false;
        return 100 * outKb >= originalKb * CANCEL_RATIO_PCT;
    }

    /** Post-encode safety net with the same gate as the live check: never keep an output ≥ the original. */
    public static boolean finalTooBig(long outKb, long originalKb, Quality q, boolean allowSizeIncrease) {
        if (originalKb <= 0 || allowSizeIncrease) return false;
        if (q.B && originalKb < q.C / 8) return false;
        return outKb >= originalKb;
    }

    /** percent = time_ms*100 / (durationSec*1000) */
    public static int percent(double timeMs, long durationSec) {
        long d = durationSec * 1000;
        if (d <= 0) return 0;
        return (int) (timeMs * 100.0 / d);
    }

    /** Default output name (VideoDetails §2): truncate to 70, append ext, "(i) " prefix on collision, ':'→'-'. */
    public static String defaultName(String display, String ext, java.util.function.Predicate<String> exists) {
        String n = display == null ? "video" : display;
        if (n.length() > 70) n = n.substring(0, 70);
        if (!n.endsWith(ext)) n = n + "." + ext;
        String base = n;
        if (exists.test(n)) {
            for (int i = 1; i <= 100; i++) {
                n = "(" + i + ") " + base;
                if (!exists.test(n)) break;
            }
        }
        return n.replace(":", "-");
    }

    /** Strip surrogates (emoji) like Proton's disable_handle_emojis=false path. */
    public static String stripEmoji(String v, String ext, int rand) {
        boolean has = false;
        for (int i = 0; i < v.length(); i++) { char c = v.charAt(i); if (c >= 0xD800 && c < 0xE000) { has = true; break; } }
        if (!has) return v;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < v.length(); i++) { char c = v.charAt(i); if (c < 0xD800 || c >= 0xE000) sb.append(c); }
        if (sb.length() == 0) return "(" + rand + ") " + Brand.NAME + " Compressed Video." + ext;
        return sb.toString();
    }

    /** File name sheet validation (e30). Returns error text or null. */
    public static String validateName(String n) {
        if (n == null || n.trim().isEmpty()) return "Please enter a file name";
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (c < 32 || "\"*/:<\\|>?".indexOf(c) >= 0 || c == 127)
                return "Invalid file name. Should not contain: \" * / : < \\ | > ?";
        }
        return null;
    }

    public static String stripKnownExt(String n) {
        String l = lc(n);
        for (String e : new String[]{".mp4", ".mkv", ".ts", ".avi", ".mov", ".mpeg", ".webm", ".3gp", ".qt", ".m4v", ".wmv"})
            if (l.endsWith(e)) return n.substring(0, n.length() - e.length());
        return n;
    }
}
