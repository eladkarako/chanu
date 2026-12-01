package com.karako.chanu.component;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.NotificationManager;
import android.content.Context;
import android.preference.PreferenceManager;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.karako.chanu.activity.SettingsActivity;
import com.karako.chanu.service.ThreadImageDownloadService;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Covers the download progress notification path that the coroutine-delayed
 * download retry now reaches from a background dispatcher.
 */
@RunWith(AndroidJUnit4.class)
public class NotificationProgressInstrumentedTest {

    private static final int NOTIFICATION_ID = 991234;
    private static final int STOPPED_NOTIFICATION_ID = 991235;
    private static final String BOARD = "g";
    private static final long THREAD_NO = 123456789L;

    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putBoolean(SettingsActivity.PREF_NOTIFICATIONS, true)
                .commit();
    }

    @After
    public void tearDown() {
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        manager.cancel(NOTIFICATION_ID);
        manager.cancel(STOPPED_NOTIFICATION_ID);
    }

    @Test
    public void progressUpdatesInsideTheThrottleWindowAreSkipped() {
        long now = System.currentTimeMillis();

        long unchanged = NotificationComponent.notifyDownloadUpdated(
                context, NOTIFICATION_ID, BOARD, THREAD_NO, 10, 1, now);

        assertEquals("a progress update inside the throttle window must be skipped",
                now, unchanged);
    }

    @Test
    public void progressUpdatesAfterTheThrottleWindowAdvanceTheTimestamp() {
        long oldUpdate = System.currentTimeMillis() - 60_000L;

        long advanced = NotificationComponent.notifyDownloadUpdated(
                context, NOTIFICATION_ID, BOARD, THREAD_NO, 10, 2, oldUpdate);

        assertTrue("a progress update after the throttle window must be posted",
                advanced > oldUpdate);
    }

    @Test
    public void scheduledAndCancelledDownloadsDoNotPostAfterStop() {
        NotificationComponent.notifyDownloadScheduled(context, STOPPED_NOTIFICATION_ID, BOARD, THREAD_NO);

        ThreadImageDownloadService.cancelDownload(context, STOPPED_NOTIFICATION_ID);

        long now = System.currentTimeMillis();
        long unchanged = NotificationComponent.notifyDownloadUpdated(
                context, STOPPED_NOTIFICATION_ID, BOARD, THREAD_NO, 10, 3, now - 60_000L);

        assertEquals("a stopped download must not refresh its progress notification",
                now - 60_000L, unchanged);
    }
}
