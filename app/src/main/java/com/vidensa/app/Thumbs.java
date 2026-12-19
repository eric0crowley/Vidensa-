package com.vidensa.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.media.ThumbnailUtils;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;
import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Minimal replacement for Glide: 300px thumbs, LRU cache, crossfade-less, tag-checked. */
public final class Thumbs {
    private Thumbs() {}
    private static final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final ExecutorService pool = Executors.newFixedThreadPool(3);
    private static final Handler main = new Handler(Looper.getMainLooper());

    public static void load(ImageView iv, String uri, String path) {
        final String key = uri != null ? uri : path;
        iv.setTag(key);
        Bitmap b = key == null ? null : cache.get(key);
        if (b != null) { iv.setImageBitmap(b); return; }
        iv.setImageDrawable(null);
        if (key == null) return;
        Context c = iv.getContext().getApplicationContext();
        pool.execute(() -> {
            Bitmap bm = null;
            try {
                if (uri != null && uri.startsWith("content://"))
                    bm = c.getContentResolver().loadThumbnail(Uri.parse(uri), new Size(300, 300), null);
            } catch (Exception ignored) {}
            if (bm == null && path != null) {
                try { bm = ThumbnailUtils.createVideoThumbnail(new File(path), new Size(300, 300), null); } catch (Exception ignored) {}
            }
            if (bm == null) bm = frame(c, uri, path, 0);
            if (bm == null) return;
            cache.put(key, bm);
            final Bitmap fb = bm;
            main.post(() -> { if (key.equals(iv.getTag())) iv.setImageBitmap(fb); });
        });
    }

    public static Bitmap frame(Context c, String uri, String path, long timeUs) {
        MediaMetadataRetriever m = new MediaMetadataRetriever();
        try {
            if (path != null && new File(path).canRead()) m.setDataSource(path); else m.setDataSource(c, Uri.parse(uri));
            Bitmap b = m.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 200, 200);
            return b;
        } catch (Exception e) { return null; }
        finally { try { m.release(); } catch (Exception ignored) {} }
    }
}
