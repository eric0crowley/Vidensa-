package com.vidensa.app;

import android.app.RecoverableSecurityException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.style.UnderlineSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.view.WindowCompat;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** CompressionStatsActivity: "Compressing" ring screen → Results screen. */
public class StatsActivity extends AppCompatActivity implements CompressionService.Listener {
    private FrameLayout root;
    private RingView ring; private TextView pct, file;
    private boolean pulsed, resumed, pendingFinish, showingResults;
    private Result pendingDelete; private Runnable pendingDeleteDone;

    private final ActivityResultLauncher<IntentSenderRequest> consent = registerForActivityResult(
            new ActivityResultContracts.StartIntentSenderForResult(), r -> {
                if (r.getResultCode() == RESULT_OK && pendingDelete != null) {
                    // API 30+: the system already deleted it; API 29: consent granted, delete now.
                    try { getContentResolver().delete(Uri.parse(pendingDelete.video.uri), null, null); } catch (Exception ignored) {}
                    pendingDelete.originalDeleted = true; App.reloadVideos = true;
                    if (pendingDeleteDone != null) pendingDeleteDone.run();
                }
                pendingDelete = null;
            });

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        root = new FrameLayout(this);
        Ui.insets(root);
        setContentView(root);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (showingResults) { finishResults(); return; }
                moveTaskToBack(true);   // compression keeps running; same as leaving the app
            }
        });
        if (!CompressionService.running && CompressionService.finished) showResults();
        else if (!CompressionService.running) { startActivity(new android.content.Intent(this, MainActivity.class)); finish(); }
        else showCompressing();
    }

    private ImageView hero;
    private android.animation.Animator breath;

    private void showCompressing() {
        root.removeAllViews();
        LinearLayout col = Ui.vbox(this); col.setGravity(Gravity.CENTER_HORIZONTAL);
        int p = Ui.dp(this, 20); col.setPaddingRelative(p, Ui.dp(this, 4), p, p);
        // top bar: back (leaves app running) + centered brand
        FrameLayout bar = new FrameLayout(this);
        ImageView back = Ui.icon(this, Icons.BACK, Brand.ON_BG, 22, 11);
        back.setBackground(Ui.round(this, 0x33FFFFFF, 22));
        back.setOnClickListener(v -> moveTaskToBack(true));
        bar.addView(back, Ui.flp(Ui.dp(this, 44), Ui.dp(this, 44), Gravity.START | Gravity.CENTER_VERTICAL));
        bar.addView(Ui.text(this, Brand.NAME, 18, 0xFFFFFFFF, 1), Ui.flp(Ui.WRAP, Ui.WRAP, Gravity.CENTER));
        col.addView(bar, Ui.lp(Ui.MATCH, Ui.dp(this, 52)));

        // hero art + ring overlapping its bottom
        hero = new ImageView(this); hero.setImageResource(R.drawable.hero_compress);
        hero.setScaleType(ImageView.ScaleType.FIT_END);
        col.addView(hero, Ui.lpm(this, Ui.MATCH, 0, -Ui.dp(this, 10), 0, -Ui.dp(this, 10), 0));
        ((LinearLayout.LayoutParams) hero.getLayoutParams()).weight = 1;
        hero.setPivotY(0);
        FrameLayout rf = new FrameLayout(this);
        ring = new RingView(this);
        rf.addView(ring, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        pct = Ui.text(this, "0%", 40, 0xFFFFFFFF, 1); pct.setGravity(Gravity.CENTER);
        rf.addView(pct, Ui.flp(Ui.WRAP, Ui.WRAP, Gravity.CENTER));
        col.addView(rf, Ui.lpm(this, Ui.dp(this, 188), Ui.dp(this, 188), 0, -Ui.dp(this, 34), 0, 0));
        // slow breathing of the art
        android.animation.ObjectAnimator br = android.animation.ObjectAnimator.ofPropertyValuesHolder(hero,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.04f),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.04f),
                android.animation.PropertyValuesHolder.ofFloat(View.ALPHA, 0.9f, 1f));
        br.setDuration(3200); br.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        br.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        br.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        br.start();
        breath = br;

        VideoItem v = CompressionService.sVideo;
        file = Ui.text(this, v != null ? v.name : "", 17, 0xFFFFFFFF, 1); file.setGravity(Gravity.CENTER);
        file.setSingleLine(true); file.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        col.addView(file, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 16, 0, 0));
        col.addView(centered(Ui.text(this, "Compressing\u2026", 14, Brand.ON_SURFACE_VARIANT)), Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 4, 0, 0));
        if (v != null) {
            Quality q = CompressionService.sQuality;
            String meta = Fmt.size(true, v.sizeKb * 1000) + (q != null && q.desc != null && !q.desc.isEmpty() ? "  \u2192  " + q.desc.split("\\|")[0].trim().replace("x", " \u00d7 ") : "");
            col.addView(centered(Ui.text(this, meta, 13, Brand.MUTED)), Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 4, 0, 0));
        }
        TextView tip = Ui.text(this, "Keep the app open to complete compression.  Why?", 13, Brand.ON_BG);
        tip.setGravity(Gravity.CENTER);
        int q2 = Ui.dp(this, 14); tip.setPaddingRelative(q2, q2, q2, q2);
        Ui.clickable(tip, Ui.glass(this, 16));
        tip.setOnClickListener(x -> PagesActivity.batterySheet(this));
        col.addView(tip, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 18, 0, 16));
        TextView cancel = Ui.secondary(this, "Cancel");
        cancel.setOnClickListener(x -> Ui.dialog(this).setTitle("Cancel compression?")
                .setPositiveButton("Yes", (a, b2) -> {
                    CompressionService.setListener(null);
                    CompressionService.cancelByUser();
                    finish();
                }).setNegativeButton("No", null).show());
        col.addView(cancel, Ui.lpm(this, Ui.dp(this, 160), Ui.dp(this, 52), 0, 0, 0, 4));
        root.addView(col, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
    }

    private TextView centered(TextView t) { t.setGravity(Gravity.CENTER); return t; }

    @Override protected void onStart() {
        super.onStart();
        if (!showingResults) {
            CompressionService.setListener(this);
            if (!CompressionService.running && CompressionService.finished) onFinished();
        }
    }
    @Override protected void onResume() { super.onResume(); resumed = true; if (pendingFinish) { pendingFinish = false; onFinished(); } }
    @Override protected void onPause() { resumed = false; super.onPause(); }
    @Override protected void onStop() { CompressionService.setListener(null); super.onStop(); }

    @Override public void onProgress(int percent, String name) {
        if (ring == null) return;
        ring.setProgress(percent);
        pct.setText(percent + "%");
        if (name != null && file.getText().length() == 0) file.setText(name);
        if (!pulsed && percent > 0) {
            pulsed = true;
            ring.animate().scaleX(1.04f).scaleY(1.04f).setDuration(850).start();
        }
    }

    @Override public void onResult(Result r) {
        if (r.type == Result.Type.FAILED) Ui.vibrate(this, 160);
    }

    @Override public void onFinished() {
        if (showingResults) return;
        if (!resumed) { pendingFinish = true; return; }
        if (ring != null) ring.animate().scaleX(1f).scaleY(1f).setDuration(300).start();
        Ui.vibrateDone(this);
        showResults();
    }

    // ---------------- Results ----------------
    private void finishResults() {
        CompressionService.finished = false;
        finish();
    }

    @Override protected void onDestroy() { if (breath != null) breath.cancel(); super.onDestroy(); }

    private void showResults() {
        if (breath != null) { breath.cancel(); breath = null; }
        showingResults = true;
        CompressionService.setListener(null);
        App.reloadVideos = true;
        setResult(RESULT_OK);
        root.removeAllViews();
        LinearLayout col = Ui.vbox(this);
        int p = Ui.dp(this, 16); col.setPaddingRelative(p, Ui.dp(this, 4), p, p);
        FrameLayout bar = new FrameLayout(this);
        ImageView back = Ui.icon(this, Icons.BACK, Brand.ACCENT_LIGHT, 24, 10);
        back.setOnClickListener(v -> finishResults());
        bar.addView(back, Ui.flp(Ui.dp(this, 44), Ui.dp(this, 44), Gravity.START | Gravity.CENTER_VERTICAL));
        bar.addView(Ui.text(this, "Results", 28, 0xFFFFFFFF, 1), Ui.flp(Ui.WRAP, Ui.WRAP, Gravity.CENTER));
        col.addView(bar, Ui.lpm(this, Ui.MATCH, Ui.dp(this, 60), 0, 0, 0, 8));
        ScrollView sv = new ScrollView(this);
        LinearLayout listBox = Ui.vbox(this);
        sv.addView(listBox);
        col.addView(sv, Ui.lp(Ui.MATCH, 0, 1f));
        List<Result> rs;
        synchronized (CompressionService.results) { rs = new ArrayList<>(CompressionService.results); }
        if (rs.isEmpty()) listBox.addView(Ui.text(this, "Compression was cancelled.", 14, Brand.MUTED));
        for (Result r : rs) listBox.addView(resultRow(r), Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 0, 0, 12));
        TextView close = Ui.primary(this, "Done");
        close.setTextSize(20);
        close.setOnClickListener(v -> finishResults());
        col.addView(close, Ui.lpm(this, Ui.MATCH, Ui.dp(this, 60), 0, 8, 0, 0));
        root.addView(col, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
    }

    private View resultRow(Result r) {
        LinearLayout wrap = Ui.vbox(this);
        boolean ok = r.type == Result.Type.SUCCESS;

        // --- status + file card
        LinearLayout card = Ui.vbox(this);
        int p = Ui.dp(this, 16); card.setPaddingRelative(p, p, p, p);
        card.setBackground(Ui.glassSelected(this, 22));
        LinearLayout top = Ui.hbox(this);
        String head = ok ? "Compression successful" : r.type == Result.Type.OPTIMAL ? "Already optimal" : "Compression failed";
        int hc = r.type == Result.Type.FAILED ? Brand.ERROR : r.type == Result.Type.OPTIMAL ? Brand.ACCENT_LIGHT : Brand.SUCCESS;
        ImageView st = new ImageView(this);
        st.setImageDrawable(Icons.of(this, r.type == Result.Type.FAILED ? Icons.ERROR_ICON : Icons.CHECK, hc, 24));
        top.addView(st, Ui.lp(Ui.dp(this, 26), Ui.dp(this, 26)));
        top.addView(Ui.text(this, head, 17, 0xFFFFFFFF, 1), Ui.lpm(this, 0, Ui.WRAP, 10, 0, 0, 0));
        ((LinearLayout.LayoutParams) top.getChildAt(1).getLayoutParams()).weight = 1;
        card.addView(top);
        View div = new View(this); div.setBackgroundColor(0x229D85FF);
        card.addView(div, Ui.lpm(this, Ui.MATCH, Math.max(1, Ui.dp(this, 1)), 0, 14, 0, 14));

        LinearLayout mid = Ui.hbox(this);
        FrameLayout tf = new FrameLayout(this);
        ImageView th = new ImageView(this); th.setScaleType(ImageView.ScaleType.CENTER_CROP);
        th.setBackground(Ui.round(this, 0xFF1C1640, 14)); th.setClipToOutline(true);
        tf.addView(th, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        if (ok) {
            Thumbs.load(th, r.outUri, r.outPath);
            ImageView play = new ImageView(this); play.setImageDrawable(Icons.of(this, Icons.PLAY, 0xFFFFFFFF, 26));
            tf.addView(play, Ui.flp(Ui.dp(this, 28), Ui.dp(this, 28), Gravity.CENTER));
            tf.setOnClickListener(v -> play(r));
        } else Thumbs.load(th, r.video.uri, r.video.path);
        mid.addView(tf, Ui.lp(Ui.dp(this, 64), Ui.dp(this, 64)));
        LinearLayout info = Ui.vbox(this);
        TextView n = Ui.text(this, "", 15, 0xFFFFFFFF, 1); LText.raw(n, ok ? r.quality.v : r.video.name);
        n.setSingleLine(true); n.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        info.addView(n);
        String sub = Fmt.mmss(r.video.durationSec) + (ok && r.outH > 0 ? " \u2022 " + Math.min(r.outW, r.outH) + "p" : "");
        info.addView(Ui.text(this, sub, 13, Brand.ON_SURFACE_VARIANT), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 3, 0, 0));
        if (ok && r.outPath != null) {
            TextView full = Ui.text(this, "View full path", 13, Brand.ACCENT_LIGHT);
            full.setPaddingRelative(0, Ui.dp(this, 4), 0, 0);
            full.setOnClickListener(v -> Ui.dialog(this).setTitle("Full compressed file path").setMessage(r.outPath)
                    .setPositiveButton("Copy", (x, y) -> {
                        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("path", r.outPath));
                        Ui.toast(this, "Path copied to clipboard");
                    }).setNegativeButton("Close", null).show());
            info.addView(full);
        }
        mid.addView(info, Ui.lpm(this, 0, Ui.WRAP, 14, 0, 0, 0)); ((LinearLayout.LayoutParams) info.getLayoutParams()).weight = 1;
        ImageView more = Ui.icon(this, Icons.MORE, Brand.ACCENT_LIGHT, 22, 8);
        if (ok) mid.addView(more, Ui.lp(Ui.dp(this, 40), Ui.dp(this, 40)));
        card.addView(mid);
        if (!ok) {
            String msg = r.type == Result.Type.OPTIMAL
                    ? "This video is already well compressed. Compressing it further would make the file larger, so we kept your original."
                    : (r.error == null ? "" : r.error);
            card.addView(Ui.text(this, msg, 14, Brand.ON_BG), Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 14, 0, 0));
            if (r.outUri != null) {
                TextView retryPublish = Ui.secondary(this, "Retry gallery publishing");
                retryPublish.setOnClickListener(v -> CompressionService.retryPendingPublish(this));
                card.addView(retryPublish, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
            }
        }
        wrap.addView(card);

        if (ok) {
            // --- before / after tiles
            LinearLayout sizes = Ui.hbox(this);
            sizes.addView(sizeCard(true, "Compressed", Fmt.size(true, r.outKb * 1000), r.outW > 0 ? Fmt.wxh(r.outW, r.outH) : ""), Ui.lp(0, Ui.dp(this, 168), 1f));
            View g = new View(this); sizes.addView(g, Ui.lp(Ui.dp(this, 12), 1));
            sizes.addView(sizeCard(false, "Original", Fmt.size(true, r.video.sizeKb * 1000), Fmt.wxh(r.video.width, r.video.height)), Ui.lp(0, Ui.dp(this, 168), 1f));
            wrap.addView(sizes, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 14, 0, 0));

            // --- "61% smaller" badge
            long o = Math.max(1, r.video.sizeKb);
            int saved = (int) Math.round(100.0 * (o - r.outKb) / o);
            TextView badge = Ui.text(this, saved > 0 ? saved + "% smaller" : "Same size", 22, 0xFFFFFFFF, 1);
            badge.setGravity(Gravity.CENTER);
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF5B3FE0, Brand.ACCENT, 0xFF9C84FF});
            bg.setCornerRadius(Ui.dp(this, 30)); bg.setStroke(Ui.dp(this, 1), 0x99E3DAFF);
            badge.setBackground(bg);
            badge.setPaddingRelative(Ui.dp(this, 28), Ui.dp(this, 12), Ui.dp(this, 28), Ui.dp(this, 12));
            Ui.glow(badge, 14);
            LinearLayout bw = Ui.hbox(this); bw.setGravity(Gravity.CENTER);
            bw.addView(badge);
            wrap.addView(bw, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 22, 0, 6));
            badge.setScaleX(0.6f); badge.setScaleY(0.6f); badge.setAlpha(0f);
            badge.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(250).setDuration(450)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();

            LinearLayout act = Ui.hbox(this);
            TextView cmp = Ui.secondary(this, "Compare"), share = Ui.secondary(this, "Share");
            cmp.setCompoundDrawablesRelativeWithIntrinsicBounds(Icons.of(this, Icons.COMPARE, Brand.ACCENT_LIGHT, 20), null, null, null);
            share.setCompoundDrawablesRelativeWithIntrinsicBounds(Icons.of(this, Icons.SHARE, Brand.ACCENT_LIGHT, 20), null, null, null);
            cmp.setCompoundDrawablePadding(Ui.dp(this, 8)); share.setCompoundDrawablePadding(Ui.dp(this, 8));
            act.addView(cmp, Ui.lp(0, Ui.dp(this, 52), 1f));
            View g2 = new View(this); act.addView(g2, Ui.lp(Ui.dp(this, 12), 1));
            act.addView(share, Ui.lp(0, Ui.dp(this, 52), 1f));
            wrap.addView(act, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 14, 0, 0));
            share.setOnClickListener(v -> {
                if (r.compressedDeleted) { Ui.toast(this, "File not found"); return; }
                Uri content = outputUri(r);
                startActivity(Intent.createChooser(buildShareIntent(getContentResolver(), content), "Share via"));
            });
            cmp.setOnClickListener(v -> startActivity(new Intent(this, CompareActivity.class)
                    .putExtra("originalUri", r.video.uri).putExtra("compressedPath", r.outPath).putExtra("compressedUri", r.outUri)
                    .putExtra("originalFileSize", r.video.sizeKb).putExtra("compressedFileSize", r.outKb)));
            more.setOnClickListener(v -> {
                PopupMenu m = new PopupMenu(this, more);
                if (!r.compressedDeleted) m.getMenu().add(0, 1, 0, L.t("Delete compressed video"));
                if (!r.originalDeleted) m.getMenu().add(0, 2, 0, L.t("Delete original video"));
                m.setOnMenuItemClickListener(it -> {
                    if (it.getItemId() == 1) confirmDeleteCompressed(r, tf);
                    else confirmDeleteOriginal(r);
                    return true;
                });
                m.show();
            });
        }
        return wrap;
    }

    private View sizeCard(boolean hi, String label, String size, String wxh) {
        LinearLayout c = Ui.vbox(this); c.setGravity(Gravity.CENTER);
        int p = Ui.dp(this, 12); c.setPaddingRelative(p, p, p, p);
        if (hi) {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{0xFF6A4BF0, 0xFF4A2FC0});
            g.setCornerRadius(Ui.dp(this, 22)); g.setStroke(Ui.dp(this, 1), 0xAAD6CBFF);
            c.setBackground(g); Ui.glow(c, 12);
        } else c.setBackground(Ui.glass(this, 22));
        ImageView ic = new ImageView(this);
        ic.setImageDrawable(Icons.of(this, hi ? Icons.DOWNLOAD : Icons.FILE, hi ? 0xFFE3DAFF : Brand.ON_SURFACE_VARIANT, 24));
        c.addView(ic, Ui.lp(Ui.dp(this, 26), Ui.dp(this, 26)));
        c.addView(centered(Ui.text(this, label, 15, hi ? 0xFFE3DAFF : Brand.ON_SURFACE_VARIANT, 1)), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 8, 0, 0));
        c.addView(centered(Ui.text(this, size, 26, hi ? 0xFFFFFFFF : 0xFFC9C2E6, 1)));
        if (!wxh.isEmpty()) c.addView(centered(Ui.text(this, wxh, 13, hi ? 0xDDFFFFFF : Brand.MUTED)), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 4, 0, 0));
        return c;
    }

    private Uri fileUri(String path) { return FileProvider.getUriForFile(this, getPackageName() + ".provider", new File(path)); }
    private Uri outputUri(Result r) { return r.outUri != null ? Uri.parse(r.outUri) : fileUri(r.outPath); }

    static Intent buildShareIntent(android.content.ContentResolver resolver, Uri content) {
        Intent share = new Intent(Intent.ACTION_SEND).setType("video/*");
        share.putExtra(Intent.EXTRA_STREAM, content);
        share.setClipData(ClipData.newUri(resolver, "Compressed video", content));
        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return share;
    }

    private void play(Result r) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(outputUri(r), "video/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Play using:"));
        } catch (Exception e) { Ui.toast(this, "No app found to play video"); }
    }

    private void confirmDeleteCompressed(Result r, View thumb) {
        Ui.dialog(this).setTitle("Warning").setMessage("Are you sure you want to delete the compressed video?\n\nNOTE: This action cannot be reversed")
                .setPositiveButton("Delete", (x, y) -> {
                    boolean deleted = false;
                    try {
                        if (r.outUri != null) deleted = getContentResolver().delete(Uri.parse(r.outUri), null, null) > 0;
                        else {
                            File f = new File(r.outPath);
                            deleted = f.delete() || !f.exists();
                            if (deleted) MediaScannerConnection.scanFile(this, new String[]{r.outPath}, null, null);
                        }
                    } catch (Exception ignored) {}
                    if (deleted) {
                        r.compressedDeleted = true;
                        thumb.setAlpha(0.3f); thumb.setOnClickListener(null);
                        Ui.toast(this, "Deleted");
                    } else Ui.toast(this, "Unable to delete file");
                }).setNegativeButton("Cancel", null).show();
    }

    private void confirmDeleteOriginal(Result r) {
        if ("shared".equals(r.video.source) || "browse".equals(r.video.source)) { Ui.toast(this, "Cannot delete externally opened files"); return; }
        Ui.dialog(this).setTitle("Warning").setMessage("Are you sure you want to delete the original video?\n\nNOTE: This action cannot be reversed")
                .setPositiveButton("Delete", (x, y) -> deleteOriginal(r, () -> Ui.toast(this, "Deleted"), 0))
                .setNegativeButton("Cancel", null).show();
    }

    private void deleteOriginal(Result r, Runnable done, int depth) {
        if (depth > 10) return;
        try {
            int n = getContentResolver().delete(Uri.parse(r.video.uri), null, null);
            if (n > 0) { r.originalDeleted = true; done.run(); App.reloadVideos = true; }
            else Ui.toast(this, "Unable to delete file");
        } catch (RecoverableSecurityException e) {
            pendingDelete = r; pendingDeleteDone = done;
            consent.launch(new IntentSenderRequest.Builder(e.getUserAction().getActionIntent().getIntentSender()).build());
        } catch (SecurityException e) {
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    pendingDelete = r; pendingDeleteDone = done;
                    android.app.PendingIntent pi = android.provider.MediaStore.createDeleteRequest(getContentResolver(), java.util.Collections.singletonList(Uri.parse(r.video.uri)));
                    consent.launch(new IntentSenderRequest.Builder(pi.getIntentSender()).build());
                    return;
                } catch (Exception ignored) {}
            }
            Ui.toast(this, "Unable to delete file");
        } catch (Exception e) { Ui.toast(this, "Unable to delete file"); }
    }
}
