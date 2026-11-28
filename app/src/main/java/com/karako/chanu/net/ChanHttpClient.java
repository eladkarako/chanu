package com.karako.chanu.net;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import com.karako.chanu.BuildConfig;
import com.karako.chanu.data.PersistentCookieStore;

import org.chromium.net.CronetEngine;
import org.chromium.net.UrlRequest;
import org.chromium.net.UrlResponseInfo;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.Cache;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.brotli.BrotliInterceptor;

/**
 * Central HTTP stack for Chanu.
 *
 * <p>OkHttp handles posting, image downloads and the fallback path. Cronet is used for
 * API GETs when selected in settings, which enables HTTP/3 over QUIC. All API responses
 * flow through {@link ChanApiCache} so identical requests within the TTL never leave the
 * device.</p>
 *
 * <p>Both transports compress responses: Cronet is configured with Brotli, HTTP/2 and
 * QUIC, and OkHttp is wrapped with {@code BrotliInterceptor} so the fallback and image
 * downloads also request {@code Accept-Encoding: br, gzip}. Smaller bodies matter on
 * metered mobile connections and make the five-minute API cache hold more entries.</p>
 */
public class ChanHttpClient {

    private static final String TAG = ChanHttpClient.class.getSimpleName();
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private static volatile ChanHttpClient instance;

    private final Context context;
    private final PersistentCookieStore cookieStore;
    private final ChanApiCache apiCache;
    private final OkHttpClient okHttpClient;
    /** Lazily built copy of {@link #okHttpClient} that also negotiates Brotli. */
    private volatile OkHttpClient brotliOkHttpClient;

    private volatile CronetEngine cronetEngine;
    private volatile boolean cronetFailed;

    private static final ExecutorService CRONET_EXECUTOR = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "chanu-cronet");
        thread.setDaemon(true);
        return thread;
    });

    private ChanHttpClient(Context context) {
        this.context = context.getApplicationContext();
        this.cookieStore = new PersistentCookieStore(this.context);
        this.apiCache = new ChanApiCache(this.context,
                ChanNetworkSettings.getApiCacheMaxBytes(this.context));

        File httpCacheDir = new File(this.context.getCacheDir(), "http_cache");
        Cache cache = new Cache(httpCacheDir, ChanNetworkSettings.getHttpCacheBytes(this.context));

        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .cookieJar(cookieStore)
                .cache(cache)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .connectTimeout(ChanNetworkSettings.getConnectTimeoutMs(this.context), TimeUnit.MILLISECONDS)
                .readTimeout(ChanNetworkSettings.getReadTimeoutMs(this.context), TimeUnit.MILLISECONDS)
                .writeTimeout(ChanNetworkSettings.getReadTimeoutMs(this.context), TimeUnit.MILLISECONDS)
                .addInterceptor(chain -> {
                    Request request = chain.request();
                    if (request.header("User-Agent") == null) {
                        request = request.newBuilder().header("User-Agent", userAgent()).build();
                    }
                    return chain.proceed(request);
                });

        okHttpClient = builder.build();
    }

    public static ChanHttpClient get(Context context) {
        if (instance == null) {
            synchronized (ChanHttpClient.class) {
                if (instance == null) {
                    instance = new ChanHttpClient(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    public OkHttpClient okHttpClient() {
        return okHttpClientFor(ChanNetworkSettings.isBrotliEnabled(context));
    }

    /**
     * Returns the shared client, adding transparent Brotli support when enabled.
     *
     * <p>OkHttp only advertises gzip by itself. {@code BrotliInterceptor} adds
     * {@code Accept-Encoding: br, gzip} and decodes either encoding, so API calls,
     * posting, HTML scraping and image downloads all shrink on HTTP/1.1 and
     * HTTP/2. {@code newBuilder()} shares the connection pool, dispatcher and
     * cache with the base client, and the setting is read per request so toggling
     * it in Settings takes effect without restarting the app. Cronet already
     * negotiates Brotli and HTTP/3 over QUIC through {@code enableBrotli()} and
     * {@code enableQuic()}.</p>
     */
    private OkHttpClient okHttpClientFor(boolean brotli) {
        if (!brotli) {
            return okHttpClient;
        }
        if (brotliOkHttpClient == null) {
            synchronized (this) {
                if (brotliOkHttpClient == null) {
                    brotliOkHttpClient = okHttpClient.newBuilder()
                            .addInterceptor(BrotliInterceptor.INSTANCE)
                            .build();
                }
            }
        }
        return brotliOkHttpClient;
    }

    public ChanApiCache apiCache() {
        return apiCache;
    }

    public PersistentCookieStore cookieStore() {
        return cookieStore;
    }

    public static String userAgent() {
        return "Chanu/" + BuildConfig.VERSION_NAME + " (Android " + Build.VERSION.RELEASE + ")";
    }

    /**
     * Executes a request, serving a fresh cached body when possible and revalidating stale
     * entries with conditional headers.
     */
    public ChanHttpResponse execute(ChanHttpRequest request) throws IOException {
        ChanApiCache.Entry cached = null;
        if (request.isGet()) {
            cached = apiCache.get(request.getUrl());
            if (cached != null && !request.isForceRefresh()
                    && cached.isFresh(ChanNetworkSettings.getApiCacheTtlMs(context))) {
                return responseFromCache(cached);
            }
        }

        ChanHttpResponse response = executeNetwork(request, cached);

        if (response.isNotModified() && cached != null) {
            apiCache.touch(request.getUrl());
            return responseFromCache(cached);
        }

        if (request.isGet() && response.isSuccessful()) {
            apiCache.put(request.getUrl(), response.getBody(), response.getContentType(),
                    response.getHeader("ETag"), response.getHeader("Last-Modified"),
                    response.getCode());
        }
        return response;
    }

    private ChanHttpResponse responseFromCache(ChanApiCache.Entry cached) {
        return new ChanHttpResponse(cached.code, cached.body, cached.contentType,
                Collections.emptyMap(), true);
    }

    private ChanHttpResponse executeNetwork(ChanHttpRequest request,
                                            ChanApiCache.Entry cached) throws IOException {
        if (request.isGet() && ChanNetworkSettings.isCronetEngine(context) && !cronetFailed) {
            try {
                return executeCronet(request, cached);
            } catch (IOException e) {
                // Network errors are real failures; do not disable Cronet permanently.
                throw e;
            } catch (Exception e) {
                Log.w(TAG, "Cronet request failed, falling back to OkHttp", e);
                cronetFailed = true;
            } catch (LinkageError e) {
                // The bundled native library could not be loaded on this device/ABI.
                Log.w(TAG, "Cronet native library unavailable, falling back to OkHttp", e);
                cronetFailed = true;
            }
        }
        return executeOkHttp(request, cached);
    }

    private ChanHttpResponse executeOkHttp(ChanHttpRequest request,
                                           ChanApiCache.Entry cached) throws IOException {
        Map<String, String> headers = new LinkedHashMap<>(request.getHeaders());
        if (cached != null) {
            if (cached.etag != null && !cached.etag.isEmpty()) {
                headers.put("If-None-Match", cached.etag);
            }
            if (cached.lastModified != null && !cached.lastModified.isEmpty()) {
                headers.put("If-Modified-Since", cached.lastModified);
            }
        }

        Request.Builder builder = new Request.Builder().url(request.getUrl());
        for (Map.Entry<String, String> header : headers.entrySet()) {
            builder.header(header.getKey(), header.getValue());
        }

        RequestBody body = request.getBody();
        if (body == null && !request.isGet()) {
            body = RequestBody.create(new byte[0], null);
        }
        builder.method(request.getMethod(), body);

        try (Response response = okHttpClient().newCall(builder.build()).execute()) {
            byte[] bytes = response.body() == null ? new byte[0] : response.body().bytes();
            String contentType = response.header("Content-Type");
            Map<String, String> responseHeaders = new LinkedHashMap<>();
            for (String name : response.headers().names()) {
                responseHeaders.put(name, response.header(name));
            }
            return new ChanHttpResponse(response.code(), bytes, contentType, responseHeaders, false);
        }
    }

    private ChanHttpResponse executeCronet(ChanHttpRequest request,
                                           ChanApiCache.Entry cached) throws Exception {
        Map<String, String> headers = new LinkedHashMap<>(request.getHeaders());
        if (cached != null) {
            if (cached.etag != null && !cached.etag.isEmpty()) {
                headers.put("If-None-Match", cached.etag);
            }
            if (cached.lastModified != null && !cached.lastModified.isEmpty()) {
                headers.put("If-Modified-Since", cached.lastModified);
            }
        }

        CronetEngine engine = cronetEngine();
        CronetCallback callback = new CronetCallback();
        UrlRequest.Builder builder = engine.newUrlRequestBuilder(
                request.getUrl(), callback, CRONET_EXECUTOR)
                .setHttpMethod(request.getMethod());

        if (!hasHeader(headers, "User-Agent")) {
            builder.addHeader("User-Agent", userAgent());
        }
        for (Map.Entry<String, String> header : headers.entrySet()) {
            builder.addHeader(header.getKey(), header.getValue());
        }

        UrlRequest urlRequest = builder.build();
        callback.attach(urlRequest);
        urlRequest.start();

        long timeout = ChanNetworkSettings.getConnectTimeoutMs(context)
                + ChanNetworkSettings.getReadTimeoutMs(context);
        if (!callback.latch.await(timeout, TimeUnit.MILLISECONDS)) {
            urlRequest.cancel();
            throw new IOException("Cronet request timed out for " + request.getUrl());
        }
        if (callback.error.get() != null) {
            throw new IOException(callback.error.get());
        }

        Integer code = callback.code.get();
        return new ChanHttpResponse(code == null ? 0 : code, callback.body.toByteArray(),
                callback.contentType.get(), callback.headers, false);
    }

    private CronetEngine cronetEngine() {
        if (cronetEngine == null) {
            synchronized (this) {
                if (cronetEngine == null) {
                    File cronetDir = new File(context.getCacheDir(), "cronet");
                    if (!cronetDir.isDirectory() && !cronetDir.mkdirs()) {
                        Log.w(TAG, "Could not create Cronet storage path " + cronetDir);
                    }
                    CronetEngine.Builder builder = new CronetEngine.Builder(context)
                            .enableQuic(ChanNetworkSettings.isQuicEnabled(context))
                            .enableHttp2(ChanNetworkSettings.isHttp2Enabled(context))
                            .enableBrotli(ChanNetworkSettings.isBrotliEnabled(context));
                    if (cronetDir.isDirectory()) {
                        builder.setStoragePath(cronetDir.getAbsolutePath())
                                .enableHttpCache(CronetEngine.Builder.HTTP_CACHE_DISK,
                                        ChanNetworkSettings.getHttpCacheBytes(context));
                    }
                    cronetEngine = builder.build();
                }
            }
        }
        return cronetEngine;
    }

    /**
     * Downloads a URL straight to a file (used by the image cache and posting previews).
     */
    public void downloadToFile(String url, File target) throws IOException {
        if (target == null) {
            throw new IOException("Null download target");
        }
        File parent = target.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create " + parent);
        }
        File part = new File(target.getPath() + ".part");
        Request request = new Request.Builder().url(url).build();
        try (Response response = okHttpClient().newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("HTTP " + response.code() + " for " + url);
            }
            try (InputStream in = response.body().byteStream();
                 OutputStream out = new FileOutputStream(part)) {
                byte[] buffer = new byte[16 * 1024];
                int read;
                while ((read = in.read(buffer)) >= 0) {
                    out.write(buffer, 0, read);
                }
            }
            if (part.length() == 0) {
                throw new IOException("Empty response for " + url);
            }
        } catch (IOException e) {
            if (part.exists() && !part.delete()) {
                Log.w(TAG, "Could not delete partial download " + part);
            }
            throw e;
        }
    }

    public byte[] download(String url) throws IOException {
        Request request = new Request.Builder().url(url).build();
        try (Response response = okHttpClient().newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("HTTP " + response.code() + " for " + url);
            }
            return response.body().bytes();
        }
    }

    public void clearCaches() {
        apiCache.clear();
        try {
            okHttpClient.cache().evictAll();
        } catch (Exception e) {
            Log.w(TAG, "Could not clear OkHttp cache", e);
        }
    }

    private static boolean hasHeader(Map<String, String> headers, String name) {
        for (String key : headers.keySet()) {
            if (name.equalsIgnoreCase(key)) {
                return true;
            }
        }
        return false;
    }

    private static final class CronetCallback extends UrlRequest.Callback {

        final CountDownLatch latch = new CountDownLatch(1);
        final java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
        final AtomicReference<Integer> code = new AtomicReference<>();
        final AtomicReference<String> contentType = new AtomicReference<>();
        final AtomicReference<Throwable> error = new AtomicReference<>();
        final AtomicBoolean finished = new AtomicBoolean(false);
        final Map<String, String> headers = new LinkedHashMap<>();

        private UrlRequest request;
        private ByteBuffer buffer = ByteBuffer.allocateDirect(32 * 1024);

        void attach(UrlRequest request) {
            this.request = request;
        }

        @Override
        public void onRedirectReceived(UrlRequest request, UrlResponseInfo info, String newLocationUrl) {
            request.followRedirect();
        }

        @Override
        public void onResponseStarted(UrlRequest request, UrlResponseInfo info) {
            code.set(info.getHttpStatusCode());
            for (Map.Entry<String, List<String>> header : info.getAllHeaders().entrySet()) {
                if (header.getValue() != null && !header.getValue().isEmpty()) {
                    headers.put(header.getKey(), header.getValue().get(0));
                }
            }
            contentType.set(contentTypeHeader(headers));
            buffer.clear();
            request.read(buffer);
        }

        @Override
        public void onReadCompleted(UrlRequest request, UrlResponseInfo info, ByteBuffer byteBuffer) {
            byteBuffer.flip();
            byte[] chunk = new byte[byteBuffer.remaining()];
            byteBuffer.get(chunk);
            body.write(chunk, 0, chunk.length);
            byteBuffer.clear();
            if (!finished.get()) {
                try {
                    request.read(byteBuffer);
                } catch (Exception e) {
                    error.set(e);
                    finish();
                }
            }
        }

        @Override
        public void onSucceeded(UrlRequest request, UrlResponseInfo info) {
            finish();
        }

        @Override
        public void onFailed(UrlRequest request, UrlResponseInfo info, org.chromium.net.CronetException exception) {
            error.set(exception);
            finish();
        }

        @Override
        public void onCanceled(UrlRequest request, UrlResponseInfo info) {
            error.set(new IOException("Cancelled"));
            finish();
        }

        private void finish() {
            if (finished.compareAndSet(false, true)) {
                latch.countDown();
            }
        }

        /**
         * Cronet reports header names in lowercase, so a plain {@code get("Content-Type")}
         * would always miss. Match case-insensitively.
         */
        private static String contentTypeHeader(Map<String, String> headers) {
            for (Map.Entry<String, String> header : headers.entrySet()) {
                if ("content-type".equalsIgnoreCase(header.getKey())) {
                    return header.getValue();
                }
            }
            return null;
        }
    }
}
