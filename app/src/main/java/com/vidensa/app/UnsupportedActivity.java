package com.vidensa.app;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

/** UnsupportedDeviceActivity: shown when the FFmpeg native library cannot load. */
public class UnsupportedActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout c = Ui.vbox(this); c.setGravity(Gravity.CENTER);
        int p = Ui.dp(this, 32); c.setPaddingRelative(p, p, p, p);
        c.setBackgroundColor(Brand.ACCENT_DARK);
        ImageView logo = new ImageView(this); logo.setImageResource(R.mipmap.ic_launcher);
        c.addView(logo, Ui.lp(Ui.dp(this, 80), Ui.dp(this, 80)));
        TextView t = Ui.text(this, "Unsupported Device", 24, 0xFFFFFFFF, 1); t.setGravity(Gravity.CENTER);
        c.addView(t, Ui.lpm(this, Ui.WRAP, Ui.WRAP, 0, 16, 0, 8));
        TextView d = Ui.text(this, "Unfortunately, it seems that your device is not currently supported.\n\nWe are constantly working to expand our compatibility list to include a wider range of devices. Thank you for your understanding.", 14, Brand.ON_SURFACE_VARIANT);
        d.setGravity(Gravity.CENTER);
        c.addView(d);
        TextView exit = Ui.secondary(this, "Exit");
        exit.setOnClickListener(v -> finishAffinity());
        c.addView(exit, Ui.lpm(this, Ui.MATCH, Ui.dp(this, 52), 0, 32, 0, 0));
        setContentView(c);
    }
}
