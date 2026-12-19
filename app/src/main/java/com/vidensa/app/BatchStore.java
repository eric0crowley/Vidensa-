package com.vidensa.app;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

/** Keeps the current folder queue in memory and on disk (survives app/process death). */
public final class BatchStore {
    private BatchStore() {}
    private static Batch current;
    private static boolean loaded;

    private static File file(Context c) { return new File(c.getFilesDir(), "batch.ser"); }

    public static synchronized Batch load(Context c) {
        if (current != null || loaded) return current;
        loaded = true;
        File f = file(c);
        if (!f.exists()) return null;
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(f))) { current = (Batch) in.readObject(); }
        catch (Exception e) { current = null; }
        return current;
    }

    public static synchronized void save(Context c, Batch b) {
        current = b; loaded = true;
        if (b == null) { //noinspection ResultOfMethodCallIgnored
            file(c).delete(); return; }
        File tmp = new File(c.getFilesDir(), "batch.ser.tmp");
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(tmp))) { out.writeObject(b); }
        catch (Exception e) { return; }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(file(c));
    }

    public static synchronized void clear(Context c) {
        Batch old = load(c);
        save(c, null);
        if (old != null) releaseTrees(c, old, null);
    }

    /** Give back persisted folder grants of an old queue (Android caps them at 128/512 per app). */
    public static void releaseTrees(Context c, Batch old, Batch keep) {
        for (String t : new String[]{old.srcTree, old.destTree}) {
            if (t == null) continue;
            if (keep != null && (t.equals(keep.srcTree) || t.equals(keep.destTree))) continue;
            if (t.equals(App.prefs().getString("batch_dest_tree", null))) continue;   // remembered destination
            try { c.getContentResolver().releasePersistableUriPermission(android.net.Uri.parse(t),
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION); }
            catch (Exception ignored) {}
        }
    }
}
