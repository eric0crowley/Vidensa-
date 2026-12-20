package com.vidensa.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ContentResolver;
import android.content.Intent;
import android.net.Uri;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/** Regression tests for sharing URI-backed compression results. */
@RunWith(RobolectricTestRunner.class)
public class StatsActivityTest {
    @Test public void shareIntentIncludesUriAndReadGrant() {
        ContentResolver resolver = ApplicationProvider.getApplicationContext().getContentResolver();
        Uri output = Uri.parse("content://com.vidensa.app.test/videos/42");

        Intent intent = StatsActivity.buildShareIntent(resolver, output);

        assertEquals(Intent.ACTION_SEND, intent.getAction());
        assertEquals("video/*", intent.getType());
        assertEquals(output, intent.getParcelableExtra(Intent.EXTRA_STREAM));
        assertNotNull(intent.getClipData());
        assertEquals(output, intent.getClipData().getItemAt(0).getUri());
        assertTrue((intent.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
    }
}
