package com.vidensa.app;

import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.style.UnderlineSpan;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;

/** EntryActivity: reads shared URI, shows onboarding once, then opens MainActivity (with data). */
public class EntryActivity extends AppCompatActivity {
    private Uri shared;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        shared = readShared(getIntent());
        if (!App.prefs().getBoolean(Prefs.SHOW_GET_STARTED, true)) { proceed(); return; }

        FrameLayout root = new FrameLayout(this);
        ScrollView sv = new ScrollView(this); sv.setFillViewport(true);
        LinearLayout col = Ui.vbox(this); col.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = Ui.dp(this, 22); col.setPaddingRelative(p, 0, p, p);
        sv.addView(col);
        root.addView(sv, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        Ui.insets(root);

        ImageView hero = new ImageView(this); hero.setImageResource(R.drawable.hero_welcome);
        hero.setScaleType(ImageView.ScaleType.CENTER_CROP); hero.setAdjustViewBounds(true);
        LinearLayout.LayoutParams hl = Ui.lp(Ui.MATCH, Ui.WRAP);
        hl.leftMargin = -p; hl.rightMargin = -p;
        col.addView(hero, hl);
        hero.setAlpha(0f); hero.setScaleX(0.92f); hero.setScaleY(0.92f);
        hero.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(900).start();

        TextView name = Ui.text(this, Brand.NAME, 46, 0xFFFFFFFF, 1); name.setGravity(Gravity.CENTER);
        name.setShadowLayer(Ui.dp(this, 18), 0, 0, 0xAA7C5CFF);
        col.addView(name, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, -Ui.dp(this, 24), 0, 0));
        // Bilingual brand block: Latin name above, Persian name + both subtitles below.
        TextView sub = Ui.text(this, "", 18, 0xFFE3DAFF); LText.raw(sub, Brand.FULL_NAME.substring(Brand.NAME.length() + 3)); sub.setGravity(Gravity.CENTER);
        col.addView(sub);
        TextView subFa = Ui.text(this, "", 16, 0xFFB9A6FF, 2); LText.raw(subFa, L.NAME_FA + " \u2013 \u0641\u0634\u0631\u062f\u0647\u200c\u0633\u0627\u0632 \u0648\u06cc\u062f\u06cc\u0648");
        subFa.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this, R.font.vazirmatn_medium)); subFa.setGravity(Gravity.CENTER);
        col.addView(subFa, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 2, 0, 0));
        col.addView(Ui.space(this, 26));
        col.addView(feature(Icons.COMPRESS, "Exceptional Compression", " \u2014 Up to 90% smaller, same quality"));
        col.addView(Ui.space(this, 12));
        col.addView(feature(Icons.OFFLINE, "100% Offline", " \u2014 Your videos never leave your phone"));
        col.addView(Ui.space(this, 12));
        col.addView(feature(Icons.FOLDER_ZIP, "Whole folders", " \u2014 Clone a folder with every video compressed"));
        LinearLayout spacer = new LinearLayout(this);
        col.addView(spacer, Ui.lp(1, 0, 1f));
        col.addView(Ui.space(this, 22));

        TextView go = Ui.primary(this, "Get Started");
        go.setOnClickListener(v -> {
            Ui.vibrate(this, 65);
            App.prefs().edit().putBoolean(Prefs.SHOW_GET_STARTED, false).apply();
            proceed();
        });
        col.addView(go, Ui.lp(Ui.MATCH, Ui.dp(this, 56)));

        SpannableString s = new SpannableString(L.t("By continuing you agree to our privacy policy"));
        String str = s.toString(); String link = L.fa() ? "\u062d\u0631\u06cc\u0645 \u062e\u0635\u0648\u0635\u06cc" : "privacy policy";
        int at = Math.max(0, str.indexOf(link));
        s.setSpan(new UnderlineSpan(), at, Math.min(str.length(), at + link.length()), 0);
        TextView priv = Ui.text(this, "", 12, Brand.MUTED); priv.setText(s); priv.setGravity(Gravity.CENTER);
        priv.setPaddingRelative(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        priv.setOnClickListener(v -> startActivity(new Intent(this, PagesActivity.class).putExtra("page", "privacy")));
        col.addView(priv, Ui.lp(Ui.MATCH, Ui.WRAP));
        setContentView(root);
    }

    private LinearLayout feature(String icon, String title0, String desc0) {
        String title = L.t(title0), desc = L.t(desc0);
        LinearLayout row = Ui.hbox(this);
        int p = Ui.dp(this, 14); row.setPaddingRelative(p, p, Ui.dp(this, 16), p);
        row.setBackground(Ui.glass(this, 18));
        FrameLayout tile = new FrameLayout(this);
        tile.setBackground(Ui.stroke(this, 0x447C5CFF, 0x559D85FF, 10, 1));
        ImageView iv = new ImageView(this); iv.setImageDrawable(Icons.of(this, icon, Brand.ACCENT_LIGHT, 20));
        tile.addView(iv, Ui.flp(Ui.dp(this, 20), Ui.dp(this, 20), Gravity.CENTER));
        row.addView(tile, Ui.lp(Ui.dp(this, 38), Ui.dp(this, 38)));
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(title);
        sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, title.length(), 0);
        sb.append(desc);
        sb.setSpan(new android.text.style.ForegroundColorSpan(Brand.ON_SURFACE_VARIANT), title.length(), sb.length(), 0);
        TextView t = Ui.text(this, "", 15, 0xFFFFFFFF); t.setText(sb);
        row.addView(t, Ui.lpm(this, 0, Ui.WRAP, 14, 0, 0, 0)); ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        row.setLayoutParams(Ui.lp(Ui.MATCH, Ui.WRAP));
        return row;
    }

    static Uri readShared(Intent i) {
        if (i == null) return null;
        String a = i.getAction();
        if (Intent.ACTION_SEND.equals(a)) {
            Uri u = null;
            try { u = i.getParcelableExtra(Intent.EXTRA_STREAM); } catch (Exception ignored) {}
            if (u == null) { String s = i.getStringExtra(Intent.EXTRA_STREAM); if (s != null) u = Uri.parse(s); }
            if (u == null) { ClipData cd = i.getClipData(); if (cd != null && cd.getItemCount() > 0) u = cd.getItemAt(0).getUri(); }
            return u;
        }
        if (Intent.ACTION_VIEW.equals(a) || Intent.ACTION_EDIT.equals(a)) return i.getData();
        return null;
    }

    /** s() */
    private void proceed() {
        Intent m = new Intent(this, MainActivity.class);
        if (shared != null) {
            m.setData(shared); m.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        try { startActivity(m); }
        catch (SecurityException e) { Ui.toast(this, "No permission to read the video file"); startActivity(new Intent(this, MainActivity.class)); }
        catch (Exception e) { Ui.toast(this, "Unable to read video file"); startActivity(new Intent(this, MainActivity.class)); }
        finish();
    }
}
