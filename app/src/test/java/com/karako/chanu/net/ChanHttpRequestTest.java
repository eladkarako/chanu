package com.karako.chanu.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import okhttp3.MediaType;
import okhttp3.RequestBody;

import org.junit.Test;

/**
 * Pure JVM checks for the immutable request description used by the network
 * layer. These do not touch Android or the network.
 */
public class ChanHttpRequestTest {

    @Test
    public void getBuildsARequestWithDefaults() {
        ChanHttpRequest request = ChanHttpRequest.get("https://a.4cdn.org/g/catalog.json").build();

        assertEquals("https://a.4cdn.org/g/catalog.json", request.getUrl());
        assertEquals("GET", request.getMethod());
        assertTrue(request.isGet());
        assertFalse(request.isForceRefresh());
        assertTrue(request.getHeaders().isEmpty());
        assertNull(request.getBody());
    }

    @Test
    public void headersAreKeptInInsertionOrderAndLaterValuesWin() {
        ChanHttpRequest request = ChanHttpRequest.get("https://example.test/")
                .header("Accept", "application/json")
                .header("User-Agent", "Chanu/test")
                .header("Accept", "application/json; q=1")
                .build();

        assertEquals("application/json; q=1", request.getHeaders().get("Accept"));
        assertEquals("Chanu/test", request.getHeaders().get("User-Agent"));
        assertEquals(
                "[Accept, User-Agent]",
                request.getHeaders().keySet().toString()
        );
    }

    @Test
    public void nullHeaderNamesAndValuesAreIgnored() {
        ChanHttpRequest request = ChanHttpRequest.get("https://example.test/")
                .header(null, "value")
                .header("name", null)
                .build();

        assertTrue(request.getHeaders().isEmpty());
    }

    @Test
    public void headersMapCanBeCopiedInOneCall() {
        java.util.Map<String, String> source = new java.util.LinkedHashMap<>();
        source.put("If-None-Match", "\"abc\"");
        source.put("If-Modified-Since", "Wed, 21 Oct 2015 07:28:00 GMT");

        ChanHttpRequest request = ChanHttpRequest.get("https://example.test/")
                .headers(source)
                .build();

        assertEquals("\"abc\"", request.getHeaders().get("If-None-Match"));
        assertEquals("Wed, 21 Oct 2015 07:28:00 GMT", request.getHeaders().get("If-Modified-Since"));
    }

    @Test
    public void postKeepsItsBody() {
        RequestBody body = RequestBody.create(MediaType.parse("text/plain"), "payload");
        ChanHttpRequest request = ChanHttpRequest.post("https://example.test/post")
                .body(body)
                .build();

        assertEquals("POST", request.getMethod());
        assertFalse(request.isGet());
        assertSame(body, request.getBody());
    }

    @Test
    public void forceRefreshIsCarriedThrough() {
        ChanHttpRequest request = ChanHttpRequest.get("https://example.test/")
                .forceRefresh(true)
                .build();

        assertTrue(request.isForceRefresh());
    }
}
