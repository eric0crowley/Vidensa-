package com.vidensa.app;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

/** Persian layer: phrases, dynamic patterns, segments, digits, file-name safety. */
public class LTest {
    @Test public void phrasesAndPatterns() {
        assertEquals("فشرده‌سازی", L.t("Compress"));
        assertEquals("۶۱٪ کم‌حجم‌تر", L.t("61% smaller"));
        assertEquals("۱۲ ویدیو · ۱٫۴ گیگابایت", L.t("12 videos · 1.4 GB"));
        assertEquals("۱ ویدیو", L.t("1 video"));
        assertEquals("فشرده‌سازی ۳ از ۱۰", L.t("Compressing 3 of 10"));
        assertEquals("حدود ۱ ساعت و ۵ دقیقه مانده", L.t("~1 h 5 min left"));
        assertEquals("شروع: ۴ ویدیو + ۹ فایل", L.t("Start · 4 videos + 9 files"));
        assertEquals("تلاش دوباره برای انتشار در گالری", L.t("Retry gallery publishing"));
        assertEquals("ابتدا باید خروجی قبلی در گالری منتشر شود. کار جدید در صف قرار نگرفت؛ پس از آن دوباره آغازش کنید.",
                L.t("The previous output must be published first. The new job was not queued; start it again afterward."));
        assertEquals("فایل فشرده ساخته شد اما در گالری منتشر نشد. برای تلاش دوباره بزنید.",
                L.t("The compressed file was created but could not be published to the gallery. Tap to retry publication."));
        assertEquals("فایل فشرده در گالری منتشر نشد. برای تلاش دوباره بزنید.",
                L.t("The compressed file could not be published to the gallery. Tap to retry."));
        assertEquals("اعتبار فایل فشرده تأیید نشد. پیش از تلاش دوباره پوشهٔ خروجی را بررسی کنید.",
                L.t("The compressed file could not be verified. Check the output folder before trying again."));
    }
    @Test public void segmentsAndLines() {
        assertEquals("۳٫۲ مگابایت · در حال فشرده‌سازی…", L.t("3.2 MB · compressing…"));
        assertEquals("از قبل بهینه است · اصل فایل کپی شد", L.t("Already optimal · original copied"));
        assertEquals("۳ فایل دیگر · ۲ مگابایت\nبقیهٔ فایل‌ها کپی نمی‌شوند", L.t("3 other files · 2 MB\nOther files will not be copied"));
    }
    @Test public void fileNamesKeepTheirDigits() {
        assertEquals("IMG_2041.mp4", L.t("IMG_2041.mp4"));
        assertEquals("VID-20240101.mov", L.t("VID-20240101.mov"));
        assertEquals("clip 2.mp4", L.t("clip 2.mp4"));
        assertEquals("Vidensa", L.t("Vidensa"));
        // isolated names keep their digits even inside translated patterns
        assertEquals("\u2068Trip 2026\u2069 · ۱۲ فایل", L.t(L.iso("Trip 2026") + " · 12 items"));
        assertEquals("ذخیره شد در \u2068Download/Day 2\u2069", L.t("Saved in " + L.iso("Download/Day 2")));
    }
}
