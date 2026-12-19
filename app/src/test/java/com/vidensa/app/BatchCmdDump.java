package com.vidensa.app;
import org.junit.Test;
public class BatchCmdDump {
    @Test public void dump() throws Exception {
        String in = System.getProperty("user.home") + "/Lumi-benchmark/input.mp4";
        StringBuilder sb = new StringBuilder();
        for (String k : BatchPlanner.KEYS) {
            Quality q = BatchPlanner.qualityFor(k, 1920, 1080, 5224);
            sb.append(k).append('\t').append(String.join("\u0001", Cmd.build(in, "/tmp/batch_" + k.replace(' ', '_') + ".mp4", "mp4", 15, q))).append('\n');
        }
        try (java.io.FileWriter w = new java.io.FileWriter(System.getProperty("user.home") + "/batch_cmds.txt")) { w.write(sb.toString()); }
    }
}
