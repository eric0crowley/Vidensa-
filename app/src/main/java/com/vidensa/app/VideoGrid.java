package com.vidensa.app;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Video grid: rounded 4:3 glass cells, thumbnail, duration + size pills, "Compressed" badge, press-scale. */
public class VideoGrid extends RecyclerView.Adapter<VideoGrid.H> {
    private final List<VideoItem> items = new ArrayList<>();
    private final Consumer<VideoItem> onTap;

    public VideoGrid(Consumer<VideoItem> onTap) { this.onTap = onTap; }

    @SuppressWarnings("NotifyDataSetChanged")
    public void set(List<VideoItem> l) { items.clear(); items.addAll(l); notifyDataSetChanged(); }

    static final class Cell extends FrameLayout {
        Cell(Context c) { super(c); }
        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            super.onMeasure(w, MeasureSpec.makeMeasureSpec((int) (width * 0.82f), MeasureSpec.EXACTLY));
        }
    }

    static final class H extends RecyclerView.ViewHolder {
        ImageView thumb; TextView dur, size, badge;
        H(View v) { super(v); }
    }

    private static TextView badge(Context c, String path) {
        TextView t = Ui.text(c, "", 12, 0xFFFFFFFF, 2);
        t.setBackground(Ui.round(c, 0xA6080614, 14));
        t.setPaddingRelative(Ui.dp(c, 8), Ui.dp(c, 4), Ui.dp(c, 10), Ui.dp(c, 4));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setCompoundDrawablePadding(Ui.dp(c, 4));
        t.setCompoundDrawablesRelative(sized(Icons.of(c, path, 0xFFFFFFFF, 14), Ui.dp(c, 14)), null, null, null);
        return t;
    }
    private static android.graphics.drawable.Drawable sized(android.graphics.drawable.Drawable d, int s) { d.setBounds(0, 0, s, s); return d; }

    @NonNull @Override public H onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        Context c = parent.getContext();
        Cell sq = new Cell(c);
        RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(Ui.MATCH, Ui.WRAP);
        int m = Ui.dp(c, 6); lp.setMargins(m, m, m, m); sq.setLayoutParams(lp);
        GradientDrawable bg = Ui.round(c, 0xFF120D2B, 20); bg.setStroke(Math.max(1, Ui.dp(c, 1)), 0x669D85FF);
        sq.setBackground(bg); sq.setClipToOutline(true);
        H h = new H(sq);
        h.thumb = new ImageView(c); h.thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        sq.addView(h.thumb, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        View shade = new View(c);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0x00000000, 0x99070516}));
        sq.addView(shade, Ui.flp(Ui.MATCH, Ui.MATCH, 0));
        LinearLayout strip = Ui.hbox(c);
        int p = Ui.dp(c, 8); strip.setPaddingRelative(p, p, p, p);
        h.dur = badge(c, Icons.PLAY); h.size = badge(c, Icons.FILM);
        strip.addView(h.dur, Ui.lp(Ui.WRAP, Ui.WRAP));
        strip.addView(new View(c), Ui.lp(0, 1, 1f));
        strip.addView(h.size, Ui.lp(Ui.WRAP, Ui.WRAP));
        sq.addView(strip, Ui.flp(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM));
        h.badge = Ui.pill(c, "Compressed", Brand.ACCENT, 0xFFFFFFFF);
        FrameLayout.LayoutParams bl = Ui.flp(Ui.WRAP, Ui.WRAP, Gravity.TOP | Gravity.END); bl.setMargins(p, p, p, p);
        sq.addView(h.badge, bl);
        sq.setForeground(Ui.ripple(null, Ui.round(c, 0xFFFFFFFF, 20)));
        sq.setClickable(true);
        sq.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(100).start();
            else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL)
                v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
            return false;
        });
        return h;
    }

    @Override public void onBindViewHolder(@NonNull H h, int pos) {
        VideoItem v = items.get(pos);
        Thumbs.load(h.thumb, v.uri, v.path);
        h.dur.setText(Fmt.mmss(v.durationSec));
        h.size.setText(Fmt.size(true, v.sizeKb * 1000));
        h.badge.setVisibility(v.isCompressedOutput() ? View.VISIBLE : View.GONE);
        h.itemView.setOnClickListener(x -> onTap.accept(v));
    }

    @Override public int getItemCount() { return items.size(); }
}
