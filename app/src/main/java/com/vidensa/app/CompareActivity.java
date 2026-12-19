package com.vidensa.app;

import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import java.io.File;

/** CompareActivity: two stacked players (original / compressed), size chips, not synchronized (as Proton). */
@OptIn(markerClass = UnstableApi.class)
public class CompareActivity extends AppCompatActivity {
    private ExoPlayer a, b;

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        String ou = getIntent().getStringExtra("originalUri"), cp = getIntent().getStringExtra("compressedPath");
        String cu = getIntent().getStringExtra("compressedUri");
        long os = getIntent().getLongExtra("originalFileSize", 0), cs = getIntent().getLongExtra("compressedFileSize", 0);
        if (ou == null || (cp == null && cu == null)) { finish(); return; }
        LinearLayout col = Ui.vbox(this);
        col.addView(Ui.header(this, "Compare", null));
        a = new ExoPlayer.Builder(this).build(); b = new ExoPlayer.Builder(this).build();
        a.setMediaItem(MediaItem.fromUri(Uri.parse(ou)));
        b.setMediaItem(MediaItem.fromUri(cu != null ? Uri.parse(cu) : Uri.fromFile(new File(cp))));
        a.prepare(); b.prepare();
        col.addView(panel("Original", os, a), Ui.lp(Ui.MATCH, 0, 1f));
        col.addView(panel("Compressed", cs, b), Ui.lp(Ui.MATCH, 0, 1f));
        Ui.insets(col);
        setContentView(col);
    }

    private View panel(String label, long kb, ExoPlayer p) {
        FrameLayout f = new FrameLayout(this);
        f.setPaddingRelative(Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 10));
        boolean hi = label.equals("Compressed");
        FrameLayout box = new FrameLayout(this);
        box.setBackground(hi ? Ui.glassSelected(this, 22) : Ui.glass(this, 22));
        box.setClipToOutline(true);
        int bp = Ui.dp(this, 2); box.setPaddingRelative(bp, bp, bp, bp);
        f.addView(box, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        PlayerView pv = new PlayerView(this);
        pv.setPlayer(p); pv.setControllerShowTimeoutMs(3000);
        pv.setShowNextButton(false); pv.setShowPreviousButton(false); pv.setShowShuffleButton(false); pv.setShowSubtitleButton(false);
        pv.setBackground(Ui.round(this, 0xFF05030F, 20)); pv.setClipToOutline(true);
        box.addView(pv, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        LinearLayout tag = Ui.hbox(this);
        tag.setPaddingRelative(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
        tag.setBackground(Ui.round(this, hi ? 0xCC5B3FE0 : 0xAA140F2E, 20));
        tag.addView(Ui.text(this, label, 13, 0xFFFFFFFF, 1));
        if (kb > 0) {
            TextView chip = Ui.text(this, Fmt.size(true, kb * 1000), 12, 0xFFFFFFFF);
            chip.setBackground(Ui.round(this, 0x33FFFFFF, 10));
            chip.setPaddingRelative(Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2));
            tag.addView(chip, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 8, 0, 0, 0));
        }
        FrameLayout.LayoutParams tl = Ui.flp(Ui.WRAP, Ui.WRAP, Gravity.TOP | Gravity.START);
        tl.setMargins(Ui.dp(this, 10), Ui.dp(this, 10), 0, 0);
        box.addView(tag, tl);
        return f;
    }

    @Override protected void onPause() { super.onPause(); if (a != null) a.pause(); if (b != null) b.pause(); }
    @Override protected void onDestroy() { if (a != null) a.release(); if (b != null) b.release(); super.onDestroy(); }
}
