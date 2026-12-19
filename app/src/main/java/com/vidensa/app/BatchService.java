package com.vidensa.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Log;
import com.arthenica.ffmpegkit.FFmpegKit;
import com.arthenica.ffmpegkit.FFmpegKitConfig;
import com.arthenica.ffmpegkit.FFmpegSession;
import com.arthenica.ffmpegkit.ReturnCode;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CountDownLatch;

/**
 * Folder compression queue. Items are processed strictly one by one on a worker thread with the same engine,
 * option list, retry ladder and 97% auto-cancel as single-video mode.
 */
public class BatchService extends Service {
    private static final String TAG = "VidensaBatch";
    private static final int FG_ID = 1101;
    private static final int STOP_NONE = 0, STOP_PAUSE = 1, STOP_CANCEL = 2;

    public static volatile boolean running;

    public interface Listener {
        void onItemChanged(int index);
        void onBatchChanged();
    }
    private static final java.util.concurrent.CopyOnWriteArrayList<Listener> listeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
    public static void removeListener(Listener l) { listeners.remove(l); }

    static final String ACTION_PAUSE = "com.vidensa.app.batch.PAUSE", ACTION_CANCEL = "com.vidensa.app.batch.CANCEL";
    private static final int STOP_SKIP = 3;
    private static volatile int stopRequest = STOP_NONE;
    private volatile boolean pendingRestart;
    private static volatile long sessionId = -1;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private PowerManager.WakeLock wakeLock;
    private Thread worker;
    private Batch batch;
    private final Map<String, Uri> dirCache = new HashMap<>();
    private final Map<Batch.Item, Integer> itemIndices = new IdentityHashMap<>();
    private long lastNotify, lastUi;

    // ------------------------------------------------------------ control API
    public static void start(Context c) {
        stopRequest = STOP_NONE;
        c.startForegroundService(new Intent(c, BatchService.class));
    }

    public static void pause() { request(STOP_PAUSE); }
    public static void cancelAll() { request(STOP_CANCEL); }
    /** Skip only the file being processed now; the queue continues with the next one. */
    public static void skipCurrent() { request(STOP_SKIP); }

    private static void request(int r) {
        stopRequest = r;
        long id = sessionId;
        if (id >= 0) FFmpegKit.cancel(id);
    }

    // ------------------------------------------------------------ lifecycle
    @Override public void onCreate() {
        super.onCreate();
        wakeLock = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "App:VidensaBatch");
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        try { startForeground(FG_ID, notification("Preparing…", "", 0, true), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); }
        catch (Exception e) { Log.w(TAG, "startForeground not allowed", e); stopSelf(); return START_NOT_STICKY; }
        String action = intent == null ? null : intent.getAction();
        if (ACTION_PAUSE.equals(action) || ACTION_CANCEL.equals(action)) {
            if (worker != null && worker.isAlive()) { if (ACTION_PAUSE.equals(action)) pause(); else cancelAll(); }
            else shutdown();
            return START_NOT_STICKY;
        }
        if (worker != null && worker.isAlive()) { pendingRestart = true; return START_STICKY; }
        running = true;
        try { wakeLock.acquire(6 * 3_600_000L); } catch (Exception ignored) {}
        // Queue deserialization and orphan deletion can touch large files; keep them off the main thread.
        worker = new Thread(() -> {
            batch = BatchStore.load(this);
            if (batch == null) {
                if (BatchStore.lastError() != null) post("Queue could not be restored", BatchStore.lastError());
                main.post(this::shutdown);
                return;
            }
            if (batch.isFinished() || (intent == null && batch.paused)) {
                main.post(this::shutdown);
                return;
            }
            itemIndices.clear();
            for (int i = 0; i < batch.items.size(); i++) itemIndices.put(batch.items.get(i), i);
            for (String orphan : batch.resetInterrupted()) deleteQuietly(Uri.parse(orphan));
            batch.paused = false; batch.cancelled = false; batch.pauseNote = null;
            if (!BatchStore.save(this, batch)) {
                post("Queue could not be saved", BatchStore.lastError());
                main.post(this::shutdown);
                return;
            }
            loop();
        }, "vidensa-batch-start");
        worker.start();
        return START_STICKY;
    }

    /** Android 15 caps dataSync services (~6 h/day): pause cleanly and tell the user why. */
    @Override public void onTimeout(int startId, int fgsType) {
        if (batch != null) batch.pauseNote = "Paused by Android (background time limit). Tap Resume.";
        request(STOP_PAUSE);
    }

    @Override public void onDestroy() {
        running = false;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    // ------------------------------------------------------------ worker
    private void loop() {
        try {
            while (true) {
                if (stopRequest == STOP_CANCEL) { cancelRemaining(); break; }
                if (stopRequest == STOP_PAUSE) { batch.paused = true; break; }
                int k = batch.nextWaiting();
                if (k < 0) break;
                Batch.Item it = batch.items.get(k);
                it.status = Batch.Item.RUNNING; it.progress = 0; it.note = null;
                if (!save()) {
                    it.status = Batch.Item.WAITING;
                    batch.paused = true;
                    stopRequest = STOP_PAUSE;
                    post("Queue could not be saved", BatchStore.lastError());
                    break;
                }
                ui(k, true);
                try {
                    if (it.isVideo) compress(it);
                    else copyItem(it, Batch.Item.COPIED, null);
                } catch (Throwable t) {
                    if (BuildConfig.DEBUG) Log.w(TAG, "item failed", t);
                    else Log.w(TAG, "item failed: " + t.getClass().getSimpleName());
                    if (it.status == Batch.Item.RUNNING) { it.status = Batch.Item.FAILED; it.note = "Unexpected error"; }
                }
                if (it.status == Batch.Item.RUNNING) {          // interrupted by pause / cancel / skip
                    if (stopRequest == STOP_SKIP) { it.status = Batch.Item.SKIPPED; it.note = "Skipped"; stopRequest = STOP_NONE; }
                    else it.status = stopRequest == STOP_CANCEL ? Batch.Item.SKIPPED : Batch.Item.WAITING;
                    it.progress = 0;
                } else if (stopRequest == STOP_SKIP) stopRequest = STOP_NONE;
                save(); ui(k, true);
            }
        } finally {
            if (batch.isFinished()) batch.finishedAt = System.currentTimeMillis();
            save();
            main.post(this::onLoopEnd);
        }
    }

    private void onLoopEnd() {
        App.reloadVideos = true;
        if (pendingRestart && !batch.isFinished() && stopRequest == STOP_NONE) {   // resume tapped while pausing
            pendingRestart = false;
            batch.paused = false; batch.pauseNote = null; save();
            worker = new Thread(this::loop, "vidensa-batch");
            worker.start();
            for (Listener l : listeners) l.onBatchChanged();
            return;
        }
        pendingRestart = false;
        for (Listener l : listeners) l.onBatchChanged();
        if (batch.isFinished()) {
            int[] c = batch.counts(); long[] s = batch.saved();
            String text = c[Batch.N_COMPRESSED] + " compressed · saved " + Fmt.size(true, s[0])
                    + (c[Batch.N_FAILED] > 0 ? " · " + c[Batch.N_FAILED] + " failed" : "");
            post(batch.cancelled ? "Folder compression stopped" : "Folder compressed: " + batch.title, text);
            Ui.vibrateDone(this);
        }
        shutdown();
    }

    private void shutdown() {
        running = false; sessionId = -1;
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Exception ignored) {}
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void cancelRemaining() {
        batch.cancelled = true;
        for (Batch.Item i : batch.items) if (!i.isTerminal()) { i.status = Batch.Item.SKIPPED; i.note = "Cancelled"; }
    }

    // ------------------------------------------------------------ one video
    private void compress(Batch.Item it) throws Exception {
        // If the process died after encoding but before publishing/recording DONE, never encode twice.
        if (it.outputReady && it.outUri != null) {
            Uri ready = Uri.parse(it.outUri);
            long readyBytes = querySize(ready);
            if (readyBytes <= 0) {
                it.status = Batch.Item.FAILED;
                it.note = "Finished output could not be verified";
                return;
            }
            if (!publish(ready)) {
                it.status = Batch.Item.FAILED;
                it.note = "Could not publish output; retry publication";
                return;
            }
            it.outBytes = readyBytes;
            it.outputReady = false;
            it.progress = 100;
            it.status = Batch.Item.DONE;
            it.note = null;
            return;
        }
        ContentResolver cr = getContentResolver();
        // 1) probe: rotation-corrected size + duration
        int w = 0, h = 0, rot = 0; long durMs = 0;
        MediaMetadataRetriever m = new MediaMetadataRetriever();
        try {
            if (it.path != null && new File(it.path).canRead()) m.setDataSource(it.path); else m.setDataSource(this, Uri.parse(it.srcUri));
            w = parse(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            h = parse(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            rot = parse(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
            durMs = parse(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
        } catch (Exception e) {
            if (BuildConfig.DEBUG) Log.w(TAG, "probe failed " + it.name, e);
            else Log.w(TAG, "video probe failed: " + e.getClass().getSimpleName());
        }
        finally { try { m.release(); } catch (Exception ignored) {} }
        if (w <= 0 || h <= 0 || durMs <= 0) { notSmaller(it, Batch.Item.FAILED, "Not a readable video"); return; }
        if (rot == 90 || rot == 270) { int t = w; w = h; h = t; }
        it.durationMs = durMs;
        long durSec = durMs / 1000;
        long sizeKb = it.sizeBytes / 1000;
        Quality q = BatchPlanner.qualityFor(batch.qualityKey, w, h, sizeKb);

        boolean direct = it.path != null && new File(it.path).canRead();
        int attempts = 0;
        while (true) {
            // 2) input — a SAF descriptor is closed by FFmpeg when the session ends, so open a fresh one per attempt
            String in;
            if (direct) in = it.path;
            else {
                in = FFmpegKitConfig.getSafParameterForRead(this, Uri.parse(it.srcUri));
                if (in.endsWith(".unknown")) in = in.substring(0, in.length() - "unknown".length()) + it.ext;
            }
            // 3) output document
            Uri outUri = createOutput(it, BatchPlanner.mimeFor(it.ext), outName(it));
            if (outUri == null) { notSmaller(it, Batch.Item.FAILED, "Can't write to the destination folder"); return; }
            it.outUri = outUri.toString();
            if (!save()) {
                deleteOut(outUri);
                it.outUri = null;
                it.status = Batch.Item.FAILED;
                it.note = "Could not save queue before encoding";
                post("Queue could not be saved", BatchStore.lastError());
                return;
            }
            String out = FFmpegKitConfig.getSafParameterForWrite(this, outUri);
            List<String> args = Cmd.build(in, out, it.ext, durSec, q);
            if (BuildConfig.DEBUG) Log.d(TAG, "ffmpeg " + Cmd.join(args));

            final boolean[] auto = {false};
            final CountDownLatch done = new CountDownLatch(1);
            final FFmpegSession[] ses = {null};
            final long origKb = sizeKb;
            final Quality fq = q;
            FFmpegSession s = FFmpegKit.executeWithArgumentsAsync(args.toArray(new String[0]),
                    session -> { ses[0] = session; done.countDown(); },
                    log -> {},
                    st -> {
                        int pct = Math.max(0, Math.min(100, Policy.percent(st.getTime(), durSec)));
                        if (!auto[0] && Policy.shouldAutoCancel(st.getSize() / 1000, origKb, fq, Prefs.allowSizeIncrease())) {
                            auto[0] = true;
                            Log.i(TAG, "auto-cancel (already optimal)");
                            FFmpegKit.cancel(st.getSessionId());
                        }
                        it.progress = pct;
                        uiProgress(it);
                    });
            sessionId = s.getSessionId();
            done.await();
            sessionId = -1;
            FFmpegSession r = ses[0] != null ? ses[0] : s;
            ReturnCode rc = r.getReturnCode();

            if (ReturnCode.isSuccess(rc)) {
                long outBytes = querySize(outUri);
                if (outBytes <= 0) {
                    deleteOut(outUri);
                    it.outUri = null; it.outBytes = 0; it.outputReady = false;
                    it.status = Batch.Item.FAILED; it.note = "Output size could not be verified";
                    return;
                }
                if (Policy.finalTooBig(outBytes / 1000, sizeKb, q, Prefs.allowSizeIncrease())) {
                    deleteOut(outUri);
                    it.outUri = null; it.outBytes = 0; it.outputReady = false;
                    notSmaller(it, Batch.Item.OPTIMAL, "Already optimal"); return;
                }
                it.outBytes = outBytes;
                it.outputReady = true;
                if (!save()) {
                    deleteOut(outUri);
                    it.outUri = null; it.outBytes = 0; it.outputReady = false;
                    it.status = Batch.Item.FAILED;
                    it.note = "Could not save finished output";
                    post("Queue could not be saved", BatchStore.lastError());
                    return;
                }
                if (!publish(outUri)) {
                    it.progress = 100;
                    it.status = Batch.Item.FAILED;
                    it.note = "Could not publish output; retry publication";
                    return;
                }
                it.outputReady = false; it.progress = 100; it.status = Batch.Item.DONE;
                return;
            }
            deleteOut(outUri); it.outUri = null;
            if (ReturnCode.isCancel(rc)) {
                if (auto[0] && stopRequest == STOP_NONE) { notSmaller(it, Batch.Item.OPTIMAL, "Already optimal"); }
                return;     // paused / cancelled: loop() marks it
            }
            String log = r.getAllLogsAsString(5000); if (log == null) log = "";
            if (Policy.retriable(log, q, attempts, Build.VERSION.SDK_INT)) {
                attempts++;
                Policy.applyRetry(log, q, Build.VERSION.SDK_INT, rnd.nextInt(1000));
                q.J = false;            // output already goes through SAF/MediaStore
                it.progress = 0;
                continue;
            }
            if (BuildConfig.DEBUG) Log.w(TAG, "failed " + it.name + "\n" + (log.length() > 3000 ? log.substring(log.length() - 3000) : log));
            else Log.w(TAG, "item failed: " + Policy.classify(log));
            notSmaller(it, Batch.Item.FAILED, Policy.message(Policy.classify(log), it.ext).split("\n")[0]);
            return;
        }
    }

    /** Video that can't get smaller (or failed): full-clone mode copies the original so the folder stays complete. */
    private void notSmaller(Batch.Item it, int status, String note) throws Exception {
        if (batch.mode == Batch.MODE_TREE && batch.copyOthers) {
            copyItem(it, status, note + " · original copied");
        } else {
            it.status = status; it.note = note + (status == Batch.Item.OPTIMAL ? " · skipped" : ""); it.progress = 100;
        }
    }

    private String outName(Batch.Item it) {
        String n = it.name;
        if (!BatchPlanner.VIDEO_EXTS.contains(BatchPlanner.ext(n))) n = n + "." + it.ext;
        return n;
    }

    // ------------------------------------------------------------ copying (full clone)
    private void copyItem(Batch.Item it, int finalStatus, String note) throws Exception {
        if (batch.mode != Batch.MODE_TREE) { it.status = Batch.Item.SKIPPED; it.note = "Not a video"; return; }
        Uri out = createOutput(it, it.mime == null ? "application/octet-stream" : it.mime, it.name);
        if (out == null) { it.status = Batch.Item.FAILED; it.note = "Can't write to the destination folder"; return; }
        it.outUri = out.toString();
        if (!save()) {
            deleteOut(out);
            it.outUri = null;
            it.status = Batch.Item.FAILED;
            it.note = "Could not save queue before copying";
            post("Queue could not be saved", BatchStore.lastError());
            return;
        }
        ContentResolver cr = getContentResolver();
        long total = Math.max(1, it.sizeBytes), done = 0;
        boolean ok = false;
        try (InputStream in = cr.openInputStream(Uri.parse(it.srcUri)); OutputStream os = cr.openOutputStream(out, "wt")) {
            if (in == null || os == null) throw new java.io.IOException("stream");
            byte[] buf = new byte[256 * 1024]; int n;
            while ((n = in.read(buf)) > 0) {
                if (stopRequest != STOP_NONE) break;
                os.write(buf, 0, n); done += n;
                it.progress = (int) Math.min(100, done * 100 / total); uiProgress(it);
            }
            ok = stopRequest == STOP_NONE;
        } catch (Exception e) {
            if (BuildConfig.DEBUG) Log.w(TAG, "copy failed " + it.name, e);
            else Log.w(TAG, "copy failed: " + e.getClass().getSimpleName());
        }
        if (!ok) {
            deleteOut(out); it.outUri = null;
            if (stopRequest == STOP_NONE) { it.status = Batch.Item.FAILED; it.note = "Copy failed"; }
            return;   // paused/cancelled → loop() decides
        }
        it.outUri = out.toString(); it.outBytes = done; it.progress = 100;
        it.status = finalStatus; it.note = note;
    }

    // ------------------------------------------------------------ destinations
    private Uri createOutput(Batch.Item it, String mime, String name) {
        try {
            if (batch.mode == Batch.MODE_TREE) {
                Uri dir = ensureDir(it.relDir);
                if (dir == null) return null;
                return DocumentsContract.createDocument(getContentResolver(), dir, mime, name);
            }
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Fmt.relativeOutDir() + "/" + safeSeg(batch.title) + " (" + Brand.NAME + ")/");
            cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
            return getContentResolver().insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), cv);
        } catch (Exception e) { Log.w(TAG, "createOutput", e); return null; }
    }

    private static String safeSeg(String s) { return s.replaceAll("[\\\\/:*?\"<>|]", "_").trim(); }

    /** Root "<title> (Vidensa)" folder in the destination tree + mirrored sub-folders. */
    private Uri ensureDir(String rel) throws Exception {
        ContentResolver cr = getContentResolver();
        if (batch.destRootDoc == null) {
            Uri tree = Uri.parse(batch.destTree);
            Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            Set<String> names = childNames(tree, DocumentsContract.getTreeDocumentId(tree));
            Uri root = DocumentsContract.createDocument(cr, parent, DocumentsContract.Document.MIME_TYPE_DIR, BatchPlanner.rootFolderName(batch.title, names));
            if (root == null) return null;
            batch.destRootDoc = root.toString();
            save();
        }
        if (rel == null || rel.isEmpty()) return Uri.parse(batch.destRootDoc);
        Uri cached = dirCache.get(rel);
        if (cached != null) return cached;
        int slash = rel.lastIndexOf('/');
        Uri parent = ensureDir(slash < 0 ? "" : rel.substring(0, slash));
        String seg = slash < 0 ? rel : rel.substring(slash + 1);
        Uri existing = findChildDir(parent, seg);
        Uri d = existing != null ? existing : DocumentsContract.createDocument(cr, parent, DocumentsContract.Document.MIME_TYPE_DIR, seg);
        if (d != null) dirCache.put(rel, d);
        return d;
    }

    private Set<String> childNames(Uri tree, String docId) {
        Set<String> s = new HashSet<>();
        try (Cursor c = getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId),
                new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            while (c != null && c.moveToNext()) s.add(c.getString(0));
        } catch (Exception ignored) {}
        return s;
    }

    private Uri findChildDir(Uri parentDoc, String name) {
        try {
            Uri tree = Uri.parse(batch.destTree);
            String pid = DocumentsContract.getDocumentId(parentDoc);
            try (Cursor c = getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, pid),
                    new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
                while (c != null && c.moveToNext())
                    if (name.equals(c.getString(1)) && DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2)))
                        return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0));
            }
        } catch (Exception ignored) {}
        return null;
    }

    /** Publish an album item and confirm it is no longer pending before reporting success. */
    private boolean publish(Uri out) {
        if (batch.mode != Batch.MODE_ALBUM) return true;
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (getContentResolver().update(out, cv, null, null) > 0) return true;
            // Providers may report zero for an already-published row. Verify actual state rather than assuming failure.
            try (Cursor c = getContentResolver().query(out,
                    new String[]{MediaStore.MediaColumns.IS_PENDING}, null, null, null)) {
                return c != null && c.moveToFirst() && (c.isNull(0) || c.getInt(0) == 0);
            }
        } catch (Exception e) {
            if (BuildConfig.DEBUG) Log.w(TAG, "publish failed", e);
            else Log.w(TAG, "publish failed: " + e.getClass().getSimpleName());
            return false;
        }
    }

    private void deleteQuietly(Uri u) {
        try { if (!DocumentsContract.deleteDocument(getContentResolver(), u)) getContentResolver().delete(u, null, null); }
        catch (Exception e) { try { getContentResolver().delete(u, null, null); } catch (Exception ignored) {} }
    }

    private void deleteOut(Uri out) {
        try {
            if (batch.mode == Batch.MODE_TREE) DocumentsContract.deleteDocument(getContentResolver(), out);
            else getContentResolver().delete(out, null, null);
        } catch (Exception e) { Log.w(TAG, "delete partial", e); }
    }

    private long querySize(Uri u) {
        try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getLong(0);
        } catch (Exception ignored) {}
        try (android.os.ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(u, "r")) {
            if (pfd != null) return pfd.getStatSize();
        } catch (Exception ignored) {}
        return 0;
    }

    private static int parse(String s) { try { return s == null ? 0 : (int) Long.parseLong(s.trim()); } catch (Exception e) { return 0; } }

    // ------------------------------------------------------------ state, UI, notifications
    private boolean save() { return BatchStore.save(this, batch); }

    private void ui(int index, boolean force) {
        main.post(() -> { for (Listener l : listeners) { l.onItemChanged(index); l.onBatchChanged(); } });
        updateNotification(force);
    }

    private void uiProgress(Batch.Item it) {
        long now = System.currentTimeMillis();
        if (now - lastUi > 250) {
            lastUi = now;
            Integer idx = itemIndices.get(it);
            if (idx != null) main.post(() -> { for (Listener l : listeners) { l.onItemChanged(idx); l.onBatchChanged(); } });
        }
        updateNotification(false);
    }

    private void updateNotification(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastNotify < 1000) return;
        lastNotify = now;
        int[] c = batch.counts();
        int k = batch.runningIndex();
        String name = k >= 0 ? batch.items.get(k).name : "";
        String title = "Compressing " + batch.title + " · " + Math.min(batch.items.size(), c[Batch.DONE_ALL] + 1) + "/" + batch.items.size();
        try { getSystemService(NotificationManager.class).notify(FG_ID, notification(title, name, batch.overallPercent(), false)); } catch (Exception ignored) {}
    }

    private PendingIntent openQueue() {
        Intent i = new Intent(this, BatchActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 1, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private PendingIntent serviceAction(String action, int req) {
        return PendingIntent.getService(this, req, new Intent(this, BatchService.class).setAction(action), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification notification(String title, String text, int pct, boolean indeterminate) {
        Notification.Builder b = new Notification.Builder(this, Brand.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif).setContentTitle(L.t(title)).setContentText(L.t(text))
                .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(openQueue()).setColor(Brand.ACCENT)
                .setProgress(100, pct, indeterminate);
        if (!indeterminate) {
            b.addAction(new Notification.Action.Builder(null, L.t("Pause"), serviceAction(ACTION_PAUSE, 2)).build());
            b.addAction(new Notification.Action.Builder(null, L.t("Cancel"), serviceAction(ACTION_CANCEL, 3)).build());
        }
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    private void post(String title, String text) {
        Notification n = new Notification.Builder(this, Brand.CHANNEL_ID).setSmallIcon(R.drawable.ic_notif).setColor(Brand.ACCENT)
                .setContentTitle(L.t(title)).setContentText(L.t(text)).setAutoCancel(true).setContentIntent(openQueue()).build();
        try { getSystemService(NotificationManager.class).notify(1200, n); } catch (Exception ignored) {}
    }
}
