package com.vidensa.app;

/** Vidensa brand: names, folder, colour tokens ("Dense Matter" theme: deep indigo space, electric violet crystal). */
public final class Brand {
    private Brand() {}
    public static final String NAME = "Vidensa";
    public static final String FULL_NAME = "Vidensa \u2013 Video Compressor";
    public static final String FOLDER = "Vidensa";                            // Movies/<FOLDER>
    public static final String CHANNEL_ID = "com.vidensa.app.channel_1";
    public static final String PREFS = "com.vidensa.app_prefs";

    // Surfaces
    public static final int BG = 0x00000000;              // transparent: the cosmic window background shows through
    public static final int SPACE = 0xFF07051A;           // solid fallback / deep space
    public static final int SURFACE = 0xFF140F2E;         // opaque sheets & dialogs
    public static final int GLASS = 0x8C120D2B;           // translucent glass cards
    public static final int GLASS_HI = 0xB31A1440;
    public static final int GLASS_STROKE = 0x4D9D85FF;
    public static final int DIALOG = 0xFF1A1533;
    // Text
    public static final int ON_BG = 0xFFF1EEFF;
    public static final int ON_SURFACE_VARIANT = 0xFFA9A3C9;
    public static final int MUTED = 0xFF8580A8;
    // Accent
    public static final int ACCENT = 0xFF7C5CFF;
    public static final int ACCENT_LIGHT = 0xFFB9A6FF;
    public static final int ACCENT_DEEP = 0xFF5A3BE6;
    public static final int ACCENT_DARK = 0xFF2A1F66;
    public static final int SECONDARY = 0xFFB9A6FF;
    public static final int TRACK = 0x26FFFFFF;
    public static final int DISABLED = 0xFF4A4566;
    public static final int RIPPLE = 0x409D85FF;
    public static final int ERROR = 0xFFFF6B7A;
    public static final int SUCCESS = 0xFF34D399;
    public static final int SUCCESS_TEXT = 0xFF6EE7B7;
    public static final int WARN = 0xFFFBBF24;
    public static final int LINK = 0xFFB9A6FF;
    public static final int ORIGINAL_CARD = GLASS_HI;
    public static final int COMPRESSED_CARD = ACCENT;
    public static final int RESET = 0xFFB9A6FF;
    public static final int DIVIDER = 0x1FFFFFFF;
    public static int ACCENT_TEXT() { return 0xFFB9A6FF; }
}
