package com.vidensa.app;

import android.content.Context;
import android.text.Spanned;
import android.view.Gravity;
import android.widget.TextView;
import androidx.appcompat.widget.AppCompatTextView;

/**
 * TextView that passes every plain String through {@link L#t} (Persian + Persian digits). Use {@link #raw} for file names.
 * In Persian mode: text containing Persian is laid out as an RTL paragraph (so "Day 2 · ۴۸۸ مگابایت" keeps its order),
 * and non-centred text aligns to the view's start (right) even when it is pure Latin, e.g. a file name.
 */
public class LText extends AppCompatTextView {
    private boolean rawNext, centred; private String lastRaw;
    public LText(Context c) { super(c); }

    @Override public void setText(CharSequence text, BufferType type) {
        boolean raw = rawNext; rawNext = false;
        // setSingleLine / transformation changes call setText(mText) again: keep raw text raw.
        if (!raw && lastRaw != null && text != null && lastRaw.contentEquals(text.toString().replace(" \u2022 ", " \u00b7 "))) raw = true;
        lastRaw = raw && text != null ? text.toString().replace(" \u2022 ", " \u00b7 ") : null;
        if (text == null || text instanceof Spanned || !L.fa()) { super.setText(text, type); fix(text); return; }
        String s = raw ? text.toString() : L.t(text);
        s = s.replace(" \u00b7 ", " \u2022 ");          // "·" next to Persian digits reads like a zero (۰)
        super.setText(s, type);
        fix(s);
    }
    private void fix(CharSequence s) {
        if (!L.fa() || s == null) return;
        setTextDirection(hasPersian(s) ? TEXT_DIRECTION_RTL : TEXT_DIRECTION_FIRST_STRONG);
        if (!centred) setTextAlignment(TEXT_ALIGNMENT_VIEW_START);
    }
    @Override public void setGravity(int g) {
        int h = g & Gravity.HORIZONTAL_GRAVITY_MASK;
        centred = h == Gravity.CENTER_HORIZONTAL || (g & Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK) == Gravity.END;
        super.setGravity(g);
        if (L.fa()) setTextAlignment(centred ? TEXT_ALIGNMENT_GRAVITY : TEXT_ALIGNMENT_VIEW_START);
    }
    static boolean hasPersian(CharSequence s) {
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); if (c >= 0x0600 && c <= 0x06FF) return true; }
        return false;
    }
    /** Set text exactly as given (no translation, no digit change). */
    public void raw(CharSequence s) { rawNext = true; setText(s); }

    public static void raw(TextView t, CharSequence s) { if (t instanceof LText) ((LText) t).raw(s); else t.setText(s); }
}
