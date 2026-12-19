import com.lumi.compress.*;
import java.io.*;
import java.util.*;

/**
 * Real, non-mocked encode test. Uses Lumi's own Options/Cmd/Policy classes to build the exact argument list,
 * runs a real ffmpeg (libx264 / libvpx-vp9), parses its -progress output like FFmpegKit Statistics,
 * and applies the same 97% auto-cancel rule live. Usage: RealEncode <ffmpeg> <input> <ext> <outdir> <option-key|all> [targetMB]
 */
public class RealEncode {
    public static void main(String[] a) throws Exception {
        String ff = a[0], in = a[1], ext = a[2], outDir = a[3], which = a[4];
        int[] info = probe(ff, in);
        int W = info[0], H = info[1]; long durSec = info[2] / 1000; long inBytes = new File(in).length();
        long inKb = inBytes / 1000;
        System.out.printf(Locale.US, "INPUT %s %dx%d %ds %d KB%n", new File(in).getName(), W, H, durSec, inKb);
        for (Quality q : Options.build(W, H, inKb)) {
            if (!which.equals("all") && !which.equals(q.key)) continue;
            if (q.F) continue;
            if (q.H) { System.out.println("SKIP(disabled) " + q.key + " : " + q.I); continue; }
            if (q.B && q.C == -1) {
                int mb = a.length > 5 ? Integer.parseInt(a[5]) : 5;
                // same validation as the Custom File Size sheet
                if ((long) mb * 1000 > inKb) { System.out.printf("%-34s BLOCKED by sheet: \"File size must be less than %d MB\"%n", q.key, inKb / 1000); continue; }
                if (Cmd.targetBitrates(mb * 8000L, durSec) == null) { System.out.printf("%-34s BLOCKED by sheet: target too small%n", q.key); continue; }
                q.C = mb * 8000L;
            }
            int attempts = 0;
            while (true) {
            String safe = q.key.replaceAll("[^A-Za-z0-9]+", "_");
            File out = new File(outDir, safe + "." + ext);
            q.v = out.getName();
            List<String> args = new ArrayList<>(Cmd.build(in, out.getAbsolutePath(), ext, durSec, q));
            List<String> cmd = new ArrayList<>(); cmd.add(ff); cmd.add("-hide_banner"); cmd.add("-nostats"); cmd.add("-progress"); cmd.add("pipe:1");
            cmd.addAll(args);
            long t0 = System.currentTimeMillis();
            Process p = new ProcessBuilder(cmd).redirectError(new File(outDir, safe + ".log")).start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line; long size = 0; double timeMs = 0; boolean cancelled = false;
            while (true) {
                try { line = r.readLine(); } catch (IOException closed) { break; }
                if (line == null) break;
                if (line.startsWith("total_size=")) try { size = Long.parseLong(line.substring(11)); } catch (Exception ignored) {}
                if (line.startsWith("out_time_us=")) try { timeMs = Long.parseLong(line.substring(12)) / 1000.0; } catch (Exception ignored) {}
                if (line.startsWith("progress=") && !cancelled && Policy.shouldAutoCancel(size / 1000, inKb, q, false)) {
                    cancelled = true; p.destroy();   // same as FFmpegKit.cancel → SIGINT/terminate
                }
            }
            int rc = p.waitFor();
            long secs = (System.currentTimeMillis() - t0) / 1000;
            if (cancelled) { out.delete(); System.out.printf(Locale.US, "%-34s ALREADY_OPTIMAL (auto-cancel at %d%%, output had reached %d KB of %d KB) -> original kept%n", q.key, Policy.percent(timeMs, durSec), size / 1000, inKb); break; }
            if (rc != 0) {
                String log = read(new File(outDir, safe + ".log"));
                if (Policy.retriable(log, q, attempts, 34)) {
                    attempts++;
                    String ev = Policy.applyRetry(log, q, 34, 7);
                    System.out.printf("%-34s attempt %d failed -> retry (%s)%n", q.key, attempts, ev);
                    out.delete();
                    continue;
                }
                System.out.printf("%-34s FAILED rc=%d (%s)%n", q.key, rc, Policy.classify(log)); break;
            }
            long ob = out.length();
            if (Policy.finalTooBig(ob / 1000, inKb, q, false)) { out.delete(); System.out.printf("%-34s ALREADY_OPTIMAL (final check) -> original kept%n", q.key); break; }
            System.out.printf(Locale.US, (attempts > 0 ? "[after " + attempts + " retry] " : "") + "%-34s OK %8d KB  ratio %5.1f%%  saving %5.1f%%  %ds   [%s]%n", q.key, ob / 1000, 100.0 * ob / inBytes, 100 - 100.0 * ob / inBytes, secs, Cmd.join(args).replace(in, "IN").replace(out.getAbsolutePath(), "OUT"));
            break;
            }
        }
    }

    static String read(File f) throws IOException { return new String(java.nio.file.Files.readAllBytes(f.toPath())); }

    static int[] probe(String ff, String in) throws Exception {
        Process p = new ProcessBuilder(ff, "-hide_banner", "-i", in).redirectErrorStream(true).start();
        String s = new String(p.getInputStream().readAllBytes()); p.waitFor();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Video: .*?(\\d{2,5})x(\\d{2,5})").matcher(s);
        java.util.regex.Matcher d = java.util.regex.Pattern.compile("Duration: (\\d+):(\\d+):(\\d+)\\.(\\d+)").matcher(s);
        int w = 0, h = 0; long ms = 0;
        if (m.find()) { w = Integer.parseInt(m.group(1)); h = Integer.parseInt(m.group(2)); }
        if (s.contains("rotation of -90") || s.contains("rotate          : 90") || s.contains("rotate          : -90") || s.contains("rotation of -90") || s.contains("rotation of 90")) { int t = w; w = h; h = t; }
        if (d.find()) ms = ((Long.parseLong(d.group(1)) * 60 + Long.parseLong(d.group(2))) * 60 + Long.parseLong(d.group(3))) * 1000 + Long.parseLong(d.group(4)) * 10;
        return new int[]{w, h, (int) ms};
    }
}
