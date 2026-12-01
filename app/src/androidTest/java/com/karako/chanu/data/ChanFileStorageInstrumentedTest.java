package com.karako.chanu.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.preference.PreferenceManager;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.karako.chanu.activity.SettingsActivity;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;

/**
 * Exercises the disk paths that the coroutine migration moved off the UI
 * thread: the download folder, thread serialization and the startup migration.
 */
@RunWith(AndroidJUnit4.class)
public class ChanFileStorageInstrumentedTest {

    private static final String BOARD = "zz";
    private static final long THREAD_NO = 987654321L;

    private final Context context = ApplicationProvider.getApplicationContext();

    @After
    public void tearDown() {
        File file = ChanFileStorage.getThreadDataFile(context, BOARD, THREAD_NO);
        if (file != null) {
            file.delete();
        }
    }

    @Test
    public void downloadFolderIsCreatedAndWritable() {
        File folder = ChanFileStorage.getDownloadFolder(context, BOARD, THREAD_NO, true);

        assertNotNull(folder);
        assertTrue("download folder was not created: " + folder, folder.isDirectory());
        assertTrue("download folder is not writable: " + folder, folder.canWrite());
    }

    @Test
    public void storedThreadIsWrittenToDiskAndReloads() throws Exception {
        ChanThread thread = new ChanThread();
        thread.board = BOARD;
        thread.no = THREAD_NO;
        thread.lastFetched = System.currentTimeMillis() / 1000L;
        thread.posts = new ChanPost[0];
        thread.viewPosition = 7;
        thread.viewOffset = 42;

        ChanFileStorage.storeThreadData(context, thread);

        File file = ChanFileStorage.getThreadDataFile(context, BOARD, THREAD_NO);
        assertNotNull(file);
        assertTrue("thread file was not written: " + file, file.exists());
        assertTrue("thread file is empty: " + file, file.length() > 0);

        ChanThread loaded = ChanFileStorage.loadThreadData(context, BOARD, THREAD_NO);
        assertNotNull(loaded);
        assertEquals(THREAD_NO, loaded.no);
        assertEquals(7, loaded.viewPosition);
        assertEquals(42, loaded.viewOffset);
    }

    @Test
    public void downloadFolderFollowsTheConfiguredGrouping() {
        File base = new File(context.getExternalFilesDir(null), "chanu-download-test");
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putString(SettingsActivity.PREF_DOWNLOAD_LOCATION, base.getAbsolutePath())
                .putString(SettingsActivity.PREF_DOWNLOAD_IMAGES,
                        SettingsActivity.DownloadImages.PER_THREAD.toString())
                .commit();
        try {
            File perThread = ChanFileStorage.getDownloadFolder(context, BOARD, THREAD_NO, false);
            assertTrue("PER_THREAD should append /" + BOARD + "_" + THREAD_NO + " but was " + perThread,
                    perThread.getAbsolutePath().endsWith(File.separator + BOARD + "_" + THREAD_NO));

            PreferenceManager.getDefaultSharedPreferences(context)
                    .edit()
                    .putString(SettingsActivity.PREF_DOWNLOAD_IMAGES,
                            SettingsActivity.DownloadImages.STANDARD.toString())
                    .commit();
            File single = ChanFileStorage.getDownloadFolder(context, BOARD, THREAD_NO, true);
            assertEquals("a single image goes straight into the configured folder",
                    base.getAbsolutePath(), single.getAbsolutePath());
        } finally {
            PreferenceManager.getDefaultSharedPreferences(context)
                    .edit()
                    .remove(SettingsActivity.PREF_DOWNLOAD_LOCATION)
                    .remove(SettingsActivity.PREF_DOWNLOAD_IMAGES)
                    .commit();
        }
    }

    @Test
    public void startupMigrationCanRunTwice() {
        ChanFileStorage.migrateIfNecessary(context);
        ChanFileStorage.migrateIfNecessary(context);
    }
}
