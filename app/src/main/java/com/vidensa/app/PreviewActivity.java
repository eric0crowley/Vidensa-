package com.vidensa.app;

import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import com.arthenica.ffmpegkit.FFmpegKit;
import com.arthenica.ffmpegkit.FFmpegKitConfig;
import com.arthenica.ffmpegkit.FFmpegSession;
import com.arthenica.ffmpegkit.ReturnCode;
import java.io.File;
import java.util.List;
import java.util.Locale;

/** PreviewActivity: filmstrip seek, duration chips, generate (ultrafast CRF 27), play, Re-preview / Compress. */
@OptIn(markerClass = UnstableApi.class)
public class PreviewActivity extends AppCompatActivity {
    private static final int[] CHIPS = {5, 10, 15, 20, 30, 45, 60};
    private final Handler main = new Handler(Looper.getMainLooper());
    private VideoItem video; private Quality quality;
    private FrameLayout stage;
    private int chosen = 10;
    private long startMs;
    private long sessionId = -1;
    private boolean generating;
    private ExoPlayer player;
    private File out;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        video = (VideoItem) getIntent().getSerializableExtra("video");
        quality = (Quality) getIntent().getSerializableExtra("quality");
        if (video == null || quality == null) { finish(); return; }
        if (video.durationSec < 5) { Ui.toast(this, "Video is too short for preview."); finish(); return; }
        out = new File(new File(getCacheDir(), "previews"), "preview.mp4");
        //noinspection ResultOfMethodCallIgnored
        out.getParentFile().mkdirs();
        LinearLayout col = Ui.vbox(this);
        LinearLayout head = Ui.hbox(this);
        head.setPaddingRelative(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
        ImageView close = Ui.icon(this, Icons.CLOSE, Brand.ON_BG, 24, 12);
        close.setOnClickListener(v -> { cancelGen(); finish(); });
        head.addView(close, Ui.lp(Ui.dp(this, 48), Ui.dp(this, 48)));
        head.addView(Ui.text(this, "Preview Sample Output", 18, 0xFFFFFFFF, 1), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 8, 0, 0, 0));
        col.addView(head);
        col.addView(Ui.divider(this, 0x229D85FF));
        stage = new FrameLayout(this);
        col.addView(stage, Ui.lp(Ui.MATCH, 0, 1f));
        Ui.insets(col);
        setContentView(col);
        boolean hasTen = video.durationSec > 10;
        chosen = hasTen ? 10 : 5;
        idle();
    }

    private void idle() {
        releasePlayer();
        stage.removeAllViews();
        LinearLayout c = Ui.vbox(this);
        int p = Ui.dp(this, 16); c.setPaddingRelative(p, p, p, p);
        // filmstrip with a fixed centre handle
        FrameLayout fs = new FrameLayout(this);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout strip = Ui.hbox(this);
        int half = getResources().getDisplayMetrics().widthPixels / 2 - p;
        strip.setPaddingRelative(half, 0, half, 0);
        hs.addView(strip);
        fs.addView(hs, Ui.flp(Ui.MATCH, Ui.dp(this, 68), 0));
        View handle = new View(this); handle.setBackgroundColor(Brand.ACCENT);
        fs.addView(handle, Ui.flp(Ui.dp(this, 3), Ui.dp(this, 76), Gravity.CENTER));
        c.addView(fs, Ui.lp(Ui.MATCH, Ui.dp(this, 76)));
        TextView label = Ui.text(this, "", 14, 0xFFFFFFFF, 2);
        c.addView(label, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 10, 0, 6));
        c.addView(Ui.text(this, "\"Preview\" compresses a short clip using your selected settings so you can check quality before compressing the full video. Generation may take some time.", 13, Brand.ON_SURFACE_VARIANT));
        LinearLayout chips = Ui.hbox(this);
        HorizontalScrollView chs = new HorizontalScrollView(this); chs.addView(chips); chs.setHorizontalScrollBarEnabled(false);
        c.addView(chs, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 14, 0, 0));
        Runnable[] upd = new Runnable[1];
        for (int d : CHIPS) {
            if (d >= video.durationSec) continue;
            TextView chip = Ui.text(this, d + "s", 14, 0xFFFFFFFF, 2);
            chip.setPaddingRelative(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
            chip.setTag(d);
            chip.setOnClickListener(v -> { chosen = (int) v.getTag(); upd[0].run(); });
            chips.addView(chip, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 0, 8, 0));
        }
        View sp = new View(this); c.addView(sp, Ui.lp(1, 0, 1f));
        TextView gen = Ui.primary(this, "Generate Preview");
        c.addView(gen, Ui.lp(Ui.MATCH, Ui.dp(this, 52)));
        stage.addView(c, Ui.flp(Ui.MATCH, Ui.MATCH, 0));

        upd[0] = () -> {
            for (int i = 0; i < chips.getChildCount(); i++) {
                TextView t = (TextView) chips.getChildAt(i);
                boolean s = (int) t.getTag() == chosen;
                t.setBackground(s ? Ui.round(this, Brand.ACCENT, 18) : Ui.glass(this, 18));
            }
            long durMs = video.durationMs > 0 ? video.durationMs : video.durationSec * 1000;
            int range = Math.max(1, strip.getWidth() - hs.getWidth());
            startMs = Math.max(0, Math.min(durMs - 1000, (long) ((double) hs.getScrollX() / range * durMs)));
            long remain = (durMs - startMs) / 1000;
            int eff = (int) Math.min(chosen, remain);
            label.setText("Start: " + Fmt.mmss(startMs / 1000) + "  ·  Duration: " + eff + "s" + (eff < chosen ? " (end of video)" : ""));
        };
        hs.setOnScrollChangeListener((v, x, y, ox, oy) -> upd[0].run());
        upd[0].run();
        gen.setOnClickListener(v -> generate());

        long dur = video.durationSec;
        int n = dur < 60 ? (int) Math.max(1, dur / 3) : dur < 600 ? (int) Math.min(60, dur / 10) : dur < 3600 ? (int) Math.min(120, dur / 30) : (int) Math.min(120, dur / 60);
        int sz = Ui.dp(this, 68);
        for (int i = 0; i < n; i++) {
            ImageView iv = new ImageView(this); iv.setScaleType(ImageView.ScaleType.CENTER_CROP); iv.setBackgroundColor(0xFF000000);
            strip.addView(iv, Ui.lp(sz, sz));
        }
        new Thread(() -> {
            long durUs = (video.durationMs > 0 ? video.durationMs : dur * 1000) * 1000;
            for (int i = 0; i < n; i++) {
                if (isFinishing() || generating) return;
                Bitmap bm = Thumbs.frame(this, video.uri, video.path, durUs * i / n);
                final int k = i;
                main.post(() -> { if (k < strip.getChildCount() && bm != null) ((ImageView) strip.getChildAt(k)).setImageBitmap(bm); });
            }
        }).start();
    }

    private void generate() {
        generating = true;
        stage.removeAllViews();
        LinearLayout c = Ui.vbox(this); c.setGravity(Gravity.CENTER);
        int p = Ui.dp(this, 24); c.setPaddingRelative(p, p, p, p);
        c.addView(Ui.text(this, "Generating preview...", 18, 0xFFFFFFFF, 1));
        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal); pb.setMax(100);
        c.addView(pb, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 20, 0, 8));
        TextView pct = Ui.text(this, "0%", 14, Brand.ON_SURFACE_VARIANT);
        c.addView(pct);
        TextView cancel = Ui.secondary(this, "Cancel");
        c.addView(cancel, Ui.lpm(this, Ui.MATCH, Ui.dp(this, 52), 0, 32, 0, 0));
        stage.addView(c, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        cancel.setOnClickListener(v -> { cancelGen(); generating = false; idle(); });

        String in;
        if (video.path != null && new File(video.path).canRead()) in = video.path;
        else { in = FFmpegKitConfig.getSafParameterForRead(this, Uri.parse(video.uri)); if (in.endsWith(".unknown")) in = in.replace("unknown", video.ext); }
        long durMs = video.durationMs > 0 ? video.durationMs : video.durationSec * 1000;
        final int eff = (int) Math.max(1, Math.min(chosen, (durMs - startMs) / 1000));
        //noinspection ResultOfMethodCallIgnored
        out.delete();
        List<String> args = Cmd.preview(in, out.getAbsolutePath(), video.ext, startMs / 1000.0, eff, quality);
        FFmpegSession s = FFmpegKit.executeWithArgumentsAsync(args.toArray(new String[0]),
                session -> main.post(() -> {
                    generating = false; sessionId = -1;
                    if (isFinishing()) return;
                    if (ReturnCode.isSuccess(session.getReturnCode())) playing();
                    else if (!ReturnCode.isCancel(session.getReturnCode())) { Ui.toast(this, "Unable to generate preview"); idle(); }
                }),
                log -> {},
                st -> {
                    int v = (int) Math.min(100, st.getTime() * 100 / (eff * 1000.0));
                    main.post(() -> { pb.setProgress(v); pct.setText(String.format(Locale.US, "%d%%", v)); });
                });
        sessionId = s.getSessionId();
    }

    private void playing() {
        stage.removeAllViews();
        if (!out.exists()) { Ui.toast(this, "Preview file not found"); idle(); return; }
        LinearLayout c = Ui.vbox(this);
        int p = Ui.dp(this, 16); c.setPaddingRelative(p, p, p, p);
        PlayerView pv = new PlayerView(this);
        pv.setBackgroundColor(0xFF000000);
        player = new ExoPlayer.Builder(this).build();
        pv.setPlayer(player);
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(out)));
        player.prepare(); player.play();
        c.addView(pv, Ui.lp(Ui.MATCH, 0, 1f));
        c.addView(Ui.text(this, "Original: " + video.width + "×" + video.height + ", " + Fmt.size(true, video.sizeKb * 1000), 14, Brand.ON_BG), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 12, 0, 0));
        c.addView(Ui.text(this, "Preview clip: " + Fmt.size(true, out.length()), 14, Brand.ON_BG), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 4, 0, 12));
        LinearLayout row = Ui.hbox(this);
        TextView again = Ui.secondary(this, "Re-preview"), comp = Ui.primary(this, "Compress");
        row.addView(again, Ui.lp(0, Ui.dp(this, 52), 1f));
        View g = new View(this); row.addView(g, Ui.lp(Ui.dp(this, 12), 1));
        row.addView(comp, Ui.lp(0, Ui.dp(this, 52), 1f));
        c.addView(row);
        stage.addView(c, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        again.setOnClickListener(v -> { //noinspection ResultOfMethodCallIgnored
            out.delete(); idle(); });
        comp.setOnClickListener(v -> {
            releasePlayer();
            if (MainActivity.busy(this)) return;
            DetailsActivity.startFromPreview(this, video, quality);
            finish();
        });
    }

    private void cancelGen() { if (generating && sessionId >= 0) FFmpegKit.cancel(sessionId); }
    private void releasePlayer() { if (player != null) { player.release(); player = null; } }

    @Override protected void onPause() { super.onPause(); if (player != null) player.pause(); }
    @Override protected void onDestroy() { cancelGen(); releasePlayer(); super.onDestroy(); }

    static ViewGroup.LayoutParams mm() { return new ViewGroup.LayoutParams(-1, -1); }
}
