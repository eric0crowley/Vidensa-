package com.vidensa.app;

import static org.junit.Assert.*;

import org.junit.Test;

/** Service decisions vs Proton smali (sv.smali / CompressionService.a,c,e,g,i). */
public class PolicyTest {
    static Quality q() { Quality q = new Quality(); q.v = "a.mp4"; return q; }

    @Test public void classifyFirstMatchWins() {
        assertEquals(Policy.Err.FILE_NOT_FOUND, Policy.classify("x: No such file or directory ... No space left on device"));
        assertEquals(Policy.Err.NO_SPACE, Policy.classify("No space left on device"));
        assertEquals(Policy.Err.INCORRECT_PARAMS, Policy.classify("Error while opening encoder - maybe incorrect parameters such as bit_rate, rate, width or height"));
        assertEquals(Policy.Err.INVALID_FILE, Policy.classify("Invalid data found when processing input"));
        assertEquals(Policy.Err.UNABLE_TO_READ, Policy.classify("Bad file descriptor"));
        assertEquals(Policy.Err.UNKNOWN, Policy.classify("something else"));
    }

    @Test public void retryLadder() {
        Quality q = q();
        String odd = "[libx264] width not divisible by 2 (1279x720)";
        assertTrue(Policy.retriable(odd, q, 0, 34));
        assertEquals("odd_dimension_retry", Policy.applyRetry(odd, q, 34, 5));
        assertTrue(q.O);
        assertFalse("same failure twice is not retried", Policy.retriable(odd, q, 1, 34));

        Quality d = q();
        String rem = "Rematrix is needed between 5.1 and stereo";
        assertTrue(Policy.retriable(rem, d, 0, 34));
        assertEquals("audio_channel_downmix_retry", Policy.applyRetry(rem, d, 34, 5));
        assertTrue(d.N);
        assertTrue(Cmd.join(Cmd.audio(d, true)).startsWith("-af aresample=async=1 -ac 2 -c:a aac"));

        Quality p = q();
        String perm = "Error opening output /x.mp4: Permission denied";
        assertFalse("API 29 has no MediaStore retry", Policy.retriable(perm, p, 0, 29));
        assertTrue(Policy.retriable(perm, p, 0, 30));
        assertEquals("output_permission_uri_retry", Policy.applyRetry(perm, p, 30, 5));
        assertTrue(p.J);

        assertFalse("budget Q=2", Policy.retriable(odd, q(), 2, 34));
        assertFalse("unknown errors are not retried offline", Policy.retriable("Invalid data found when processing input", q(), 0, 34));

        Quality fe = q();
        String both = "File exists ... not divisible by 2";
        Policy.applyRetry(both, fe, 34, 42);
        assertEquals("(42) a.mp4", fe.v);   // File exists branch wins (first match), O not set
        assertFalse(fe.O);
    }

    @Test public void autoCancelGate() {
        Quality q = q();
        assertFalse(Policy.shouldAutoCancel(9600, 10000, q, false));
        assertTrue(Policy.shouldAutoCancel(9700, 10000, q, false));
        assertFalse("setting disables it", Policy.shouldAutoCancel(20000, 10000, q, true));
        Quality wa = q(); wa.B = true; wa.C = 128000;          // 16 MB target
        assertFalse("original smaller than target → never cancel", Policy.shouldAutoCancel(15000, 15000, wa, false));
        assertTrue(Policy.shouldAutoCancel(55600, 57300, wa, false));
    }

    @Test public void finalSafetyNet() {
        assertTrue(Policy.finalTooBig(10001, 10000, q(), false));
        assertFalse(Policy.finalTooBig(9999, 10000, q(), false));
        assertFalse(Policy.finalTooBig(20000, 10000, q(), true));
        Quality wa = q(); wa.B = true; wa.C = 128000;
        assertFalse(Policy.finalTooBig(15500, 15000, wa, false));
    }

    @Test public void percentAndNames() {
        assertEquals(50, Policy.percent(7500, 15));
        assertEquals(0, Policy.percent(7500, 0));
        assertEquals("clip.mp4", Policy.defaultName("clip.mp4", "mp4", n -> false));
        assertEquals("(2) clip.mp4", Policy.defaultName("clip.mp4", "mp4", n -> n.equals("clip.mp4") || n.equals("(1) clip.mp4")));
        assertEquals("a-b.mov.mp4", Policy.defaultName("a:b.mov", "mp4", n -> false));
        assertEquals("abc.mp4", Policy.stripEmoji("ab\uD83D\uDE00c.mp4", "mp4", 1));
        assertEquals("(7) Vidensa Compressed Video.mp4", Policy.stripEmoji("\uD83D\uDE00", "mp4", 7));
        assertNotNull(Policy.validateName("a/b"));
        assertNull(Policy.validateName("holiday 2024"));
        assertEquals("x", Policy.stripKnownExt("x.MP4"));
    }
}
