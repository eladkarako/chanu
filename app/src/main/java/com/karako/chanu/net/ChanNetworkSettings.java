package com.karako.chanu.net;

import com.karako.chanu.R;
import com.karako.chanu.util.ResConfig;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

/**
 * Read access to every network and image-cache tuning value.
 */
public final class ChanNetworkSettings {

    public static final String PREF_NETWORK_ENGINE = "pref_network_engine";
    public static final String PREF_ENABLE_QUIC = "pref_enable_quic";
    public static final String PREF_PREFER_HTTP2 = "pref_prefer_http2";
    public static final String PREF_ENABLE_BROTLI = "pref_enable_brotli";
    public static final String PREF_API_CACHE_TTL_MINUTES = "pref_api_cache_ttl_minutes";
    public static final String PREF_API_CACHE_SIZE_MB = "pref_api_cache_size_mb";
    public static final String PREF_HTTP_CACHE_SIZE_MB = "pref_http_cache_size_mb";
    public static final String PREF_GLIDE_DISK_CACHE_MB = "pref_glide_disk_cache_mb";
    public static final String PREF_GLIDE_MEMORY_PERCENT = "pref_glide_memory_percent";
    public static final String PREF_READ_TIMEOUT_SECONDS = "pref_read_timeout_seconds";
    public static final String PREF_CONNECT_TIMEOUT_SECONDS = "pref_connect_timeout_seconds";
    public static final String PREF_IMAGE_PRELOAD = "pref_image_preload";

    public static final String ENGINE_CRONET = "cronet";
    public static final String ENGINE_OKHTTP = "okhttp";

    private ChanNetworkSettings() {
    }

    private static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    public static String getEngine(Context context) {
        return prefs(context).getString(PREF_NETWORK_ENGINE, ENGINE_CRONET);
    }

    public static boolean isCronetEngine(Context context) {
        return ENGINE_CRONET.equals(getEngine(context));
    }

    public static boolean isQuicEnabled(Context context) {
        return prefs(context).getBoolean(PREF_ENABLE_QUIC,
                ResConfig.bool(context, R.bool.pref_default_enable_quic));
    }

    public static boolean isHttp2Enabled(Context context) {
        return prefs(context).getBoolean(PREF_PREFER_HTTP2,
                ResConfig.bool(context, R.bool.pref_default_prefer_http2));
    }

    public static boolean isBrotliEnabled(Context context) {
        return prefs(context).getBoolean(PREF_ENABLE_BROTLI,
                ResConfig.bool(context, R.bool.pref_default_enable_brotli));
    }

    public static boolean isImagePreloadEnabled(Context context) {
        return prefs(context).getBoolean(PREF_IMAGE_PRELOAD,
                ResConfig.bool(context, R.bool.pref_default_image_preload));
    }

    public static long getApiCacheTtlMs(Context context) {
        return Math.max(0, getInt(context, PREF_API_CACHE_TTL_MINUTES,
                ResConfig.integer(context, R.integer.default_api_cache_ttl_minutes))) * 60_000L;
    }

    public static long getApiCacheMaxBytes(Context context) {
        return Math.max(1, getInt(context, PREF_API_CACHE_SIZE_MB,
                ResConfig.integer(context, R.integer.default_api_cache_size_mb))) * 1024L * 1024L;
    }

    public static long getHttpCacheBytes(Context context) {
        return Math.max(1, getInt(context, PREF_HTTP_CACHE_SIZE_MB,
                ResConfig.integer(context, R.integer.default_http_cache_size_mb))) * 1024L * 1024L;
    }

    public static long getGlideDiskCacheBytes(Context context) {
        return Math.max(16, getInt(context, PREF_GLIDE_DISK_CACHE_MB,
                ResConfig.integer(context, R.integer.default_glide_disk_cache_mb))) * 1024L * 1024L;
    }

    public static int getGlideMemoryCachePercent(Context context) {
        int percent = getInt(context, PREF_GLIDE_MEMORY_PERCENT,
                ResConfig.integer(context, R.integer.default_glide_memory_percent));
        return Math.max(5, Math.min(50, percent));
    }

    public static int getReadTimeoutMs(Context context) {
        return Math.max(1, getInt(context, PREF_READ_TIMEOUT_SECONDS,
                ResConfig.integer(context, R.integer.default_read_timeout_seconds))) * 1000;
    }

    public static int getConnectTimeoutMs(Context context) {
        return Math.max(1, getInt(context, PREF_CONNECT_TIMEOUT_SECONDS,
                ResConfig.integer(context, R.integer.default_connect_timeout_seconds))) * 1000;
    }

    private static int getInt(Context context, String key, int defaultValue) {
        try {
            return Integer.parseInt(prefs(context).getString(key, String.valueOf(defaultValue)));
        } catch (Exception e) {
            return defaultValue;
        }
    }
}
