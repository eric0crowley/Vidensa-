package com.vidensa.app;

import static org.junit.Assert.*;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;

/**
 * Golden tests: every command Vidensa builds must equal, token for token, the command Proton 3.4.1 builds
 * (reference = proton_sim.py, itself reconstructed from Proton's bytecode). Fixtures: tools/gen_fixtures.py.
 */
public class ProtonParityTest {
    static String key(String simLabel) {
        switch (simLabel) {
            case "WhatsApp 16 MB": return "Compress for WhatsApp | 16 MB";
            case "Gmail 25 MB": return "Compress for Gmail | 25 MB";
            default: return simLabel;
        }
    }

    @Test public void commandsMatchProtonReference() throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(
                getClass().getClassLoader().getResourceAsStream("proton_fixtures.tsv"), StandardCharsets.UTF_8));
        String line; int n = 0, bad = 0; StringBuilder first = new StringBuilder();
        while ((line = r.readLine()) != null) {
            if (line.isEmpty()) continue;
            String[] f = line.split("\t");
            int w = Integer.parseInt(f[0]), h = Integer.parseInt(f[1]);
            long kb = Long.parseLong(f[2]), dur = Long.parseLong(f[3]);
            String ext = f[4], k = key(f[5]); int fl = Integer.parseInt(f[6]);
            Quality q = null;
            for (Quality o : Options.build(w, h, kb)) if (k.equals(o.key)) { q = o.copy(); break; }
            assertNotNull("option missing: " + line, q);
            if ("Custom File Size".equals(k)) q.C = 20 * 8000;
            switch (fl) {
                case 1: q.D = true; break;
                case 2: q.G = true; break;
                case 3: q.u = 1.5; break;
                case 4: q.u = 0.37; break;
                case 5: q.O = true; break;
                default: break;
            }
            String got = Cmd.join(Cmd.build("IN", "OUT", ext, dur, q));
            n++;
            if (!got.equals(f[7])) { bad++; if (first.length() < 2000) first.append("\nEXP ").append(f[7]).append("\nGOT ").append(got).append("\n  @ ").append(line, 0, Math.min(80, line.length())); }
        }
        assertTrue("no fixtures", n > 20000);
        assertEquals("mismatches out of " + n + ":" + first, 0, bad);
    }

    @Test public void optionOrderMatchesProton() {
        // Proton order for 1280x720 / 57.3 MB (the user's real test file)
        List<String> keys = new ArrayList<>();
        for (Quality q : Options.build(1280, 720, 57300)) keys.add(q.title);
        assertEquals(Arrays.asList("Original Resolution", "Recommended resolution (640p)", "Medium Resolution", "Small Resolution",
                "Custom Resolution", "Compress for WhatsApp | 16 MB", "Compress for Gmail | 25 MB", "Custom File Size",
                "640p", "512p", "480p", "360p", "240p", "160p", "128p"), keys);
        Quality orig = Options.build(1280, 720, 57300).get(0);
        assertNull(orig.z); assertNull(orig.A);          // default option = Original, no scaling
        assertEquals("(1280x720) | Compress at original resolution", orig.desc);
    }

    @Test public void disabledTargetsBelowLimit() {
        List<Quality> l = Options.build(1920, 1080, 15000);
        Quality wa = null, gm = null;
        for (Quality q : l) { if (q.title.contains("WhatsApp")) wa = q; if (q.title.contains("Gmail")) gm = q; }
        assertTrue(wa.H); assertTrue(gm.H);
        assertEquals("File size is already smaller than 16 MB", wa.I);
        assertFalse(Options.build(1920, 1080, 30000).get(5).H);
    }

    @Test public void targetBitrateMath() {
        assertArrayEquals(new long[]{1601, 128, 1729}, Cmd.targetBitrates(128000, 74));
        assertArrayEquals(new long[]{120, 80, 200}, Cmd.targetBitrates(200, 1)); // T-128 <= 128 branch
        assertNull(Cmd.targetBitrates(128000, 0));
        assertNull(Cmd.targetBitrates(10, 600));
    }

    @Test public void sizeFormatMatchesProton() {
        assertEquals("57MB", Fmt.size(false, 57_300_000));
        assertEquals("57 MB", Fmt.size(true, 57_300_000));
        assertEquals("850KB", Fmt.size(false, 850_000));
        assertEquals("2GB", Fmt.size(false, 2_000_000_000L));
        assertEquals("0KB", Fmt.size(false, 0));
    }
}
