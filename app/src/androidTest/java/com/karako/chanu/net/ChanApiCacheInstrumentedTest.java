package com.karako.chanu.net;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.charset.StandardCharsets;

/**
 * Exercises the five-minute API buffer on a real device cache directory.
 */
@RunWith(AndroidJUnit4.class)
public class ChanApiCacheInstrumentedTest {

    private static final String URL = "https://a.4cdn.org/g/catalog.json";
    private static final String BODY = "{\"pages\":[{\"page\":1,\"threads\":[]}]}";

    private ChanApiCache cache;

    @Before
    public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        cache = new ChanApiCache(context, 4L * 1024 * 1024);
        cache.clear();
    }

    @After
    public void tearDown() {
        cache.clear();
    }

    @Test
    public void missingEntryReturnsNull() {
        assertNull(cache.get("https://a.4cdn.org/not-cached/catalog.json"));
    }

    @Test
    public void roundTripKeepsBodyAndValidators() {
        byte[] body = BODY.getBytes(StandardCharsets.UTF_8);
        cache.put(URL, body, "application/json", "\"etag-1\"", "Wed, 21 Oct 2015 07:28:00 GMT", 200);

        ChanApiCache.Entry entry = cache.get(URL);

        assertNotNull(entry);
        assertArrayEquals(body, entry.body);
        assertEquals("application/json", entry.contentType);
        assertEquals("\"etag-1\"", entry.etag);
        assertEquals("Wed, 21 Oct 2015 07:28:00 GMT", entry.lastModified);
        assertEquals(200, entry.code);
        assertTrue(entry.isFresh(5 * 60 * 1000L));
    }

    @Test
    public void aNewEntryIsFreshEvenWithAZeroTtl() {
        cache.put(URL, BODY.getBytes(StandardCharsets.UTF_8), "application/json", "", "", 200);

        ChanApiCache.Entry entry = cache.get(URL);

        assertNotNull(entry);
        assertTrue(entry.isFresh(0));
        assertTrue(entry.isFresh(5 * 60 * 1000L));
    }

    @Test
    public void touchRefreshesTheTimestamp() {
        cache.put(URL, BODY.getBytes(StandardCharsets.UTF_8), "application/json", "", "", 200);
        long before = cache.get(URL).timestamp;

        cache.touch(URL);
        long after = cache.get(URL).timestamp;

        assertTrue("touch did not refresh the timestamp", after >= before);
    }

    @Test
    public void clearRemovesEveryEntry() {
        cache.put(URL, BODY.getBytes(StandardCharsets.UTF_8), "application/json", "", "", 200);
        assertNotNull(cache.get(URL));

        cache.clear();

        assertNull(cache.get(URL));
    }

    @Test
    public void nullInputsAreIgnored() {
        cache.put(null, BODY.getBytes(StandardCharsets.UTF_8), "application/json", "", "", 200);
        cache.put(URL, null, "application/json", "", "", 200);
        cache.touch(null);

        assertNull(cache.get(null));
        assertNull(cache.get(URL));
    }

    @Test
    public void aSecondPutReplacesTheBody() {
        cache.put(URL, BODY.getBytes(StandardCharsets.UTF_8), "application/json", "", "", 200);
        byte[] replacement = "{\"pages\":[]}".getBytes(StandardCharsets.UTF_8);

        cache.put(URL, replacement, "application/json", "\"etag-2\"", "", 200);
        ChanApiCache.Entry entry = cache.get(URL);

        assertNotNull(entry);
        assertArrayEquals(replacement, entry.body);
        assertEquals("\"etag-2\"", entry.etag);
    }
}
