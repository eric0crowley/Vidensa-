package com.vidensa.app;

import android.content.Context;
import android.graphics.Typeface;
import androidx.core.content.res.ResourcesCompat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Language layer. The UI is written in English in code; {@link #t} turns any UI string into Persian (default)
 * through: exact phrases → per-line → dynamic patterns → known fragments → Persian digits & units.
 * File names and other "raw" text keep their original digits (see {@link LText#raw}).
 * The brand stays bilingual: "Vidensa" in Latin everywhere, "ویدنسا" next to it where a subtitle fits.
 */
public final class L {
    private L() {}

    public static final String PREF = "lang";          // "fa" (default) | "en"
    public static final String NAME_FA = "ویدنسا";
    private static Boolean faCache;

    /** Bidi-isolate a user name (file/folder/album) inside a Persian sentence so its digits don't merge with ours. */
    public static String iso(String s) { return s == null || !fa() ? s : "\u2068" + s + "\u2069"; }

    public static boolean fa() {
        if (faCache == null) {
            try { faCache = !"en".equals(App.prefs().getString(PREF, "fa")); } catch (Exception e) { faCache = true; }
        }
        return faCache;
    }
    public static void setFa(boolean on) { App.prefs().edit().putString(PREF, on ? "fa" : "en").apply(); faCache = on; }

    // ---------------------------------------------------------------- fonts
    private static Typeface reg, med, bold;
    /** style: 0 regular, 1 bold, 2 medium, 3 light (as Ui.text). Null → keep the platform font (English). */
    public static Typeface font(Context c, int style) {
        if (!fa()) return null;
        try {
            if (reg == null) {
                reg = ResourcesCompat.getFont(c, R.font.vazirmatn_regular);
                med = ResourcesCompat.getFont(c, R.font.vazirmatn_medium);
                bold = ResourcesCompat.getFont(c, R.font.vazirmatn_bold);
            }
        } catch (Exception e) { return null; }
        return style == 1 ? bold : style == 2 ? med : reg;
    }

    // ---------------------------------------------------------------- translation
    private static final Map<String, String> EXACT = new HashMap<>();
    private static final List<Object[]> RULES = new ArrayList<>();      // {Pattern, replacement}
    private static final List<String[]> FRAG = new ArrayList<>();        // {english fragment, persian}

    private static void p(String en, String fa) { EXACT.put(en, fa); }
    private static void r(String regex, String fa) { RULES.add(new Object[]{Pattern.compile(regex), fa}); }
    private static void f(String en, String fa) { FRAG.add(new String[]{en, fa}); }

    public static String t(CharSequence cs) {
        if (cs == null) return null;
        String s = cs.toString();
        if (!fa() || s.isEmpty()) return s;
        if (s.indexOf('\n') >= 0) {
            String whole = EXACT.get(s);
            if (whole != null) return digits(whole);
            String[] lines = s.split("\n", -1);
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < lines.length; i++) { if (i > 0) b.append('\n'); b.append(line(lines[i])); }
            return b.toString();
        }
        return line(s);
    }

    private static String line(String s) {
        if (s.isEmpty()) return s;
        String e = EXACT.get(s);
        if (e != null) return digits(e);
        for (Object[] rule : RULES) {
            Matcher m = ((Pattern) rule[0]).matcher(s);
            if (m.matches()) {
                String out = (String) rule[1];
                for (int g = m.groupCount(); g >= 1; g--) {
                    String v = m.group(g) == null ? "" : m.group(g);
                    out = out.replace("$" + g, sub(v));
                }
                return digits(out);
            }
        }
        if (s.contains(" · ")) {                       // translate each " · " segment on its own
            String[] seg = s.split(" · ", -1);
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < seg.length; i++) { if (i > 0) b.append(" · "); b.append(line(seg[i])); }
            return b.toString();
        }
        String out = s;
        for (String[] fr : FRAG) if (out.contains(fr[0])) out = out.replace(fr[0], fr[1]);
        return digits(out);
    }

    /** A captured group may itself be a translatable phrase (e.g. a status word). */
    private static String sub(String v) { String e = EXACT.get(v); return e != null ? e : v; }

    private static final Pattern DIM = Pattern.compile("(\\d+) ?[x\u00d7] ?(\\d+)");
    private static final Pattern UNIT = Pattern.compile("(\\d+(?:\\.\\d+)?) ?(GB|MB|KB)\\b");
    private static final Pattern NUM = Pattern.compile("(?<![A-Za-z_\\-.\\d])\\d+(?:\\.\\d+)?(?![A-Za-z_\\d]|\\.[A-Za-z])");

    /** Persian digits for numbers that stand alone (not inside file names like IMG_2041.jpg). */
    public static String digits(String s) {
        if (!fa() || s == null) return s;
        int open = s.indexOf('\u2068');
        if (open >= 0) {                                   // leave isolated user names untouched
            int close = s.indexOf('\u2069', open);
            if (close > open) return digits(s.substring(0, open)) + s.substring(open, close + 1) + digits(s.substring(close + 1));
        }
        s = DIM.matcher(s).replaceAll("$1 \u00d7 $2");
        Matcher u = UNIT.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (u.find()) {
            String unit = u.group(2).equals("GB") ? "گیگابایت" : u.group(2).equals("MB") ? "مگابایت" : "کیلوبایت";
            u.appendReplacement(sb, Matcher.quoteReplacement(u.group(1) + " " + unit));
        }
        u.appendTail(sb); s = sb.toString();
        Matcher m = NUM.matcher(s);
        sb = new StringBuffer();
        while (m.find()) m.appendReplacement(sb, Matcher.quoteReplacement(fa(m.group())));
        m.appendTail(sb);
        return sb.toString().replace('%', '٪');
    }

    private static String fa(String n) {
        StringBuilder b = new StringBuilder(n.length());
        for (char ch : n.toCharArray()) {
            if (ch >= '0' && ch <= '9') b.append((char) ('۰' + (ch - '0')));
            else if (ch == '.') b.append('٫');
            else b.append(ch);
        }
        return b.toString();
    }

    // ---------------------------------------------------------------- dictionary
    static {
        final String N = Brand.NAME, FN = Brand.FULL_NAME, FO = Brand.FOLDER;
        final String WAIT = "فرآیند فشرده‌سازی دیگری در حال اجراست؛ لطفاً تا پایان آن صبر کنید";

        // ---------- common
        p("Cancel", "لغو"); p("Ok", "باشه"); p("Yes", "بله"); p("No", "خیر"); p("Done", "تمام"); p("Close", "بستن");
        p("Back", "بازگشت"); p("Menu", "منو"); p("Help", "راهنما"); p("Info", "توضیح"); p("Share", "اشتراک‌گذاری");
        p("Compare", "مقایسه"); p("Delete", "حذف"); p("Deleted", "حذف شد"); p("Copy", "کپی"); p("Change", "تغییر");
        p("Reset", "بازنشانی"); p("Start", "شروع"); p("Pause", "توقف موقت"); p("Resume", "ادامه"); p("Skip", "رد کردن");
        p("Keep", "ادامه بده"); p("Warning", "هشدار"); p("Settings", "تنظیمات"); p("Sort", "مرتب‌سازی");
        p("More options", "گزینه‌های بیشتر"); p("Folder", "پوشه"); p("Exit", "خروج"); p("Unknown", "نامشخص");
        p("Something went wrong", "مشکلی پیش آمد"); p("Something went wrong. Please try again", "مشکلی پیش آمد. لطفاً دوباره تلاش کنید");
        p("Unexpected error", "خطای غیرمنتظره"); p("Others", "سایر");
        p("Another compression is still running, please wait for it to complete", WAIT);
        p("A folder is being compressed. Pause it from the queue first", "یک پوشه در حال فشرده‌سازی است. اول آن را از صف متوقف کنید");
        p("No file manager found", "برنامهٔ مدیریت فایل پیدا نشد");
        p("No app found", "برنامه‌ای پیدا نشد"); p("No app found to play video", "برنامه‌ای برای پخش ویدیو پیدا نشد");
        p("No app found to open this file", "برنامه‌ای برای باز کردن این فایل پیدا نشد");
        p("No application found to open url", "برنامه‌ای برای باز کردن لینک پیدا نشد");
        p("File not found", "فایل پیدا نشد"); p("Unable to delete file", "حذف فایل ممکن نشد");
        p("Path copied to clipboard", "مسیر کپی شد"); p("Thanks for your feedback!", "ممنون از بازخوردتان!");
        p("Was this helpful?", "مفید بود؟");

        // ---------- welcome
        p("Video Compressor", "فشرده‌ساز ویدیو");
        p("Get Started", "شروع کنیم");
        p("Exceptional Compression", "فشرده‌سازی فوق‌العاده"); f(" \u2014 Up to 90% smaller, same quality", " \u2014 تا ۹۰٪ کم‌حجم‌تر، با همان کیفیت");
        p("100% Offline", "۱۰۰٪ آفلاین"); f(" \u2014 Your videos never leave your phone", " \u2014 ویدیوهایتان هیچ‌وقت از گوشی خارج نمی‌شوند");
        p("Whole folders", "پوشهٔ کامل"); f(" \u2014 Clone a folder with every video compressed", " \u2014 یک کپی از پوشه، با همهٔ ویدیوهای فشرده");
        p("By continuing you agree to our privacy policy", "با ادامه، سیاست حریم خصوصی را می‌پذیرید");

        // ---------- home
        p("Videos", "ویدیوها"); p("Folders", "پوشه‌ها"); p("All albums", "همهٔ آلبوم‌ها");
        p("Compress Folder", "فشرده‌سازی پوشه"); p("Compress all", "فشرده‌سازی همه");
        p("No videos yet", "هنوز ویدیویی نیست");
        p("Videos you record or download will show up here. You can also compress a whole folder.", "ویدیوهایی که ضبط یا دانلود می‌کنید اینجا نمایش داده می‌شوند. می‌توانید یک پوشهٔ کامل را هم فشرده کنید.");
        p("Allow access to your videos to see them here.", "برای دیدن ویدیوها، اجازهٔ دسترسی بدهید.");
        p("Allow access", "اجازهٔ دسترسی"); p("Choose a folder", "انتخاب پوشه");
        p("You have given access to a select number of videos", "فقط به تعدادی از ویدیوها اجازهٔ دسترسی داده‌اید");
        p("Manage", "مدیریت");
        p("Compress a whole folder", "فشرده‌سازی یک پوشهٔ کامل");
        p(N + " makes a compressed copy of the folder. Every video is queued and compressed one by one. Your originals are never changed.",
                N + " یک کپی فشرده از پوشه می‌سازد. همهٔ ویدیوها در صف قرار می‌گیرند و یکی‌یکی فشرده می‌شوند. فایل‌های اصلی هیچ تغییری نمی‌کنند.");
        p("Choose any folder", "انتخاب هر پوشه‌ای"); p("Keeps sub-folders and other files \u2014 a full clone", "زیرپوشه‌ها و بقیهٔ فایل‌ها هم می‌آیند \u2014 کپی کامل");
        p("From my video folders", "از پوشه‌های ویدیوی من"); p("Pick one of the folders in the Folders tab", "یکی از پوشه‌های تب «پوشه‌ها» را انتخاب کنید");
        p("Tap \"Compress all\" next to a folder", "کنار پوشهٔ موردنظر «فشرده‌سازی همه» را بزنید");
        p("Open last queue", "باز کردن آخرین صف");
        p("Compress a folder", "فشرده‌سازی پوشه"); p("Folder queue", "صف پوشه");
        p("Sort by:", "مرتب‌سازی بر اساس:"); p("Newest date first", "جدیدترین"); p("Oldest date first", "قدیمی‌ترین");
        p("Largest size first", "بزرگ‌ترین حجم"); p("Smallest size first", "کوچک‌ترین حجم");
        p("Longest duration first", "طولانی‌ترین"); p("Shortest duration first", "کوتاه‌ترین");
        p("Name A - Z", "نام (الف تا ی)"); p("Name Z - A", "نام (ی تا الف)");
        p("Share App", "اشتراک‌گذاری برنامه"); p("FAQ", "پرسش‌های پرتکرار"); p("Privacy Policy", "حریم خصوصی");
        p("Are you sure want to exit?", "از برنامه خارج می‌شوید؟");
        p("We need file access permissions to work. Restart the app to grant permissions", "برنامه برای کار به دسترسی فایل نیاز دارد. برنامه را دوباره باز کنید و اجازه بدهید");
        p("Unable to read video file", "خواندن فایل ویدیو ممکن نشد"); p("No permission to read the video file", "اجازهٔ خواندن این ویدیو وجود ندارد");
        p("No permission to read file", "اجازهٔ خواندن فایل وجود ندارد");
        r("^(\\d+) videos? · (.+)$", "$1 ویدیو · $2");
        r("^These videos were already compressed by (.+)$", "این ویدیوها قبلاً با $1 فشرده شده‌اند");
        r("^Compressing folder (\\d+)% · (.+?)  \u2014  (\\d+) / (\\d+)   ›$", "فشرده‌سازی پوشه $1% · $2  \u2014  $3 از $4   ‹");
        r("^Folder paused · (.+?)  \u2014  (\\d+) / (\\d+)   ›$", "پوشه متوقف شده · $1  \u2014  $2 از $3   ‹");
        r("^Folder unfinished · (.+?)  \u2014  (\\d+) / (\\d+)   ›$", "پوشهٔ نیمه‌تمام · $1  \u2014  $2 از $3   ‹");
        r("^(.+) · (\\d+) items$", "$1 · $2 فایل");
        r("^Compressing folder (\\d+)%$", "فشرده‌سازی پوشه $1%"); p("Folder paused", "پوشه متوقف شده"); p("Folder unfinished", "پوشهٔ نیمه‌تمام");

        // ---------- quality screen
        p("Choose quality", "انتخاب کیفیت"); p("MORE OPTIONS", "گزینه‌های بیشتر");
        p("Original Resolution", "رزولوشن اصلی"); p("Recommended", "پیشنهادی"); p("Medium", "متوسط"); p("Small", "کوچک");
        p("Medium Resolution", "رزولوشن متوسط"); p("Small Resolution", "رزولوشن کوچک");
        p("Custom Resolution", "رزولوشن دلخواه"); p("Tap to choose custom resolution", "برای انتخاب رزولوشن دلخواه بزنید");
        p("WhatsApp", "واتس‌اپ"); p("Gmail", "جیمیل"); p("Custom File Size", "حجم دلخواه");
        p("BEST BALANCE", "بهترین تعادل"); p("FOR SHARING", "برای اشتراک"); p("FOR EMAIL", "برای ایمیل");
        p("16 MB", "۱۶ مگابایت"); p("25 MB", "۲۵ مگابایت");
        f(" · Compress at original resolution", " · فشرده‌سازی با رزولوشن اصلی");
        f(" · Optimal quality & file size", " · کیفیت و حجم بهینه");
        f(" · Medium quality & medium file size", " · کیفیت و حجم متوسط");
        f(" · Low quality & small file size", " · کیفیت پایین و حجم کم");
        p("Output file name", "نام فایل خروجی");
        p("Copy Metadata", "کپی اطلاعات فایل"); p("Copy metadata", "کپی اطلاعات فایل");
        p("Copy original file's metadata like original date, description, author, etc. to the compressed file", "اطلاعات فایل اصلی مثل تاریخ، توضیحات و سازنده به فایل فشرده هم منتقل می‌شود");
        p("Remove Audio", "حذف صدا"); p("Remove audio", "حذف صدا");
        p("If this option is selected, the output file will not have any sound, music or audio", "با فعال کردن این گزینه، فایل خروجی هیچ صدایی نخواهد داشت");
        p("Audio Volume", "بلندی صدا"); p("100% (Original)", "۱۰۰٪ (اصلی)");
        p("Preview", "پیش‌نمایش"); p("Compress", "فشرده‌سازی");
        p("Please select a resolution", "لطفاً یک رزولوشن انتخاب کنید"); p("This option is disabled", "این گزینه غیرفعال است");
        p("Preview Feature Tip", "نکتهٔ پیش‌نمایش");
        p("Use the Preview feature to see how your video will look like before compressing it.\n\nTo preview a sample of the output, click on the Preview button.",
                "با «پیش‌نمایش» می‌توانید قبل از فشرده‌سازی ببینید ویدیو چه شکلی می‌شود.\n\nبرای دیدن نمونهٔ خروجی، دکمهٔ پیش‌نمایش را بزنید.");
        p("This video format is not supported.\nPlease try another video.", "این فرمت ویدیو پشتیبانی نمی‌شود.\nلطفاً ویدیوی دیگری را امتحان کنید.");
        p("File size is already smaller than 16 MB", "حجم فایل همین الان کمتر از ۱۶ مگابایت است");
        p("File size is already smaller than 25 MB", "حجم فایل همین الان کمتر از ۲۵ مگابایت است");
        p("Video is already smaller than 16 MB required by WhatsApp.\n\nDo you still want to proceed?", "این ویدیو از ۱۶ مگابایتِ واتس‌اپ کوچک‌تر است.\n\nباز هم ادامه می‌دهید؟");
        p("Video is already smaller than 25 MB required by Gmail.\n\nDo you still want to proceed?", "این ویدیو از ۲۵ مگابایتِ جیمیل کوچک‌تر است.\n\nباز هم ادامه می‌دهید؟");
        r("^Video is already smaller than (\\d+) MB\\.$", "این ویدیو همین الان کمتر از $1 مگابایت است.");
        p("Do you still want to proceed?", "باز هم ادامه می‌دهید؟");
        p("File name", "نام فایل"); p("Please enter a file name", "لطفاً نام فایل را وارد کنید");
        p("File with this name already exists", "فایلی با این نام وجود دارد"); p("File exists", "فایل وجود دارد");
        p("Invalid file name. Should not contain: \" * / : < \\ | > ?", "نام فایل نامعتبر است. این نویسه‌ها مجاز نیستند: \" * / : < \\ | > ?");
        p("Unable to rename. Please try with a different name", "تغییر نام ممکن نشد. نام دیگری امتحان کنید");
        p("Size", "حجم"); p("Please enter a size", "لطفاً حجم را وارد کنید");
        p("File size must be greater than or equal to 2 MB", "حجم باید دست‌کم ۲ مگابایت باشد");
        r("^File size must be less than (.+)$", "حجم باید کمتر از $1 باشد");
        r("^Original file size: (.+)$", "حجم فایل اصلی: $1");
        p("Target size is too small for this video's length. Please choose a larger size.", "این حجم برای طول این ویدیو خیلی کم است. حجم بیشتری انتخاب کنید.");
        p("Width", "عرض"); p("Height", "ارتفاع"); p("Lock aspect ratio", "حفظ نسبت تصویر");
        p("Width and height must be greater than or equal to 128", "عرض و ارتفاع باید دست‌کم ۱۲۸ باشند");
        p("Width and height must be multiples of 2", "عرض و ارتفاع باید زوج باشند");
        r("^Width should be less than (.+)$", "عرض باید کمتر از $1 باشد"); r("^Height should be less than (.+)$", "ارتفاع باید کمتر از $1 باشد");
        r("^Original: (.+)$", "اصلی: $1"); r("^New Resolution: (.+)$", "رزولوشن جدید: $1");
        r("^Recommended resolution \\((\\d+)p\\)$", "رزولوشن پیشنهادی ($1p)");

        // ---------- preview
        p("Preview Sample Output", "پیش‌نمایش نمونهٔ خروجی"); p("Generate Preview", "ساخت پیش‌نمایش");
        p("Generating preview...", "در حال ساخت پیش‌نمایش…"); p("Re-preview", "پیش‌نمایش دوباره");
        p("Unable to generate preview", "ساخت پیش‌نمایش ممکن نشد"); p("Preview file not found", "فایل پیش‌نمایش پیدا نشد");
        p("Video is too short for preview.", "ویدیو برای پیش‌نمایش خیلی کوتاه است.");
        p("\"Preview\" compresses a short clip using your selected settings so you can check quality before compressing the full video. Generation may take some time.",
                "«پیش‌نمایش» یک تکهٔ کوتاه را با تنظیمات انتخابی فشرده می‌کند تا قبل از فشرده‌سازی کامل، کیفیت را ببینید. ساختش ممکن است کمی طول بکشد.");
        r("^Preview clip: (.+)$", "تکهٔ پیش‌نمایش: $1"); r("^Start: (.+)$", "شروع: $1");
        f(" (end of video)", " (انتهای ویدیو)"); f("  ·  Duration: ", "  ·  مدت: ");

        // ---------- compressing / results
        p("Compressing", "در حال فشرده‌سازی"); p("Compressing\u2026", "در حال فشرده‌سازی…"); p("Compressor Running", "فشرده‌ساز در حال کار است");
        p("Keep the app open to complete compression.  Why?", "تا پایان کار، برنامه را باز نگه دارید.  چرا؟");
        p("Cancel compression?", "فشرده‌سازی لغو شود؟");
        p("Results", "نتیجه"); p("Compression successful", "فشرده‌سازی موفق بود"); p("Compression Successful", "فشرده‌سازی موفق بود");
        p("Already optimal", "از قبل بهینه است"); p("Already Optimal", "از قبل بهینه است");
        p("Compression failed", "فشرده‌سازی ناموفق بود"); p("Compression Failed", "فشرده‌سازی ناموفق بود");
        p("Compression was cancelled.", "فشرده‌سازی لغو شد.");
        p("The previous output must be published first. The new job was not queued; start it again afterward.", "ابتدا باید خروجی قبلی در گالری منتشر شود. کار جدید در صف قرار نگرفت؛ پس از آن دوباره آغازش کنید.");
        p("The compressed file could not be verified. Check the output folder before trying again.", "اعتبار فایل فشرده تأیید نشد. پیش از تلاش دوباره پوشهٔ خروجی را بررسی کنید.");
        p("Could not safely record the finished output; compression was not reported as successful.", "ثبت امن خروجی کامل‌شده ممکن نشد؛ فشرده‌سازی موفق اعلام نشد.");
        p("The compressed file was created but could not be published to the gallery. Tap to retry publication.", "فایل فشرده ساخته شد اما در گالری منتشر نشد. برای تلاش دوباره بزنید.");
        p("The finished output could not be verified yet. Tap to retry.", "اعتبار خروجی کامل‌شده هنوز تأیید نشده است. برای تلاش دوباره بزنید.");
        p("The compressed file could not be published to the gallery. Tap to retry.", "فایل فشرده در گالری منتشر نشد. برای تلاش دوباره بزنید.");
        p("Retry gallery publishing", "تلاش دوباره برای انتشار در گالری");
        p("Compressed", "فشرده"); p("Original", "اصلی"); p("Same size", "هم‌حجم");
        p("View full path", "نمایش مسیر کامل"); p("Full compressed file path", "مسیر کامل فایل فشرده");
        p("Share via", "اشتراک‌گذاری با"); p("Play using:", "پخش با:");
        p("Delete compressed video", "حذف ویدیوی فشرده"); p("Delete original video", "حذف ویدیوی اصلی");
        p("Are you sure you want to delete the compressed video?\n\nNOTE: This action cannot be reversed", "ویدیوی فشرده حذف شود؟\n\nتوجه: این کار برگشت‌پذیر نیست");
        p("Are you sure you want to delete the original video?\n\nNOTE: This action cannot be reversed", "ویدیوی اصلی حذف شود؟\n\nتوجه: این کار برگشت‌پذیر نیست");
        p("Cannot delete externally opened files", "فایل‌هایی که از برنامهٔ دیگری باز شده‌اند حذف نمی‌شوند");
        p("This video is already well compressed. Compressing it further would make the file larger, so we kept your original.",
                "این ویدیو از قبل به‌خوبی فشرده شده است. فشرده‌سازی دوباره حجمش را بیشتر می‌کرد، پس فایل اصلی را نگه داشتیم.");
        r("^(-?\\d+)% smaller$", "$1% کم‌حجم‌تر");
        r("^(.+) \u2022 (\\d+)p$", "$1 \u2022 $2p");
        r("^Compression Failed\\n(.+)$", "فشرده‌سازی ناموفق بود\n$1");
        r("^App killed\\. Retrying compression\\.\\.\\. \\((.+)\\)$", "برنامه بسته شد. تلاش دوباره… ($1)");

        // ---------- policy errors
        p("An unknown error occurred. The problem may be with the video or our system.\nPlease try again, or try a different option.",
                "خطای ناشناخته‌ای رخ داد. ممکن است مشکل از ویدیو یا برنامه باشد.\nدوباره تلاش کنید یا گزینهٔ دیگری را امتحان کنید.");
        p("Invalid, unsupported, corrupted or damaged video file", "فایل ویدیو نامعتبر، پشتیبانی‌نشده یا خراب است");
        p("File not found or unreadable.\nMake sure the filename doesn't have any invalid characters", "فایل پیدا نشد یا قابل خواندن نیست.\nمطمئن شوید نام فایل نویسهٔ نامعتبر ندارد");
        p("Not enough space left on device", "فضای کافی روی گوشی نیست");
        p("The video file has some incorrect parameters like bitrate, framerate, etc", "بعضی مشخصات این ویدیو (مثل بیت‌ریت یا نرخ فریم) نادرست است");
        p("Channel layout change is not supported", "تغییر چیدمان کانال‌های صدا پشتیبانی نمی‌شود");
        p("Unable to read file. Retrying may fix this.", "خواندن فایل ممکن نشد. تلاش دوباره ممکن است مشکل را حل کند.");

        // ---------- folder: setup
        p("Compress folder", "فشرده‌سازی پوشه"); p("Scanning folder\u2026", "در حال بررسی پوشه…"); p("Scanning\u2026", "در حال بررسی…");
        r("^Scanning\u2026 (\\d+) files$", "در حال بررسی… $1 فایل");
        p("QUALITY FOR EVERY VIDEO", "کیفیت برای همهٔ ویدیوها");
        p("Original resolution", "رزولوشن اصلی");
        p("Same resolution · smart compression", "همان رزولوشن · فشرده‌سازی هوشمند");
        p("1080p \u2192 720p, 4K \u2192 1080p · best balance", "1080p \u2192 720p، 4K \u2192 1080p · بهترین تعادل");
        p("60% of the resolution · much smaller", "۶۰٪ رزولوشن · خیلی کم‌حجم‌تر");
        p("40% of the resolution · smallest files", "۴۰٪ رزولوشن · کم‌حجم‌ترین");
        p("Each video gets its own size from the same options as single-video mode. Videos that can't get smaller are never made bigger.",
                "هر ویدیو با همان گزینه‌های حالت تکی فشرده می‌شود. ویدیویی که کوچک‌تر نشود، هرگز بزرگ‌تر هم نمی‌شود.");
        p("CLONE & DESTINATION", "کپی و مقصد"); p("DESTINATION", "مقصد");
        p("Full clone", "کپی کامل");
        p("Also copy photos, documents and videos that can't get smaller, so the new folder is complete", "عکس‌ها، اسناد و ویدیوهایی که کوچک‌تر نمی‌شوند هم کپی شوند تا پوشهٔ جدید کامل باشد");
        p("Save to", "ذخیره در"); p("Choose a folder\u2026", "انتخاب پوشه…"); p("Choose where to save", "محل ذخیره را انتخاب کنید");
        p("Long folder? Keep " + N + " open, or turn off battery optimization so Android doesn't stop it. Learn how ›",
                "پوشهٔ بزرگ است؟ " + N + " را باز نگه دارید یا بهینه‌سازی باتری را خاموش کنید تا اندروید کار را متوقف نکند. ‹ راهنما");
        p("Compressed copies are saved as a new album. Originals stay untouched.", "نسخه‌های فشرده در یک آلبوم جدید ذخیره می‌شوند. فایل‌های اصلی دست نمی‌خورند.");
        p("No videos in this folder", "این پوشه ویدیویی ندارد");
        p("Other files will not be copied", "بقیهٔ فایل‌ها کپی نمی‌شوند");
        r("^(\\d+) other files? · (.+)$", "$1 فایل دیگر · $2");
        r("^(\\d+) sub-folders? will be recreated$", "$1 زیرپوشه دوباره ساخته می‌شود");
        r("^Start · (\\d+) videos?$", "شروع فشرده‌سازی $1 ویدیو");
        r("^Start · (\\d+) videos? \\+ (\\d+) files$", "شروع: $1 ویدیو + $2 فایل");
        p("Replace unfinished queue?", "صف نیمه‌تمام جایگزین شود؟"); p("Keep it", "نگهش دار"); p("Replace", "جایگزین کن");
        r("^\"(.+)\" still has (\\d+) files waiting\\. Starting a new folder will drop them \\(files already finished are kept\\)\\.$",
                "در «$1» هنوز $2 فایل منتظر است. با شروع پوشهٔ جدید، این‌ها کنار گذاشته می‌شوند (فایل‌های تمام‌شده می‌مانند).");
        p("Storage may run out", "ممکن است فضا کم بیاید"); p("Start anyway", "با این حال شروع کن");
        r("^This copy may need about (.+), but only (.+) is free on your phone\\.$", "این کپی حدود $1 فضا لازم دارد، اما فقط $2 روی گوشی خالی است.");
        r("^Movies / (.+)$", "Movies / $1");

        // ---------- folder: queue
        p("No folder queue yet", "هنوز صفی ساخته نشده");
        p("Saved", "صرفه‌جویی"); p("Left", "مانده"); p("Failed", "ناموفق"); p("QUEUE", "صف");
        p("Completed", "تمام شد"); p("Stopped", "متوقف شد"); p("Paused", "متوقف موقت"); p("Pausing…", "در حال توقف…");
        p("Waiting", "در انتظار"); p("File", "فایل"); p("Optimal", "بهینه"); p("Copied", "کپی شد"); p("Skipped", "رد شد");
        p("Cancelled", "لغو شد"); p("Clear list", "پاک کردن فهرست"); p("Open folder", "باز کردن پوشه");
        p("Cancel folder compression?", "فشرده‌سازی پوشه لغو شود؟");
        p("Files already finished stay in the new folder. Remaining files are skipped.", "فایل‌های تمام‌شده در پوشهٔ جدید می‌مانند و بقیه رد می‌شوند.");
        p("Keep going", "ادامه بده"); p("Cancel all", "لغو همه");
        p("Skip this file and continue with the next one?", "این فایل رد شود و کار با فایل بعدی ادامه پیدا کند؟");
        p("Couldn't compress", "فشرده نشد");
        p("Paused by Android (background time limit). Tap Resume.", "اندروید کار را متوقف کرد (محدودیت زمان پس‌زمینه). «ادامه» را بزنید.");
        p("under a minute left", "کمتر از یک دقیقه مانده");
        r("^~(\\d+) min left$", "حدود $1 دقیقه مانده");
        r("^~(\\d+) h (\\d+) min left$", "حدود $1 ساعت و $2 دقیقه مانده");
        r("^Compressing (\\d+) of (\\d+)$", "فشرده‌سازی $1 از $2");
        r("^Retry (\\d+) failed$", "تلاش دوباره ($1)");
        r("^Saved in (.+)$", "ذخیره شد در $1");
        p("Not a readable video", "ویدیوی قابل خواندنی نیست"); p("Not a video", "ویدیو نیست");
        p("Can't write to the destination folder", "نوشتن در پوشهٔ مقصد ممکن نیست"); p("Copy failed", "کپی ناموفق بود");
        f(" · compressing…", " · در حال فشرده‌سازی…"); f(" · copying…", " · در حال کپی…");
        f("Already optimal · original copied", "از قبل بهینه · اصل فایل کپی شد"); f("Already optimal · skipped", "از قبل بهینه · رد شد");
        f(" · original copied", " · اصل فایل کپی شد"); f(" · skipped", " · رد شد");
        f("Already optimal", "از قبل بهینه"); f("Something went wrong", "مشکلی پیش آمد"); f("Not a readable video", "ویدیوی قابل خواندنی نیست");
        f("  \u2192  ", "  \u2190  ");
        // notifications
        p("Preparing…", "در حال آماده‌سازی…");
        r("^Compressing (.+) · (\\d+)/(\\d+)$", "فشرده‌سازی $1 · $2 از $3");
        r("^(\\d+) compressed · saved (.+?) · (\\d+) failed$", "$1 فشرده شد · $2 صرفه‌جویی · $3 ناموفق");
        r("^(\\d+) compressed · saved (.+)$", "$1 فشرده شد · $2 صرفه‌جویی");
        r("^Folder compressed: (.+)$", "پوشه فشرده شد: $1");
        p("Folder compression stopped", "فشرده‌سازی پوشه متوقف شد");

        // ---------- settings / pages
        p("Continue even if file size increases", "ادامه حتی اگر حجم بیشتر شود");
        p("By default, compression stops when the output would be larger than the original. Turn this on if you're compressing for other reasons, like boosting volume or removing audio, and don't mind a larger file.",
                "به‌طور پیش‌فرض اگر خروجی از اصل بزرگ‌تر شود، کار متوقف می‌شود. اگر برای کار دیگری (مثل بلند کردن صدا یا حذف صدا) فشرده می‌کنید و حجم بیشتر مهم نیست، این را روشن کنید.");
        p("Language", "زبان"); p("فارسی / English", "فارسی / English");
        p("Why doesn't the app work in the background?", "چرا برنامه در پس‌زمینه کار نمی‌کند؟");
        p("Android limits apps from doing background processing to save battery and resources. Turning off battery optimization for " + FN
                        + " may help prevent it from being killed, but it's not a guarantee.\n\nTo do so, open settings, go to Battery > Battery Optimisation, search for "
                        + FN + " in all apps, and turn off Battery Optimization for " + N + ".",
                "اندروید برای صرفه‌جویی در باتری، کار برنامه‌ها در پس‌زمینه را محدود می‌کند. خاموش کردن بهینه‌سازی باتری برای " + N
                        + " کمک می‌کند سیستم آن را نبندد، اما تضمینی نیست.\n\nبرای این کار به تنظیمات ← باتری ← بهینه‌سازی باتری بروید، " + N + " را پیدا کنید و بهینه‌سازی را خاموش کنید.");
        p("Open Settings", "باز کردن تنظیمات");
        p("Why does my phone heat up when I compress a video?", "چرا هنگام فشرده‌سازی گوشی گرم می‌شود؟");
        p("Video compression is a resource-intensive process that uses your phone's battery, RAM, and CPU.\nThis high usage of CPU can cause your phone to heat up.",
                "فشرده‌سازی ویدیو کار سنگینی است و از باتری، حافظه و پردازندهٔ گوشی استفاده می‌کند.\nهمین مصرف بالای پردازنده باعث گرم شدن گوشی می‌شود.");
        p("Where can I find my compressed videos?", "ویدیوهای فشرده کجا ذخیره می‌شوند؟");
        r("^Your compressed videos are saved inside the \"Movies/" + Pattern.quote(FO) + "\" folder, usually at the following location:$",
                "ویدیوهای فشرده در پوشهٔ «Movies/" + FO + "» ذخیره می‌شوند؛ معمولاً در این مسیر:");
        p("Why does it take a long time to compress some videos?", "چرا فشرده‌سازی بعضی ویدیوها طول می‌کشد؟");
        p("The time it takes to compress a video depends on several factors, such as the video format, duration, file size, bitrate, and framerate. It also depends on your device's available resources, such as RAM and CPU speed. Larger and longer videos take more time to compress compared to smaller and shorter ones.\nIf your video file is too big, it may take a while to compress it.",
                "زمان فشرده‌سازی به فرمت، مدت، حجم، بیت‌ریت و نرخ فریم ویدیو بستگی دارد و همچنین به توان گوشی (حافظه و پردازنده). ویدیوهای بزرگ‌تر و طولانی‌تر زمان بیشتری می‌برند.\nاگر فایل خیلی بزرگ است، کمی صبر لازم است.");
        p("Why are some videos not compressed or less compressed than others?", "چرا بعضی ویدیوها کمتر فشرده می‌شوند؟");
        p("The level of compression achieved when compressing a video depends on several factors. Some videos may not be capable of being compressed, or they may not be compressed as much as others. As a result, you may not see the same level of improvement in the size or quality of some videos as you do with others.",
                "میزان فشرده‌سازی به عوامل مختلفی بستگی دارد. بعضی ویدیوها از قبل فشرده‌اند و جای کم کردن ندارند، بنابراین نتیجهٔ همهٔ ویدیوها یکسان نیست.");
        p("Why did I get \"Already Optimal\"?", "چرا پیام «از قبل بهینه است» گرفتم؟");
        p("If the compressed file would end up almost as large as the original (97% or more), " + N
                        + " stops automatically and keeps your original, so you never get a bigger file. You can change this in Settings.",
                "اگر فایل فشرده تقریباً هم‌حجم اصل شود (۹۷٪ یا بیشتر)، " + N + " خودکار متوقف می‌شود و فایل اصلی را نگه می‌دارد تا هیچ‌وقت فایل بزرگ‌تری نگیرید. این رفتار در تنظیمات قابل تغییر است.");
        p("Your videos never leave your device", "ویدیوهایتان هیچ‌وقت از گوشی خارج نمی‌شوند");
        p(FN + " compresses videos entirely on your phone. No video, thumbnail, file name or metadata is uploaded anywhere.",
                N + " ویدیوها را کاملاً روی گوشی فشرده می‌کند. هیچ ویدیو، تصویر، نام فایل یا اطلاعاتی جایی ارسال نمی‌شود.");
        p("No internet access", "بدون دسترسی به اینترنت");
        p("The app does not request the Internet permission, so it cannot send any data. There are no ads, analytics, crash reporters or trackers.",
                "برنامه اجازهٔ اینترنت ندارد، پس نمی‌تواند داده‌ای بفرستد. هیچ تبلیغ، آمارگیر یا ردیابی در کار نیست.");
        p("Permissions", "دسترسی‌ها");
        p("Video/storage access: to list and read the videos you choose.\nNotifications: to show compression status.\nForeground service and wake lock: to keep compressing while the screen is off.\nVibration: short feedback when a compression finishes.",
                "دسترسی ویدیو/حافظه: برای نمایش و خواندن ویدیوهای انتخابی.\nاعلان‌ها: برای نمایش وضعیت فشرده‌سازی.\nسرویس پیش‌زمینه: برای ادامهٔ کار وقتی صفحه خاموش است.\nلرزش: بازخورد کوتاه در پایان کار.");
        p("Files", "فایل‌ها");
        p("Compressed videos are saved to Movies/" + FO + ". Your original video is never modified; it is only deleted if you explicitly choose \"Delete original video\" and confirm.",
                "ویدیوهای فشرده در Movies/" + FO + " ذخیره می‌شوند. فایل اصلی هیچ تغییری نمی‌کند و فقط وقتی حذف می‌شود که خودتان «حذف ویدیوی اصلی» را بزنید و تأیید کنید.");
        p("Contact", "تماس");
        p("This is a personal build. Questions can be sent to the person who gave you the app.", "این یک نسخهٔ شخصی است. سؤال‌ها را از کسی که برنامه را به شما داده بپرسید.");
        p("Background processing", "کار در پس‌زمینه");
        p("Android OS limits apps from doing background processing to save battery and resources.\nThe system may kill " + FN
                        + " and compression will stop if you put the app in background, switch to another app or lock your device.",
                "اندروید برای صرفه‌جویی در باتری، کار برنامه‌ها در پس‌زمینه را محدود می‌کند.\nاگر برنامه را ببندید، به برنامهٔ دیگری بروید یا گوشی را قفل کنید، ممکن است سیستم " + N + " را ببندد و فشرده‌سازی متوقف شود.");
        p("Turning OFF battery optimization for " + N + " may help prevent it from being killed by the system, but it's still NOT a guarantee.\n\nTo do so, turn OFF battery optimization for "
                        + FN + " in settings.",
                "خاموش کردن بهینه‌سازی باتری برای " + N + " کمک می‌کند سیستم آن را نبندد، ولی تضمینی نیست.\n\nبرای این کار، بهینه‌سازی باتری " + N + " را در تنظیمات خاموش کنید.");
        p("Don't kill my app", "Don't kill my app (راهنمای سازندگان گوشی)"); p("Battery settings not found", "تنظیمات باتری پیدا نشد");
        p("Quality for every video", "کیفیت برای همهٔ ویدیوها"); p("Clone & destination", "کپی و مقصد"); p("Destination", "مقصد");
        p("CLONE & DESTINATION", "کپی و مقصد");
        r("^(\\d+) videos?$", "$1 ویدیو");
        p("compressing…", "در حال فشرده‌سازی…"); p("copying…", "در حال کپی…"); p("original copied", "اصل فایل کپی شد"); p("skipped", "رد شد");
        p("Compress at original resolution", "فشرده‌سازی با رزولوشن اصلی"); p("Optimal quality & file size", "کیفیت و حجم بهینه");
        p("Medium quality & medium file size", "کیفیت و حجم متوسط"); p("Low quality & small file size", "کیفیت پایین و حجم کم");
        p("Choose language", "انتخاب زبان");
        p("Notifications are off, so you won't see progress outside the app. Turn them on ›", "اعلان‌ها خاموش است و پیشرفت کار بیرون از برنامه دیده نمی‌شود. ‹ روشن کردن");
        p("Settings not found", "تنظیمات پیدا نشد");
        p("Unsupported Device", "دستگاه پشتیبانی نمی‌شود");
        p("Unfortunately, it seems that your device is not currently supported.\n\nWe are constantly working to expand our compatibility list to include a wider range of devices. Thank you for your understanding.",
                "متأسفانه این دستگاه فعلاً پشتیبانی نمی‌شود.\n\nدر تلاشیم دستگاه‌های بیشتری را پشتیبانی کنیم. از صبرتان ممنونیم.");
    }
}
