package com.karako.chanu.loader;

import android.content.Context;
import android.os.Environment;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Deterministic on-disk cache for remote images.
 *
 * <p>Glide reads and writes through this cache (see {@link ChanImageDataFetcher}) so the
 * rest of the application can resolve the local file for a given URL without knowing
 * anything about Glide's internal cache keys. This is used by notifications, widgets and
 * the offline album.</p>
 */
public class ChanDiskCache {

    private static final String TAG = ChanDiskCache.class.getSimpleName();
    private static final String CACHE_DIR = "image_cache";

    private static volatile ChanDiskCache instance;

    private final File cacheDir;

    private ChanDiskCache(Context context) {
        File base = context.getExternalFilesDir(null);
        if (base == null || (!base.exists() && !base.mkdirs())) {
            base = context.getFilesDir();
        }
        cacheDir = new File(base, CACHE_DIR);
        if (!cacheDir.exists() && !cacheDir.mkdirs()) {
            Log.e(TAG, "Could not create image cache directory " + cacheDir);
        }
    }

    public static ChanDiskCache get(Context context) {
        if (instance == null) {
            synchronized (ChanDiskCache.class) {
                if (instance == null) {
                    instance = new ChanDiskCache(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    public File getDirectory() {
        return cacheDir;
    }

    /**
     * Returns the cache file for a URL. The file may not exist yet.
     */
    public File get(String url) {
        if (url == null || url.isEmpty()) {
            return null;
        }
        return new File(cacheDir, fileNameFor(url));
    }

    /**
     * Returns an existing, non-empty cache file, or {@code null}.
     */
    public File getExisting(String url) {
        File file = get(url);
        if (file != null && file.isFile() && file.length() > 0) {
            return file;
        }
        return null;
    }

    /**
     * Opens a temporary output stream next to the final cache file.
     */
    public OutputStream openTempOutput(String url) throws IOException {
        File target = get(url);
        if (target == null) {
            throw new IOException("Invalid image url");
        }
        File parent = target.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create cache directory " + parent);
        }
        return new FileOutputStream(new File(target.getPath() + ".part"));
    }

    public void commit(String url) {
        File target = get(url);
        if (target == null) {
            return;
        }
        File part = new File(target.getPath() + ".part");
        if (part.exists()) {
            if (target.exists() && !target.delete()) {
                Log.w(TAG, "Could not replace cached image " + target);
            }
            if (!part.renameTo(target)) {
                Log.w(TAG, "Could not commit cached image " + target);
            }
        }
    }

    public void abort(String url) {
        File target = get(url);
        if (target != null) {
            File part = new File(target.getPath() + ".part");
            if (part.exists() && !part.delete()) {
                Log.w(TAG, "Could not delete partial image " + part);
            }
        }
    }

    public InputStream openInput(String url) throws IOException {
        File file = getExisting(url);
        if (file == null) {
            throw new IOException("No cached image for " + url);
        }
        return new FileInputStream(file);
    }

    public long size() {
        return directorySize(cacheDir);
    }

    public void clear() {
        File[] children = cacheDir.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            deleteRecursively(child);
        }
    }

    /**
     * Deletes the least recently modified files until the cache fits in {@code maxBytes}.
     */
    public void trimTo(long maxBytes) {
        long total = size();
        if (total <= maxBytes) {
            return;
        }
        File[] files = cacheDir.listFiles();
        if (files == null) {
            return;
        }
        java.util.Arrays.sort(files, new java.util.Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(a.lastModified(), b.lastModified());
            }
        });
        for (File file : files) {
            if (total <= maxBytes) {
                break;
            }
            long length = file.length();
            if (deleteRecursively(file)) {
                total -= length;
            }
        }
    }

    private static long directorySize(File dir) {
        long size = 0;
        File[] files = dir.listFiles();
        if (files == null) {
            return 0;
        }
        for (File file : files) {
            size += file.isDirectory() ? directorySize(file) : file.length();
        }
        return size;
    }

    private static boolean deleteRecursively(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        return file.delete();
    }

    private static String fileNameFor(String url) {
        String extension = extensionFor(url);
        return sha1(url) + extension;
    }

    private static String extensionFor(String url) {
        String path = url;
        int query = path.indexOf('?');
        if (query >= 0) {
            path = path.substring(0, query);
        }
        int slash = path.lastIndexOf('/');
        if (slash >= 0) {
            path = path.substring(slash + 1);
        }
        int dot = path.lastIndexOf('.');
        if (dot >= 0 && dot < path.length() - 1) {
            String ext = path.substring(dot).toLowerCase(Locale.US);
            if (ext.length() <= 6) {
                return ext;
            }
        }
        return ".img";
    }

    private static String sha1(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] bytes = digest.digest(value.getBytes("UTF-8"));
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
