package com.vidensa.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.view.WindowCompat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Folder compression setup: what's inside, which quality, full clone, where to save → Start. */
public class BatchSetupActivity extends AppCompatActivity {
    public static final String EXTRA_TREE = "tree", EXTRA_ALBUM = "album", EXTRA_VIDEOS = "videos";
    private static final String PREF_DEST = "batch_dest_tree", PREF_KEY = "batch_quality", PREF_CLONE = "batch_clone";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Batch.Item> items = new ArrayList<>();
    private boolean treeMode, scanned;
    private String title = "Folder", srcTree, destTree;
    private String key;
    private TextView summary, sub, destText, start, nameView;
    private ProgressBar scanBar;
    private SwitchCompat clone;
    private final List<View> qualityRows = new ArrayList<>();

    private final ActivityResultLauncher<Uri> pickDest = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), u -> {
        if (u == null) return;
        try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); }
        catch (Exception ignored) {}
        destTree = u.toString();
        App.prefs().edit().putString(PREF_DEST, destTree).apply();
        refresh();
    });

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        srcTree = getIntent().getStringExtra(EXTRA_TREE);
        treeMode = srcTree != null;
        key = App.prefs().getString(PREF_KEY, "Original Resolution");
        if (treeMode) {
            String d = App.prefs().getString(PREF_DEST, null);
            if (d != null && hasPermission(Uri.parse(d))) destTree = d;
        } else {
            title = getIntent().getStringExtra(EXTRA_ALBUM);
            if (title == null) title = "Folder";
        }

        LinearLayout root = Ui.vbox(this);
        root.addView(Ui.header(this, "Compress folder", null));
        ScrollView sv = new ScrollView(this);
        LinearLayout col = Ui.vbox(this);
        int p = Ui.dp(this, 16); col.setPaddingRelative(p, Ui.dp(this, 4), p, p);
        sv.addView(col);
        root.addView(sv, Ui.lp(Ui.MATCH, 0, 1f));

        // --- hero card
        LinearLayout hero = Ui.vbox(this); hero.setBackground(Ui.glassSelected(this, 24));
        hero.setPaddingRelative(Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18), Ui.dp(this, 18));
        LinearLayout hr = Ui.hbox(this);
        FrameLayout ib = new FrameLayout(this); ib.setBackground(Ui.round(this, 0x557C5CFF, 16));
        ImageView iv = new ImageView(this); iv.setImageDrawable(Icons.of(this, Icons.FOLDER, 0xFFFFFFFF, 30));
        ib.addView(iv, Ui.flp(Ui.dp(this, 30), Ui.dp(this, 30), Gravity.CENTER));
        hr.addView(ib, Ui.lp(Ui.dp(this, 56), Ui.dp(this, 56)));
        LinearLayout ht = Ui.vbox(this);
        TextView name = Ui.text(this, "", 20, 0xFFFFFFFF, 1); LText.raw(name, title); name.setSingleLine(true); name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        nameView = name;
        ht.addView(name);
        summary = Ui.text(this, "Scanning folder…", 14, Brand.ACCENT_LIGHT, 2);
        ht.addView(summary, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 4, 0, 0));
        hr.addView(ht, Ui.lpm(this, 0, Ui.WRAP, 14, 0, 0, 0)); ((LinearLayout.LayoutParams) ht.getLayoutParams()).weight = 1;
        hero.addView(hr);
        sub = Ui.text(this, "", 13, Brand.ON_SURFACE_VARIANT);
        hero.addView(sub, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        scanBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        scanBar.setIndeterminate(true);
        scanBar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Brand.ACCENT_LIGHT));
        hero.addView(scanBar, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        col.addView(hero);

        // --- quality
        col.addView(section("Quality for every video"));
        for (String k : BatchPlanner.KEYS) {
            View r = qualityRow(k);
            qualityRows.add(r);
            col.addView(r, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 0, 0, 10));
        }
        col.addView(Ui.text(this, "Each video gets its own size from the same options as single-video mode. Videos that can't get smaller are never made bigger.", 12, Brand.MUTED), Ui.lpm(this, Ui.MATCH, Ui.WRAP, 4, 2, 4, 0));

        // --- options
        col.addView(section(treeMode ? "Clone & destination" : "Destination"));
        if (treeMode) {
            LinearLayout cr = Ui.hbox(this); cr.setBackground(Ui.glass(this, 18));
            cr.setPaddingRelative(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14));
            LinearLayout ct = Ui.vbox(this);
            ct.addView(Ui.text(this, "Full clone", 16, 0xFFFFFFFF, 1));
            ct.addView(Ui.text(this, "Also copy photos, documents and videos that can't get smaller, so the new folder is complete", 13, Brand.ON_SURFACE_VARIANT), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 2, 0, 0));
            cr.addView(ct, Ui.lpm(this, 0, Ui.WRAP, 0, 0, 10, 0)); ((LinearLayout.LayoutParams) ct.getLayoutParams()).weight = 1;
            clone = new SwitchCompat(this);
            clone.setChecked(App.prefs().getBoolean(PREF_CLONE, true));
            clone.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
            clone.setTrackTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{Brand.ACCENT, 0x55FFFFFF}));
            clone.setOnCheckedChangeListener((v, c) -> { App.prefs().edit().putBoolean(PREF_CLONE, c).apply(); refresh(); });
            cr.addView(clone);
            col.addView(cr, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 0, 0, 10));
        }
        LinearLayout dr = Ui.hbox(this); dr.setBackground(Ui.ripple(Ui.glass(this, 18), null));
        dr.setPaddingRelative(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14));
        ImageView di = new ImageView(this); di.setImageDrawable(Icons.of(this, Icons.FOLDER_OPEN, Brand.ACCENT_LIGHT, 24));
        dr.addView(di, Ui.lp(Ui.dp(this, 26), Ui.dp(this, 26)));
        LinearLayout dt = Ui.vbox(this);
        dt.addView(Ui.text(this, "Save to", 13, Brand.ON_SURFACE_VARIANT));
        destText = Ui.text(this, "", 15, 0xFFFFFFFF, 2);
        dt.addView(destText);
        dr.addView(dt, Ui.lpm(this, 0, Ui.WRAP, 14, 0, 8, 0)); ((LinearLayout.LayoutParams) dt.getLayoutParams()).weight = 1;
        if (treeMode) {
            TextView ch = Ui.text(this, "Change", 14, Brand.ACCENT_LIGHT, 1);
            dr.addView(ch);
            dr.setClickable(true);
            dr.setOnClickListener(v -> { try { pickDest.launch(null); } catch (Exception e) { Ui.toast(this, "No file manager found"); } });
        }
        col.addView(dr);

        TextView tip = Ui.text(this, "Long folder? Keep Vidensa open, or turn off battery optimization so Android doesn't stop it. Learn how ›", 12, Brand.MUTED);
        tip.setPaddingRelative(Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 4));
        tip.setOnClickListener(v -> PagesActivity.batterySheet(this));
        col.addView(tip);
        // Notifications off → queue still runs, but progress & controls are invisible outside the app.
        android.app.NotificationManager nm = getSystemService(android.app.NotificationManager.class);
        if (nm != null && !nm.areNotificationsEnabled()) {
            TextView nt = Ui.text(this, "Notifications are off, so you won't see progress outside the app. Turn them on ›", 12, Brand.WARN);
            nt.setPaddingRelative(Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 4));
            nt.setOnClickListener(v -> {
                try { startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName())); }
                catch (Exception e) { Ui.toast(this, "Settings not found"); }
            });
            col.addView(nt);
        }

        // --- start
        start = Ui.primary(this, "Start");
        start.setOnClickListener(v -> startBatch());
        root.addView(start, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 16, 8, 16, 16));
        setContentView(root);
        Ui.insets(root);

        if (treeMode) scan(); else loadAlbum();
    }

    /** Album mode: reload the album from MediaStore (keeps the Intent tiny) and leave out Vidensa's own outputs. */
    @SuppressWarnings("unchecked")
    private void loadAlbum() {
        ArrayList<VideoItem> extra = (ArrayList<VideoItem>) getIntent().getSerializableExtra(EXTRA_VIDEOS);   // tests / small lists
        new Thread(() -> {
            List<VideoItem> all = extra != null ? extra : VideoRepo.load(this);
            List<Batch.Item> found = new ArrayList<>();
            for (VideoItem v : all) {
                if (extra == null && !title.equals(v.bucket)) continue;
                if (v.isCompressedOutput()) continue;
                Batch.Item it = new Batch.Item();
                it.srcUri = v.uri; it.path = v.path; it.name = v.name; it.sizeBytes = v.sizeBytes > 0 ? v.sizeBytes : v.sizeKb * 1000;
                it.isVideo = true; it.ext = v.ext; it.mime = BatchPlanner.mimeFor(v.ext); it.durationMs = v.durationMs;
                found.add(it);
            }
            main.post(() -> { if (isFinishing()) return; items.clear(); items.addAll(found); scanned = true; refresh(); });
        }, "vidensa-album").start();
    }

    private boolean hasPermission(Uri u) {
        for (android.content.UriPermission p : getContentResolver().getPersistedUriPermissions())
            if (p.getUri().equals(u) && p.isWritePermission()) return true;
        return false;
    }

    private View section(String s) {
        TextView t = Ui.text(this, s.toUpperCase(Locale.US), 12, Brand.ACCENT_LIGHT, 1);
        t.setLetterSpacing(0.08f);
        t.setPaddingRelative(Ui.dp(this, 4), Ui.dp(this, 22), 0, Ui.dp(this, 10));
        return t;
    }

    private View qualityRow(String k) {
        LinearLayout r = Ui.hbox(this);
        r.setPaddingRelative(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        View radio = new View(this);
        r.addView(radio, Ui.lp(Ui.dp(this, 22), Ui.dp(this, 22)));
        LinearLayout t = Ui.vbox(this);
        t.addView(Ui.text(this, BatchPlanner.keyLabel(k), 16, 0xFFFFFFFF, 1));
        t.addView(Ui.text(this, BatchPlanner.keyDesc(k), 13, Brand.ON_SURFACE_VARIANT), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 2, 0, 0));
        r.addView(t, Ui.lpm(this, 0, Ui.WRAP, 14, 0, 0, 0)); ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        r.setTag(k);
        r.setClickable(true);
        r.setOnClickListener(v -> { key = k; App.prefs().edit().putString(PREF_KEY, k).apply(); refresh(); });
        return r;
    }

    private void scan() {
        Uri tree = Uri.parse(srcTree);
        new Thread(() -> {
            String n = BatchScanner.treeName(this, tree);
            main.post(() -> { title = n; LText.raw(nameView, n); refresh(); });
            List<Batch.Item> found = BatchScanner.scan(this, tree, c -> main.post(() -> summary.setText("Scanning… " + c + " files")));
            main.post(() -> { if (isFinishing()) return; items.clear(); items.addAll(found); scanned = true; refresh(); });
        }, "vidensa-scan").start();
    }

    private void refresh() {
        for (View r : qualityRows) {
            boolean sel = key.equals(r.getTag());
            r.setBackground(Ui.ripple(sel ? Ui.glassSelected(this, 18) : Ui.glass(this, 18), null));
            View radio = ((LinearLayout) r).getChildAt(0);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            if (sel) { g.setColor(Brand.ACCENT); g.setStroke(Ui.dp(this, 5), 0xFFE3DAFF); }
            else { g.setColor(0x00000000); g.setStroke(Ui.dp(this, 2), Brand.MUTED); }
            radio.setBackground(g);
        }
        int videos = 0, others = 0; long vb = 0, ob = 0;
        java.util.Set<String> dirs = new java.util.HashSet<>();
        for (Batch.Item i : items) { if (i.isVideo) { videos++; vb += i.sizeBytes; } else { others++; ob += i.sizeBytes; } if (!i.relDir.isEmpty()) dirs.add(i.relDir); }
        if (scanned) {
            scanBar.setVisibility(View.GONE);
            summary.setText(videos + (videos == 1 ? " video" : " videos") + " · " + Fmt.size(true, vb));
            StringBuilder s = new StringBuilder();
            if (treeMode) {
                s.append(others).append(others == 1 ? " other file" : " other files").append(" · ").append(Fmt.size(true, ob));
                if (!dirs.isEmpty()) s.append("\n").append(dirs.size()).append(dirs.size() == 1 ? " sub-folder" : " sub-folders").append(" will be recreated");
                if (clone != null && !clone.isChecked() && others > 0) s.append("\nOther files will not be copied");
            } else s.append("Compressed copies are saved as a new album. Originals stay untouched.");
            sub.setText(s.toString());
        }
        boolean cloneOn = clone == null || clone.isChecked();
        if (treeMode) {
            if (destTree == null) destText.setText("Choose a folder…"); else LText.raw(destText, BatchScanner.treeName(this, Uri.parse(destTree)) + " / " + title + " (" + Brand.NAME + ")");
            destText.setTextColor(destTree == null ? Brand.WARN : 0xFFFFFFFF);
        } else LText.raw(destText, "Movies / " + Brand.FOLDER + " / " + title + " (" + Brand.NAME + ")");
        int work = treeMode && cloneOn ? items.size() : videos;
        start.setText(!scanned ? "Scanning…" : videos == 0 ? "No videos in this folder" : treeMode && destTree == null ? "Choose where to save" :
                "Start · " + videos + (videos == 1 ? " video" : " videos") + (treeMode && cloneOn && others > 0 ? " + " + others + " files" : ""));
        start.setEnabled(scanned && videos > 0);
        start.setTag(work);
    }

    private void startBatch() {
        if (treeMode && destTree == null) { try { pickDest.launch(null); } catch (Exception e) { Ui.toast(this, "No file manager found"); } return; }
        if (MainActivity.busy(this)) return;
        Batch old = BatchStore.load(this);
        if (old != null && !old.isFinished()) {
            int left = old.counts()[Batch.N_WAITING];
            Ui.dialog(this).setTitle("Replace unfinished queue?")
                    .setMessage("\"" + L.iso(old.title) + "\" still has " + left + " files waiting. Starting a new folder will drop them (files already finished are kept).")
                    .setNegativeButton("Keep it", null).setPositiveButton("Replace", (d, w) -> checkSpaceThenStart()).show();
            return;
        }
        checkSpaceThenStart();
    }

    /** Warn if the phone storage is clearly too small for the copy (compressed videos ≈ ≤60% + copied files). */
    private void checkSpaceThenStart() {
        boolean full = treeMode && (clone == null || clone.isChecked());
        long need = 0;
        for (Batch.Item i : items) need += i.isVideo ? (long) (i.sizeBytes * 0.6) : (full ? i.sizeBytes : 0);
        long free = new android.os.StatFs(android.os.Environment.getExternalStorageDirectory().getPath()).getAvailableBytes();
        if (need > free) {
            Ui.dialog(this).setTitle("Storage may run out")
                    .setMessage("This copy may need about " + Fmt.size(true, need) + ", but only " + Fmt.size(true, free) + " is free on your phone.")
                    .setNegativeButton("Cancel", null).setPositiveButton("Start anyway", (d, w) -> doStart()).show();
            return;
        }
        doStart();
    }

    private void doStart() {
        if (MainActivity.busy(this)) return;
        Batch b = new Batch();
        b.title = title; b.mode = treeMode ? Batch.MODE_TREE : Batch.MODE_ALBUM;
        b.srcTree = srcTree; b.destTree = destTree; b.qualityKey = key;
        b.copyOthers = treeMode && (clone == null || clone.isChecked());
        b.destLabel = destText.getText().toString();
        for (Batch.Item i : items) if (i.isVideo || b.copyOthers) b.items.add(i);
        // videos first so the important work finishes early, files after
        b.items.sort((x, y) -> x.isVideo == y.isVideo ? 0 : x.isVideo ? -1 : 1);
        Batch old = BatchStore.load(this);
        if (old == null && BatchStore.lastError() != null) {
            Ui.dialog(this).setTitle("Saved queue could not be read")
                    .setMessage(BatchStore.lastError() + ". The existing queue was preserved; clear or recover it before starting a new folder.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        if (!BatchStore.save(this, b)) {
            Ui.dialog(this).setTitle("Queue could not be saved")
                    .setMessage(BatchStore.lastError() + ". Free some storage and try again.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        if (old != null) BatchStore.releaseTrees(this, old, b);
        BatchService.start(this);
        startActivity(new Intent(this, BatchActivity.class));
        finish();
    }
}
