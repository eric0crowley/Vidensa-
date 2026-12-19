package com.vidensa.app;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** Programmatic view kit implementing Proton's styles (ButtonPrimary/Secondary, item_selected, surface_round_8dp…). */
public final class Ui {
    private Ui() {}
    public static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    public static int dp(Context c, float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics())); }

    public static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(c, radiusDp)); return g;
    }
    public static GradientDrawable stroke(Context c, int fill, int strokeColor, float radiusDp, float strokeDp) {
        GradientDrawable g = round(c, fill, radiusDp); g.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor); return g;
    }
    public static Drawable ripple(Drawable content, Drawable mask) {
        return new RippleDrawable(ColorStateList.valueOf(Brand.RIPPLE), content, mask);
    }
    public static void clickable(View v, Drawable bg) {
        v.setBackground(ripple(bg, bg == null ? new android.graphics.drawable.ColorDrawable(Color.WHITE) : null));
        v.setClickable(true); v.setFocusable(true);
    }

    public static TextView text(Context c, String s, float sp, int color, int style) {
        TextView t = new LText(c); t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        Typeface fa = L.font(c, style);
        if (fa != null) { t.setTypeface(fa); t.setIncludeFontPadding(true); }
        else t.setTypeface(Typeface.create("sans-serif" + (style == 2 ? "-medium" : style == 3 ? "-light" : ""), style == 1 ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }
    public static TextView text(Context c, String s, float sp, int color) { return text(c, s, sp, color, 0); }

    /** Primary: violet gradient pill with a soft violet glow. */
    public static TextView primary(Context c, String s) {
        TextView b = text(c, s, 17, 0xFFFFFFFF, 1);
        b.setGravity(Gravity.CENTER); b.setMinHeight(dp(c, 56)); b.setPaddingRelative(dp(c, 20), 0, dp(c, 20), 0);
        b.setAllCaps(false);
        GradientDrawable on = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF9F86FF, Brand.ACCENT, Brand.ACCENT_DEEP});
        on.setCornerRadius(dp(c, 28)); on.setStroke(Math.max(1, dp(c, 1)), 0x66E3DAFF);
        GradientDrawable off = round(c, Brand.DISABLED, 28);
        android.graphics.drawable.StateListDrawable sl = new android.graphics.drawable.StateListDrawable();
        sl.addState(new int[]{-android.R.attr.state_enabled}, off);
        sl.addState(new int[]{}, on);
        b.setBackground(ripple(sl, null)); b.setClickable(true); b.setFocusable(true);
        glow(b, 10);
        return b;
    }
    /** Secondary: glass fill, violet outline, light-violet text. */
    public static TextView secondary(Context c, String s) {
        TextView b = text(c, s, 16, Brand.ACCENT_TEXT(), 1);
        b.setGravity(Gravity.CENTER); b.setMinHeight(dp(c, 52)); b.setPaddingRelative(dp(c, 16), 0, dp(c, 16), 0);
        b.setBackground(ripple(stroke(c, 0x33120D2B, 0xCC8E72FF, 18, 1.5f), null)); b.setClickable(true); b.setFocusable(true);
        return b;
    }

    /** Violet glow under a view (API 28+ coloured shadow). */
    public static void glow(View v, float elevationDp) {
        v.setElevation(dp(v.getContext(), elevationDp));
        v.setOutlineAmbientShadowColor(Brand.ACCENT); v.setOutlineSpotShadowColor(Brand.ACCENT);
    }

    /** Glass card background. */
    public static GradientDrawable glass(Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x9E1A1440, 0x8C0E0A24});
        g.setCornerRadius(dp(c, radiusDp)); g.setStroke(Math.max(1, dp(c, 1)), Brand.GLASS_STROKE); return g;
    }
    /** Selected glass: violet tint + bright border. */
    public static GradientDrawable glassSelected(Context c, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xB33A2A8C, 0x99241A5C});
        g.setCornerRadius(dp(c, radiusDp)); g.setStroke(dp(c, 1.5f), 0xFFA58FFF); return g;
    }
    /** Small rounded pill (badges). */
    public static TextView pill(Context c, String s, int bg, int fg) {
        TextView t = text(c, s, 11, fg, 2);
        t.setBackground(round(c, bg, 12)); t.setPaddingRelative(dp(c, 8), dp(c, 3), dp(c, 8), dp(c, 3));
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    /** App logo (crystal play icon) as an ImageView. */
    public static ImageView logo(Context c, int sizeDp) {
        ImageView iv = new ImageView(c); iv.setImageResource(R.drawable.logo_crystal);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return iv;
    }

    public static ImageView icon(Context c, String path, int color, int sizeDp, int padDp) {
        ImageView iv = new ImageView(c);
        iv.setImageDrawable(Icons.of(c, path, color, sizeDp));
        iv.setPaddingRelative(dp(c, padDp), dp(c, padDp), dp(c, padDp), dp(c, padDp));
        GradientDrawable mask = new GradientDrawable(); mask.setShape(GradientDrawable.OVAL); mask.setColor(Color.WHITE);
        iv.setBackground(new RippleDrawable(ColorStateList.valueOf(Brand.RIPPLE), null, mask));
        iv.setClickable(true); iv.setFocusable(true);
        iv.setContentDescription(L.t(describe(path)));
        return iv;
    }

    /** Spoken label for icon-only buttons (TalkBack). */
    static String describe(String path) {
        if (Icons.BACK.equals(path)) return "Back";
        if (Icons.MENU.equals(path)) return "Menu";
        if (Icons.SORT.equals(path)) return "Sort";
        if (Icons.MORE.equals(path)) return "More options";
        if (Icons.HELP.equals(path)) return "Help";
        if (Icons.CLOSE.equals(path)) return "Close";
        if (Icons.FOLDER_OPEN.equals(path) || Icons.FOLDER.equals(path)) return "Folder";
        if (Icons.INFO.equals(path)) return "Info";
        if (Icons.SHARE.equals(path)) return "Share";
        return null;
    }

    public static LinearLayout vbox(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    public static LinearLayout hbox(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }

    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    public static LinearLayout.LayoutParams lp(int w, int h, float weight) { return new LinearLayout.LayoutParams(w, h, weight); }
    public static LinearLayout.LayoutParams lpm(Context c, int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b)); p.setMarginStart(dp(c, l)); p.setMarginEnd(dp(c, r)); return p;
    }

    public static View divider(Context c, int color) {
        View v = new View(c); v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(c, 1)))); return v;
    }
    public static View space(Context c, int hDp) { View v = new View(c); v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, hDp))); return v; }

    /** Header: back + title (+ optional right view), with divider #454545. */
    public static LinearLayout header(Activity a, String title, View right) {
        LinearLayout box = vbox(a);
        LinearLayout row = hbox(a);
        row.setPaddingRelative(dp(a, 4), dp(a, 4), dp(a, 8), dp(a, 4));
        ImageView back = icon(a, Icons.BACK, Brand.ON_BG, 24, 12);
        back.setOnClickListener(v -> { if (a instanceof androidx.activity.ComponentActivity) ((androidx.activity.ComponentActivity) a).getOnBackPressedDispatcher().onBackPressed(); else a.finish(); });
        row.addView(back, lp(dp(a, 48), dp(a, 48)));
        TextView t = text(a, title, 20, Brand.ON_BG, 1);
        t.setSingleLine(true); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(t, lpm(a, 0, WRAP, 8, 0, 8, 0)); ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        if (right != null) row.addView(right, lp(dp(a, 48), dp(a, 48)));
        box.addView(row);
        return box;
    }

    /** Edge-to-edge padding for system bars. */
    public static void insets(View root) {
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, in) -> {
            Insets s = in.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPaddingRelative(s.left, s.top, s.right, s.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    public static void toast(Context c, String s) { Toast.makeText(c, L.t(s), Toast.LENGTH_SHORT).show(); }
    public static void toastLong(Context c, String s) { Toast.makeText(c, L.t(s), Toast.LENGTH_LONG).show(); }

    public static void vibrate(Context c, long ms) {
        try {
            Vibrator v = c.getSystemService(Vibrator.class);
            if (v != null) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Exception ignored) {}
    }
    public static void vibrateDone(Context c) {
        try {
            Vibrator v = c.getSystemService(Vibrator.class);
            if (v != null && v.hasAmplitudeControl()) v.vibrate(VibrationEffect.createWaveform(new long[]{0, 60, 50, 100}, new int[]{0, 180, 0, 255}, -1));
            else if (v != null) v.vibrate(VibrationEffect.createOneShot(160, VibrationEffect.DEFAULT_AMPLITUDE));
        } catch (Exception ignored) {}
    }

    public static FrameLayout.LayoutParams flp(int w, int h, int gravity) { return new FrameLayout.LayoutParams(w, h, gravity); }

    public static androidx.appcompat.app.AlertDialog.Builder dialog(Context c) { return new LDialog(c); }

    /** Dialog builder that translates every label and lays out right-to-left in Persian. */
    public static class LDialog extends androidx.appcompat.app.AlertDialog.Builder {
        LDialog(Context c) { super(c, R.style.VidensaDialog); }
        @Override public LDialog setTitle(CharSequence t) { super.setTitle(L.t(t)); return this; }
        @Override public LDialog setMessage(CharSequence m) { super.setMessage(L.t(m)); return this; }
        @Override public LDialog setPositiveButton(CharSequence t, android.content.DialogInterface.OnClickListener l) { super.setPositiveButton(L.t(t), l); return this; }
        @Override public LDialog setNegativeButton(CharSequence t, android.content.DialogInterface.OnClickListener l) { super.setNegativeButton(L.t(t), l); return this; }
        @Override public LDialog setNeutralButton(CharSequence t, android.content.DialogInterface.OnClickListener l) { super.setNeutralButton(L.t(t), l); return this; }
        @Override public LDialog setItems(CharSequence[] items, android.content.DialogInterface.OnClickListener l) {
            CharSequence[] o = new CharSequence[items.length]; for (int i = 0; i < items.length; i++) o[i] = L.t(items[i]);
            super.setItems(o, l); return this;
        }
        @Override public androidx.appcompat.app.AlertDialog create() {
            androidx.appcompat.app.AlertDialog d = super.create();
            if (L.fa()) d.setOnShowListener(x -> {
                android.view.Window w = d.getWindow(); if (w == null) return;
                w.getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                Typeface f = L.font(d.getContext(), 0), fb = L.font(d.getContext(), 1);
                applyFont(w.getDecorView(), f, fb);
                w.getDecorView().post(() -> applyFont(w.getDecorView(), f, fb));   // list items are laid out after show
            });
            return d;
        }
    }
    /** Vazirmatn on every TextView under v (bold where the view was bold). */
    public static void applyFont(View v, Typeface reg, Typeface bold) {
        if (reg == null) return;
        if (v instanceof TextView) {
            TextView t = (TextView) v; Typeface cur = t.getTypeface();
            t.setTypeface(cur != null && cur.isBold() ? bold : reg);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) applyFont(g.getChildAt(i), reg, bold);
        }
    }

    public static void card(View v, int color) { v.setBackground(glass(v.getContext(), 20)); }

    public static boolean atLeast(int sdk) { return Build.VERSION.SDK_INT >= sdk; }
}
