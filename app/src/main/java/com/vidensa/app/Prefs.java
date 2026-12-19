package com.vidensa.app;

import android.util.Base64;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;

/** Proton's preference keys (main prefs file) with the same defaults. */
public final class Prefs {
    private Prefs() {}
    public static final String SHOW_GET_STARTED = "show_get_started";        // true
    public static final String SORT = "sort";                                // DATE_DSC
    public static final String ALLOW_SIZE_INCREASE = "allow_size_increase";  // false
    public static final String PREVIEW_DIALOG_SHOWN = "preview_dialog_shown";// false
    public static final String VIDEO = "video";                              // crash-retry payload
    public static final String QUALITY = "quality";
    public static final String SINGLE_OUTPUT_URI = "single_output_uri";
    public static final String SINGLE_OUTPUT_READY = "single_output_ready";
    public static final String EXCELLENT_COUNT = "excellent_compressions_count";
    public static final String EVER_FAILED = "ever_failed";

    public static boolean allowSizeIncrease() { return App.prefs().getBoolean(ALLOW_SIZE_INCREASE, false); }

    public static String encode(Serializable o) {
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            ObjectOutputStream oo = new ObjectOutputStream(bo);
            oo.writeObject(o); oo.close();
            return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) { return ""; }
    }

    @SuppressWarnings("unchecked")
    public static <T> T decode(String s) {
        if (s == null || s.isEmpty()) return null;
        try (ObjectInputStream oi = new ObjectInputStream(new ByteArrayInputStream(Base64.decode(s, Base64.NO_WRAP)))) {
            return (T) oi.readObject();
        } catch (Exception e) { return null; }
    }
}
