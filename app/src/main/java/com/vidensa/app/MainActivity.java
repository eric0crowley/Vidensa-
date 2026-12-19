package com.vidensa.app;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** MainActivity + HomeFragment: drawer, toolbar (browse/sort), tabs All Videos / Albums. */
public class MainActivity extends AppCompatActivity {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private DrawerLayout drawer;
    private FrameLayout overlay;
    private VideoGrid allGrid, albumGrid;
    private AlbumAdapter albumAdapter;
    private RecyclerView albumList, albumVideos;
    private TextView albumTitle; private ImageView albumIcon;
    private View partialBanner, emptyAll;
    private boolean inAlbum;
    private List<VideoItem> all = new ArrayList<>();
    private boolean loadedOnce;
    private ViewPager2 pager;
    private TextView batchBanner;

    private final ActivityResultLauncher<Uri> pickTree = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), u -> {
        if (u == null) return;
        try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); }
        catch (Exception ignored) {}
        startActivity(new Intent(this, BatchSetupActivity.class).putExtra(BatchSetupActivity.EXTRA_TREE, u.toString()));
    });

    private final ActivityResultLauncher<String[]> browse = registerForActivityResult(new ActivityResultContracts.OpenDocument(), u -> {
        if (u != null) openShared(u, "browse");
    });
    private final ActivityResultLauncher<String[]> perms = registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), r -> {
        if (!hasVideoAccess()) Ui.toastLong(this, "We need file access permissions to work. Restart the app to grant permissions");
        reload();
    });

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        drawer = new DrawerLayout(this);
        drawer.setScrimColor(0x00000000);
        FrameLayout content = new FrameLayout(this);
        LinearLayout col = Ui.vbox(this);
        content.addView(col, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        drawer.addView(content, new DrawerLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        View d = buildDrawer();
        DrawerLayout.LayoutParams dl = new DrawerLayout.LayoutParams(Ui.dp(this, 290), Ui.MATCH); dl.gravity = androidx.core.view.GravityCompat.START;
        drawer.addView(d, dl);
        Ui.insets(drawer);

        col.addView(toolbar());
        TabLayout tabs = new TabLayout(this);
        tabs.setBackgroundColor(0x00000000);
        android.graphics.drawable.GradientDrawable ind = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF7C5CFF, 0xFFC4B5FF, 0xFF7C5CFF});
        ind.setCornerRadius(Ui.dp(this, 3));
        tabs.setSelectedTabIndicator(ind);
        tabs.setSelectedTabIndicatorHeight(Ui.dp(this, 4));
        tabs.setSelectedTabIndicatorColor(0);
        tabs.setTabIndicatorFullWidth(false);
        tabs.setTabRippleColor(android.content.res.ColorStateList.valueOf(Brand.RIPPLE));
        tabs.setTabTextColors(Brand.MUTED, 0xFFFFFFFF);
        col.addView(tabs, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 8, 0, 8, 0));
        col.addView(Ui.divider(this, Brand.DIVIDER));
        batchBanner = Ui.text(this, "", 13, Brand.ON_BG, 2);
        batchBanner.setPaddingRelative(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        batchBanner.setCompoundDrawablePadding(Ui.dp(this, 10));
        android.graphics.drawable.Drawable qd = Icons.of(this, Icons.QUEUE, Brand.ACCENT_LIGHT, 20); qd.setBounds(0, 0, Ui.dp(this, 20), Ui.dp(this, 20));
        batchBanner.setCompoundDrawablesRelative(qd, null, null, null);
        batchBanner.setBackground(Ui.ripple(Ui.glassSelected(this, 16), null)); batchBanner.setClickable(true);
        batchBanner.setOnClickListener(v -> startActivity(new Intent(this, BatchActivity.class)));
        batchBanner.setVisibility(View.GONE);
        col.addView(batchBanner, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 12, 10, 12, 2));
        pager = new ViewPager2(this);
        col.addView(pager, Ui.lp(Ui.MATCH, 0, 1f));
        pager.setAdapter(new PagesAdapter());
        new TabLayoutMediator(tabs, pager, (t, i) -> t.setText(L.t(i == 0 ? "Videos" : "Folders"))).attach();
        for (int i = 0; i < tabs.getTabCount(); i++) {           // Vazirmatn on the tab labels too
            com.google.android.material.tabs.TabLayout.Tab tb = tabs.getTabAt(i);
            if (tb != null) Ui.applyFont(tb.view, L.font(this, 2), L.font(this, 1));
        }
        // title-case, larger tab labels (s1 design)
        android.view.ViewGroup strip = (android.view.ViewGroup) tabs.getChildAt(0);
        for (int ti = 0; ti < strip.getChildCount(); ti++) {
            android.view.ViewGroup tv = (android.view.ViewGroup) strip.getChildAt(ti);
            for (int ci = 0; ci < tv.getChildCount(); ci++)
                if (tv.getChildAt(ci) instanceof TextView) { TextView x = (TextView) tv.getChildAt(ci); x.setAllCaps(false); x.setTextSize(17); x.setLetterSpacing(0f); }
        }

        content.addView(folderFab(), Ui.flp(Ui.WRAP, Ui.WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        overlay = new FrameLayout(this); overlay.setBackgroundColor(0x75000000); overlay.setClickable(true);
        overlay.addView(new ProgressBar(this), Ui.flp(Ui.WRAP, Ui.WRAP, Gravity.CENTER));
        overlay.setVisibility(View.GONE);
        content.addView(overlay, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        setContentView(drawer);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (drawer.isDrawerOpen(androidx.core.view.GravityCompat.START)) { drawer.closeDrawer(androidx.core.view.GravityCompat.START); return; }
                if (inAlbum) { closeAlbum(); return; }
                Ui.dialog(MainActivity.this).setMessage("Are you sure want to exit?")
                        .setPositiveButton("Yes", (x, y) -> finish()).setNegativeButton("No", null).show();
            }
        });

        try { com.arthenica.ffmpegkit.FFmpegKitConfig.getFFmpegVersion(); }
        catch (Throwable t) { startActivity(new Intent(this, UnsupportedActivity.class)); finish(); return; }
        requestPerms();
        handleIntent(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); handleIntent(i); }

    private void handleIntent(Intent i) {
        if (i == null) return;
        if (i.getBooleanExtra("start_stats", false)) startActivity(new Intent(this, StatsActivity.class));
        Uri u = i.getData();
        if (u != null) { i.setData(null); openShared(u, "shared"); }
    }

    @Override protected void onStart() {
        super.onStart();
        if (App.reloadVideos || !loadedOnce) { App.reloadVideos = false; reload(); }
        refreshBatchBanner();
        BatchService.addListener(bannerListener);
    }

    private void refreshBatchBanner() {
        if (batchBanner == null) return;
        Batch b = BatchStore.load(this);
        if (b == null || b.isFinished() && !BatchService.running) { batchBanner.setVisibility(View.GONE); return; }
        int[] c = b.counts();
        String state = BatchService.running ? "Compressing folder " + b.overallPercent() + "%" : (b.paused ? "Folder paused" : "Folder unfinished");
        LText.raw(batchBanner, L.t(state) + " · " + L.iso(b.title) + "  —  " + L.digits(c[Batch.DONE_ALL] + (L.fa() ? " از " : " / ") + b.items.size()) + (L.fa() ? "   ‹" : "   ›"));
        batchBanner.setVisibility(View.VISIBLE);
    }

    // live banner while a folder queue runs
    private final BatchService.Listener bannerListener = new BatchService.Listener() {
        private long last;
        @Override public void onItemChanged(int index) {}
        @Override public void onBatchChanged() {
            long now = System.currentTimeMillis();
            if (now - last < 700 && BatchService.running) return;
            last = now; refreshBatchBanner();
        }
    };

    @Override protected void onStop() { BatchService.removeListener(bannerListener); super.onStop(); }

    static boolean busy(android.content.Context c) {
        if (CompressionService.running || BatchService.running) {
            Ui.toastLong(c, BatchService.running ? "A folder is being compressed. Pause it from the queue first" : "Another compression is still running, please wait for it to complete");
            return true;
        }
        return false;
    }

    /** Big glowing round button: compress a whole folder. */
    private View folderFab() {
        LinearLayout box = Ui.vbox(this); box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPaddingRelative(0, 0, 0, Ui.dp(this, 14));
        FrameLayout circle = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{0xFFB9A6FF, 0xFF7C5CFF, 0xFF4B2ED1});
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL); g.setStroke(Ui.dp(this, 2), 0x99EDE8FF);
        circle.setBackground(Ui.ripple(g, null)); circle.setClickable(true);
        Ui.glow(circle, 18);
        ImageView ic = new ImageView(this); ic.setImageDrawable(Icons.of(this, Icons.FOLDER_ZIP, 0xFFFFFFFF, 30));
        circle.addView(ic, Ui.flp(Ui.dp(this, 32), Ui.dp(this, 32), Gravity.CENTER));
        circle.setOnClickListener(v -> folderSheet());
        box.addView(circle, Ui.lp(Ui.dp(this, 68), Ui.dp(this, 68)));
        TextView t = Ui.text(this, "Compress Folder", 13, 0xFFFFFFFF, 2);
        t.setShadowLayer(Ui.dp(this, 6), 0, 0, 0xFF000000);
        box.addView(t, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 6, 0, 0));
        return box;
    }

    private void folderSheet() {
        if (CompressionService.running) { Ui.toastLong(this, "Another compression is still running, please wait for it to complete"); return; }
        if (BatchService.running) { startActivity(new Intent(this, BatchActivity.class)); return; }
        BottomSheetDialog sh = new BottomSheetDialog(this);
        LinearLayout l = Ui.vbox(this);
        int p = Ui.dp(this, 20); l.setPaddingRelative(p, p, p, p);
        View grip = new View(this); grip.setBackground(Ui.round(this, 0x55FFFFFF, 3));
        LinearLayout.LayoutParams gl = Ui.lp(Ui.dp(this, 40), Ui.dp(this, 5)); gl.gravity = Gravity.CENTER_HORIZONTAL; l.addView(grip, gl);
        l.addView(Ui.text(this, "Compress a whole folder", 22, 0xFFFFFFFF, 1), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 18, 0, 6));
        l.addView(Ui.text(this, "Vidensa makes a compressed copy of the folder. Every video is queued and compressed one by one. Your originals are never changed.", 14, Brand.ON_SURFACE_VARIANT));
        l.addView(sheetOption(Icons.FOLDER_OPEN, "Choose any folder", "Keeps sub-folders and other files — a full clone", () -> {
            sh.dismiss();
            try { pickTree.launch(null); } catch (Exception e) { Ui.toast(this, "No file manager found"); }
        }), Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 20, 0, 0));
        l.addView(sheetOption(Icons.FOLDER, "From my video folders", "Pick one of the folders in the Folders tab", () -> {
            sh.dismiss(); pager.setCurrentItem(1, true);
            Ui.toastLong(this, "Tap \"Compress all\" next to a folder");
        }), Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        Batch b = BatchStore.load(this);
        if (b != null) l.addView(sheetOption(Icons.QUEUE, "Open last queue", L.iso(b.title) + " · " + b.items.size() + " items", () -> {
            sh.dismiss(); startActivity(new Intent(this, BatchActivity.class));
        }), Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        sh.setContentView(l);
        sh.show();
    }

    private View sheetOption(String icon, String title, String sub, Runnable r) {
        LinearLayout row = Ui.hbox(this);
        int p = Ui.dp(this, 16); row.setPaddingRelative(p, p, p, p);
        FrameLayout ib = new FrameLayout(this); ib.setBackground(Ui.round(this, 0x337C5CFF, 14));
        ImageView iv = new ImageView(this); iv.setImageDrawable(Icons.of(this, icon, Brand.ACCENT_LIGHT, 24));
        ib.addView(iv, Ui.flp(Ui.dp(this, 26), Ui.dp(this, 26), Gravity.CENTER));
        row.addView(ib, Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48)));
        LinearLayout t = Ui.vbox(this);
        t.addView(Ui.text(this, title, 16, 0xFFFFFFFF, 1));
        t.addView(Ui.text(this, sub, 13, Brand.ON_SURFACE_VARIANT), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 2, 0, 0));
        row.addView(t, Ui.lpm(this, 0, Ui.WRAP, 14, 0, 8, 0)); ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        ImageView ch = new ImageView(this); ch.setImageDrawable(Icons.of(this, Icons.CHEVRON, Brand.MUTED, 22));
        row.addView(ch, Ui.lp(Ui.dp(this, 22), Ui.dp(this, 22)));
        row.setBackground(Ui.ripple(Ui.glass(this, 18), null)); row.setClickable(true);
        row.setOnClickListener(v -> r.run());
        return row;
    }

    private void startAlbumBatch(String name, List<VideoItem> l) {
        if (busy(this)) return;
        int fresh = 0; for (VideoItem v : l) if (!v.isCompressedOutput()) fresh++;
        if (fresh == 0) { Ui.toastLong(this, "These videos were already compressed by " + Brand.NAME); return; }
        // only the album name travels in the Intent (a big album would exceed the Binder limit); the setup screen reloads it
        startActivity(new Intent(this, BatchSetupActivity.class).putExtra(BatchSetupActivity.EXTRA_ALBUM, name));
    }

    private boolean hasVideoAccess() {
        if (Build.VERSION.SDK_INT >= 33)
            return granted(Manifest.permission.READ_MEDIA_VIDEO) || (Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED));
        return granted(Manifest.permission.READ_EXTERNAL_STORAGE);
    }
    private boolean partialOnly() {
        return Build.VERSION.SDK_INT >= 34 && !granted(Manifest.permission.READ_MEDIA_VIDEO) && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
    }
    private boolean granted(String p) { return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED; }

    /** Empty-state button: ask again, or open App info when Android won't show the dialog any more. */
    private void allowAccess() {
        if (App.prefs().getBoolean("perm_asked", false)) {
            try { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); return; }
            catch (Exception ignored) {}
        }
        App.prefs().edit().putBoolean("perm_asked", true).apply();
        requestPerms();
    }

    private void refreshEmpty(boolean isEmpty) {
        if (emptyAll == null) return;
        emptyAll.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        if (!isEmpty) return;
        LinearLayout e = (LinearLayout) emptyAll;
        boolean ok = hasVideoAccess();
        ((TextView) e.getChildAt(2)).setText(ok ? "Videos you record or download will show up here. You can also compress a whole folder." : "Allow access to your videos to see them here.");
        ((TextView) e.getChildAt(3)).setText(ok ? "Choose a folder" : "Allow access");
    }

    private void requestPerms() {
        String[] p;
        if (Build.VERSION.SDK_INT >= 34) p = new String[]{Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED};
        else if (Build.VERSION.SDK_INT >= 33) p = new String[]{Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.READ_MEDIA_VIDEO};
        else p = new String[]{Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE};
        boolean need = false;
        for (String s : p) if (!granted(s)) need = true;
        if (need && !hasVideoAccess()) perms.launch(p);
    }

    private void reload() {
        loadedOnce = true;
        io.execute(() -> {
            List<VideoItem> l = hasVideoAccess() ? VideoRepo.load(this) : new ArrayList<>();
            main.post(() -> {
                all = l;
                if (allGrid != null) allGrid.set(l);
                refreshEmpty(l.isEmpty());
                if (partialBanner != null) partialBanner.setVisibility(partialOnly() ? View.VISIBLE : View.GONE);
                if (albumAdapter != null) albumAdapter.set(VideoRepo.albums(l));
            });
        });
    }

    private void openVideo(VideoItem v, String source) {
        if (busy(this)) return;
        v.source = source;
        startActivity(new Intent(this, DetailsActivity.class).putExtra("video", v).putExtra("source", source));
    }

    private void openShared(Uri u, String source) {
        overlay.setVisibility(View.VISIBLE);
        io.execute(() -> {
            VideoItem v = null; String err = null;
            try { v = VideoRepo.fromUri(this, u, source); }
            catch (SecurityException e) { err = "No permission to read the video file"; }
            catch (Exception e) { err = "Unable to read video file"; }
            final VideoItem fv = v; final String fe = err;
            main.post(() -> {
                overlay.setVisibility(View.GONE);
                if (fv == null) { Ui.toast(this, fe); return; }
                openVideo(fv, source);
            });
        });
    }

    // ---------------- toolbar & drawer ----------------
    private View toolbar() {
        LinearLayout row = Ui.hbox(this);
        row.setPaddingRelative(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6));
        ImageView menu = Ui.icon(this, Icons.MENU, Brand.ON_BG, 24, 12);
        menu.setOnClickListener(v -> drawer.openDrawer(androidx.core.view.GravityCompat.START));
        row.addView(menu, Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48)));
        ImageView logo = Ui.logo(this, 40);
        row.addView(logo, Ui.lp(Ui.dp(this, 40), Ui.dp(this, 40)));
        LinearLayout t = Ui.vbox(this);
        t.addView(Ui.text(this, Brand.NAME, 26, 0xFFFFFFFF, 1));
        row.addView(t, Ui.lpm(this, 0, Ui.WRAP, 8, 0, 0, 0)); ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
        ImageView br = Ui.icon(this, Icons.FOLDER_OPEN, Brand.ON_BG, 24, 12);
        br.setOnClickListener(v -> { try { browse.launch(new String[]{"video/*"}); } catch (Exception e) { Ui.toast(this, "No app found"); } });
        row.addView(br, Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48)));
        ImageView so = Ui.icon(this, Icons.SORT, Brand.ON_BG, 24, 12);
        so.setOnClickListener(v -> sortSheet());
        row.addView(so, Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48)));
        return row;
    }

    private View buildDrawer() {
        LinearLayout d = Ui.vbox(this);
        android.graphics.drawable.GradientDrawable dbg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFA120D2B, 0xFA07051A});
        dbg.setCornerRadii(new float[]{0, 0, Ui.dp(this, 28), Ui.dp(this, 28), Ui.dp(this, 28), Ui.dp(this, 28), 0, 0});
        d.setBackground(dbg);
        d.setClickable(true);
        int p = Ui.dp(this, 20);
        d.setPaddingRelative(p, p * 2, p, p);
        d.addView(Ui.logo(this, 80));
        d.addView(Ui.text(this, Brand.NAME, 26, 0xFFFFFFFF, 1), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 12, 0, 0));
        TextView dsub = Ui.text(this, "", 14, Brand.ACCENT_LIGHT); LText.raw(dsub, "Video Compressor");
        d.addView(dsub);
        TextView dfa = Ui.text(this, "", 13, Brand.ON_SURFACE_VARIANT, 2); LText.raw(dfa, L.NAME_FA + " \u2013 \u0641\u0634\u0631\u062f\u0647\u200c\u0633\u0627\u0632 \u0648\u06cc\u062f\u06cc\u0648");
        dfa.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this, R.font.vazirmatn_medium));
        d.addView(dfa, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 2, 0, 24));
        d.addView(drawerItem(Icons.FOLDER_ZIP, "Compress a folder", this::folderSheet));
        d.addView(drawerItem(Icons.QUEUE, "Folder queue", () -> {
            if (BatchStore.load(this) == null) Ui.toast(this, "No folder queue yet"); else startActivity(new Intent(this, BatchActivity.class));
        }));
        d.addView(drawerItem(Icons.SHARE, "Share App", () -> {
            Intent s = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, Brand.FULL_NAME + "\n\nMost powerful and fast video compressor to easily compress large video files without loosing quality");
            startActivity(Intent.createChooser(s, "Share via"));
        }));
        d.addView(drawerItem(Icons.SHIELD, "Privacy Policy", () -> startActivity(new Intent(this, PagesActivity.class).putExtra("page", "privacy"))));
        d.addView(drawerItem(Icons.HELP, "FAQ", () -> startActivity(new Intent(this, PagesActivity.class).putExtra("page", "faq").putExtra("source", "drawer"))));
        d.addView(drawerItem(Icons.SETTINGS, "Settings", () -> startActivity(new Intent(this, PagesActivity.class).putExtra("page", "settings"))));
        View sp = new View(this); d.addView(sp, Ui.lp(1, 0, 1f));
        d.addView(Ui.text(this, "V" + BuildConfig.VERSION_NAME, 12, Brand.MUTED));
        return d;
    }

    private View drawerItem(String icon, String label, Runnable r) {
        LinearLayout row = Ui.hbox(this);
        int p = Ui.dp(this, 12); row.setPaddingRelative(p, p, p, p);
        ImageView iv = new ImageView(this); iv.setImageDrawable(Icons.of(this, icon, Brand.ACCENT_LIGHT, 22));
        row.addView(iv, Ui.lp(Ui.dp(this, 24), Ui.dp(this, 24)));
        row.addView(Ui.text(this, label, 15, 0xFFFFFFFF, 2), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 20, 0, 0, 0));
        row.setBackground(Ui.ripple(null, Ui.round(this, 0xFFFFFFFF, 14))); row.setClickable(true);
        row.setOnClickListener(v -> { drawer.closeDrawer(androidx.core.view.GravityCompat.START); r.run(); });
        return row;
    }

    private void sortSheet() {
        BottomSheetDialog sh = new BottomSheetDialog(this);
        LinearLayout l = Ui.vbox(this);
        l.setPaddingRelative(0, Ui.dp(this, 8), 0, Ui.dp(this, 16));
        l.addView(Ui.text(this, "Sort by:", 16, 0xFFFFFFFF, 1), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 16, 8, 16, 8));
        VideoRepo.Sort cur = VideoRepo.currentSort();
        for (VideoRepo.Sort s : VideoRepo.Sort.values()) {
            TextView t = Ui.text(this, s.label, 15, 0xFFFFFFFF);
            t.setPaddingRelative(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
            Ui.clickable(t, s == cur ? Ui.round(this, 0x667C5CFF, 14) : Ui.round(this, 0x00000000, 14));
            t.setOnClickListener(v -> {
                App.prefs().edit().putString(Prefs.SORT, s.name()).apply();
                VideoRepo.sort(all, s);
                allGrid.set(all);
                albumAdapter.set(VideoRepo.albums(all));
                sh.dismiss();
            });
            l.addView(t, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 12, 2, 12, 2));
        }
        sh.setContentView(l);
        sh.show();
    }

    // ---------------- pages ----------------
    private final class PagesAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemViewType(int position) { return position; }
        @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            View v = type == 0 ? allPage() : albumsPage();
            v.setLayoutParams(new ViewGroup.LayoutParams(Ui.MATCH, Ui.MATCH));
            return new RecyclerView.ViewHolder(v) {};
        }
        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int p) {}
        @Override public int getItemCount() { return 2; }
    }

    private View allPage() {
        LinearLayout col = Ui.vbox(this);
        LinearLayout banner = Ui.hbox(this);
        int p = Ui.dp(this, 12); banner.setPaddingRelative(p, p, p, p);
        banner.setBackground(Ui.glass(this, 16));
        banner.addView(Ui.text(this, "You have given access to a select number of videos", 13, Brand.ON_BG), Ui.lp(0, Ui.WRAP, 1f));
        TextView manage = Ui.text(this, "Manage", 14, Brand.SECONDARY, 1);
        manage.setPaddingRelative(p, p / 2, p, p / 2);
        manage.setOnClickListener(v -> requestPermsForce());
        banner.addView(manage);
        banner.setVisibility(View.GONE);
        partialBanner = banner;
        col.addView(banner, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 12, 8, 12, 0));
        FrameLayout f = new FrameLayout(this);
        RecyclerView rv = new RecyclerView(this);
        rv.setLayoutManager(new GridLayoutManager(this, 2));
        rv.setHasFixedSize(true);
        rv.setPaddingRelative(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 120)); rv.setClipToPadding(false);
        allGrid = new VideoGrid(v -> openVideo(v, "video_list"));
        rv.setAdapter(allGrid);
        f.addView(rv, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        LinearLayout empty = Ui.vbox(this); empty.setGravity(Gravity.CENTER_HORIZONTAL);
        empty.setPaddingRelative(Ui.dp(this, 32), 0, Ui.dp(this, 32), Ui.dp(this, 120));
        empty.addView(Ui.logo(this, 84));
        TextView et = Ui.text(this, "No videos yet", 20, 0xFFFFFFFF, 1); et.setGravity(Gravity.CENTER);
        empty.addView(et, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 14, 0, 6));
        TextView es = Ui.text(this, hasVideoAccess() ? "Videos you record or download will show up here. You can also compress a whole folder." : "Allow access to your videos to see them here.", 14, Brand.ON_SURFACE_VARIANT);
        es.setGravity(Gravity.CENTER);
        empty.addView(es);
        TextView eb = Ui.secondary(this, hasVideoAccess() ? "Choose a folder" : "Allow access");
        eb.setOnClickListener(v -> { if (hasVideoAccess()) { if (!busy(this)) try { pickTree.launch(null); } catch (Exception e) { Ui.toast(this, "No file manager found"); } } else allowAccess(); });
        empty.addView(eb, Ui.lpm(this, Ui.dp(this, 200), Ui.dp(this, 48), 0, 18, 0, 0));
        empty.setVisibility(View.GONE); emptyAll = empty;
        f.addView(empty, Ui.flp(Ui.MATCH, Ui.WRAP, Gravity.CENTER));
        col.addView(f, Ui.lp(Ui.MATCH, 0, 1f));
        allGrid.set(all);
        partialBanner.setVisibility(partialOnly() ? View.VISIBLE : View.GONE);
        return col;
    }

    private void requestPermsForce() {
        if (Build.VERSION.SDK_INT >= 34)
            perms.launch(new String[]{Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED});
    }

    private View albumsPage() {
        LinearLayout col = Ui.vbox(this);
        LinearLayout head = Ui.hbox(this);
        head.setPaddingRelative(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        albumIcon = Ui.icon(this, Icons.FOLDER, Brand.ON_BG, 22, 6);
        albumIcon.setOnClickListener(v -> { if (inAlbum) closeAlbum(); });
        head.addView(albumIcon, Ui.lp(Ui.dp(this, 36), Ui.dp(this, 36)));
        albumTitle = Ui.text(this, "All albums", 16, 0xFFFFFFFF, 1);
        head.addView(albumTitle, Ui.lpm(this, 0, Ui.WRAP, 8, 0, 0, 0)); ((LinearLayout.LayoutParams) albumTitle.getLayoutParams()).weight = 1;
        col.addView(head);
        FrameLayout f = new FrameLayout(this);
        albumList = new RecyclerView(this);
        albumList.setLayoutManager(new LinearLayoutManager(this));
        albumList.setPaddingRelative(0, 0, 0, Ui.dp(this, 120)); albumList.setClipToPadding(false);
        albumAdapter = new AlbumAdapter();
        albumList.setAdapter(albumAdapter);
        f.addView(albumList, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        albumVideos = new RecyclerView(this);
        albumVideos.setLayoutManager(new GridLayoutManager(this, 2));
        albumVideos.setBackgroundColor(0xF007051A);
        albumVideos.setPaddingRelative(Ui.dp(this, 10), 0, Ui.dp(this, 10), Ui.dp(this, 120)); albumVideos.setClipToPadding(false);
        albumGrid = new VideoGrid(v -> openVideo(v, "albums"));
        albumVideos.setAdapter(albumGrid);
        albumVideos.setVisibility(View.GONE);
        f.addView(albumVideos, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        col.addView(f, Ui.lp(Ui.MATCH, 0, 1f));
        albumAdapter.set(VideoRepo.albums(all));
        return col;
    }

    private void openAlbum(String name, List<VideoItem> l) {
        inAlbum = true;
        albumGrid.set(l);
        LText.raw(albumTitle, name);
        albumIcon.setImageDrawable(Icons.of(this, Icons.BACK, Brand.ON_BG, 22));
        albumVideos.setVisibility(View.VISIBLE);
        float w = getResources().getDisplayMetrics().widthPixels;
        albumVideos.setTranslationX(L.fa() ? -w : w);
        albumVideos.animate().translationX(0).setDuration(300).start();
    }

    private void closeAlbum() {
        inAlbum = false;
        albumTitle.setText("All albums");
        albumIcon.setImageDrawable(Icons.of(this, Icons.FOLDER, Brand.ON_BG, 22));
        float w = getResources().getDisplayMetrics().widthPixels;
        albumVideos.animate().translationX(w).setDuration(300).withEndAction(() -> albumVideos.setVisibility(View.GONE)).start();
    }

    private final class AlbumAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        final List<String> names = new ArrayList<>(); final List<List<VideoItem>> lists = new ArrayList<>();
        @SuppressWarnings("NotifyDataSetChanged")
        void set(Map<String, List<VideoItem>> m) {
            names.clear(); lists.clear();
            for (Map.Entry<String, List<VideoItem>> e : m.entrySet()) { names.add(e.getKey()); lists.add(e.getValue()); }
            notifyDataSetChanged();
        }
        @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            LinearLayout row = Ui.hbox(MainActivity.this);
            int p = Ui.dp(MainActivity.this, 10); row.setPaddingRelative(p, p, p * 3 / 2, p);
            RecyclerView.LayoutParams rl = new RecyclerView.LayoutParams(Ui.MATCH, Ui.WRAP);
            rl.setMargins(Ui.dp(MainActivity.this, 12), Ui.dp(MainActivity.this, 5), Ui.dp(MainActivity.this, 12), Ui.dp(MainActivity.this, 5));
            row.setLayoutParams(rl);
            ImageView iv = new ImageView(MainActivity.this); iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(Ui.round(MainActivity.this, 0xFF000000, 14)); iv.setClipToOutline(true);
            row.addView(iv, Ui.lp(Ui.dp(MainActivity.this, 72), Ui.dp(MainActivity.this, 72)));
            LinearLayout t = Ui.vbox(MainActivity.this);
            t.addView(Ui.text(MainActivity.this, "", 15, 0xFFFFFFFF, 2));
            t.addView(Ui.text(MainActivity.this, "", 12, Brand.ON_SURFACE_VARIANT));
            row.addView(t, Ui.lpm(MainActivity.this, 0, Ui.WRAP, 14, 0, 8, 0)); ((LinearLayout.LayoutParams) t.getLayoutParams()).weight = 1;
            TextView all = Ui.text(MainActivity.this, "Compress all", 13, 0xFFFFFFFF, 1);
            all.setPaddingRelative(Ui.dp(MainActivity.this, 14), Ui.dp(MainActivity.this, 8), Ui.dp(MainActivity.this, 14), Ui.dp(MainActivity.this, 8));
            all.setBackground(Ui.ripple(Ui.stroke(MainActivity.this, 0x557C5CFF, 0xCC9D85FF, 16, 1), null)); all.setClickable(true);
            row.addView(all);
            row.setBackground(Ui.ripple(Ui.glass(MainActivity.this, 18), null)); row.setClickable(true);
            return new RecyclerView.ViewHolder(row) {};
        }
        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int pos) {
            LinearLayout row = (LinearLayout) h.itemView;
            ImageView iv = (ImageView) row.getChildAt(0);
            LinearLayout t = (LinearLayout) row.getChildAt(1);
            List<VideoItem> l = lists.get(pos);
            LText.raw((TextView) t.getChildAt(0), names.get(pos));
            ((TextView) t.getChildAt(1)).setText(l.size() == 1 ? "1 video" : l.size() + " videos");
            Thumbs.load(iv, l.get(0).uri, l.get(0).path);
            long total = 0; for (VideoItem x : l) total += x.sizeKb * 1000;
            ((TextView) t.getChildAt(1)).setText((l.size() == 1 ? "1 video" : l.size() + " videos") + " · " + Fmt.size(true, total));
            row.setOnClickListener(v -> openAlbum(names.get(pos), l));
            row.getChildAt(2).setOnClickListener(v -> startAlbumBatch(names.get(pos), l));
        }
        @Override public int getItemCount() { return names.size(); }
    }

    @Override protected void onDestroy() { io.shutdown(); super.onDestroy(); }
}
