package com.vidensa.app;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import org.junit.Test;

public class BatchPlannerTest {
    @Test public void detectsVideosByExtension() {
        assertTrue(BatchPlanner.isVideo("Trip.MP4", null));
        assertTrue(BatchPlanner.isVideo("a.mkv", "application/octet-stream"));
        assertFalse(BatchPlanner.isVideo("photo.jpg", "image/jpeg"));
        assertTrue(BatchPlanner.isVideo("noext", "video/mp4"));
        assertFalse(BatchPlanner.isVideo("song.mp3", "audio/mpeg"));
        assertEquals("mov", BatchPlanner.outExt("x.MOV"));
        assertEquals("mp4", BatchPlanner.outExt("weird.flv"));
        assertEquals("video/webm", BatchPlanner.mimeFor("webm"));
    }

    @Test public void rootFolderIsUnique() {
        assertEquals("Trip (Vidensa)", BatchPlanner.rootFolderName("Trip", new HashSet<>()));
        assertEquals("Trip (Vidensa 2)", BatchPlanner.rootFolderName("Trip", new HashSet<>(Arrays.asList("Trip (Vidensa)"))));
        assertEquals("Trip (Vidensa 3)", BatchPlanner.rootFolderName("Trip", new HashSet<>(Arrays.asList("Trip (Vidensa)", "Trip (Vidensa 2)"))));
        assertEquals("a (1).mp4", BatchPlanner.uniqueName("a.mp4", new HashSet<>(Arrays.asList("a.mp4"))));
    }

    @Test public void skipsHiddenAndOwnOutputs() {
        assertTrue(BatchPlanner.skipEntry(".nomedia", false));
        assertTrue(BatchPlanner.skipEntry("Trip (Vidensa)", true));
        assertFalse(BatchPlanner.skipEntry("Trip (Vidensa)", false));
        assertFalse(BatchPlanner.skipEntry("Day 1", true));
    }

    /** Folder mode must use exactly the single-video option for the same key (same engine settings). */
    @Test public void qualityMatchesSingleVideoOption() {
        for (String key : BatchPlanner.KEYS) {
            Quality q = BatchPlanner.qualityFor(key, 1920, 1080, 347000);
            Quality ref = null;
            for (Quality o : Options.build(1920, 1080, 347000)) if (key.equals(o.key)) ref = o;
            assertNotNull(key, ref);
            assertEquals(key, ref.z, q.z);
            assertEquals(key, ref.A, q.A);
            assertFalse(q.B);
            assertEquals("folder", q.w);
            List<String> a = Cmd.build("in.mp4", "out.mp4", "mp4", 60, q), b = Cmd.build("in.mp4", "out.mp4", "mp4", 60, ref.copy());
            // only metadata copy may differ (folder mode never copies metadata)
            a.removeAll(Arrays.asList("-map_metadata", "0")); b.removeAll(Arrays.asList("-map_metadata", "0"));
            assertEquals(key, b, a);
        }
        // Recommended on 1080p → 720p
        assertEquals(Integer.valueOf(720), BatchPlanner.qualityFor("Recommended", 1920, 1080, 1000).A);
        // tiny video has no Recommended → falls back to Original
        assertEquals("Original Resolution", BatchPlanner.qualityFor("Small Resolution", 320, 240, 500).key);
    }

    @Test public void batchProgressAndSavings() {
        Batch b = new Batch();
        Batch.Item v = new Batch.Item(); v.isVideo = true; v.sizeBytes = 100; v.status = Batch.Item.DONE; v.outBytes = 40;
        Batch.Item w = new Batch.Item(); w.isVideo = true; w.sizeBytes = 100; w.status = Batch.Item.RUNNING; w.progress = 50;
        Batch.Item f = new Batch.Item(); f.sizeBytes = 200;
        b.items.addAll(Arrays.asList(v, w, f));
        assertEquals(38, b.overallPercent());           // (100 + 50) / 400
        assertEquals(60, b.saved()[0]);
        assertEquals(1, b.runningIndex());
        assertEquals(2, b.nextWaiting());
        assertFalse(b.isFinished());
        int[] c = b.counts();
        assertEquals(1, c[Batch.N_COMPRESSED]); assertEquals(1, c[Batch.N_RUNNING]); assertEquals(1, c[Batch.N_WAITING]);
    }

    @Test public void crashAfterEncodePreservesOutputForPublicationRetry() {
        Batch b = new Batch();
        Batch.Item i = new Batch.Item();
        i.status = Batch.Item.RUNNING; i.progress = 100; i.outUri = "content://media/verified";
        i.outBytes = 4096; i.outputReady = true;
        b.items.add(i);

        assertTrue(b.resetInterrupted().isEmpty());
        assertEquals(Batch.Item.WAITING, i.status);
        assertEquals("content://media/verified", i.outUri);
        assertEquals(4096, i.outBytes);
        assertTrue(i.outputReady);

        i.status = Batch.Item.FAILED; i.note = "publish failed";
        assertEquals(1, b.retry(false));
        assertEquals(Batch.Item.WAITING, i.status);
        assertEquals("content://media/verified", i.outUri);
        assertTrue(i.outputReady);
        assertEquals(100, i.progress);
    }

    @Test public void crashRecoveryAndRetry() {
        Batch b = new Batch();
        Batch.Item a = new Batch.Item(); a.status = Batch.Item.RUNNING; a.progress = 70; a.outUri = "content://x/partial";
        Batch.Item f = new Batch.Item(); f.status = Batch.Item.FAILED; f.note = "boom";
        Batch.Item k = new Batch.Item(); k.status = Batch.Item.SKIPPED;
        Batch.Item d = new Batch.Item(); d.status = Batch.Item.DONE; d.outUri = "content://x/done";
        b.items.addAll(Arrays.asList(a, f, k, d));
        assertEquals(Arrays.asList("content://x/partial"), b.resetInterrupted());
        assertEquals(Batch.Item.WAITING, a.status); assertEquals(0, a.progress); assertNull(a.outUri);
        assertEquals("content://x/done", d.outUri);            // finished outputs are never touched
        b.cancelled = true;
        assertEquals(1, b.retry(false));
        assertEquals(Batch.Item.WAITING, f.status); assertNull(f.note); assertFalse(b.cancelled);
        assertEquals(Batch.Item.SKIPPED, k.status);
        assertEquals(1, b.retry(true));
        assertEquals(Batch.Item.WAITING, k.status);
        assertEquals(0, b.retry(true));
    }
}
