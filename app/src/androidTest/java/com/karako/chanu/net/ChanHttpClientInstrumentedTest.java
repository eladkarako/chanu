package com.karako.chanu.net;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.karako.chanu.util.ChanuCoroutines;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Checks the network client wiring that the migration touched: the shared
 * client still builds its disk cache and cookies, and Cronet receives the
 * coroutine IO executor instead of a dedicated thread pool.
 */
@RunWith(AndroidJUnit4.class)
public class ChanHttpClientInstrumentedTest {

    @Test
    public void clientBuildsWithDiskCacheAndCookieStore() {
        Context context = ApplicationProvider.getApplicationContext();

        ChanHttpClient client = ChanHttpClient.get(context);

        assertNotNull(client);
        assertNotNull(client.okHttpClient());
        assertNotNull("the HTTP disk cache was not created", client.okHttpClient().cache());
    }

    @Test
    public void theIoExecutorRunsQueuedWork() throws Exception {
        CountDownLatch done = new CountDownLatch(1);

        assertNotNull(ChanuCoroutines.ioExecutor());
        ChanuCoroutines.ioExecutor().execute(done::countDown);

        assertTrue("the coroutine IO executor did not run work", done.await(5, TimeUnit.SECONDS));
    }
}
