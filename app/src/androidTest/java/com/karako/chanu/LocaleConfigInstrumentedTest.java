package com.karako.chanu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Process;
import android.preference.PreferenceManager;
import android.view.View;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.karako.chanu.util.LocaleConfig;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Locale;

/**
 * Long end-to-end check for the "System default (matching system language)"
 * option.
 *
 * <p>A real device-language change is delivered by the framework as
 * {@link Application#onConfigurationChanged(Configuration)}. This test feeds the
 * same callback a configuration for another shipped language and then asserts,
 * step by step, that Chanu's resources, {@link Locale#getDefault()} and layout
 * direction follow it while the process, the {@link Application} instance and
 * the user's explicit overrides all stay intact.</p>
 *
 * <p>The test never restarts the process: the PID and the application instance
 * are captured before the first change and compared at the end. It also covers
 * the two override modes, so a regression where "System default" stops
 * following the device, or where an explicit language is clobbered by a device
 * change, fails here.</p>
 */
@RunWith(AndroidJUnit4.class)
public class LocaleConfigInstrumentedTest {

    private Context context;
    private SharedPreferences preferences;
    private Configuration originalConfiguration;
    private String originalLanguage;
    private String originalDirection;
    private Locale originalLocale;

    @Before
    public void captureOriginalState() {
        context = ApplicationProvider.getApplicationContext();
        preferences = PreferenceManager.getDefaultSharedPreferences(context);
        originalConfiguration = new Configuration(context.getResources().getConfiguration());
        originalLanguage = preferences.getString(
                LocaleConfig.PREF_LANGUAGE, LocaleConfig.LANGUAGE_SYSTEM);
        originalDirection = preferences.getString(
                LocaleConfig.PREF_LAYOUT_DIRECTION, LocaleConfig.DIRECTION_AUTO);
        originalLocale = Locale.getDefault();
    }

    @After
    public void restoreOriginalState() {
        preferences.edit()
                .putString(LocaleConfig.PREF_LANGUAGE, originalLanguage)
                .putString(LocaleConfig.PREF_LAYOUT_DIRECTION, originalDirection)
                .commit();
        ((ChanuApp) context).onConfigurationChanged(originalConfiguration);
        Locale.setDefault(originalLocale);
    }

    @Test
    public void deviceLanguageChangeIsFollowedWithoutProcessRestart() {
        ChanuApp application = (ChanuApp) context;
        Application applicationInstance = ApplicationProvider.getApplicationContext();
        int pidBefore = Process.myPid();

        // The XML defaults are the "follow the device" values, and a fresh
        // install therefore follows the phone language.
        assertEquals("the language default must be the system language",
                LocaleConfig.LANGUAGE_SYSTEM, context.getString(R.string.pref_default_language));
        assertEquals("the direction default must match the language",
                LocaleConfig.DIRECTION_AUTO, context.getString(R.string.pref_default_layout_direction));
        preferences.edit()
                .putString(LocaleConfig.PREF_LANGUAGE, LocaleConfig.LANGUAGE_SYSTEM)
                .putString(LocaleConfig.PREF_LAYOUT_DIRECTION, LocaleConfig.DIRECTION_AUTO)
                .commit();
        assertTrue("Chanu must follow the device in the default mode",
                LocaleConfig.isFollowingSystem(context));

        // A context pinned to a locale is the oracle for what the app should show.
        Context english = localized(Locale.ENGLISH);
        Context german = localized(Locale.GERMAN);
        Context spanish = localized(Locale.forLanguageTag("es"));
        Context french = localized(Locale.forLanguageTag("fr"));
        Context hebrew = localized(Locale.forLanguageTag("iw"));

        String englishSettings = english.getString(R.string.settings_menu);
        String germanSettings = german.getString(R.string.settings_menu);
        String spanishSettings = spanish.getString(R.string.settings_menu);
        String frenchSettings = french.getString(R.string.settings_menu);
        String hebrewSettings = hebrew.getString(R.string.settings_menu);
        assertNotEquals("the German oracle is not translated", englishSettings, germanSettings);
        assertNotEquals("the Spanish oracle is not translated", englishSettings, spanishSettings);
        assertNotEquals("the French oracle is not translated", englishSettings, frenchSettings);
        assertNotEquals("the Hebrew oracle is not translated", englishSettings, hebrewSettings);

        // Step 1: the device switches to German. Chanu follows it.
        application.onConfigurationChanged(configurationWith(Locale.GERMAN));
        assertEquals("de", activeLanguage(application));
        assertEquals(germanSettings, application.getString(R.string.settings_menu));
        assertEquals("de", Locale.getDefault().getLanguage());

        // Step 2: the device switches to Spanish. No restart, no stale cache.
        application.onConfigurationChanged(configurationWith(Locale.forLanguageTag("es")));
        assertEquals("es", activeLanguage(application));
        assertEquals(spanishSettings, application.getString(R.string.settings_menu));
        assertEquals("es", Locale.getDefault().getLanguage());

        // Step 3: the device switches to Hebrew. The layout flips to RTL because
        // the direction preference is still "matching language".
        application.onConfigurationChanged(configurationWith(Locale.forLanguageTag("iw")));
        assertEquals(hebrewSettings, application.getString(R.string.settings_menu));
        assertEquals("Hebrew must flip the automatic layout to RTL",
                View.LAYOUT_DIRECTION_RTL,
                application.getResources().getConfiguration().getLayoutDirection());

        // Step 4: an explicit language override must win over device changes.
        preferences.edit().putString(LocaleConfig.PREF_LANGUAGE, "fr").commit();
        application.onConfigurationChanged(configurationWith(Locale.GERMAN));
        assertEquals("fr", activeLanguage(application));
        assertEquals(frenchSettings, application.getString(R.string.settings_menu));
        assertEquals("an explicit language must survive a device change",
                "fr", Locale.getDefault().getLanguage());

        // Step 5: going back to "System default" resumes following the device.
        preferences.edit().putString(LocaleConfig.PREF_LANGUAGE, LocaleConfig.LANGUAGE_SYSTEM).commit();
        application.onConfigurationChanged(configurationWith(Locale.GERMAN));
        assertEquals("de", activeLanguage(application));
        assertEquals(germanSettings, application.getString(R.string.settings_menu));

        // Step 6: an explicit LTR override keeps a left-to-right layout even for
        // a right-to-left language.
        preferences.edit()
                .putString(LocaleConfig.PREF_LANGUAGE, LocaleConfig.LANGUAGE_SYSTEM)
                .putString(LocaleConfig.PREF_LAYOUT_DIRECTION, LocaleConfig.DIRECTION_LTR)
                .commit();
        application.onConfigurationChanged(configurationWith(Locale.forLanguageTag("iw")));
        assertEquals(hebrewSettings, application.getString(R.string.settings_menu));
        assertEquals("an explicit LTR override must beat the language",
                View.LAYOUT_DIRECTION_LTR,
                application.getResources().getConfiguration().getLayoutDirection());

        // Step 7: and an explicit RTL override flips an LTR language.
        preferences.edit()
                .putString(LocaleConfig.PREF_LANGUAGE, "en")
                .putString(LocaleConfig.PREF_LAYOUT_DIRECTION, LocaleConfig.DIRECTION_RTL)
                .commit();
        application.onConfigurationChanged(configurationWith(Locale.GERMAN));
        assertEquals("en", activeLanguage(application));
        assertEquals(englishSettings, application.getString(R.string.settings_menu));
        assertEquals("an explicit RTL override must beat the language",
                View.LAYOUT_DIRECTION_RTL,
                application.getResources().getConfiguration().getLayoutDirection());

        // Step 8: the whole sequence happened in the same process and the same
        // Application object, which is what "without restart" means here.
        assertEquals("the process must not be restarted", pidBefore, Process.myPid());
        assertSame("the Application instance must survive",
                applicationInstance, ApplicationProvider.getApplicationContext());

        // Recreating the (empty) activity back stack must be a harmless no-op.
        LocaleConfig.recreateAll();
        assertEquals(pidBefore, Process.myPid());
    }

    private Configuration configurationWith(Locale locale) {
        Configuration configuration = new Configuration(originalConfiguration);
        configuration.setLocale(locale);
        return configuration;
    }

    private Context localized(Locale locale) {
        return context.createConfigurationContext(configurationWith(locale));
    }

    private static String activeLanguage(Context context) {
        return context.getResources().getConfiguration().getLocales().get(0).getLanguage();
    }
}
