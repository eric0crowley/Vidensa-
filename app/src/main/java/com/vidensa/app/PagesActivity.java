package com.vidensa.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.switchmaterial.SwitchMaterial;

/** Settings / FAQ / Privacy screens + the battery-optimisation sheet (cl). */
public class PagesActivity extends AppCompatActivity {

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        String page = getIntent().getStringExtra("page");
        LinearLayout col = Ui.vbox(this);
        ScrollView sv = new ScrollView(this);
        LinearLayout outer = Ui.vbox(this);
        int op = Ui.dp(this, 16); outer.setPaddingRelative(op, Ui.dp(this, 4), op, op);
        LinearLayout body = Ui.vbox(this);
        body.setBackground(Ui.glass(this, 22));
        body.setPaddingRelative(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6));
        outer.addView(body, Ui.lp(Ui.MATCH, Ui.WRAP));
        sv.addView(outer);
        if ("settings".equals(page)) { col.addView(Ui.header(this, "Settings", null)); settings(body); }
        else if ("faq".equals(page)) { col.addView(Ui.header(this, "FAQ", null)); faq(body); }
        else { col.addView(Ui.header(this, "Privacy Policy", null)); privacy(body); }
        col.addView(sv, Ui.lp(Ui.MATCH, 0, 1f));
        Ui.insets(col);
        setContentView(col);
    }

    // ---------------- Settings ----------------
    private void settings(LinearLayout body) {
        body.addView(switchRow("Continue even if file size increases",
                "By default, compression stops when the output would be larger than the original. Turn this on if you're compressing for other reasons, like boosting volume or removing audio, and don't mind a larger file.",
                Prefs.ALLOW_SIZE_INCREASE, false));
        body.addView(Ui.divider(this, Brand.DIVIDER));
        // Language: Persian (default) / English. Restarts the task so every screen re-lays out.
        LinearLayout lr = Ui.vbox(this);
        int p = Ui.dp(this, 16); lr.setPaddingRelative(p, p, p, p);
        lr.addView(Ui.text(this, "Language", 14, 0xFFECECEC, 2));
        TextView cur = Ui.text(this, "", 12, Brand.ACCENT_LIGHT); LText.raw(cur, L.fa() ? "\u0641\u0627\u0631\u0633\u06cc" : "English");
        lr.addView(cur, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 4, 0, 0));
        Ui.clickable(lr, null);
        lr.setOnClickListener(v -> Ui.dialog(this).setTitle("Choose language")
                .setItems(new CharSequence[]{"\u0641\u0627\u0631\u0633\u06cc", "English"}, (d, w) -> {
                    boolean fa = w == 0; if (fa == L.fa()) return;
                    L.setFa(fa);
                    startActivity(new android.content.Intent(this, MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
                }).show());
        body.addView(lr);
        body.addView(Ui.divider(this, Brand.DIVIDER));
    }

    private View switchRow(String title, String desc, String key, boolean def) {
        LinearLayout row = Ui.hbox(this);
        int p = Ui.dp(this, 16); row.setPaddingRelative(p, p, p, p);
        LinearLayout t = Ui.vbox(this);
        t.addView(Ui.text(this, title, 14, 0xFFECECEC, 2));
        t.addView(Ui.text(this, desc, 12, Brand.MUTED), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 4, 0, 0));
        row.addView(t, Ui.lp(0, Ui.WRAP, 1f));
        SwitchMaterial sw = new SwitchMaterial(this);
        sw.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
        sw.setTrackTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{Brand.ACCENT, 0x55FFFFFF}));
        sw.setChecked(App.prefs().getBoolean(key, def));
        sw.setOnCheckedChangeListener((x, on) -> App.prefs().edit().putBoolean(key, on).apply());
        row.addView(sw, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 12, 0, 0, 0));
        row.setOnClickListener(v -> sw.toggle());
        return row;
    }

    // ---------------- FAQ ----------------
    private void faq(LinearLayout body) {
        int p = Ui.dp(this, 12); body.setPaddingRelative(p, p, p, p);
        body.addView(faqItem("Why doesn't the app work in the background?",
                "Android limits apps from doing background processing to save battery and resources. Turning off battery optimization for " + Brand.FULL_NAME
                        + " may help prevent it from being killed, but it's not a guarantee.\n\nTo do so, open settings, go to Battery > Battery Optimisation, search for "
                        + Brand.FULL_NAME + " in all apps, and turn off Battery Optimization for " + Brand.NAME + ".",
                "Open Settings", () -> openBatterySettings(this)));
        body.addView(faqItem("Why does my phone heat up when I compress a video?",
                "Video compression is a resource-intensive process that uses your phone's battery, RAM, and CPU.\nThis high usage of CPU can cause your phone to heat up.", null, null));
        body.addView(faqItem("Where can I find my compressed videos?",
                "Your compressed videos are saved inside the \"Movies/" + Brand.FOLDER + "\" folder, usually at the following location:\n\n" + Fmt.outDir().getAbsolutePath(), null, null));
        body.addView(faqItem("Why does it take a long time to compress some videos?",
                "The time it takes to compress a video depends on several factors, such as the video format, duration, file size, bitrate, and framerate. It also depends on your device's available resources, such as RAM and CPU speed. Larger and longer videos take more time to compress compared to smaller and shorter ones.\nIf your video file is too big, it may take a while to compress it.", null, null));
        body.addView(faqItem("Why are some videos not compressed or less compressed than others?",
                "The level of compression achieved when compressing a video depends on several factors. Some videos may not be capable of being compressed, or they may not be compressed as much as others. As a result, you may not see the same level of improvement in the size or quality of some videos as you do with others.", null, null));
        body.addView(faqItem("Why did I get \"Already Optimal\"?",
                "If the compressed file would end up almost as large as the original (97% or more), " + Brand.NAME
                        + " stops automatically and keeps your original, so you never get a bigger file. You can change this in Settings.", null, null));
    }

    private View faqItem(String q, String a, String button, Runnable action) {
        LinearLayout card = Ui.vbox(this);
        int p = Ui.dp(this, 14); card.setPaddingRelative(p, p, p, p);
        Ui.card(card, Brand.SURFACE);
        LinearLayout head = Ui.hbox(this);
        head.addView(Ui.text(this, q, 15, 0xFFFFFFFF, 1), Ui.lp(0, Ui.WRAP, 1f));
        ImageView chev = new ImageView(this); chev.setImageDrawable(Icons.of(this, Icons.CHEVRON, Brand.ON_SURFACE_VARIANT, 22));
        chev.setRotation(90);
        head.addView(chev, Ui.lp(Ui.dp(this, 24), Ui.dp(this, 24)));
        card.addView(head);
        LinearLayout ans = Ui.vbox(this);
        ans.addView(Ui.text(this, a, 14, Brand.ON_SURFACE_VARIANT), Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 10, 0, 0));
        if (button != null) {
            TextView btn = Ui.primary(this, button);
            btn.setOnClickListener(v -> action.run());
            ans.addView(btn, Ui.lpm(this, Ui.MATCH, Ui.dp(this, 46), 0, 12, 0, 0));
        }
        LinearLayout fb = Ui.hbox(this);
        fb.addView(Ui.text(this, "Was this helpful?", 12, Brand.MUTED), Ui.lp(0, Ui.WRAP, 1f));
        TextView yes = Ui.text(this, "Yes", 13, Brand.SECONDARY, 1), no = Ui.text(this, "No", 13, Brand.SECONDARY, 1);
        yes.setPaddingRelative(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        no.setPaddingRelative(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
        View.OnClickListener thanks = v -> { Ui.toast(this, "Thanks for your feedback!"); fb.setVisibility(View.GONE); };
        yes.setOnClickListener(thanks); no.setOnClickListener(thanks);
        fb.addView(yes); fb.addView(no);
        ans.addView(fb, Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 8, 0, 0));
        ans.setVisibility(View.GONE);
        card.addView(ans);
        card.setOnClickListener(v -> {
            boolean open = ans.getVisibility() != View.VISIBLE;
            ans.setVisibility(open ? View.VISIBLE : View.GONE);
            chev.animate().rotation(open ? 270 : 90).setDuration(200).start();
        });
        card.setLayoutParams(Ui.lpm(this, Ui.MATCH, Ui.WRAP, 0, 0, 0, 10));
        return card;
    }

    // ---------------- Privacy (offline page) ----------------
    private void privacy(LinearLayout body) {
        int p = Ui.dp(this, 20); body.setPaddingRelative(p, p, p, p);
        String[][] s = {
                {"Privacy Policy", ""},
                {"Your videos never leave your device", Brand.FULL_NAME + " compresses videos entirely on your phone. No video, thumbnail, file name or metadata is uploaded anywhere."},
                {"No internet access", "The app does not request the Internet permission, so it cannot send any data. There are no ads, analytics, crash reporters or trackers."},
                {"Permissions", "Video/storage access: to list and read the videos you choose.\nNotifications: to show compression status.\nForeground service and wake lock: to keep compressing while the screen is off.\nVibration: short feedback when a compression finishes."},
                {"Files", "Compressed videos are saved to Movies/" + Brand.FOLDER + ". Your original video is never modified; it is only deleted if you explicitly choose \"Delete original video\" and confirm."},
                {"Contact", "This is a personal build. Questions can be sent to the person who gave you the app."},
        };
        for (String[] x : s) {
            body.addView(Ui.text(this, x[0], x[1].isEmpty() ? 22 : 16, 0xFFFFFFFF, 1), Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 12, 0, 4));
            if (!x[1].isEmpty()) body.addView(Ui.text(this, x[1], 14, Brand.ON_SURFACE_VARIANT));
        }
    }

    // ---------------- Battery sheet ----------------
    static void openBatterySettings(Activity a) {
        try { a.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
        catch (Exception e) { Ui.toast(a, "Battery settings not found"); }
    }

    static void batterySheet(Activity a) {
        BottomSheetDialog d = new BottomSheetDialog(a);
        LinearLayout l = Ui.vbox(a);
        int p = Ui.dp(a, 20); l.setPaddingRelative(p, p, p, p);
        l.addView(Ui.text(a, "Background processing", 20, 0xFFFFFFFF, 1));
        l.addView(Ui.text(a, "Android OS limits apps from doing background processing to save battery and resources.\nThe system may kill " + Brand.FULL_NAME
                + " and compression will stop if you put the app in background, switch to another app or lock your device.", 14, Brand.ON_SURFACE_VARIANT), Ui.lpm(a, Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        l.addView(Ui.text(a, "Turning OFF battery optimization for " + Brand.NAME + " may help prevent it from being killed by the system, but it's still NOT a guarantee.\n\nTo do so, turn OFF battery optimization for "
                + Brand.FULL_NAME + " in settings.", 14, Brand.ON_SURFACE_VARIANT), Ui.lpm(a, Ui.MATCH, Ui.WRAP, 0, 12, 0, 0));
        TextView link = Ui.text(a, "Don't kill my app", 14, Brand.LINK, 1);
        link.setPaddingRelative(0, Ui.dp(a, 12), 0, Ui.dp(a, 12));
        link.setOnClickListener(v -> {
            try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://dontkillmyapp.com/"))); }
            catch (Exception e) { Ui.toast(a, "No application found to open url"); }
        });
        l.addView(link);
        TextView open = Ui.primary(a, "Open Settings");
        open.setOnClickListener(v -> { openBatterySettings(a); d.dismiss(); });
        l.addView(open, Ui.lpm(a, Ui.MATCH, Ui.dp(a, 52), 0, 8, 0, 10));
        TextView close = Ui.secondary(a, "Close");
        close.setOnClickListener(v -> d.dismiss());
        l.addView(close, Ui.lp(Ui.MATCH, Ui.dp(a, 52)));
        d.setContentView(l);
        d.show();
    }
}
