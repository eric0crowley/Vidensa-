package com.vidensa.app;

import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** Renders real activities to PNG (Robolectric native graphics) for visual review against the design references. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w393dp-h852dp-port-xhdpi")
public class ScreenshotRender {
    static final File OUT = new File(System.getProperty("user.home"), "Vidensa-shots");

    static VideoItem video(String name, long mb, int w, int h, long sec, String bucket) {
        VideoItem v = new VideoItem();
        v.name = name; v.uri = "content://media/external/video/media/" + name.hashCode();
        v.sizeKb = mb * 1000; v.sizeBytes = mb * 1_000_000; v.width = w; v.height = h; v.durationSec = sec; v.durationMs = sec * 1000;
        v.bucket = bucket; v.ext = "mp4"; v.date = System.currentTimeMillis() / 1000;
        return v;
    }

    interface Hook { void run(Activity a) throws Exception; }

    private void shoot(Class<? extends Activity> cls, Intent i, String name) throws Exception { shoot(cls, i, name, null); }

    private void shoot(Class<? extends Activity> cls, Intent i, String name, Hook hook) throws Exception {
        ActivityController<? extends Activity> c = Robolectric.buildActivity(cls, i).setup();
        for (int k = 0; k < 6; k++) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400)); Thread.sleep(60); }
        Activity a = c.get();
        if (hook != null) { hook.run(a); for (int k = 0; k < 4; k++) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400)); Thread.sleep(60); } }
        View root = a.getWindow().getDecorView();
        int w = 393 * 2, h = 852 * 2;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(1200));
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        OUT.mkdirs();
        try (FileOutputStream fo = new FileOutputStream(new File(OUT, name + ".png"))) { bmp.compress(Bitmap.CompressFormat.PNG, 100, fo); }
        // text audit: every visible text on the screen, for the untranslated-string check
        StringBuilder sb = new StringBuilder(); collect(root, sb);
        File td = new File(OUT, "texts"); td.mkdirs();
        try (FileOutputStream fo = new FileOutputStream(new File(td, name + ".txt"))) { fo.write(sb.toString().getBytes("UTF-8")); }
        c.pause().stop().destroy();
    }

    static void collect(View v, StringBuilder sb) {
        if (v.getVisibility() != View.VISIBLE) return;
        if (v instanceof android.widget.TextView) {
            CharSequence t = ((android.widget.TextView) v).getText();
            if (t != null && t.length() > 0) sb.append(t.toString().replace("\n", " \u23CE ")).append('\n');
            CharSequence h = ((android.widget.TextView) v).getHint();
            if (h != null && h.length() > 0) sb.append("[hint] ").append(h).append('\n');
        }
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.length() > 0) sb.append("[a11y] ").append(cd).append('\n');
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), sb);
        }
    }

    static Object get(Object o, String f) throws Exception { java.lang.reflect.Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); return x.get(o); }
    static void set(Object o, String f, Object v) throws Exception { java.lang.reflect.Field x = o.getClass().getDeclaredField(f); x.setAccessible(true); x.set(o, v); }

    @Test public void renderAll() throws Exception {
        android.content.Context ctx = RuntimeEnvironment.getApplication();
        App.prefs().edit().putBoolean(Prefs.SHOW_GET_STARTED, true).putBoolean(Prefs.PREVIEW_DIALOG_SHOWN, true).commit();
        shoot(EntryActivity.class, new Intent(ctx, EntryActivity.class), "s0_welcome");

        App.prefs().edit().putBoolean(Prefs.SHOW_GET_STARTED, false).commit();
        // home with realistic library: thumbnails injected into the Thumbs cache
        String[][] lib = {{"Sunset beach.mp4", "347", "154", "Camera"}, {"Birthday_2026.mp4", "189", "76", "Camera"},
                {"City lights.mp4", "762", "267", "Trip 2026"}, {"Concert.mp4", "628", "231", "Trip 2026"},
                {"Puppy.mp4", "118", "58", "WhatsApp Video"}, {"Mountains.mp4", "1240", "440", "Trip 2026"}};
        java.util.List<VideoItem> all = new ArrayList<>();
        java.lang.reflect.Field cf = Thumbs.class.getDeclaredField("cache"); cf.setAccessible(true);
        @SuppressWarnings("unchecked") android.util.LruCache<String, Bitmap> cache = (android.util.LruCache<String, Bitmap>) cf.get(null);
        for (int k = 0; k < lib.length; k++) {
            VideoItem x = video(lib[k][0], Long.parseLong(lib[k][1]), 1920, 1080, Long.parseLong(lib[k][2]), lib[k][3]);
            all.add(x);
            try (java.io.InputStream in = getClass().getClassLoader().getResourceAsStream("thumbs/t" + k + ".jpg")) {
                cache.put(x.uri, android.graphics.BitmapFactory.decodeStream(in));
            }
        }
        Hook fill = a -> {
            set(a, "all", all);
            ((VideoGrid) get(a, "allGrid")).set(all);
            ((View) get(a, "emptyAll")).setVisibility(View.GONE);
            Object albums = get(a, "albumAdapter");
            if (albums != null) { java.lang.reflect.Method m = albums.getClass().getDeclaredMethod("set", java.util.Map.class); m.setAccessible(true); m.invoke(albums, VideoRepo.albums(all)); }
        };
        shoot(MainActivity.class, new Intent(ctx, MainActivity.class), "s1_home", fill);
        shoot(MainActivity.class, new Intent(ctx, MainActivity.class), "s1b_folders", a -> {
            ((androidx.viewpager2.widget.ViewPager2) get(a, "pager")).setCurrentItem(1, false);
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500));
            fill.run(a);
        });

        VideoItem v = video("Birthday_2026.mp4", 347, 1920, 1080, 161, "Camera");
        shoot(DetailsActivity.class, new Intent(ctx, DetailsActivity.class).putExtra("video", v), "s4_quality");

        CompressionService.running = true; CompressionService.finished = false;
        CompressionService.sVideo = v;
        Quality q = BatchPlanner.qualityFor("Recommended", 1920, 1080, v.sizeKb); q.v = v.name;
        CompressionService.sQuality = q;
        shoot(StatsActivity.class, new Intent(ctx, StatsActivity.class), "s2_compressing");

        CompressionService.running = false; CompressionService.finished = true;
        Result r = new Result(); r.type = Result.Type.SUCCESS; r.video = v; r.quality = q; r.outKb = 136000; r.outW = 1280; r.outH = 720;
        r.outPath = "/storage/emulated/0/Movies/Vidensa/Birthday_2026.mp4";
        synchronized (CompressionService.results) { CompressionService.results.clear(); CompressionService.results.add(r); }
        shoot(StatsActivity.class, new Intent(ctx, StatsActivity.class), "s3_results");

        ArrayList<VideoItem> vids = new ArrayList<>();
        vids.add(video("Beach day.mp4", 212, 1920, 1080, 95, "Trip 2026"));
        vids.add(video("Sunset timelapse.mp4", 488, 3840, 2160, 60, "Trip 2026"));
        vids.add(video("Dinner.mp4", 96, 1280, 720, 44, "Trip 2026"));
        shoot(BatchSetupActivity.class, new Intent(ctx, BatchSetupActivity.class)
                .putExtra(BatchSetupActivity.EXTRA_ALBUM, "Trip 2026").putExtra(BatchSetupActivity.EXTRA_VIDEOS, vids), "s5_folder_setup");

        Batch b = new Batch();
        b.title = "Trip 2026"; b.mode = Batch.MODE_TREE; b.qualityKey = "Recommended"; b.destLabel = "Download / Trip 2026 (Vidensa)";
        String[][] rows = {
                {"Beach day.mp4", "212", "2", "84"}, {"Sunset timelapse.mp4", "488", "2", "141"}, {"Dinner.mp4", "96", "3", "0"},
                {"Hotel tour.mp4", "305", "1", "0"}, {"Boat ride.mp4", "158", "0", "0"}, {"Fireworks.mov", "264", "0", "0"},
                {"IMG_2041.jpg", "4", "0", "0"}, {"Tickets.pdf", "1", "0", "0"}};
        for (String[] x : rows) {
            Batch.Item it = new Batch.Item();
            it.name = x[0]; it.srcUri = "content://x/" + x[0]; it.sizeBytes = Long.parseLong(x[1]) * 1_000_000L;
            it.isVideo = BatchPlanner.isVideo(x[0], null); it.status = Integer.parseInt(x[2]);
            it.outBytes = Long.parseLong(x[3]) * 1_000_000L; it.durationMs = 74_000;
            if (it.status == Batch.Item.RUNNING) it.progress = 64;
            if (it.status == Batch.Item.OPTIMAL) it.note = "Already optimal · original copied";
            if (!it.isVideo) it.mime = "image/jpeg";
            b.items.add(it);
        }
        b.items.get(1).relDir = "Day 2";
        BatchStore.save(ctx, b);
        BatchService.running = true;
        shoot(BatchActivity.class, new Intent(ctx, BatchActivity.class), "s6_queue");
        BatchService.running = false;

        // ---- extra coverage: pages, empty state, drawer, non-success results
        shoot(PagesActivity.class, new Intent(ctx, PagesActivity.class).putExtra("page", "settings"), "s7_settings");
        shoot(PagesActivity.class, new Intent(ctx, PagesActivity.class).putExtra("page", "faq"), "s8_faq");
        shoot(PagesActivity.class, new Intent(ctx, PagesActivity.class).putExtra("page", "privacy"), "s9_privacy");
        shoot(MainActivity.class, new Intent(ctx, MainActivity.class), "s10_empty");
        shoot(MainActivity.class, new Intent(ctx, MainActivity.class), "s11_drawer", a -> {
            fill.run(a);
            ((androidx.drawerlayout.widget.DrawerLayout) get(a, "drawer")).openDrawer(androidx.core.view.GravityCompat.START, false);
        });
        Result ro = new Result(); ro.type = Result.Type.OPTIMAL; ro.video = video("Dinner.mp4", 96, 1280, 720, 44, "Camera"); ro.quality = q;
        Result rf = new Result(); rf.type = Result.Type.FAILED; rf.video = video("Old_clip.avi", 54, 640, 480, 30, "Camera"); rf.quality = q;
        rf.error = "Invalid, unsupported, corrupted or damaged video file";
        synchronized (CompressionService.results) { CompressionService.results.clear(); CompressionService.results.add(ro); CompressionService.results.add(rf); }
        shoot(StatsActivity.class, new Intent(ctx, StatsActivity.class), "s12_results_other");

        // ---- English mode must still be intact
        L.setFa(false);
        try {
            shoot(MainActivity.class, new Intent(ctx, MainActivity.class), "s13_en_home", fill);
            shoot(DetailsActivity.class, new Intent(ctx, DetailsActivity.class).putExtra("video", v), "s14_en_quality");
        } finally { L.setFa(true); }
    }
}
