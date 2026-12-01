package com.karako.chanu;
import com.karako.chanu.R;
import com.karako.chanu.util.LocaleConfig;
import com.karako.chanu.util.ResConfig;

import android.app.Application;
import android.content.res.Configuration;
import android.util.Log;

import com.karako.chanu.data.ChanFileStorage;
import com.karako.chanu.loader.ImageLoader;
import com.karako.chanu.service.NetworkProfileManager;
import com.karako.chanu.util.ChanuCoroutines;

/**
 * Application entry point. Owns the process-wide image loader and performs lightweight
 * migrations that used to live in the bundled gallery application.
 */
public class ChanuApp extends Application {

    private static final boolean DEBUG = false;
    private static final String TAG = ChanuApp.class.getSimpleName();

    @Override
    public void onCreate() {
        super.onCreate();
        ImageLoader.getInstance().init(this);
        ChanuCoroutines.background(new Runnable() {
            @Override
            public void run() {
                ChanFileStorage.migrateIfNecessary(getApplicationContext());
            }
        });
        LocaleConfig.install(this);
        LocaleConfig.apply(this);
        if (DEBUG) Log.i(TAG, "onCreate() activity=" + NetworkProfileManager.instance().getActivityId());
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // Keep the in-app overrides after rotation or a system-language change.
        if (LocaleConfig.isFollowingSystem(this)) {
            LocaleConfig.onSystemConfigurationChanged(newConfig);
        }
        LocaleConfig.apply(this);
    }
}
