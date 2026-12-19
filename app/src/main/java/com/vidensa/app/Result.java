package com.vidensa.app;

import java.io.Serializable;

/** ho2 (success) / fo2 (already optimal) / go2 (failure). */
public final class Result implements Serializable {
    private static final long serialVersionUID = 1L;
    public enum Type { SUCCESS, OPTIMAL, FAILED }
    public Type type;
    public VideoItem video;
    public Quality quality;
    public int outW = -1, outH = -1;
    public long outKb = -1;
    public String outPath;
    /** Content URI when output was written through MediaStore and no filesystem path is exposed. */
    public String outUri;
    public String error;            // user-facing message for FAILED
    public boolean compressedDeleted, originalDeleted;

    static Result of(Type t, VideoItem v, Quality q) { Result r = new Result(); r.type = t; r.video = v; r.quality = q; return r; }
}
