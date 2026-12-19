package com.vidensa.app;

import java.io.Serializable;

/** Mirror of Proton's VideoV2 (mo2). Sizes are DECIMAL kilobytes (_size / 1000), like Proton. */
public final class VideoItem implements Serializable {
    private static final long serialVersionUID = 1L;
    public long id;
    public String name = "Unknown";
    public String uri;            // content:// uri string
    public long date;
    public long durationSec;      // MediaStore duration / 1000 (integer seconds, like Proton)
    public long durationMs;
    public long sizeKb;           // _size / 1000
    public long sizeBytes;
    public int width, height;     // as stored (not rotation corrected)
    public String bucket = "Others";
    public String path;           // _data, may be null
    public int orientation;
    public String ext = "mp4";    // output container == input container (mo2.a())
    public String source = "unknown";

    public boolean isCompressedOutput() {
        return path != null && path.contains("/" + Brand.FOLDER);
    }
}
