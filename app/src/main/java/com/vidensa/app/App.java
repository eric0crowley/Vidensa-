package com.vidensa.app;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.SharedPreferences;
import androidx.appcompat.app.AppCompatDelegate;
import java.io.File;

/** Mirror of Proton's App.onCreate (minus analytics/ads/remote config: offline defaults are hard-coded). */
public class App extends Application {
    private static App inst;
    /** "a compression finished during this session" → reload lists (App.v in Proton). */
    public static volatile boolean reloadVideos;

    @Override public void onCreate() {
        super.onCreate();
        inst = this;
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        NotificationChannel ch = new NotificationChannel(Brand.CHANNEL_ID, Brand.FULL_NAME, NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        // Cosmic window background for every screen (content views stay transparent).
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(@androidx.annotation.NonNull android.app.Activity a, android.os.Bundle b) {
                float s = a instanceof MainActivity ? 1f : (a instanceof StatsActivity || a instanceof EntryActivity) ? 0.22f : 0.55f;
                a.getWindow().setBackgroundDrawable(new CosmosDrawable(a, s));
            }
            @Override public void onActivityPostCreated(@androidx.annotation.NonNull android.app.Activity a, android.os.Bundle b) {
                // Persian UI: whole window right-to-left (children inherit; START/END margins mirror).
                a.getWindow().getDecorView().setLayoutDirection(L.fa() ? android.view.View.LAYOUT_DIRECTION_RTL : android.view.View.LAYOUT_DIRECTION_LTR);
            }
            @Override public void onActivityStarted(@androidx.annotation.NonNull android.app.Activity a) {}
            @Override public void onActivityResumed(@androidx.annotation.NonNull android.app.Activity a) {}
            @Override public void onActivityPaused(@androidx.annotation.NonNull android.app.Activity a) {}
            @Override public void onActivityStopped(@androidx.annotation.NonNull android.app.Activity a) {}
            @Override public void onActivitySaveInstanceState(@androidx.annotation.NonNull android.app.Activity a, @androidx.annotation.NonNull android.os.Bundle b) {}
            @Override public void onActivityDestroyed(@androidx.annotation.NonNull android.app.Activity a) {}
        });
        File[] old = new File(getCacheDir(), "previews").listFiles();
        if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    public static App get() { return inst; }
    public static SharedPreferences prefs() { return inst.getSharedPreferences(Brand.PREFS, Context.MODE_PRIVATE); }
}
