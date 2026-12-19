package com.vidensa.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Log;
import android.widget.Toast;
import com.arthenica.ffmpegkit.FFmpegKit;
import com.arthenica.ffmpegkit.FFmpegKitConfig;
import com.arthenica.ffmpegkit.FFmpegSession;
import com.arthenica.ffmpegkit.ReturnCode;
import com.arthenica.ffmpegkit.Statistics;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;

/** Port of Proton's CompressionService (foreground dataSync, single job, retry ladder, 97% auto-cancel). */
public class CompressionService extends Service {
    private static final String TAG = "VidensaService";
    public static final String KEY_VIDEO = "key_video", KEY_QUALITY = "key_quality";
    private static final int FG_ID = 1001;
    private static final String ACTION_RETRY_PUBLISH = "com.vidensa.app.compression.RETRY_PUBLISH";

    /** R */
    public static volatile boolean running;
    /** S / T statics */
    public static VideoItem sVideo; public static Quality sQuality;

    public interface Listener {
        void onProgress(int percent, String fileName);
        void onResult(Result r);
        void onFinished();
    }
    private static Listener listener;
    public static final List<Result> results = new ArrayList<>();
    public static volatile boolean finished;
    private static volatile long sessionId = -1;
    private static volatile long jobGeneration;
    private static CompressionService instance;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final LinkedBlockingQueue<Object[]> queue = new LinkedBlockingQueue<>();
    private final ExecutorService completionExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "vidensa-completion"); t.setDaemon(true); return t;
    });
    private PowerManager.WakeLock wakeLock;
    private int attempts;                 // P
    private volatile boolean autoCancelled; // L (service field)
    private boolean firstStats;
    private final Random rnd = new Random();

    public static void setListener(Listener l) {
        listener = l;
    }

    /** iu0.t(video, quality) */
    public static void start(Context c, VideoItem v, Quality q) {
        if (App.prefs().getString(Prefs.SINGLE_OUTPUT_URI, null) != null) {
            Toast.makeText(c, L.t("The previous output must be published first. The new job was not queued; start it again afterward."), Toast.LENGTH_LONG).show();
            retryPendingPublish(c);
            return;
        }
        sVideo = v; sQuality = q;
        App.prefs().edit().putString(Prefs.VIDEO, Prefs.encode(v)).putString(Prefs.QUALITY, Prefs.encode(q))
                .putInt(v.uri, 0).apply();
        synchronized (results) { results.clear(); }
        finished = false;
        Intent i = new Intent(c, CompressionService.class);
        i.putExtra(KEY_VIDEO, v); i.putExtra(KEY_QUALITY, q);
        i.setData(Uri.parse(v.uri));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        c.startForegroundService(i);
    }

    public static void retryPendingPublish(Context c) {
        c.startForegroundService(new Intent(c, CompressionService.class).setAction(ACTION_RETRY_PUBLISH));
    }

    /** Cancel this FFmpeg session, then force-stop only if it is still the active session after 3 s. */
    public static void cancelByUser() {
        final long cancelledSession = sessionId;
        final long cancelledGeneration = jobGeneration;
        if (cancelledSession >= 0) FFmpegKit.cancel(cancelledSession);
        CompressionService s = instance;
        if (s != null) s.main.postDelayed(() -> {
            // A queued/restarted job may have started during the grace period; never stop that newer work.
            if (instance == s && jobGeneration == cancelledGeneration && sessionId == cancelledSession) s.stop();
        }, 3000);
    }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        wakeLock = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "App:VidensaWakeLock");
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (running) return START_STICKY; // Ignore duplicate starts while an encode/publication is already active.
        running = true;
        VideoItem v = null; Quality q = null;
        if (intent != null) {
            v = (VideoItem) intent.getSerializableExtra(KEY_VIDEO);
            q = (Quality) intent.getSerializableExtra(KEY_QUALITY);
        }
        if (v == null) v = sVideo;
        if (q == null) q = sQuality;
        try { startForeground(FG_ID, runningNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); }
        catch (Exception e) { Log.w(TAG, "startForeground not allowed", e); running = false; stopSelf(); return START_NOT_STICKY; }
        if (v == null || q == null) {
            // Restarted by the system after a kill: restore from prefs (START_STICKY recovery)
            v = Prefs.decode(App.prefs().getString(Prefs.VIDEO, null));
            q = Prefs.decode(App.prefs().getString(Prefs.QUALITY, null));
            if (v == null || q == null) {
                discardIncompletePendingOutput();
                stop(); return START_NOT_STICKY;
            }
            boolean outputReady = App.prefs().getBoolean(Prefs.SINGLE_OUTPUT_READY, false)
                    && App.prefs().getString(Prefs.SINGLE_OUTPUT_URI, null) != null;
            if (!outputReady) {
                int n = App.prefs().getInt(v.uri, 0);
                if (n >= Policy.KILL_RETRY_LIMIT) {
                    discardIncompletePendingOutput();
                    stop(); return START_NOT_STICKY;
                }
                App.prefs().edit().putInt(v.uri, n + 1).apply();
                final int shown = n + 1;
                main.post(() -> Toast.makeText(this, "App killed. Retrying compression... (" + shown + ")", Toast.LENGTH_LONG).show());
            }
            sVideo = v; sQuality = q;
        }
        String pendingUri = App.prefs().getString(Prefs.SINGLE_OUTPUT_URI, null);
        if (pendingUri != null) {
            finished = false;
            if (App.prefs().getBoolean(Prefs.SINGLE_OUTPUT_READY, false)) {
                final VideoItem recoverVideo = v; final Quality recoverQuality = q; final String recoverUri = pendingUri;
                jobGeneration++;
                running = true; finished = false;
                try { wakeLock.acquire(3_540_000L); } catch (Exception ignored) {}
                completionExecutor.execute(() -> completePendingOutput(recoverVideo, recoverQuality, recoverUri));
                return START_STICKY;
            }
            // The service died before FFmpeg confirmed success: discard the incomplete pending row, then retry.
            try { getContentResolver().delete(Uri.parse(pendingUri), null, null); } catch (Exception ignored) {}
            clearPendingOutput(pendingUri);
        } else if (ACTION_RETRY_PUBLISH.equals(intent == null ? null : intent.getAction())) {
            stop(); return START_NOT_STICKY;
        }
        queue.clear();
        queue.add(new Object[]{v, q});
        try { wakeLock.acquire(3_540_000L); } catch (Exception ignored) {}
        attempts = 0;
        finished = false;
        completionExecutor.execute(this::next);
        return START_STICKY;
    }

    private Notification runningNotification() {
        Notification.Builder b = new Notification.Builder(this, Brand.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif).setContentTitle(L.t("Compressing")).setContentText(L.t("Compressor Running"))
                .setOngoing(true).setContentIntent(statsIntent());
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }

    private PendingIntent statsIntent() {
        Intent i = new Intent(this, StatsActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void notifyDone(String title, String text) {
        Notification n = new Notification.Builder(this, Brand.CHANNEL_ID).setSmallIcon(R.drawable.ic_notif)
                .setContentTitle(L.t(title)).setContentText(L.t(text)).setAutoCancel(true).setContentIntent(statsIntent()).build();
        try { getSystemService(NotificationManager.class).notify(2000 + rnd.nextInt(100000), n); } catch (Exception ignored) {}
    }

    /** h(): process the next queued job. */
    private void next() {
        Object[] job = queue.poll();
        if (job == null) return;
        jobGeneration++;
        final VideoItem v = (VideoItem) job[0];
        final Quality q = (Quality) job[1];
        running = true;
        autoCancelled = false;
        firstStats = false;
        q.v = Policy.stripEmoji(q.v, v.ext, rnd.nextInt(1_000_000));

        String in;
        if (v.path != null && !v.path.isEmpty() && new File(v.path).canRead()) in = v.path;
        else {
            in = FFmpegKitConfig.getSafParameterForRead(this, Uri.parse(v.uri));
            if (in.endsWith(".unknown")) in = in.replace("unknown", v.ext);
        }
        final String outPath = new File(Fmt.outDir(), q.v).getAbsolutePath();
        String out = outPath;
        String[] storeUri = {null};
        if (q.J && Build.VERSION.SDK_INT >= 30) {
            try {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, q.v);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, BatchPlanner.mimeFor(v.ext));
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Fmt.relativeOutDir());
                cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri u = getContentResolver().insert(MediaStore.Video.Media.getContentUri("external_primary"), cv);
                if (u != null) {
                    String value = u.toString();
                    if (App.prefs().edit().putString(Prefs.SINGLE_OUTPUT_URI, value)
                            .putBoolean(Prefs.SINGLE_OUTPUT_READY, false).commit()) {
                        storeUri[0] = value; out = FFmpegKitConfig.getSafParameterForWrite(this, u);
                    } else getContentResolver().delete(u, null, null);
                }
            } catch (Exception e) {
                if (BuildConfig.DEBUG) Log.w(TAG, "MediaStore insert failed", e);
                else Log.w(TAG, "MediaStore insert failed: " + e.getClass().getSimpleName());
            }
        }
        final List<String> args = Cmd.build(in, out, v.ext, v.durationSec, q);
        if (BuildConfig.DEBUG) Log.d(TAG, "ffmpeg " + Cmd.join(args));
        final long originalKb = v.sizeKb;

        FFmpegSession s = FFmpegKit.executeWithArgumentsAsync(args.toArray(new String[0]),
                session -> {
                    try { completionExecutor.execute(() -> onComplete(session, v, q, outPath, storeUri[0])); }
                    catch (RejectedExecutionException e) { Log.w(TAG, "completion skipped after service shutdown"); }
                },
                log -> {},
                (Statistics st) -> {
                    int pct = Policy.percent(st.getTime(), v.durationSec);
                    if (!firstStats) firstStats = true;
                    long outKb = st.getSize() / 1000;
                    if (!autoCancelled && Policy.shouldAutoCancel(outKb, originalKb, q, Prefs.allowSizeIncrease())) {
                        autoCancelled = true;
                        Log.i(TAG, "Auto-cancel: output already optimal at " + pct + "% progress");
                        FFmpegKit.cancel(st.getSessionId());
                    }
                    final int p = Math.max(0, Math.min(100, pct));
                    main.post(() -> { Listener l = listener; if (l != null) l.onProgress(p, q.v); });
                });
        sessionId = s.getSessionId();
    }

    private void onComplete(FFmpegSession session, VideoItem v, Quality q, String outPath, String storeUri) {
        if (sessionId == session.getSessionId()) sessionId = -1;
        ReturnCode rc = session.getReturnCode();
        if (ReturnCode.isSuccess(rc)) {
            attempts = 0;
            String path = storeUri == null ? outPath : resolvePath(storeUri);
            long outBytes = storeUri == null ? new File(outPath).length() : querySize(storeUri);
            if (outBytes <= 0) {
                Log.w(TAG, "Output could not be verified");
                deletePartial(q, outPath, storeUri);
                clearPendingOutput(storeUri);
                App.prefs().edit().putBoolean(Prefs.EVER_FAILED, true).apply();
                Result failed = Result.of(Result.Type.FAILED, v, q);
                failed.error = "The compressed file could not be verified. Check the output folder before trying again.";
                deliver(failed); notifyDone("Compression Failed", v.name); finish(); return;
            }
            if (Policy.finalTooBig(outBytes / 1000, v.sizeKb, q, Prefs.allowSizeIncrease())) {
                // Safety net: the live 97% check can miss the last chunk on very short videos.
                Log.i(TAG, "Final output not smaller than original -> keep original");
                deletePartial(q, path, storeUri);
                deliver(Result.of(Result.Type.OPTIMAL, v, q));
                finish();
                return;
            }
            if (storeUri != null) {
                if (!App.prefs().edit().putBoolean(Prefs.SINGLE_OUTPUT_READY, true).commit()) {
                    deletePartial(q, path, storeUri); clearPendingOutput(storeUri);
                    App.prefs().edit().putBoolean(Prefs.EVER_FAILED, true).apply();
                    Result failed = Result.of(Result.Type.FAILED, v, q);
                    failed.error = "Could not safely record the finished output; compression was not reported as successful.";
                    deliver(failed); notifyDone("Compression Failed", v.name); finish(); return;
                }
                if (!publishSingle(storeUri)) {
                    App.prefs().edit().putBoolean(Prefs.EVER_FAILED, true).apply();
                    Result failed = Result.of(Result.Type.FAILED, v, q);
                    failed.error = "The compressed file was created but could not be published to the gallery. Tap to retry publication.";
                    failed.outUri = storeUri;
                    deliver(failed); notifyDone("Compression Failed", v.name); finish(); return;
                }
                clearPendingOutput(storeUri);
            }
            completeSuccess(v, q, path, storeUri, outBytes);
            return;
        }
        if (ReturnCode.isCancel(rc)) {
            deletePartial(q, outPath, storeUri);
            if (autoCancelled) { deliver(Result.of(Result.Type.OPTIMAL, v, q)); finish(); }
            else { App.prefs().edit().remove(Prefs.VIDEO).remove(Prefs.QUALITY).apply(); finished = false; stop(); }
            return;
        }
        String log = session.getAllLogsAsString(5000);
        if (log == null) log = "";
        if (Policy.retriable(log, q, attempts, Build.VERSION.SDK_INT)) {
            Log.i(TAG, "Retrying: " + attempts);
            attempts++;
            deletePartial(q, outPath, storeUri);
            Policy.applyRetry(log, q, Build.VERSION.SDK_INT, rnd.nextInt(1000));
            queue.add(new Object[]{v, q});
            next();
            return;
        }
        if (BuildConfig.DEBUG) Log.w(TAG, "Compression Failed\n" + tail(log));
        else Log.w(TAG, "Compression failed: " + Policy.classify(log));
        App.prefs().edit().putBoolean(Prefs.EVER_FAILED, true).apply();
        deletePartial(q, outPath, storeUri);
        Result r = Result.of(Result.Type.FAILED, v, q);
        r.error = Policy.message(Policy.classify(log), v.ext);
        notifyDone("Compression Failed", v.name);
        deliver(r);
        finish();
    }

    private void completePendingOutput(VideoItem v, Quality q, String outputUri) {
        long bytes = querySize(outputUri);
        if (bytes <= 0) {
            deliverPendingFailure(v, q, outputUri, "The finished output could not be verified yet. Tap to retry.");
            return;
        }
        if (Policy.finalTooBig(bytes / 1000, v.sizeKb, q, Prefs.allowSizeIncrease())) {
            try { getContentResolver().delete(Uri.parse(outputUri), null, null); } catch (Exception ignored) {}
            clearPendingOutput(outputUri);
            deliver(Result.of(Result.Type.OPTIMAL, v, q));
            finish();
            return;
        }
        if (!publishSingle(outputUri)) {
            deliverPendingFailure(v, q, outputUri, "The compressed file could not be published to the gallery. Tap to retry.");
            return;
        }
        String path = resolvePath(outputUri);
        clearPendingOutput(outputUri);
        completeSuccess(v, q, path, outputUri, bytes);
    }

    private void deliverPendingFailure(VideoItem v, Quality q, String outputUri, String message) {
        App.prefs().edit().putBoolean(Prefs.EVER_FAILED, true).apply();
        Result failed = Result.of(Result.Type.FAILED, v, q);
        failed.error = message; failed.outUri = outputUri;
        deliver(failed); notifyDone("Compression Failed", v.name); finish();
    }

    private void completeSuccess(VideoItem v, Quality q, String path, String uri, long bytes) {
        Result r = Result.of(Result.Type.SUCCESS, v, q);
        r.outPath = path; r.outUri = uri; r.outKb = bytes / 1000;
        int[] wh = dims(path, uri);
        r.outW = wh[0]; r.outH = wh[1];
        if (path != null) MediaScannerConnection.scanFile(this, new String[]{path}, new String[]{"video/*"}, null);
        notifyDone("Compression Successful", v.name);
        if (v.sizeKb > 0) {
            double saving = 100.0 - (r.outKb * 100.0 / v.sizeKb);
            if (saving > 70) App.prefs().edit().putInt(Prefs.EXCELLENT_COUNT, App.prefs().getInt(Prefs.EXCELLENT_COUNT, 0) + 1).apply();
            else App.prefs().edit().putBoolean(Prefs.EVER_FAILED, true).apply();
        }
        deliver(r); finish();
    }

    private void discardIncompletePendingOutput() {
        if (App.prefs().getBoolean(Prefs.SINGLE_OUTPUT_READY, false)) return;
        String uri = App.prefs().getString(Prefs.SINGLE_OUTPUT_URI, null);
        if (uri == null) return;
        try { getContentResolver().delete(Uri.parse(uri), null, null); } catch (Exception ignored) {}
        clearPendingOutput(uri);
    }

    private void clearPendingOutput(String uri) {
        if (uri == null) return;
        if (uri.equals(App.prefs().getString(Prefs.SINGLE_OUTPUT_URI, null))) {
            App.prefs().edit().remove(Prefs.SINGLE_OUTPUT_URI).remove(Prefs.SINGLE_OUTPUT_READY).commit();
        }
    }

    private static String tail(String s) { return s.length() > 4000 ? s.substring(s.length() - 4000) : s; }

    private String resolvePath(String uri) {
        try (Cursor c = getContentResolver().query(Uri.parse(uri), new String[]{MediaStore.MediaColumns.DATA}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) {
                String path = c.getString(0);
                if (path != null && !path.isEmpty()) return path;
            }
        } catch (Exception ignored) {}
        return null; // Scoped storage may intentionally expose no filesystem path; retain/use the content URI.
    }

    private long querySize(String uri) {
        Uri u = Uri.parse(uri);
        try (Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) {
                long size = c.getLong(0);
                if (size > 0) return size;
            }
        } catch (Exception ignored) {}
        try (android.os.ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(u, "r")) {
            if (pfd != null && pfd.getStatSize() > 0) return pfd.getStatSize();
        } catch (Exception ignored) {}
        return 0;
    }

    private boolean publishSingle(String value) {
        Uri uri = Uri.parse(value);
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (getContentResolver().update(uri, cv, null, null) > 0) return true;
            try (Cursor c = getContentResolver().query(uri,
                    new String[]{MediaStore.MediaColumns.IS_PENDING}, null, null, null)) {
                return c != null && c.moveToFirst() && (c.isNull(0) || c.getInt(0) == 0);
            }
        } catch (Exception e) {
            if (BuildConfig.DEBUG) Log.w(TAG, "publish failed", e);
            else Log.w(TAG, "publish failed: " + e.getClass().getSimpleName());
            return false;
        }
    }

    /** j(): delete incomplete output. Never touches the original. */
    private void deletePartial(Quality q, String outPath, String storeUri) {
        try {
            if (q.J && storeUri != null && Build.VERSION.SDK_INT >= 30) {
                getContentResolver().delete(Uri.parse(storeUri), null, null);
                clearPendingOutput(storeUri);
            } else //noinspection ResultOfMethodCallIgnored
                new File(outPath).delete();
        } catch (Exception e) {
            if (BuildConfig.DEBUG) Log.w(TAG, "incomplete_file_delete_failed", e);
            else Log.w(TAG, "incomplete output cleanup failed: " + e.getClass().getSimpleName());
        }
    }

    private int[] dims(String path, String uri) {
        MediaMetadataRetriever m = new MediaMetadataRetriever();
        try {
            if (path != null && new File(path).canRead()) m.setDataSource(path);
            else if (uri != null) m.setDataSource(this, Uri.parse(uri));
            else return new int[]{-1, -1};
            int w = Integer.parseInt(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h = Integer.parseInt(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            String rot = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if ("90".equals(rot) || "270".equals(rot)) return new int[]{h, w};
            return new int[]{w, h};
        } catch (Exception e) { return new int[]{-1, -1}; }
        finally { try { m.release(); } catch (Exception ignored) {} }
    }

    private void deliver(Result r) {
        synchronized (results) { results.add(r); }
        main.post(() -> { Listener l = listener; if (l != null) l.onResult(r); });
    }

    private void finish() {
        if (!queue.isEmpty()) { next(); return; }
        finished = true;
        App.reloadVideos = true;
        if (App.prefs().getString(Prefs.SINGLE_OUTPUT_URI, null) == null)
            App.prefs().edit().remove(Prefs.VIDEO).remove(Prefs.QUALITY).apply();
        main.post(() -> {
            try { Listener l = listener; if (l != null) l.onFinished(); }
            finally { stop(); }
        });
    }

    /** l() */
    private void stop() {
        if (Looper.myLooper() != Looper.getMainLooper()) { main.post(this::stop); return; }
        running = false;
        sessionId = -1;
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Exception ignored) {}
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public void onTimeout(int startId, int fgsType) {
        long id = sessionId; if (id >= 0) FFmpegKit.cancel(id);
        stop();
    }

    @Override public void onDestroy() {
        running = false;
        completionExecutor.shutdown(); // finish queued completion bookkeeping without blocking the main thread
        if (instance == this) instance = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
