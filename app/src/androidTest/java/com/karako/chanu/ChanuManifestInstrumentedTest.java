package com.karako.chanu;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.List;

/**
 * Checks the wiring that only exists on a device: the application class, the
 * exported deep link and the generated language list.
 */
@RunWith(AndroidJUnit4.class)
public class ChanuManifestInstrumentedTest {

    private final Context context = ApplicationProvider.getApplicationContext();

    @Test
    public void applicationClassIsChanuApp() {
        assertTrue(context.getApplicationContext() instanceof ChanuApp);
        assertNotNull(context.getPackageName());
    }

    @Test
    public void boardDeepLinkResolvesToStartupActivity() {
        Intent intent = new Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://boards.4chan.org/popular/")
        );

        ResolveInfo resolved = context.getPackageManager().resolveActivity(intent, 0);

        assertNotNull("The 4chan deep link did not resolve", resolved);
        assertEquals(
                "com.karako.chanu.activity.StartupActivity",
                resolved.activityInfo.name
        );
    }

    @Test
    public void generatedLanguageListContainsRealLanguagesOnly() {
        String[] tags = context.getResources().getStringArray(R.array.supported_language_tags);
        List<String> values = Arrays.asList(tags);

        assertTrue("The generated language list is empty", values.size() >= 2);
        assertTrue(values.contains("en"));
        assertTrue(values.contains("de"));
        assertTrue(values.contains("ja"));

        // values-land and values-sw600dp must not become language tags.
        for (String tag : values) {
            assertTrue("Unexpected language tag: " + tag, tag.matches("[a-z]{2,3}(-[A-Z]{2})?"));
        }
    }
}
