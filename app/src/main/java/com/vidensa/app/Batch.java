package com.vidensa.app;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** A folder-compression queue ("download manager" style). Persisted with Java serialization by BatchStore. */
public final class Batch implements Serializable {
    private static final long serialVersionUID = 1L;
    public static final int MODE_ALBUM = 0, MODE_TREE = 1;
    /** counts() indices */
    public static final int DONE_ALL = 0, N_COMPRESSED = 1, N_OPTIMAL = 2, N_FAILED = 3, N_COPIED = 4, N_WAITING = 5, N_RUNNING = 6, N_SKIPPED = 7;

    public String id = String.valueOf(System.currentTimeMillis());
    public String title = "Folder";
    public int mode = MODE_ALBUM;
    public String srcTree;          // MODE_TREE: picked source tree uri
    public String destTree;         // MODE_TREE: picked destination tree uri
    public String destRootDoc;      // MODE_TREE: document uri of the created "<title> (Vidensa)" folder
    public String destLabel = "";   // shown to the user
    public String qualityKey = "Original Resolution";
    public boolean copyOthers = true;   // full clone: copy non-videos and videos that can't get smaller
    public boolean paused, cancelled;
    public String pauseNote;            // why it paused when not by the user (e.g. Android time limit)
    public long createdAt = System.currentTimeMillis(), finishedAt;
    public final List<Item> items = new ArrayList<>();

    public static final class Item implements Serializable {
        private static final long serialVersionUID = 1L;
        public static final int WAITING = 0, RUNNING = 1, DONE = 2, OPTIMAL = 3, FAILED = 4, COPIED = 5, SKIPPED = 6;
        public String srcUri, path, name, relDir = "", mime, ext = "mp4";
        public boolean isVideo;
        public long sizeBytes, durationMs;
        public int status = WAITING, progress;
        public long outBytes;
        public String outUri, note;
        /** FFmpeg completed and output bytes were verified; publication can safely be resumed after a crash. */
        public boolean outputReady;

        public boolean isTerminal() { return status >= DONE; }
        public boolean isVideoDone() { return isVideo && (status == DONE); }
    }

    public int[] counts() {
        int[] c = new int[8];
        for (Item i : items) {
            switch (i.status) {
                case Item.DONE: c[N_COMPRESSED]++; break;
                case Item.OPTIMAL: c[N_OPTIMAL]++; break;
                case Item.FAILED: c[N_FAILED]++; break;
                case Item.COPIED: c[N_COPIED]++; break;
                case Item.RUNNING: c[N_RUNNING]++; break;
                case Item.SKIPPED: c[N_SKIPPED]++; break;
                default: c[N_WAITING]++;
            }
            if (i.isTerminal()) c[DONE_ALL]++;
        }
        return c;
    }

    public int videoCount() { int n = 0; for (Item i : items) if (i.isVideo) n++; return n; }
    public long videoBytes() { long n = 0; for (Item i : items) if (i.isVideo) n += i.sizeBytes; return n; }
    public long otherBytes() { long n = 0; for (Item i : items) if (!i.isVideo) n += i.sizeBytes; return n; }
    public boolean isFinished() { for (Item i : items) if (!i.isTerminal()) return false; return true; }

    /** Bytes saved by compressed videos (original − output) and the original bytes of those videos. */
    public long[] saved() {
        long before = 0, after = 0;
        for (Item i : items) if (i.status == Item.DONE) { before += i.sizeBytes; after += i.outBytes; }
        return new long[]{before - after, before};
    }

    /** Overall progress 0..100, weighting each item by its size (videos and copies). */
    public int overallPercent() {
        long total = 0; double done = 0;
        for (Item i : items) {
            long w = Math.max(1, i.sizeBytes); total += w;
            if (i.isTerminal()) done += w; else if (i.status == Item.RUNNING) done += w * (i.progress / 100.0);
        }
        return total == 0 ? 100 : (int) Math.min(100, Math.round(done * 100.0 / total));
    }

    /** After a crash/kill: RUNNING items go back to WAITING; returns their partial outputs to delete. */
    public List<String> resetInterrupted() {
        List<String> orphans = new ArrayList<>();
        for (Item i : items) if (i.status == Item.RUNNING) {
            if (i.outputReady && i.outUri != null) {
                // Encoding finished; keep the verified output and resume only its publication.
                i.status = Item.WAITING; i.progress = 100;
            } else {
                if (i.outUri != null) orphans.add(i.outUri);
                i.status = Item.WAITING; i.progress = 0; i.outUri = null; i.outBytes = 0; i.outputReady = false;
            }
        }
        return orphans;
    }

    /** Queue failed (and optionally skipped) files again. Returns how many. */
    public int retry(boolean includeSkipped) {
        int n = 0;
        for (Item i : items)
            if (i.status == Item.FAILED || (includeSkipped && i.status == Item.SKIPPED)) {
                i.status = Item.WAITING; i.progress = i.outputReady ? 100 : 0; i.note = null;
                if (!i.outputReady) { i.outBytes = 0; i.outUri = null; }
                n++;
            }
        if (n > 0) { cancelled = false; finishedAt = 0; }
        return n;
    }

    public int runningIndex() { for (int k = 0; k < items.size(); k++) if (items.get(k).status == Item.RUNNING) return k; return -1; }
    public int nextWaiting() { for (int k = 0; k < items.size(); k++) if (items.get(k).status == Item.WAITING) return k; return -1; }
}
