package com.example.tecapp;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;

/**
 * Base for every screen: applies the app's own light/dark choice (light by default), independent
 * of the phone's system setting. Colors and the theme come from values/ (light) or values-night/.
 */
public abstract class ThemedActivity extends Activity {

    private static final String PREFS = "appearance";
    private static final String KEY_DARK = "dark";

    static boolean isDark(Context context) {
        return context.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_DARK, false);
    }

    /** Saves the choice and redraws this screen in it; other screens pick it up when opened. */
    void setDark(boolean dark) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_DARK, dark).apply();
        recreate();
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        Configuration override = new Configuration();
        override.uiMode = (base.getResources().getConfiguration().uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (isDark(base) ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        applyOverrideConfiguration(override);
    }
}
