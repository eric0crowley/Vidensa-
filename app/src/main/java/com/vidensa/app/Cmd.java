package com.vidensa.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * FFmpeg argument builder — a line-by-line port of Proton 3.4.1 (dv.<init>, dv.b(), CompressionService.h(),
 * wr1.a(), wr1.b()). Verified against proton_sim.py by unit tests.
 */
public final class Cmd {
    private Cmd() {}

    /** wr1.b(): scale filter with even values, or null. */
    public static String scaleFilter(Integer z, Integer A) {
        if (z != null && A == null) return "scale=" + Options.evenDown(z) + ":-2";
        if (z == null && A != null) return "scale=-2:" + Options.evenDown(A);
        if (z != null) return "scale=" + Options.evenDown(z) + ":" + Options.evenDown(A);
        return null;
    }

    /** wr1.a(withCodec): audio arguments. */
    public static List<String> audio(Quality q, boolean withCodec) {
        List<String> a = new ArrayList<>();
        double vol = q.u == null ? 1.0 : q.u;
        if (q.G) { a.add("-an"); return a; }
        if (q.N) {
            a.add("-af"); a.add("aresample=async=1" + (vol != 1.0 ? ",volume=" + vol : ""));
            a.add("-ac"); a.add("2");
            if (withCodec) { a.add("-c:a"); a.add("aac"); }
            return a;
        }
        if (q.L) { a.add("-c:a"); a.add("copy"); return a; }
        if (vol != 1.0) {
            a.add("-filter:a"); a.add("volume=" + vol);
            if (withCodec) { a.add("-c:a"); a.add("aac"); }
            return a;
        }
        if (withCodec) { a.add("-c:a"); a.add("aac"); }
        return a;
    }

    /** CompressionService.h() target-size branch: {video kbps, audio kbps, total kbps} or null. */
    public static long[] targetBitrates(long targetKbits, long durationSec) {
        if (durationSec <= 0 || targetKbits <= 0) return null;
        long total = targetKbits / durationSec;
        if (total <= 0) return null;
        long audio = 128, video = total - 128;
        if (video <= 128) { video = (long) Math.floor(total * 0.6); audio = total - video; }
        return new long[]{Math.max(1, video), Math.max(1, audio), total};
    }

    private static List<String> videoFilter(Quality q) {
        String vf = scaleFilter(q.z, q.A);
        if (vf != null) return List.of("-filter:v", vf);
        if (q.O) return List.of("-filter:v", "scale=trunc(iw/2)*2:trunc(ih/2)*2");
        return Collections.emptyList();
    }

    /** Full compression command. ext = input container extension (VideoItem.ext). */
    public static List<String> build(String in, String out, String ext, long durationSec, Quality q) {
        List<String> a = new ArrayList<>();
        a.add("-y"); a.add("-i"); a.add(in);
        if (q.D) { a.add("-map_metadata"); a.add("0"); }
        List<String> vf = videoFilter(q);
        boolean mpegts = "mpeg".equals(ext) || "mpg".equals(ext);
        if ("webm".equals(ext)) {
            a.add("-c:v"); a.add("libvpx-vp9"); a.add("-crf"); a.add("27");
            a.addAll(vf);
            a.add("-b:v"); a.add("0"); a.add("-deadline"); a.add("realtime"); a.add("-cpu-used"); a.add("4");
            a.addAll(audio(q, false));
            a.add(out);
            return a;
        }
        long[] tb = q.B ? targetBitrates(q.C, durationSec) : null;
        if (tb != null) {
            a.add("-vcodec"); a.add("libx264"); a.add("-preset"); a.add("veryfast");
            a.add("-b:v"); a.add(tb[0] + "k"); a.add("-maxrate"); a.add(tb[2] + "k"); a.add("-bufsize"); a.add((tb[2] / 2) + "k");
            a.addAll(vf);
            a.addAll(audio(q, true));
            a.add("-b:a"); a.add(tb[1] + "k");
        } else {
            a.add("-vcodec"); a.add("libx264"); a.add("-crf"); a.add("27");
            a.addAll(vf);
            a.add("-preset"); a.add("veryfast");
            a.addAll(audio(q, true));
        }
        if (mpegts) { a.add("-f"); a.add("mpegts"); }
        a.add(out);
        return a;
    }

    /** Preview command (PreviewActivity): input-side seek, ultrafast, CRF 27 even for target-size options. */
    public static List<String> preview(String in, String out, String ext, double startSec, int durSec, Quality q) {
        List<String> a = new ArrayList<>();
        a.add("-ss"); a.add(String.valueOf(startSec)); a.add("-i"); a.add(in); a.add("-t"); a.add(String.valueOf(durSec));
        if (q.D) { a.add("-map_metadata"); a.add("0"); }
        if ("webm".equals(ext)) {
            a.add("-c:v"); a.add("libvpx-vp9"); a.add("-crf"); a.add("27");
            a.addAll(videoFilter(q));
            a.add("-b:v"); a.add("0"); a.add("-deadline"); a.add("realtime"); a.add("-cpu-used"); a.add("4");
            a.addAll(audio(q, false));
        } else {
            a.add("-vcodec"); a.add("libx264"); a.add("-preset"); a.add("ultrafast"); a.add("-crf"); a.add("27");
            a.addAll(videoFilter(q));
            a.addAll(audio(q, true));
        }
        a.add("-y"); a.add(out);
        return a;
    }

    public static String join(List<String> a) { return String.join(" ", a); }
}
