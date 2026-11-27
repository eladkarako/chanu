package com.karako.chanu.net;

import java.util.Collections;
import java.util.Map;

/**
 * Materialized HTTP response used by the API and posting layers.
 */
public class ChanHttpResponse {

    private final int code;
    private final byte[] body;
    private final String contentType;
    private final Map<String, String> headers;
    private final boolean fromCache;

    public ChanHttpResponse(int code, byte[] body, String contentType,
                            Map<String, String> headers, boolean fromCache) {
        this.code = code;
        this.body = body == null ? new byte[0] : body;
        this.contentType = contentType;
        this.headers = headers == null ? Collections.emptyMap() : headers;
        this.fromCache = fromCache;
    }

    public int getCode() {
        return code;
    }

    public byte[] getBody() {
        return body;
    }

    public String getBodyAsString() {
        return new String(body, java.nio.charset.StandardCharsets.UTF_8);
    }

    public String getContentType() {
        return contentType;
    }

    public String getHeader(String name) {
        if (headers == null || name == null) {
            return null;
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (name.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public boolean isFromCache() {
        return fromCache;
    }

    public boolean isSuccessful() {
        return code >= 200 && code < 300;
    }

    public boolean isNotModified() {
        return code == 304;
    }

    public boolean isJson() {
        return contentType != null && contentType.toLowerCase().contains("json");
    }
}
