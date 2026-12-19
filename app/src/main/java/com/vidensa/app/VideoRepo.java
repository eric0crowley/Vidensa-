package com.vidensa.app;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** AllVideosViewModel (c6/b6) + mo2.a() + shared-URI resolution. */
public final class VideoRepo {
    private VideoRepo() {}

    public enum Sort {
        NAME_ASC("Name A - Z"), NAME_DSC("Name Z - A"), DATE_ASC("Oldest date first"), DATE_DSC("Newest date first"),
        SIZE_ASC("Smallest size first"), SIZE_DSC("Largest size first"), DURATION_ASC("Shortest duration first"), DURATION_DSC("Longest duration first");
        public final String label; Sort(String l) { label = l; }
    }

    public static Sort currentSort() {
        try { return Sort.valueOf(App.prefs().getString(Prefs.SORT, "DATE_DSC")); } catch (Exception e) { return Sort.DATE_DSC; }
    }

    public static List<VideoItem> load(Context c) {
        List<VideoItem> out = new ArrayList<>();
        String[] proj = {MediaStore.Video.Media.SIZE, MediaStore.Video.Media.DATE_MODIFIED, MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.HEIGHT, MediaStore.Video.Media.WIDTH, MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.BUCKET_DISPLAY_NAME, MediaStore.Video.Media.DATA, MediaStore.Video.Media.ORIENTATION,
                MediaStore.Video.Media.MIME_TYPE};
        Uri base = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL);
        Cursor cur = null;
        try { cur = c.getContentResolver().query(base, proj, null, null, "date_modified DESC"); }
        catch (Exception e) {
            base = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
            try { cur = c.getContentResolver().query(base, proj, null, null, "date_modified DESC"); } catch (Exception ignored) {}
        }
        if (cur == null) return out;
        try (Cursor k = cur) {
            while (k.moveToNext()) {
                long dur = k.getLong(2);
                if (dur == 0) continue;
                VideoItem v = new VideoItem();
                v.sizeBytes = k.getLong(0); v.sizeKb = v.sizeBytes / 1000;
                v.date = k.getLong(1);
                v.durationMs = dur; v.durationSec = dur / 1000;
                v.height = k.getInt(3); v.width = k.getInt(4);
                v.id = k.getLong(5);
                String n = k.getString(6); if (n != null) v.name = n;
                String b = k.getString(7); if (b != null) v.bucket = b;
                v.path = k.getString(8);
                v.orientation = k.getInt(9);
                v.uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v.id).toString();
                v.ext = extFromMime(k.getString(10), v.name);
                if (v.width == 0 || v.height == 0) {
                    int[] wh = probe(c, Uri.parse(v.uri));
                    v.width = wh[0]; v.height = wh[1];
                    if (v.width == 0 || v.height == 0) continue;
                }
                out.add(v);
            }
        }
        sort(out, currentSort());
        return out;
    }

    public static void sort(List<VideoItem> l, Sort s) {
        Comparator<VideoItem> cmp;
        switch (s) {
            case NAME_ASC: cmp = (a, b) -> a.name.compareToIgnoreCase(b.name); break;
            case NAME_DSC: cmp = (a, b) -> b.name.compareToIgnoreCase(a.name); break;
            case DATE_ASC: cmp = Comparator.comparingLong(a -> a.date); break;
            case SIZE_ASC: cmp = Comparator.comparingLong(a -> a.sizeBytes); break;
            case SIZE_DSC: cmp = (a, b) -> Long.compare(b.sizeBytes, a.sizeBytes); break;
            case DURATION_ASC: cmp = Comparator.comparingLong(a -> a.durationMs); break;
            case DURATION_DSC: cmp = (a, b) -> Long.compare(b.durationMs, a.durationMs); break;
            default: cmp = (a, b) -> Long.compare(b.date, a.date);
        }
        Collections.sort(l, cmp);
    }

    public static Map<String, List<VideoItem>> albums(List<VideoItem> all) {
        Map<String, List<VideoItem>> m = new TreeMap<>();
        for (VideoItem v : all) m.computeIfAbsent(v.bucket, k -> new ArrayList<>()).add(v);
        return m;
    }

    /** mo2.a(): container from MIME ("3gpp"→3gp; qt/ts/divx → from file name; empty → mp4). */
    public static String extFromMime(String mime, String name) {
        if (mime == null || mime.isEmpty()) mime = "video/mp4";
        String e = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
        if (e == null) {
            // MimeTypeMap may not know some types
            if (mime.endsWith("/quicktime")) e = "mov"; else if (mime.endsWith("/x-matroska")) e = "mkv";
            else if (mime.endsWith("/webm")) e = "webm"; else if (mime.endsWith("/3gpp")) e = "3gp";
            else if (mime.endsWith("/mp2t")) e = "ts"; else if (mime.endsWith("/mpeg")) e = "mpeg";
            else if (mime.endsWith("/x-msvideo") || mime.endsWith("/avi")) e = "avi";
            else e = "";
        }
        e = e.toLowerCase(Locale.ROOT);
        if (e.equals("3gpp")) e = "3gp";
        if (e.equals("qt") || e.equals("ts") || e.equals("divx")) e = Fmt.extFromName(name);
        if (e.isEmpty()) e = "mp4";
        return e;
    }

    static int[] probe(Context c, Uri u) {
        MediaMetadataRetriever m = new MediaMetadataRetriever();
        try {
            m.setDataSource(c, u);
            return new int[]{parse(m.extractMetadata(18)), parse(m.extractMetadata(19)), parse(m.extractMetadata(24)), parse(m.extractMetadata(9))};
        } catch (Exception e) { return new int[]{0, 0, 0, 0}; }
        finally { try { m.release(); } catch (Exception ignored) {} }
    }
    static int parse(String s) { try { return Integer.parseInt(s); } catch (Exception e) { return 0; } }

    /** Rotation-corrected display size (m12.x()). */
    public static int[] displaySize(Context c, VideoItem v) {
        int[] p = probe(c, Uri.parse(v.uri));
        int w = p[0] > 0 ? p[0] : v.width, h = p[1] > 0 ? p[1] : v.height;
        if (p[2] == 90 || p[2] == 270) return new int[]{h, w};
        return new int[]{w, h};
    }

    /** Shared / browsed URI → VideoItem (MainActivity background resolver). */
    public static VideoItem fromUri(Context c, Uri u, String source) {
        VideoItem v = new VideoItem();
        v.uri = u.toString(); v.source = source;
        String mime = null;
        try { mime = c.getContentResolver().getType(u); } catch (Exception ignored) {}
        try (Cursor k = c.getContentResolver().query(u, null, null, null, null)) {
            if (k != null && k.moveToFirst()) {
                int i = k.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (i >= 0 && k.getString(i) != null) v.name = k.getString(i);
                i = k.getColumnIndex(OpenableColumns.SIZE); if (i >= 0) v.sizeBytes = k.getLong(i);
                i = k.getColumnIndex(MediaStore.MediaColumns.DATA); if (i >= 0) v.path = k.getString(i);
            }
        } catch (Exception ignored) {}
        if ("file".equals(u.getScheme())) {
            v.path = u.getPath();
            java.io.File f = new java.io.File(v.path);
            v.name = f.getName(); v.sizeBytes = f.length();
        }
        if (v.sizeBytes <= 0) {
            try (android.content.res.AssetFileDescriptor fd = c.getContentResolver().openAssetFileDescriptor(u, "r")) {
                if (fd != null && fd.getLength() > 0) v.sizeBytes = fd.getLength();
            } catch (Exception ignored) {}
        }
        v.sizeKb = v.sizeBytes / 1000;
        MediaMetadataRetriever m = new MediaMetadataRetriever();
        try {
            m.setDataSource(c, u);
            v.width = parse(m.extractMetadata(18)); v.height = parse(m.extractMetadata(19));
            v.durationMs = Long.parseLong(m.extractMetadata(9)); v.durationSec = v.durationMs / 1000;
            if (mime == null) mime = m.extractMetadata(12);
        } catch (Exception ignored) {} finally { try { m.release(); } catch (Exception ignored) {} }
        v.ext = extFromMime(mime, v.name);
        if (mime != null && !mime.startsWith("video/") && !Fmt.EXTS.contains(Fmt.extFromName(v.name))) v.ext = "bin";
        return v;
    }
}
