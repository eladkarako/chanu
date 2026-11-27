package com.karako.chanu.net;

import java.util.LinkedHashMap;
import java.util.Map;

import okhttp3.RequestBody;

/**
 * Immutable description of an outgoing HTTP request.
 */
public class ChanHttpRequest {

    private final String url;
    private final String method;
    private final Map<String, String> headers;
    private final RequestBody body;
    private final boolean forceRefresh;

    private ChanHttpRequest(Builder builder) {
        this.url = builder.url;
        this.method = builder.method;
        this.headers = builder.headers;
        this.body = builder.body;
        this.forceRefresh = builder.forceRefresh;
    }

    public String getUrl() {
        return url;
    }

    public String getMethod() {
        return method;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public RequestBody getBody() {
        return body;
    }

    public boolean isForceRefresh() {
        return forceRefresh;
    }

    public boolean isGet() {
        return "GET".equals(method);
    }

    public static Builder get(String url) {
        return new Builder(url, "GET");
    }

    public static Builder post(String url) {
        return new Builder(url, "POST");
    }

    public static class Builder {
        private final String url;
        private final String method;
        private final Map<String, String> headers = new LinkedHashMap<>();
        private RequestBody body;
        private boolean forceRefresh;

        Builder(String url, String method) {
            this.url = url;
            this.method = method;
        }

        public Builder header(String name, String value) {
            if (name != null && value != null) {
                headers.put(name, value);
            }
            return this;
        }

        public Builder headers(Map<String, String> values) {
            if (values != null) {
                headers.putAll(values);
            }
            return this;
        }

        public Builder body(RequestBody body) {
            this.body = body;
            return this;
        }

        public Builder forceRefresh(boolean forceRefresh) {
            this.forceRefresh = forceRefresh;
            return this;
        }

        public ChanHttpRequest build() {
            return new ChanHttpRequest(this);
        }
    }
}
