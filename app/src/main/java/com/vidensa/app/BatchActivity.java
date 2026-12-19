package com.vidensa.app;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

/** Download-manager style queue: overall ring + stats, then one row per file processed one by one. */
public class BatchActivity extends AppCompatActivity implements BatchService.Listener {
    private Batch batch;
    private RingView ring;
    private TextView pct, ringSub, title, state, savedV, doneV, leftV, failV;
    private TextView pauseBtn, cancelBtn;
    private LinearLayout controls;
    private RecyclerView list;
    private Adapter adapter;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        batch = BatchStore.load(this);
        if (batch == null) { Ui.toast(this, "No folder queue yet"); finish(); return; }

        LinearLayout root = Ui.vbox(this);
        ImageView more = Ui.icon(this, Icons.FOLDER_OPEN, Brand.ON_BG, 24, 12);
        more.setOnClickListener(v -> openOutput());
        root.addView(Ui.header(this, "Folder queue", more));

        list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setClipToPadding(false);
        list.setPaddingRelative(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 24));
        ((SimpleItemAnimator) list.getItemAnimator()).setSupportsChangeAnimations(false);
        adapter = new Adapter();
        adapter.header = headerView();
        list.setAdapter(adapter);
        root.addView(list, Ui.lp(Ui.MATCH, 0, 1f));

        controls = Ui.hbox(this);
        controls.setPaddingRelative(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 16));
        cancelBtn = Ui.secondary(this, "Cancel");
        controls.addView(cancelBtn, Ui.lpm(this, 0, Ui.WRAP, 0, 0, 6, 0)); ((LinearLayout.LayoutParams) cancelBtn.getLayoutParams()).weight = 1;
        pauseBtn = Ui.primary(this, "Pause");
        controls.addView(pauseBtn, Ui.lpm(this, 0, Ui.WRAP, 6, 0, 0, 0)); ((LinearLayout.LayoutParams) pauseBtn.getLayoutParams()).weight = 1.4f;
        root.addView(controls);
        setContentView(root);
        Ui.insets(root);
        bind();
    }

    @Override protected void onStart() {
        super.onStart();
        if (batch == null) return;
        BatchService.addListener(this);
        batch = BatchStore.load(this);
        if (batch == null) { finish(); return; }
        adapter.notifyDataSetChanged();
        bind();
    }

    @Override protected void onStop() { BatchService.removeListener(this); super.onStop(); }

    // ETA: measured from what this screen has observed (robust to pauses and app restarts)
    private long etaT0; private int etaP0 = -1;

    private String eta(int p) {
        long now = System.currentTimeMillis();
        if (!BatchService.running) { etaP0 = -1; return null; }
        if (etaP0 < 0 || p < etaP0) { etaP0 = p; etaT0 = now; return null; }
        int dp = p - etaP0; long dt = now - etaT0;
        if (dp < 2 || dt < 15000) return null;
        long left = dt * (100 - p) / dp / 1000;
        if (left < 60) return "under a minute left";
        if (left < 3600) return "~" + (left / 60 + 1) + " min left";
        return "~" + (left / 3600) + " h " + ((left % 3600) / 60) + " min left";
    }

    // ------------------------------------------------------------ header
    private View headerView() {
        LinearLayout h = Ui.vbox(this);
        h.setGravity(Gravity.CENTER_HORIZONTAL);
        h.setPaddingRelative(0, Ui.dp(this, 4), 0, Ui.dp(this, 8));
        FrameLayout rf = new FrameLayout(this);
        ring = new RingView(this);
        rf.addView(ring, Ui.flp(Ui.MATCH, Ui.MATCH, Gravity.CENTER));
        LinearLayout c = Ui.vbox(this); c.setGravity(Gravity.CENTER);
        pct = Ui.text(this, "0%", 44, Color.WHITE, 1);
        c.addView(pct);
        ringSub = Ui.text(this, "", 13, Brand.ACCENT_LIGHT);
        ringSub.setGravity(Gravity.CENTER);
        c.addView(ringSub);
        rf.addView(c, Ui.flp(Ui.WRAP, Ui.WRAP, Gravity.CENTER));
        h.addView(rf, Ui.lp(Ui.dp(this, 210), Ui.dp(this, 210)));

        title = Ui.text(this, "", 20, Color.WHITE, 1);
        title.setGravity(Gravity.CENTER); title.setSingleLine(true); title.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        h.addView(title, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 8, 14, 8, 0));
        state = Ui.text(this, "", 13, Brand.ON_SURFACE_VARIANT);
        state.setGravity(Gravity.CENTER);
        h.addView(state, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 8, 4, 8, 0));

        LinearLayout stats = Ui.hbox(this);
        stats.setBackground(Ui.glass(this, 20));
        stats.setPaddingRelative(Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14));
        savedV = stat(stats, "Saved", Brand.SUCCESS);
        doneV = stat(stats, "Done", Color.WHITE);
        leftV = stat(stats, "Left", Color.WHITE);
        failV = stat(stats, "Failed", Brand.ERROR);
        h.addView(stats, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 18, 0, 0));

        TextView q = Ui.text(this, "QUEUE", 12, Brand.ACCENT_LIGHT, 1);
        q.setLetterSpacing(0.08f);
        LinearLayout ql = Ui.hbox(this);
        ql.addView(q, Ui.lp(0, Ui.WRAP, 1f));
        TextView qk = Ui.text(this, BatchPlanner.keyLabel(batch.qualityKey), 12, Brand.ON_SURFACE_VARIANT);
        ql.addView(qk);
        ql.setPaddingRelative(Ui.dp(this, 4), Ui.dp(this, 22), Ui.dp(this, 4), Ui.dp(this, 4));
        h.addView(ql, Ui.lp(Ui.MATCH, Ui.WRAP));
        h.setLayoutParams(new RecyclerView.LayoutParams(Ui.MATCH, Ui.WRAP));
        return h;
    }

    private TextView stat(LinearLayout parent, String label, int color) {
        LinearLayout c = Ui.vbox(this); c.setGravity(Gravity.CENTER);
        TextView v = Ui.text(this, "–", 17, color, 1); v.setGravity(Gravity.CENTER); v.setMaxLines(1);
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(v, 10, 17, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        c.addView(v);
        c.addView(Ui.text(this, label, 12, Brand.ON_SURFACE_VARIANT));
        parent.addView(c, Ui.lp(0, Ui.WRAP, 1f));
        return v;
    }

    private void bind() {
        if (batch == null || ring == null) return;
        int[] c = batch.counts();
        long[] s = batch.saved();
        int total = batch.items.size();
        int p = batch.overallPercent();
        ring.setProgress(p);
        pct.setText(p + "%");
        LText.raw(title, batch.title);
        boolean live = BatchService.running;
        boolean finished = batch.isFinished();
        String st;
        if (finished) st = batch.cancelled ? "Stopped" : "Completed";
        else if (live) st = "Compressing " + Math.min(total, c[Batch.DONE_ALL] + 1) + " of " + total;
        else st = "Paused";
        ringSub.setText(st);
        String e = eta(p);
        String note = !live && !finished && batch.pauseNote != null ? batch.pauseNote : e;
        LText.raw(state, note != null ? batch.destLabel + "\n" + L.t(note) : batch.destLabel);
        savedV.setText(s[0] > 0 ? Fmt.size(true, s[0]) : "0 MB");
        doneV.setText(String.valueOf(c[Batch.DONE_ALL] - c[Batch.N_FAILED] - c[Batch.N_SKIPPED]));
        leftV.setText(String.valueOf(c[Batch.N_WAITING] + c[Batch.N_RUNNING]));
        failV.setText(String.valueOf(c[Batch.N_FAILED]));

        if (finished) {
            int failed = c[Batch.N_FAILED];
            if (failed > 0) {
                cancelBtn.setText("Retry " + failed + " failed");
                cancelBtn.setOnClickListener(v -> {
                    if (CompressionService.running) { Ui.toastLong(this, "Another compression is still running, please wait for it to complete"); return; }
                    batch.retry(false);
                    if (!BatchStore.save(this, batch)) { Ui.toastLong(this, BatchStore.lastError()); return; }
                    BatchService.start(this); adapter.notifyDataSetChanged();
                    pauseBtn.postDelayed(this::bind, 400);
                });
            } else {
                cancelBtn.setText("Clear list");
                cancelBtn.setOnClickListener(v -> { BatchStore.clear(this); finish(); });
            }
            pauseBtn.setText(batch.mode == Batch.MODE_TREE ? "Open folder" : "Done");
            pauseBtn.setOnClickListener(v -> { if (batch.mode == Batch.MODE_TREE) openOutput(); else finish(); });
        } else if (live) {
            cancelBtn.setText("Cancel");
            cancelBtn.setOnClickListener(v -> confirmCancel());
            pauseBtn.setText("Pause");
            pauseBtn.setOnClickListener(v -> { BatchService.pause(); pauseBtn.setText("Pausing…"); });
        } else {
            cancelBtn.setText("Cancel");
            cancelBtn.setOnClickListener(v -> confirmCancel());
            pauseBtn.setText("Resume");
            pauseBtn.setOnClickListener(v -> {
                if (CompressionService.running) { Ui.toastLong(this, "Another compression is still running, please wait for it to complete"); return; }
                BatchService.start(this);
                pauseBtn.postDelayed(this::bind, 400);
            });
        }
    }

    private void confirmCancel() {
        Ui.dialog(this).setTitle("Cancel folder compression?")
                .setMessage("Files already finished stay in the new folder. Remaining files are skipped.")
                .setNegativeButton("Keep going", null)
                .setPositiveButton("Cancel all", (d, w) -> {
                    if (BatchService.running) BatchService.cancelAll();
                    else {
                        batch.cancelled = true;
                        for (Batch.Item i : batch.items) if (!i.isTerminal()) { i.status = Batch.Item.SKIPPED; i.note = "Cancelled"; }
                        BatchStore.save(this, batch);
                        adapter.notifyDataSetChanged(); bind();
                    }
                }).show();
    }

    private void openOutput() {
        try {
            Intent i;
            if (batch.mode == Batch.MODE_TREE && batch.destRootDoc != null) {
                i = new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(batch.destRootDoc), DocumentsContract.Document.MIME_TYPE_DIR)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                Ui.toastLong(this, "Saved in " + L.iso(batch.destLabel));
                return;
            }
            startActivity(i);
        } catch (Exception e) { Ui.toastLong(this, "Saved in " + L.iso(batch.destLabel)); }
    }

    // ------------------------------------------------------------ service callbacks
    @Override public void onItemChanged(int index) {
        batch = BatchStore.load(this);
        if (index >= 0) adapter.notifyItemChanged(index + 1, "p"); else adapter.notifyDataSetChanged();
    }

    @Override public void onBatchChanged() { batch = BatchStore.load(this); bind(); }

    // ------------------------------------------------------------ list
    private static final int T_HEADER = 0, T_ROW = 1;

    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private View header;

        @Override public int getItemViewType(int pos) { return pos == 0 ? T_HEADER : T_ROW; }
        @Override public int getItemCount() { return batch == null ? 0 : batch.items.size() + 1; }

        @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup p, int type) {
            if (type == T_HEADER) { if (header == null) header = headerView(); return new RecyclerView.ViewHolder(header) {}; }
            return new Row();
        }

        @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int pos) {
            if (h instanceof Row) ((Row) h).bind(batch.items.get(pos - 1));
        }
    }

    /** Download-manager style row actions. */
    private void rowAction(Batch.Item it) {
        if (it.status == Batch.Item.RUNNING && BatchService.running) {
            Ui.dialog(this).setTitle(it.name).setMessage("Skip this file and continue with the next one?")
                    .setPositiveButton("Skip", (d, w) -> BatchService.skipCurrent()).setNegativeButton("Keep", null).show();
        } else if ((it.status == Batch.Item.DONE || it.status == Batch.Item.COPIED || it.status == Batch.Item.OPTIMAL) && it.outUri != null) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(it.outUri), it.isVideo ? "video/*" : (it.mime == null ? "*/*" : it.mime))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            } catch (Exception e) { Ui.toast(this, "No app found to open this file"); }
        } else if (it.status == Batch.Item.FAILED) {
            Ui.dialog(this).setTitle("Couldn't compress").setMessage(it.name + "\n\n" + (it.note == null ? "Something went wrong" : it.note))
                    .setPositiveButton("Ok", null).show();
        }
    }

    private final class Row extends RecyclerView.ViewHolder {
        final ImageView thumb, glyph;
        final TextView name, meta, chip;
        final View bar, barFill;
        final FrameLayout barBox;
        String boundUri;

        Row() {
            super(new LinearLayout(BatchActivity.this));
            LinearLayout r = (LinearLayout) itemView;
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPaddingRelative(Ui.dp(r.getContext(), 10), Ui.dp(r.getContext(), 10), Ui.dp(r.getContext(), 14), Ui.dp(r.getContext(), 10));
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(Ui.MATCH, Ui.WRAP);
            lp.bottomMargin = Ui.dp(r.getContext(), 10);
            r.setLayoutParams(lp);

            FrameLayout tf = new FrameLayout(r.getContext());
            GradientDrawable tb = Ui.round(r.getContext(), 0xFF1C1640, 14);
            tf.setBackground(tb); tf.setClipToOutline(true);
            thumb = new ImageView(r.getContext()); thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            tf.addView(thumb, Ui.flp(Ui.MATCH, Ui.MATCH, Gravity.CENTER));
            glyph = new ImageView(r.getContext());
            tf.addView(glyph, Ui.flp(Ui.dp(r.getContext(), 26), Ui.dp(r.getContext(), 26), Gravity.CENTER));
            r.addView(tf, Ui.lp(Ui.dp(r.getContext(), 64), Ui.dp(r.getContext(), 64)));

            LinearLayout col = Ui.vbox(r.getContext());
            LinearLayout top = Ui.hbox(r.getContext());
            name = Ui.text(r.getContext(), "", 15, Color.WHITE, 1);
            name.setSingleLine(true); name.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            top.addView(name, Ui.lp(0, Ui.WRAP, 1f));
            chip = Ui.pill(r.getContext(), "", 0x33FFFFFF, Color.WHITE);
            top.addView(chip, Ui.lpm(r.getContext(), Ui.WRAP, Ui.WRAP, 8, 0, 0, 0));
            col.addView(top);
            meta = Ui.text(r.getContext(), "", 12, Brand.ON_SURFACE_VARIANT);
            meta.setSingleLine(true); meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(meta, Ui.lpm(r.getContext(), Ui.MATCH, Ui.WRAP, 0, 4, 0, 0));
            barBox = new FrameLayout(r.getContext());
            bar = new View(r.getContext()); bar.setBackground(Ui.round(r.getContext(), 0x26FFFFFF, 3));
            barBox.addView(bar, Ui.flp(Ui.MATCH, Ui.MATCH, Gravity.START));
            barFill = new View(r.getContext());
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{Brand.ACCENT, Brand.ACCENT_LIGHT});
            g.setCornerRadius(Ui.dp(r.getContext(), 3));
            barFill.setBackground(g);
            barBox.addView(barFill, Ui.flp(0, Ui.MATCH, Gravity.START));
            col.addView(barBox, Ui.lpm(r.getContext(), Ui.MATCH, Ui.dp(r.getContext(), 5), 0, 8, 0, 0));
            r.addView(col, Ui.lpm(r.getContext(), 0, Ui.WRAP, 12, 0, 0, 0)); ((LinearLayout.LayoutParams) col.getLayoutParams()).weight = 1;
        }

        void bind(Batch.Item it) {
            LinearLayout r = (LinearLayout) itemView;
            boolean runningNow = it.status == Batch.Item.RUNNING;
            r.setBackground(runningNow ? Ui.glassSelected(r.getContext(), 20) : Ui.glass(r.getContext(), 20));
            LText.raw(name, it.name);
            if (!it.srcUri.equals(boundUri)) {
                boundUri = it.srcUri;
                thumb.setImageDrawable(null);
                if (it.isVideo) {
                    glyph.setImageDrawable(Icons.of(r.getContext(), Icons.PLAY, 0x99FFFFFF, 26));
                    Thumbs.load(thumb, it.srcUri, it.path);
                } else glyph.setImageDrawable(Icons.of(r.getContext(), Icons.FILE, Brand.ACCENT_LIGHT, 26));
            }
            if (it.isVideo && thumb.getDrawable() != null) glyph.setVisibility(View.GONE); else glyph.setVisibility(View.VISIBLE);

            String folder = it.relDir == null || it.relDir.isEmpty() ? "" : L.iso(it.relDir) + " · ";
            String size = Fmt.size(true, it.sizeBytes);
            int chipBg, chipFg = Color.WHITE; String chipText;
            switch (it.status) {
                case Batch.Item.RUNNING:
                    chipText = it.progress + "%"; chipBg = Brand.ACCENT;
                    LText.raw(meta, folder + L.t(size + (it.isVideo ? " · compressing…" : " · copying…")));
                    break;
                case Batch.Item.DONE:
                    int saved = it.sizeBytes > 0 ? (int) Math.round(100.0 * (it.sizeBytes - it.outBytes) / it.sizeBytes) : 0;
                    chipText = "−" + saved + "%"; chipBg = 0x3334D399; chipFg = Brand.SUCCESS;
                    LText.raw(meta, folder + L.t(size + "  →  " + Fmt.size(true, it.outBytes)));
                    break;
                case Batch.Item.OPTIMAL:
                    chipText = "Optimal"; chipBg = 0x33B9A6FF; chipFg = Brand.ACCENT_LIGHT;
                    LText.raw(meta, folder + L.t(size + " · " + (it.note == null ? "Already optimal" : it.note)));
                    break;
                case Batch.Item.COPIED:
                    chipText = "Copied"; chipBg = 0x22FFFFFF; chipFg = Brand.ON_SURFACE_VARIANT;
                    LText.raw(meta, folder + L.t(size));
                    break;
                case Batch.Item.FAILED:
                    chipText = "Failed"; chipBg = 0x33F87171; chipFg = Brand.ERROR;
                    LText.raw(meta, folder + L.t((it.note == null ? "Something went wrong" : it.note)));
                    break;
                case Batch.Item.SKIPPED:
                    chipText = "Skipped"; chipBg = 0x22FFFFFF; chipFg = Brand.MUTED;
                    LText.raw(meta, folder + L.t(size));
                    break;
                default:
                    chipText = it.isVideo ? "Waiting" : "File"; chipBg = 0x1AFFFFFF; chipFg = Brand.ON_SURFACE_VARIANT;
                    LText.raw(meta, folder + L.t(size + (it.durationMs > 0 ? " · " + Fmt.mmss(it.durationMs / 1000) : "")));
            }
            chip.setText(chipText);
            chip.setBackground(Ui.round(r.getContext(), chipBg, 20));
            chip.setTextColor(chipFg);

            boolean showBar = runningNow || it.status == Batch.Item.DONE;
            barBox.setVisibility(showBar ? View.VISIBLE : View.GONE);
            int p = runningNow ? it.progress : 100;
            barBox.post(() -> {
                ViewGroup.LayoutParams l = barFill.getLayoutParams();
                l.width = Math.round(barBox.getWidth() * p / 100f);
                barFill.setLayoutParams(l);
            });
            float a = it.status == Batch.Item.SKIPPED ? 0.5f : 1f;
            r.setAlpha(a);
            r.setOnClickListener(v -> rowAction(it));
        }
    }
}
