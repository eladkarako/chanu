package com.karako.chanu;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Fragment;
import android.preference.PreferenceScreen;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.karako.chanu.activity.AboutActivity;
import com.karako.chanu.fragment.AboutFragment;

import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Runtime check for the About screen after the credits and store-cleanup pass.
 *
 * <p>The source suite already proves that every {@code linkPreference(...)} key
 * exists in {@code about_preferences.xml}; this test inflates the real screen on
 * a device, so a missing string, a broken preference category or a removed key
 * that is still linked fails here as well.</p>
 */
@RunWith(AndroidJUnit4.class)
public class AboutActivityInstrumentedTest {

    @Test
    public void showsCreditsAndNoStoreEntry() {
        try (ActivityScenario<AboutActivity> scenario = ActivityScenario.launch(AboutActivity.class)) {
            scenario.onActivity(activity -> {
                activity.getFragmentManager().executePendingTransactions();
                Fragment fragment = activity.getFragmentManager()
                        .findFragmentById(android.R.id.content);
                assertTrue("AboutFragment was not added", fragment instanceof AboutFragment);

                PreferenceScreen screen = ((AboutFragment) fragment).getPreferenceScreen();
                assertNotNull("the preference screen did not inflate", screen);

                assertNotNull("the rebuild credit is missing",
                        screen.findPreference("pref_about_credit_rebuild"));
                assertNotNull("the original-creator credit is missing",
                        screen.findPreference("pref_about_credit_original"));
                assertNotNull("the Glide credit is missing",
                        screen.findPreference("pref_about_data_glide"));

                assertNull("the legacy Chanapps Store entry survived",
                        screen.findPreference("pref_about_store_chanapps"));
                assertNull("the legacy purchase category survived",
                        screen.findPreference("pref_about_developer_category"));
            });
        }
    }
}
