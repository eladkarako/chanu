package com.karako.chanu.net;

import android.content.Context;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;

/**
 * Small disk cache for 4chan API responses.
 *
 * <p>Entries younger than the configured TTL are served without touching the network.
 * Older entries are revalidated with {@code If-None-Match}/{@code If-Modified-Since}; a
 * 304 response refreshes the timestamp and keeps the buffered body. This keeps API load
 * low even when several screens ask for the same board at once.</p>
 */
public class ChanApiCache {

    private static final String TAG = ChanApiCache.class.getSimpleName();
    private static final String DIR = "api_cache";

    private final File directory;
    private final long maxBytes;

    public ChanApiCache(Context context, long maxBytes) {
        this.directory = new File(context.getCacheDir(), DIR);
        this.maxBytes = maxBytes;
        if (!directory.exists() && !directory.mkdirs()) {
            Log.w(TAG, "Could not create API cache directory " + directory);
        }
    }

    public static class Entry {
        public final byte[] body;
        public final String contentType;
        public final String etag;
        public final String lastModified;
        public final int code;
        public final long timestamp;

        Entry(byte[] body, String contentType, String etag, String lastModified,
              int code, long timestamp) {
            this.body = body;
            this.contentType = contentType;
            this.etag = etag;
            this.lastModified = lastModified;
            this.code = code;
            this.timestamp = timestamp;
        }

        public boolean isFresh(long ttlMs) {
            return ttlMs <= 0 || System.currentTimeMillis() - timestamp < ttlMs;
        }
    }

    public synchronized Entry get(String url) {
        if (url == null) {
            return null;
        }
        String key = sha1(url);
        File metaFile = new File(directory, key + ".meta");
        File bodyFile = new File(directory, key + ".body");
        if (!metaFile.isFile() || !bodyFile.isFile()) {
            return null;
        }
        Properties meta = new Properties();
        try (InputStream in = new FileInputStream(metaFile)) {
            meta.load(in);
            byte[] body = readAll(bodyFile);
            return new Entry(
                    body,
                    meta.getProperty("contentType", ""),
                    meta.getProperty("etag", ""),
                    meta.getProperty("lastModified", ""),
                    parseInt(meta.getProperty("code"), 200),
                    parseLong(meta.getProperty("timestamp"), 0));
        } catch (Exception e) {
            Log.w(TAG, "Could not read cached API response for " + url, e);
            return null;
        }
    }

    public synchronized void put(String url, byte[] body, String contentType, String etag,
                                 String lastModified, int code) {
        if (url == null || body == null) {
            return;
        }
        String key = sha1(url);
        File metaFile = new File(directory, key + ".meta");
        File bodyFile = new File(directory, key + ".body");
        try {
            try (FileOutputStream out = new FileOutputStream(bodyFile)) {
                out.write(body);
            }
            Properties meta = new Properties();
            meta.setProperty("url", url);
            meta.setProperty("contentType", contentType == null ? "" : contentType);
            meta.setProperty("etag", etag == null ? "" : etag);
            meta.setProperty("lastModified", lastModified == null ? "" : lastModified);
            meta.setProperty("code", String.valueOf(code));
            meta.setProperty("timestamp", String.valueOf(System.currentTimeMillis()));
            try (FileOutputStream out = new FileOutputStream(metaFile)) {
                meta.store(out, null);
            }
            trimTo(maxBytes);
        } catch (Exception e) {
            Log.w(TAG, "Could not cache API response for " + url, e);
        }
    }

    public synchronized void touch(String url) {
        if (url == null) {
            return;
        }
        String key = sha1(url);
        File metaFile = new File(directory, key + ".meta");
        if (!metaFile.isFile()) {
            return;
        }
        Properties meta = new Properties();
        try (InputStream in = new FileInputStream(metaFile)) {
            meta.load(in);
            meta.setProperty("timestamp", String.valueOf(System.currentTimeMillis()));
            try (FileOutputStream out = new FileOutputStream(metaFile)) {
                meta.store(out, null);
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not refresh cached API response for " + url, e);
        }
    }

    public synchronized void clear() {
        File[] files = directory.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (!file.delete()) {
                Log.w(TAG, "Could not delete " + file);
            }
        }
    }

    public synchronized long size() {
        return directorySize(directory);
    }

    public synchronized void trimTo(long limit) {
        long total = size();
        if (total <= limit) {
            return;
        }
        List<File> metas = new ArrayList<>();
        File[] files = directory.listFiles();
        if (files != null) {
            for (File file : files) {
                if (file.getName().endsWith(".meta")) {
                    metas.add(file);
                }
            }
        }
        metas.sort(Comparator.comparingLong(File::lastModified));
        for (File meta : metas) {
            if (total <= limit) {
                break;
            }
            File body = new File(meta.getPath().substring(0, meta.getPath().length() - 5) + ".body");
            long removed = meta.length() + body.length();
            boolean deleted = meta.delete();
            if (body.exists()) {
                deleted &= body.delete();
            }
            if (deleted) {
                total -= removed;
            }
        }
    }

    private static byte[] readAll(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) >= 0) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static long directorySize(File dir) {
        long total = 0;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File file : files) {
                total += file.isDirectory() ? directorySize(file) : file.length();
            }
        }
        return total;
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    private static long parseLong(String value, long fallback) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String sha1(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(value.hashCode());
        }
    }
}
