package com.karako.chanu.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.os.Looper;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Proves the coroutine entry points keep blocking work off the main thread and
 * deliver UI work back on it. This is the contract every migrated call site
 * relies on.
 */
@RunWith(AndroidJUnit4.class)
public class ChanuCoroutinesInstrumentedTest {

    @Test
    public void backgroundRunsOffTheMainThread() throws Exception {
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicReference<Thread> thread = new AtomicReference<>();
        final AtomicBoolean onMain = new AtomicBoolean(true);

        ChanuCoroutines.background(() -> {
            thread.set(Thread.currentThread());
            onMain.set(Looper.myLooper() == Looper.getMainLooper());
            done.countDown();
        });

        assertTrue("background work did not finish", done.await(5, TimeUnit.SECONDS));
        assertNotNull(thread.get());
        assertFalse("background work ran on the main thread", onMain.get());
    }

    @Test
    public void backgroundThenMainDeliversOnTheMainThread() throws Exception {
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicBoolean workRan = new AtomicBoolean(false);
        final AtomicBoolean doneOnMain = new AtomicBoolean(false);

        ChanuCoroutines.backgroundThenMain(
                () -> workRan.set(true),
                () -> {
                    doneOnMain.set(Looper.myLooper() == Looper.getMainLooper());
                    done.countDown();
                });

        assertTrue("main-thread callback did not finish", done.await(5, TimeUnit.SECONDS));
        assertTrue("background work never ran", workRan.get());
        assertTrue("done callback did not run on the main thread", doneOnMain.get());
    }

    @Test
    public void delayMainWaitsThenRunsOnTheMainThread() throws Exception {
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicLong elapsed = new AtomicLong();
        final AtomicBoolean onMain = new AtomicBoolean(false);
        final long start = System.currentTimeMillis();

        ChanuCoroutines.delayMain(150, () -> {
            elapsed.set(System.currentTimeMillis() - start);
            onMain.set(Looper.myLooper() == Looper.getMainLooper());
            done.countDown();
        });

        assertTrue("delayed work did not finish", done.await(5, TimeUnit.SECONDS));
        assertTrue("delayMain fired too early: " + elapsed.get() + " ms", elapsed.get() >= 100);
        assertTrue("delayed work did not run on the main thread", onMain.get());
    }

    @Test
    public void cancellingADelayedJobPreventsItFromRunning() throws Exception {
        final AtomicBoolean ran = new AtomicBoolean(false);
        kotlinx.coroutines.Job job = ChanuCoroutines.delayMain(250, () -> ran.set(true));

        ChanuCoroutines.cancel(job);
        Thread.sleep(600);

        assertFalse("a cancelled delayed job still ran", ran.get());
    }

    @Test
    public void parallelMapVisitsEveryItemAndPreservesOrder() {
        List<Integer> input = Arrays.asList(1, 2, 3, 4, 5, 6);

        List<String> result = ChanuCoroutines.parallelMap(input, value -> "v" + value);

        assertEquals(Arrays.asList("v1", "v2", "v3", "v4", "v5", "v6"), result);
    }
}
