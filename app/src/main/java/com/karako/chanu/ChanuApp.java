package com.karako.chanu;
import com.karako.chanu.R;
import com.karako.chanu.util.ResConfig;

import java.util.Locale;

import android.app.Application;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.preference.PreferenceManager;
import android.util.Log;

import com.karako.chanu.activity.SettingsActivity;
import com.karako.chanu.data.ChanFileStorage;
import com.karako.chanu.loader.ImageLoader;
import com.karako.chanu.service.NetworkProfileManager;

/**
 * Application entry point. Owns the process-wide image loader and performs lightweight
 * migrations that used to live in the bundled gallery application.
 */
public class ChanuApp extends Application {

    private static final boolean DEBUG = false;
    private static final String TAG = ChanuApp.class.getSimpleName();
    private static Locale locale = null;

    @Override
    public void onCreate() {
        super.onCreate();
        ImageLoader.getInstance().init(this);
        ChanFileStorage.migrateIfNecessary(getApplicationContext());
        forceLocaleIfConfigured();
        if (DEBUG) Log.i(TAG, "onCreate() activity=" + NetworkProfileManager.instance().getActivityId());
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (locale != null) {
            newConfig.setLocale(locale);
            Locale.setDefault(locale);
            getBaseContext().getResources().updateConfiguration(newConfig,
                    getBaseContext().getResources().getDisplayMetrics());
        }
    }

    private void forceLocaleIfConfigured() {
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(this);
        Configuration config = getBaseContext().getResources().getConfiguration();
        boolean forceEnglish = settings.getBoolean(SettingsActivity.PREF_FORCE_ENGLISH,
                ResConfig.bool(this, R.bool.pref_default_force_english));
        String lang = getString(R.string.pref_force_english_lang);
        if (forceEnglish && !"".equals(lang)
                && !config.getLocales().get(0).getLanguage().equals(lang)) {
            locale = new Locale(lang);
            Locale.setDefault(locale);
            config.setLocale(locale);
            getBaseContext().getResources().updateConfiguration(config,
                    getBaseContext().getResources().getDisplayMetrics());
        }
    }
}
