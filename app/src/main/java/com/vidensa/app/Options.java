package com.vidensa.app;

import java.util.ArrayList;
import java.util.List;

/** Mirror of Proton's option-list builder (ln2 case 1 + m12). W,H are rotation-corrected display dimensions. */
public final class Options {
    private Options() {}
    static final int[] PRESETS = {128, 160, 240, 360, 480, 512, 640, 720, 960, 1080, 1280, 1440, 2160};

    static int evenDown(int n) { return (n % 2 != 0) ? n - 1 : n; }

    public static List<Quality> build(int W, int H, long sizeKb) {
        boolean portrait = H > W;                 // m12.C()
        int S = portrait ? W : H;                 // value the presets are based on
        List<Quality> list = new ArrayList<>();

        Quality o = new Quality();
        if (W % 2 == 0 && H % 2 == 0) { o.z = null; o.A = null; }
        else {
            if (W % 2 != 0) o.z = W - 1;
            if (H % 2 != 0) o.A = H - 1;
        }
        o.title = "Original Resolution";
        o.desc = "(" + W + "x" + H + ") | Compress at original resolution";
        o.key = "Original Resolution";
        list.add(o);

        if (W > 400) {   // Proton tests the width, not the short side
            int t = S >= 1440 ? 1080 : S >= 1080 ? 720 : S >= 720 ? 640 : S;
            Quality r = new Quality();
            Integer val = (S == t) ? null : t;
            if (portrait) { r.z = val; r.A = null; r.desc = t + "x" + otherH(W, H, t) + " | Optimal quality & file size"; }
            else { r.z = null; r.A = val; r.desc = otherW(W, H, t) + "x" + t + " | Optimal quality & file size"; }
            r.title = "Recommended resolution (" + t + "p)";
            r.key = "Recommended";
            list.add(r);

            Quality m = scaled(W, H, portrait, S, 0.6);
            m.title = "Medium Resolution"; m.desc = m.desc + " | Medium quality & medium file size"; m.key = "Medium Resolution";
            list.add(m);
            Quality s = scaled(W, H, portrait, S, 0.4);
            s.title = "Small Resolution"; s.desc = s.desc + " | Low quality & small file size"; s.key = "Small Resolution";
            list.add(s);
        }

        Quality c = new Quality();
        c.title = "Custom Resolution"; c.desc = "Tap to choose custom resolution"; c.key = "Custom Resolution"; c.F = true;
        list.add(c);

        int t2 = S >= 720 ? 640 : S >= 512 ? 480 : S;
        list.add(target(portrait, t2, "Compress for WhatsApp | 16 MB", 128000, sizeKb < 16000, "File size is already smaller than 16 MB"));
        list.add(target(portrait, t2, "Compress for Gmail | 25 MB", 200000, sizeKb < 25000, "File size is already smaller than 25 MB"));
        list.add(target(portrait, t2, "Custom File Size", -1, false, null));

        for (int i = PRESETS.length - 1; i >= 0; i--) {
            int p = PRESETS[i];
            if (p >= S) continue;
            Quality q = new Quality();
            if (portrait) { q.z = p; q.desc = p + "x" + otherH(W, H, p); }
            else { q.A = p; q.desc = otherW(W, H, p) + "x" + p; }
            q.title = p + "p"; q.key = q.title;
            list.add(q);
        }
        return list;
    }

    private static Quality target(boolean portrait, int t, String title, long C, boolean disabled, String why) {
        Quality q = new Quality();
        if (portrait) q.z = t; else q.A = t;
        q.title = title; q.key = title; q.B = true; q.C = C;
        if (disabled) { q.H = true; q.I = why; }
        return q;
    }

    /** m12.y(f) */
    private static Quality scaled(int W, int H, boolean portrait, int S, double f) {
        int t = evenDown((int) (f * S));
        Quality q = new Quality();
        if (portrait) { q.z = t; q.desc = t + "x" + otherH(W, H, t); }
        else { q.A = t; q.desc = otherW(W, H, t) + "x" + t; }
        return q;
    }

    /** m12.v(d) = H*d/W */
    static int otherH(int W, int H, int d) { return (int) ((double) H * d / W); }
    /** m12.z(d) = W*d/H */
    static int otherW(int W, int H, int d) { return (int) ((double) W * d / H); }
}
