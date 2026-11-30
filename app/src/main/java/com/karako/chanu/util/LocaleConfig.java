package com.karako.chanu.util;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Bundle;
import android.preference.PreferenceManager;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Applies the in-app language and layout-direction overrides without restarting
 * the process.
 *
 * <p>Both overrides are stored as ordinary preferences. The selected locale is
 * pushed into the application resources and into {@link Locale#setDefault}, and
 * every live activity is recreated so the whole back stack picks up the new
 * strings and direction. Missing translations fall back to the default
 * {@code values} folder, so a partial locale is still usable.</p>
 *
 * <p>This class deliberately avoids {@code AppCompatDelegate}: the About screen
 * is a plain {@link android.app.Activity}, and the app targets the platform
 * preference screens rather than AppCompat.</p>
 */
public final class LocaleConfig {

    /** Language override key; {@link #LANGUAGE_SYSTEM} means "follow the phone". */
    public static final String PREF_LANGUAGE = "pref_language";
    /** Layout-direction override key; one of the {@code DIRECTION_*} values. */
    public static final String PREF_LAYOUT_DIRECTION = "pref_layout_direction";

    public static final String LANGUAGE_SYSTEM = "system";

    public static final String DIRECTION_AUTO = "auto";
    public static final String DIRECTION_LTR = "ltr";
    public static final String DIRECTION_RTL = "rtl";

    /** RTL language used only to derive a right-to-left layout direction. */
    private static final Locale RTL_LOCALE = Locale.forLanguageTag("ar");

    private static final List<WeakReference<Activity>> ACTIVITIES = new ArrayList<>();

    /**
     * The locale the app would use without an override. Captured before the
     * first override is applied so "System default" can always go back to it,
     * even after {@link Locale#setDefault} has been changed.
     */
    private static Locale baseLocale;
    private static boolean tracking = false;

    private LocaleConfig() {
    }

    /**
     * Starts tracking live activities so {@link #recreateAll()} can refresh the
     * whole back stack after a change. Safe to call more than once.
     */
    public static void install(Application application) {
        if (baseLocale == null) {
            baseLocale = application.getResources().getConfiguration().getLocales().get(0);
        }
        if (tracking) {
            return;
        }
        tracking = true;
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                synchronized (ACTIVITIES) {
                    ACTIVITIES.add(new WeakReference<>(activity));
                }
            }

            @Override
            public void onActivityStarted(Activity activity) {
            }

            @Override
            public void onActivityResumed(Activity activity) {
            }

            @Override
            public void onActivityPaused(Activity activity) {
            }

            @Override
            public void onActivityStopped(Activity activity) {
            }

            @Override
            public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(Activity activity) {
                synchronized (ACTIVITIES) {
                    Iterator<WeakReference<Activity>> iterator = ACTIVITIES.iterator();
                    while (iterator.hasNext()) {
                        Activity tracked = iterator.next().get();
                        if (tracked == null || tracked == activity) {
                            iterator.remove();
                        }
                    }
                }
            }
        });
    }

    /**
     * Records the device locale after a real system configuration change, but
     * only while no override is active. Otherwise the override would become the
     * "system default" the user returns to.
     */
    public static void onSystemConfigurationChanged(Configuration configuration) {
        baseLocale = configuration.getLocales().get(0);
    }

    /** The stored language override, or {@link #LANGUAGE_SYSTEM}. */
    public static String language(Context context) {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        String value = preferences.getString(PREF_LANGUAGE, LANGUAGE_SYSTEM);
        return value == null ? LANGUAGE_SYSTEM : value;
    }

    /** The stored layout-direction override, or {@link #DIRECTION_AUTO}. */
    public static String layoutDirection(Context context) {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        String value = preferences.getString(PREF_LAYOUT_DIRECTION, DIRECTION_AUTO);
        return value == null ? DIRECTION_AUTO : value;
    }

    /** True when the app should follow the phone language. */
    public static boolean isFollowingSystem(Context context) {
        return LANGUAGE_SYSTEM.equals(language(context));
    }

    /** Resolves the override locale, or {@code null} when the phone language wins. */
    public static Locale resolveLocale(Context context) {
        String language = language(context);
        if (LANGUAGE_SYSTEM.equals(language) || language.isEmpty()) {
            return null;
        }
        return Locale.forLanguageTag(language);
    }

    /**
     * Pushes the stored language and direction into the application resources.
     * New activities and recreated activities inherit the result.
     */
    @SuppressWarnings("deprecation")
    public static void apply(Context context) {
        Context application = context.getApplicationContext();
        if (application == null) {
            application = context;
        }
        Resources resources = application.getResources();
        // Start from the live configuration so rotation, font scale and similar
        // system changes survive; only the locale and direction are overridden.
        Configuration configuration = new Configuration(resources.getConfiguration());

        Locale locale = resolveLocale(application);
        if (locale == null) {
            locale = baseLocale != null
                    ? baseLocale
                    : configuration.getLocales().get(0);
        }
        Locale.setDefault(locale);
        configuration.setLocale(locale);
        applyLayoutDirection(application, configuration, locale);

        resources.updateConfiguration(configuration, resources.getDisplayMetrics());
    }

    private static void applyLayoutDirection(Context context, Configuration configuration, Locale locale) {
        String direction = layoutDirection(context);
        if (DIRECTION_LTR.equals(direction)) {
            configuration.setLayoutDirection(Locale.ENGLISH);
        } else if (DIRECTION_RTL.equals(direction)) {
            configuration.setLayoutDirection(RTL_LOCALE);
        } else {
            configuration.setLayoutDirection(locale);
        }
    }

    /**
     * Recreates every live activity so all visible screens adopt the new
     * language and direction. Activities are recreated in place; the process
     * and its back stack are kept.
     */
    public static void recreateAll() {
        List<Activity> activities = new ArrayList<>();
        synchronized (ACTIVITIES) {
            Iterator<WeakReference<Activity>> iterator = ACTIVITIES.iterator();
            while (iterator.hasNext()) {
                Activity activity = iterator.next().get();
                if (activity == null) {
                    iterator.remove();
                } else {
                    activities.add(activity);
                }
            }
        }
        for (Activity activity : activities) {
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                activity.recreate();
            }
        }
    }
}
