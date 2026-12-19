package com.vidensa.app;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

/** Keeps the current folder queue in memory and on disk (survives app/process death). */
public final class BatchStore {
    private static final String TAG = "VidensaBatchStore";
    private BatchStore() {}
    private static Batch current;
    private static boolean loaded;
    private static String lastError;

    private static AtomicFile file(Context c) { return new AtomicFile(new File(c.getFilesDir(), "batch.ser")); }
    private static boolean hasStoredData(File base) {
        return base.exists() || new File(base.getPath() + ".bak").exists() || new File(base.getPath() + ".new").exists();
    }

    public static synchronized Batch load(Context c) {
        if (current != null || loaded) return current;
        AtomicFile store = file(c);
        File base = store.getBaseFile();
        if (!hasStoredData(base)) { loaded = true; lastError = null; return null; }
        try (ObjectInputStream in = new ObjectInputStream(store.openRead())) {
            Object value = in.readObject();
            if (!(value instanceof Batch)) throw new IOException("Unexpected queue data");
            current = (Batch) value;
            lastError = null;
        } catch (Exception e) {
            // Do not treat a damaged queue as an empty queue. Preserve it for diagnosis/recovery.
            lastError = "Could not read the saved queue";
            if (BuildConfig.DEBUG) Log.e(TAG, lastError, e); else Log.e(TAG, lastError);
            current = null;
            loaded = false;
            return null;
        }
        loaded = true;
        return current;
    }

    /** Persists the queue atomically. Returns false when the on-disk state was not updated. */
    public static synchronized boolean save(Context c, Batch b) {
        AtomicFile store = file(c);
        if (b == null) {
            try {
                store.delete();
                if (hasStoredData(store.getBaseFile())) throw new IOException("Queue data still exists after delete");
                current = null; loaded = true; lastError = null;
                return true;
            } catch (Exception e) {
                lastError = "Could not remove the saved queue";
                if (BuildConfig.DEBUG) Log.e(TAG, lastError, e); else Log.e(TAG, lastError);
                return false;
            }
        }
        FileOutputStream stream = null;
        try {
            stream = store.startWrite();
            ObjectOutputStream out = new ObjectOutputStream(stream);
            out.writeObject(b);
            out.flush();
            stream.getFD().sync();
            store.finishWrite(stream);
            stream = null;
            current = b; loaded = true; lastError = null;
            return true;
        } catch (Exception e) {
            if (stream != null) store.failWrite(stream);
            lastError = "Could not save the queue";
            if (BuildConfig.DEBUG) Log.e(TAG, lastError, e); else Log.e(TAG, lastError);
            return false;
        }
    }

    public static synchronized String lastError() { return lastError; }

    public static synchronized void clear(Context c) {
        Batch old = load(c);
        if (save(c, null) && old != null) releaseTrees(c, old, null);
    }

    /** Give back persisted folder grants of an old queue (Android caps them at 128/512 per app). */
    public static void releaseTrees(Context c, Batch old, Batch keep) {
        if (old == null) return;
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
