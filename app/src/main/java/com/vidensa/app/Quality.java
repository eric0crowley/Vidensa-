package com.vidensa.app;

import java.io.Serializable;

/** Mirror of Proton's compression settings object (wr1). Field names follow the decompiled ones. */
public final class Quality implements Serializable {
    private static final long serialVersionUID = 1L;
    public String title;           // x
    public String desc;            // y
    public String key;             // E (analytics name)
    public Integer z;              // target width  (portrait scaling)
    public Integer A;              // target height (landscape scaling)
    public boolean B;              // target-size mode
    public long C = -1;            // target size in kilobits (WhatsApp 128000, Gmail 200000, custom MB*8000)
    public boolean F;              // custom resolution row
    public boolean H;              // disabled
    public String I;               // disabled reason
    public Double u;               // audio volume factor (null = original)
    public boolean G;              // remove audio
    public boolean D;              // copy metadata
    public String v;               // output file name (with extension)
    public String w = "unknown";   // source
    public boolean N;              // retry: downmix audio to stereo
    public boolean O;              // retry: force even dimensions
    public boolean L;              // retry: copy audio stream
    public boolean J;              // retry: write output through MediaStore
    public String lastError;       // t

    public Quality copy() {
        Quality q = new Quality();
        q.title = title; q.desc = desc; q.key = key; q.z = z; q.A = A; q.B = B; q.C = C; q.F = F; q.H = H; q.I = I;
        q.u = u; q.G = G; q.D = D; q.v = v; q.w = w; q.N = N; q.O = O; q.L = L; q.J = J; q.lastError = lastError;
        return q;
    }
}
