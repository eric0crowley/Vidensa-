package com.vidensa.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** VideoDetailsFragment: header card, options card, resolution list, sheets, Preview / Compress. */
public class DetailsActivity extends AppCompatActivity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private VideoItem video;
    private int W, H;                       // rotation-corrected
    private final List<Quality> options = new ArrayList<>();
    private final List<View> rows = new ArrayList<>();
    private int selected = 0;               // d5.f (default Original)
    private Quality current;                // v0
    private String fileName;                // y0
    private TextView fileNameView, volumeLabel;
    private CheckBox metaBox, audioBox;
    private SeekBar volume;
    private LinearLayout list;
    private Double volumeFactor;            // wr1.u

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        video = (VideoItem) getIntent().getSerializableExtra("video");
        if (video == null) { finish(); return; }
        String src = getIntent().getStringExtra("source");
        video.source = src == null ? "unknown" : src;
        if (video.path != null && !new File(video.path).canRead()) video.path = null;

        FrameLayout root = new FrameLayout(this);
        LinearLayout col = Ui.vbox(this);
        root.addView(col, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        ImageView help = Ui.icon(this, Icons.HELP, Brand.ACCENT_LIGHT, 24, 12);
        help.setOnClickListener(v -> startActivity(new Intent(this, PagesActivity.class).putExtra("page", "faq").putExtra("source", "video_details_fragment")));
        LinearLayout hdr = Ui.header(this, "Choose quality", help);
        ((TextView) ((LinearLayout) hdr.getChildAt(0)).getChildAt(1)).setTextSize(24);
        col.addView(hdr);

        ScrollView sv = new ScrollView(this);
        LinearLayout body = Ui.vbox(this);
        int p = Ui.dp(this, 16); body.setPaddingRelative(p, p, p, p);
        sv.addView(body);
        col.addView(sv, Ui.lp(Ui.MATCH, 0, 1f));

        body.addView(headerCard());
        body.addView(Ui.space(this, 16));
        list = Ui.vbox(this);
        body.addView(list, Ui.lp(Ui.MATCH, Ui.WRAP));
        ProgressBar pb = new ProgressBar(this);
        pb.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Brand.ACCENT_LIGHT));
        list.addView(pb, Ui.lp(Ui.MATCH, Ui.dp(this, 48)));
        TextView more = Ui.text(this, "MORE OPTIONS", 12, Brand.ACCENT_LIGHT, 1); more.setLetterSpacing(0.08f);
        body.addView(more, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 4, 14, 0, 10));
        body.addView(optionsCard());

        LinearLayout bar = Ui.hbox(this);
        bar.setPaddingRelative(p, Ui.dp(this, 8), p, Ui.dp(this, 12));
        bar.setBackgroundColor(0x00000000);
        TextView prev = Ui.secondary(this, "Preview");
        TextView comp = Ui.primary(this, "Compress");
        prev.setCompoundDrawablesRelativeWithIntrinsicBounds(Icons.of(this, Icons.EYE, 0xFFFFFFFF, 20), null, null, null);
        comp.setCompoundDrawablesRelativeWithIntrinsicBounds(Icons.of(this, Icons.BOLT, 0xFFFFFFFF, 20), null, null, null);
        prev.setCompoundDrawablePadding(Ui.dp(this, 8)); comp.setCompoundDrawablePadding(Ui.dp(this, 8));
        bar.addView(prev, Ui.lp(0, Ui.dp(this, 56), 1f));
        View gap = new View(this); bar.addView(gap, Ui.lp(Ui.dp(this, 12), 1));
        bar.addView(comp, Ui.lp(0, Ui.dp(this, 56), 1.25f));
        col.addView(bar, Ui.lp(Ui.MATCH, Ui.WRAP));
        prev.setOnClickListener(v -> preview());
        comp.setOnClickListener(v -> compress());

        if ("bin".equals(video.ext)) {
            TextView un = Ui.text(this, "This video format is not supported.\nPlease try another video.", 16, 0xFFFFFFFF, 1);
            un.setGravity(Gravity.CENTER); un.setBackgroundColor(0xCE000000); un.setClickable(true);
            root.addView(un, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        }
        Ui.insets(root);
        setContentView(root);

        fileName = Policy.defaultName(video.name, video.ext, n -> new File(Fmt.outDir(), n).exists());
        fileNameView.setText(fileName);

        new Thread(() -> {
            int[] d = VideoRepo.displaySize(this, video);
            W = d[0]; H = d[1];
            List<Quality> l = Options.build(W, H, video.sizeKb);
            main.post(() -> showOptions(l));
        }).start();

        if (!App.prefs().getBoolean(Prefs.PREVIEW_DIALOG_SHOWN, false) && !"bin".equals(video.ext)) {
            App.prefs().edit().putBoolean(Prefs.PREVIEW_DIALOG_SHOWN, true).apply();
            Ui.dialog(this).setTitle("Preview Feature Tip")
                    .setMessage("Use the Preview feature to see how your video will look like before compressing it.\n\nTo preview a sample of the output, click on the Preview button.")
                    .setCancelable(false).setPositiveButton("Ok", null).show();
        }
    }

    private View headerCard() {
        LinearLayout card = Ui.hbox(this);
        int p = Ui.dp(this, 12); card.setPaddingRelative(p, p, Ui.dp(this, 16), p);
        card.setBackground(Ui.glassSelected(this, 22));
        FrameLayout tf = new FrameLayout(this);
        ImageView th = new ImageView(this); th.setScaleType(ImageView.ScaleType.CENTER_CROP);
        th.setBackground(Ui.round(this, 0xFF1C1640, 14)); th.setClipToOutline(true);
        tf.addView(th, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        ImageView play = new ImageView(this); play.setImageDrawable(Icons.of(this, Icons.PLAY, 0xFFFFFFFF, 22));
        play.setBackground(Ui.stroke(this, 0x66000000, 0xCCFFFFFF, 22, 1.5f));
        play.setPaddingRelative(Ui.dp(this, 9), Ui.dp(this, 9), Ui.dp(this, 7), Ui.dp(this, 9));
        tf.addView(play, Ui.flp(Ui.dp(this, 42), Ui.dp(this, 42), Gravity.CENTER));
        TextView dur = Ui.text(this, Fmt.mmss(video.durationSec), 11, 0xFFFFFFFF, 1);
        dur.setBackground(Ui.round(this, 0x99000000, 6)); dur.setPaddingRelative(Ui.dp(this, 5), Ui.dp(this, 1), Ui.dp(this, 5), Ui.dp(this, 1));
        FrameLayout.LayoutParams dl = Ui.flp(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.START); dl.setMargins(Ui.dp(this, 6), 0, 0, Ui.dp(this, 6));
        tf.addView(dur, dl);
        Thumbs.load(th, video.uri, video.path);
        tf.setOnClickListener(v -> {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(video.uri), "video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                startActivity(i);
            } catch (Exception e) { Ui.toast(this, "No app found to play video"); }
        });
        card.addView(tf, Ui.lp(Ui.dp(this, 132), Ui.dp(this, 92)));
        LinearLayout t = Ui.vbox(this);
        TextView name = Ui.text(this, "", 16, 0xFFFFFFFF, 1); LText.raw(name, video.name);
        name.setMaxLines(1); name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        t.addView(name);
        TextView res = Ui.text(this, Fmt.size(true, video.sizeKb * 1000) + "  \u2022  " + Fmt.wxh(video.width, video.height), 13, Brand.ON_SURFACE_VARIANT);
        res.setTag("res");
        t.addView(res, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 4, 0, 0));
        android.graphics.drawable.GradientDrawable line = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{Brand.ACCENT, Brand.ACCENT_LIGHT, 0x339D85FF});
        line.setCornerRadius(Ui.dp(this, 2));
        View lv = new View(this); lv.setBackground(line);
        t.addView(lv, Ui.lpm(this, Ui.MATCH, Ui.dp(this, 3), 0, 12, 0, 0));
        TextView fmt = Ui.text(this, video.ext.toUpperCase(Locale.US), 11, Brand.MUTED, 1);
        fmt.setGravity(Gravity.END);
        t.addView(fmt, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 6, 0, 0));
        card.addView(t, Ui.lpm(this, 0, Ui.WRAP, 14, 0, 0, 0)); ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        return card;
    }

    private View optionsCard() {
        LinearLayout card = Ui.vbox(this);
        int p = Ui.dp(this, 16); card.setPaddingRelative(p, Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 10));
        card.setBackground(Ui.glass(this, 20));
        card.addView(Ui.text(this, "Output file name", 12, Brand.ON_SURFACE_VARIANT));
        LinearLayout fn = Ui.hbox(this);
        fileNameView = Ui.text(this, "", 14, 0xFFFFFFFF, 2);
        fileNameView.setMaxLines(2); fileNameView.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        fn.addView(fileNameView, Ui.lp(0, Ui.WRAP, 1f));
        ImageView ed = new ImageView(this); ed.setImageDrawable(Icons.of(this, Icons.EDIT, Brand.ACCENT_LIGHT, 18));
        fn.addView(ed, Ui.lp(Ui.dp(this, 32), Ui.dp(this, 32)));
        fn.setPaddingRelative(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        Ui.clickable(fn, null);
        fn.setOnClickListener(v -> nameSheet());
        card.addView(fn);
        card.addView(Ui.divider(this, Brand.DIVIDER), Ui.lpm(this, Ui.MATCH, 1, 0, 8, 0, 4));

        metaBox = check("Copy Metadata", "Copy metadata", "Copy original file's metadata like original date, description, author, etc. to the compressed file", card);
        audioBox = check("Remove Audio", "Remove audio", "If this option is selected, the output file will not have any sound, music or audio", card);

        LinearLayout vh = Ui.hbox(this);
        vh.addView(Ui.text(this, "Audio Volume", 14, 0xFFFFFFFF, 2), Ui.lp(0, Ui.WRAP, 1f));
        volumeLabel = Ui.text(this, "100% (Original)", 13, Brand.ON_SURFACE_VARIANT);
        vh.addView(volumeLabel);
        TextView reset = Ui.text(this, "Reset", 13, Brand.RESET, 1);
        reset.setPaddingRelative(Ui.dp(this, 12), Ui.dp(this, 6), 0, Ui.dp(this, 6));
        vh.addView(reset);
        card.addView(vh, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        volume = new SeekBar(this); volume.setMax(300); volume.setProgress(100);
        volume.setProgressTintList(android.content.res.ColorStateList.valueOf(Brand.ACCENT));
        volume.setThumbTintList(android.content.res.ColorStateList.valueOf(Brand.ACCENT_LIGHT));
        card.addView(volume, Ui.lp(Ui.MATCH, Ui.WRAP));
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int i, boolean user) {
                if (!user) return;
                if (i == 0) { audioBox.setChecked(true); volumeFactor = null; return; }
                volumeFactor = i / 100.0;
                volumeLabel.setText(String.format(Locale.US, "%d%%", i));
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        reset.setOnClickListener(v -> { volume.setProgress(100); volumeFactor = null; volumeLabel.setText("100% (Original)"); });
        audioBox.setOnCheckedChangeListener((x, on) -> { volume.setEnabled(!on); volume.setAlpha(on ? 0.4f : 1f); });
        return card;
    }

    private CheckBox check(String label, String helpTitle, String helpText, LinearLayout parent) {
        LinearLayout row = Ui.hbox(this);
        CheckBox cb = new CheckBox(this); cb.setText(L.t(label)); if (L.font(this, 0) != null) cb.setTypeface(L.font(this, 0)); cb.setTextColor(0xFFFFFFFF); cb.setTextSize(14);
        cb.setButtonTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{Brand.ACCENT_LIGHT, Brand.MUTED}));
        row.addView(cb, Ui.lp(0, Ui.WRAP, 1f));
        ImageView i = Ui.icon(this, Icons.INFO, Brand.ON_SURFACE_VARIANT, 18, 8);
        i.setOnClickListener(v -> Ui.dialog(this).setTitle(helpTitle).setMessage(helpText).setPositiveButton("Ok", null).show());
        row.addView(i, Ui.lp(Ui.dp(this, 36), Ui.dp(this, 36)));
        parent.addView(row);
        return cb;
    }

    // ---------------- option list (d5 variant 1) ----------------
    private void showOptions(List<Quality> l) {
        options.clear(); options.addAll(l);
        video.width = W; video.height = H;
        list.removeAllViews(); rows.clear();
        View resView = getWindow().getDecorView().findViewWithTag("res");
        if (resView instanceof TextView) ((TextView) resView).setText(Fmt.size(true, video.sizeKb * 1000) + "  \u2022  " + Fmt.wxh(W, H));
        for (int i = 0; i < l.size(); i++) {
            final int idx = i;
            Quality q = l.get(i);
            LinearLayout row = Ui.hbox(this);
            row.setPaddingRelative(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
            FrameLayout tile = new FrameLayout(this);
            tile.setBackground(Ui.stroke(this, 0x337C5CFF, 0x449D85FF, 12, 1));
            ImageView ic = new ImageView(this); ic.setImageDrawable(Icons.of(this, iconFor(q), Brand.ACCENT_LIGHT, 22));
            tile.addView(ic, Ui.flp(Ui.dp(this, 22), Ui.dp(this, 22), Gravity.CENTER));
            row.addView(tile, Ui.lp(Ui.dp(this, 44), Ui.dp(this, 44)));
            LinearLayout t = Ui.vbox(this);
            LinearLayout tr = Ui.hbox(this);
            String[] tt = splitTitle(q);
            TextView title = Ui.text(this, tt[0], 16, 0xFFFFFFFF, 1);
            title.setSingleLine(true); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tr.addView(title, Ui.lp(Ui.WRAP, Ui.WRAP));
            String badge = badgeFor(q);
            if (badge != null) tr.addView(Ui.pill(this, badge, 0x337C5CFF, Brand.ACCENT_LIGHT), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 8, 0, 0, 0));
            t.addView(tr);
            String desc = tt[1] != null ? tt[1] : prettyDesc(q.desc);
            TextView d = Ui.text(this, desc == null ? "" : desc, 13, Brand.ON_SURFACE_VARIANT);
            d.setSingleLine(true); d.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (desc == null) d.setVisibility(View.GONE);
            t.addView(d, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 2, 0, 0));
            TextView err = Ui.text(this, q.I == null ? "" : q.I, 12, Brand.ERROR);
            err.setVisibility(q.H ? View.VISIBLE : View.GONE);
            t.addView(err);
            row.addView(t, Ui.lpm(this, 0, Ui.WRAP, 14, 0, 8, 0)); ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
            View radio = new View(this);
            if (q.F || (q.B && q.C == -1)) {
                ImageView ch = new ImageView(this); ch.setImageDrawable(Icons.of(this, Icons.CHEVRON, Brand.ON_SURFACE_VARIANT, 22));
                radio = ch;
            }
            row.addView(radio, Ui.lp(Ui.dp(this, 22), Ui.dp(this, 22)));
            if (q.H) row.setAlpha(0.5f);
            row.setOnClickListener(v -> {
                if (options.get(idx).H) { Ui.toast(this, "This option is disabled"); return; }
                select(idx, true);
            });
            list.addView(row, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 0, 0, 10));
            rows.add(row);
        }
        if (options.get(selected).H) for (int i = 0; i < options.size(); i++) if (!options.get(i).H) { selected = i; break; }
        select(selected, false);
    }

    private void highlight() {
        for (int i = 0; i < rows.size(); i++) {
            LinearLayout r = (LinearLayout) rows.get(i);
            boolean sel = i == selected;
            r.setBackground(Ui.ripple(sel ? Ui.glassSelected(this, 18) : Ui.glass(this, 18), null));
            if (sel) Ui.glow(r, 6); else r.setElevation(0);
            View radio = r.getChildAt(2);
            if (!(radio instanceof ImageView)) {
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                if (sel) { g.setColor(Brand.ACCENT); g.setStroke(Ui.dp(this, 5), 0xFFE3DAFF); }
                else { g.setColor(0x00000000); g.setStroke(Ui.dp(this, 2), Brand.MUTED); }
                radio.setBackground(g);
            }
            FrameLayout tile = (FrameLayout) r.getChildAt(0);
            tile.setBackground(sel ? Ui.stroke(this, Brand.ACCENT, 0x88E3DAFF, 12, 1) : Ui.stroke(this, 0x337C5CFF, 0x449D85FF, 12, 1));
            ((ImageView) tile.getChildAt(0)).setImageDrawable(Icons.of(this, iconFor(options.get(i)), sel ? 0xFFFFFFFF : Brand.ACCENT_LIGHT, 22));
            if (sel && !options.get(i).H) { r.setScaleX(0.98f); r.setScaleY(0.98f); r.animate().scaleX(1f).scaleY(1f).setDuration(180).start(); }
        }
    }

    private static String iconFor(Quality q) {
        String k = q.key == null ? "" : q.key;
        if (k.startsWith("Original")) return Icons.MONITOR;
        if (k.equals("Recommended")) return Icons.SPARKLE;
        if (k.contains("WhatsApp")) return Icons.CHAT;
        if (k.contains("Gmail")) return Icons.MAIL;
        if (k.equals("Custom File Size")) return Icons.SIZE;
        if (k.equals("Custom Resolution")) return Icons.TUNE;
        return Icons.IMAGE;
    }

    private static String badgeFor(Quality q) {
        String k = q.key == null ? "" : q.key;
        if (k.equals("Recommended")) return "BEST BALANCE";
        if (k.contains("WhatsApp")) return "FOR SHARING";
        if (k.contains("Gmail")) return "FOR EMAIL";
        return null;
    }

    /** "Compress for WhatsApp | 16 MB" → {"WhatsApp", "16 MB"}; others keep their title. */
    private static String[] splitTitle(Quality q) {
        String t = q.title == null ? "" : q.title;
        if (t.contains("|")) {
            String[] a = t.split("\\|");
            return new String[]{a[0].replace("Compress for", "").trim(), a[1].trim()};
        }
        if (t.startsWith("Recommended")) return new String[]{"Recommended", null};
        if (t.endsWith(" Resolution") && !t.startsWith("Custom") && !t.startsWith("Original")) return new String[]{t.replace(" Resolution", ""), null};
        return new String[]{t, null};
    }

    /** "(1920x1080) | Compress at original resolution" → "1920 × 1080 · Compress at original resolution" */
    private static String prettyDesc(String d) {
        if (d == null) return null;
        return d.replace("(", "").replace(")", "").replaceAll("(\\d+)x(\\d+)", "$1 \u00d7 $2").replace(" | ", " \u00b7 ");
    }

    /** e0 */
    private void select(int idx, boolean user) {
        selected = idx;
        current = options.get(idx);
        highlight();
        if (!user) return;
        if (current.B && current.C == -1) customSizeSheet();
        else if (current.F) customResolutionSheet();
    }

    private void resetToOriginal() { select(0, false); }

    private void refreshRow(int idx) {
        LinearLayout r = (LinearLayout) rows.get(idx);
        TextView d = (TextView) ((LinearLayout) r.getChildAt(1)).getChildAt(1);
        d.setText(prettyDesc(options.get(idx).desc)); d.setVisibility(View.VISIBLE);
    }

    // ---------------- sheets ----------------
    private BottomSheetDialog sheet(View content) {
        BottomSheetDialog d = new BottomSheetDialog(this);
        d.setContentView(content);
        d.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        d.getBehavior().setSkipCollapsed(true);
        return d;
    }

    private EditText field(String hint, int maxLen, boolean number) {
        EditText e = new EditText(this);
        e.setHint(L.t(hint)); if (L.font(this, 0) != null) e.setTypeface(L.font(this, 0)); e.setTextColor(0xFFFFFFFF); e.setHintTextColor(Brand.MUTED); e.setSingleLine(true);
        e.setBackground(Ui.stroke(this, 0x1AFFFFFF, Brand.GLASS_STROKE, 14, 1));
        int p = Ui.dp(this, 12); e.setPaddingRelative(p, p, p, p);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        if (number) e.setInputType(InputType.TYPE_CLASS_NUMBER);
        return e;
    }

    /** 4a: Custom File Size. */
    private void customSizeSheet() {
        final int idx = selected;
        final Quality q = options.get(idx);
        LinearLayout l = Ui.vbox(this);
        int p = Ui.dp(this, 20); l.setPaddingRelative(p, p, p, p);
        LinearLayout top = Ui.hbox(this);
        top.addView(Ui.text(this, "Custom File Size", 18, 0xFFFFFFFF, 1), Ui.lp(0, Ui.WRAP, 1f));
        ImageView close = Ui.icon(this, Icons.CLOSE, Brand.ON_BG, 22, 8);
        top.addView(close, Ui.lp(Ui.dp(this, 40), Ui.dp(this, 40)));
        l.addView(top);
        l.addView(Ui.text(this, "Original file size: " + Fmt.size(false, video.sizeKb * 1000), 13, Brand.ON_SURFACE_VARIANT));
        LinearLayout r = Ui.hbox(this); r.setGravity(Gravity.CENTER);
        TextView minus = Ui.secondary(this, "−"); TextView plus = Ui.secondary(this, "+");
        EditText et = field("Size", 5, true); et.setText("20"); et.setGravity(Gravity.CENTER);
        r.addView(minus, Ui.lp(Ui.dp(this, 56), Ui.dp(this, 48)));
        r.addView(et, Ui.lpm(this, Ui.dp(this, 110), Ui.WRAP, 12, 0, 6, 0));
        r.addView(Ui.text(this, "MB", 16, 0xFFFFFFFF, 1), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 0, 12, 0));
        r.addView(plus, Ui.lp(Ui.dp(this, 56), Ui.dp(this, 48)));
        l.addView(r, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 20, 0, 8));
        SeekBar sb = new SeekBar(this); sb.setMax(95); sb.setProgress(15);
        l.addView(sb, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 8, 0, 16));
        TextView go = Ui.primary(this, "Compress");
        l.addView(go, Ui.lp(Ui.MATCH, Ui.dp(this, 52)));
        BottomSheetDialog d = sheet(l);
        final boolean[] ok = {false};
        final boolean[] lock = {false};
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int i, boolean u) { if (u) { lock[0] = true; et.setText(String.valueOf(i + 5)); lock[0] = false; } }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) {
                if (lock[0]) return;
                try { int v = Integer.parseInt(e.toString()); sb.setProgress(Math.max(0, Math.min(95, v - 5))); } catch (Exception ignored) {}
            }
        });
        minus.setOnClickListener(v -> {
            int cur = parse(et);
            if (cur - 1 < 2) { Ui.toast(this, "File size must be greater than or equal to 2 MB"); return; }
            et.setText(String.valueOf(cur - 1));
        });
        plus.setOnClickListener(v -> et.setText(String.valueOf(parse(et) + 1)));
        close.setOnClickListener(v -> d.dismiss());
        go.setOnClickListener(v -> {
            String s = et.getText().toString().trim();
            if (s.isEmpty()) { Ui.toast(this, "Please enter a size"); return; }
            int mb = parse(et);
            if (mb < 2) { Ui.toast(this, "File size must be greater than or equal to 2 MB"); return; }
            if ((long) mb * 1000 > video.sizeKb) { et.setError("File size must be less than " + Fmt.size(false, video.sizeKb * 1000)); return; }
            long C = (long) mb * 8000;
            if (Cmd.targetBitrates(C, video.durationSec) == null) { et.setError("Target size is too small for this video's length. Please choose a larger size."); return; }
            q.C = C;
            ok[0] = true;
            d.dismiss();
            compress();
        });
        d.setOnDismissListener(x -> { if (!ok[0]) { q.C = -1; resetToOriginal(); } });
        d.show();
    }

    private static int parse(EditText e) { try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception x) { return 0; } }

    /** 4b: Custom Resolution (j30). */
    private void customResolutionSheet() {
        final int idx = selected;
        final Quality q = options.get(idx);
        final boolean portrait = H > W;
        final float ratio = portrait ? (float) H / W : (float) W / H;
        LinearLayout l = Ui.vbox(this);
        int p = Ui.dp(this, 20); l.setPaddingRelative(p, p, p, p);
        l.addView(Ui.text(this, "Custom Resolution", 18, 0xFFFFFFFF, 1));
        l.addView(Ui.text(this, "Original: " + W + "x" + H, 13, Brand.ON_SURFACE_VARIANT), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 4, 0, 12));
        LinearLayout r = Ui.hbox(this);
        EditText w = field("Width", 5, true), h = field("Height", 5, true);
        int nw = q.z != null ? q.z : W, nh = q.A != null ? q.A : H;
        w.setText(String.valueOf(nw)); h.setText(String.valueOf(nh));
        r.addView(w, Ui.lp(0, Ui.WRAP, 1f));
        r.addView(Ui.text(this, "  x  ", 16, 0xFFFFFFFF, 1));
        r.addView(h, Ui.lp(0, Ui.WRAP, 1f));
        l.addView(r);
        CheckBox lock = new CheckBox(this); lock.setText(L.t("Lock aspect ratio")); if (L.font(this, 0) != null) lock.setTypeface(L.font(this, 0)); lock.setTextColor(0xFFFFFFFF); lock.setChecked(true);
        l.addView(lock, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 8, 0, 0));
        SeekBar sb = new SeekBar(this); sb.setMax(Math.min(W, H)); sb.setProgress(Math.min(nw, nh));
        l.addView(sb, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 8, 0, 16));
        TextView done = Ui.primary(this, "Done");
        l.addView(done, Ui.lp(Ui.MATCH, Ui.dp(this, 52)));
        BottomSheetDialog d = sheet(l);
        final boolean[] busy = {false}, ok = {false};
        Runnable fromW = () -> { if (!lock.isChecked() || busy[0]) return; int v = parse(w); busy[0] = true;
            h.setText(String.valueOf(Options.evenDown(portrait ? (int) (v * ratio) : (int) (v / ratio)))); busy[0] = false; };
        Runnable fromH = () -> { if (!lock.isChecked() || busy[0]) return; int v = parse(h); busy[0] = true;
            w.setText(String.valueOf(Options.evenDown(portrait ? (int) (v / ratio) : (int) (v * ratio)))); busy[0] = false; };
        w.addTextChangedListener(watch(fromW)); h.addTextChangedListener(watch(fromH));
        lock.setOnCheckedChangeListener((x, on) -> sb.setAlpha(on ? 1f : 0.3f));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int i, boolean u) {
                if (!u) return;
                lock.setChecked(true);
                int v = Options.evenDown(i);
                if (portrait) w.setText(String.valueOf(v)); else h.setText(String.valueOf(v));
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        done.setOnClickListener(v -> {
            int a = parse(w), b = parse(h);
            if (a < 128 || b < 128) { Ui.toast(this, "Width and height must be greater than or equal to 128"); return; }
            if (a > W) { Ui.toast(this, "Width should be less than " + W); return; }
            if (b > H) { Ui.toast(this, "Height should be less than " + H); return; }
            if (a % 2 != 0 || b % 2 != 0) { Ui.toast(this, "Width and height must be multiples of 2"); return; }
            if (a == W && b == H) { q.z = null; q.A = null; } else { q.z = a; q.A = b; }
            q.desc = "New Resolution: " + a + "x" + b;
            ok[0] = true;
            refreshRow(idx);
            d.dismiss();
        });
        d.setOnDismissListener(x -> { if (!ok[0]) resetToOriginal(); });
        d.show();
    }

    private static TextWatcher watch(Runnable r) {
        return new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) { r.run(); }
        };
    }

    /** 4c: output file name (e30). */
    private void nameSheet() {
        LinearLayout l = Ui.vbox(this);
        int p = Ui.dp(this, 20); l.setPaddingRelative(p, p, p, p);
        l.addView(Ui.text(this, "Output file name", 18, 0xFFFFFFFF, 1));
        LinearLayout r = Ui.hbox(this);
        EditText e = field("File name", 70, false);
        String cur = fileName.endsWith("." + video.ext) ? fileName.substring(0, fileName.length() - video.ext.length() - 1) : fileName;
        e.setText(cur); e.setSelection(e.getText().length());
        r.addView(e, Ui.lp(0, Ui.WRAP, 1f));
        r.addView(Ui.text(this, "  ." + video.ext, 15, Brand.ON_SURFACE_VARIANT));
        l.addView(r, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 12, 0, 16));
        TextView done = Ui.primary(this, "Done");
        l.addView(done, Ui.lp(Ui.MATCH, Ui.dp(this, 52)));
        BottomSheetDialog d = sheet(l);
        done.setOnClickListener(v -> {
            String n = Policy.stripKnownExt(e.getText().toString().trim());
            String err = Policy.validateName(n);
            if (err != null) { Ui.toast(this, err); return; }
            String full = n + "." + video.ext;
            File f = new File(Fmt.outDir(), full);
            if (!full.equals(fileName) && f.exists()) { Ui.toast(this, "File with this name already exists"); return; }
            if (!f.exists()) {
                try { if (!f.createNewFile()) throw new Exception(); //noinspection ResultOfMethodCallIgnored
                    f.delete(); }
                catch (Exception x) { Ui.toast(this, "Unable to rename. Please try with a different name"); return; }
            }
            fileName = full; fileNameView.setText(full);
            d.dismiss();
        });
        d.show();
    }

    // ---------------- preview / compress ----------------
    private Quality finalQuality() {
        Quality q = current.copy();
        q.v = fileName; q.D = metaBox.isChecked(); q.G = audioBox.isChecked();
        q.u = q.G ? null : volumeFactor; q.w = video.source;
        return q;
    }

    private void preview() {
        if (current == null) { Ui.toast(this, "Please select a resolution"); return; }
        if (current.B && current.C == -1) { customSizeSheet(); return; }
        startActivity(new Intent(this, PreviewActivity.class).putExtra("video", video).putExtra("quality", finalQuality()));
    }

    private void compress() {
        if (current == null) { Ui.toast(this, "Please select a resolution"); return; }
        if (current.B && current.C == -1) { customSizeSheet(); return; }
        Quality q = finalQuality();
        String msg = null;
        if (q.B && q.C == 128000 && video.sizeKb < 15950) msg = "Video is already smaller than 16 MB required by WhatsApp.\n\nDo you still want to proceed?";
        else if (q.B && q.C == 200000 && video.sizeKb < 24950) msg = "Video is already smaller than 25 MB required by Gmail.\n\nDo you still want to proceed?";
        else if (q.B && q.C > 0 && "Custom File Size".equals(q.key) && video.sizeKb < q.C / 8)
            msg = "Video is already smaller than " + (q.C / 8000) + " MB.\n\nDo you still want to proceed?";
        if (msg != null) {
            Ui.dialog(this).setTitle("Warning").setMessage(msg).setPositiveButton("Yes", (x, y) -> start(q)).setNegativeButton("No", null).show();
        } else start(q);
    }

    /** f0() */
    private void start(Quality q) {
        if (MainActivity.busy(this)) return;
        Ui.vibrate(this, 65);
        try { CompressionService.start(this, video, q); }
        catch (SecurityException e) { Ui.toast(this, "No permission to read file"); return; }
        catch (Exception e) { Ui.toast(this, "Something went wrong. Please try again"); return; }
        startActivity(new Intent(this, StatsActivity.class).putExtra("duration", video.durationSec));
        finish();
    }

    static boolean closeOnResume;

    @Override protected void onResume() {
        super.onResume();
        if (closeOnResume) { closeOnResume = false; finish(); }
    }

    static void startFromPreview(AppCompatActivity a, VideoItem v, Quality q) {
        Ui.vibrate(a, 65);
        closeOnResume = true;
        try { CompressionService.start(a, v, q); }
        catch (Exception e) { Ui.toast(a, "Something went wrong. Please try again"); return; }
        a.startActivity(new Intent(a, StatsActivity.class).putExtra("duration", v.durationSec));
    }
}
