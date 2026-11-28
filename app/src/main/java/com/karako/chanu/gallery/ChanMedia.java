package com.karako.chanu.gallery;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.karako.chanu.R;

import java.util.Locale;

/**
 * Media type helpers shared by the thread and gallery viewers.
 */
public final class ChanMedia {

    private static final long ANIMATED_GIF_MIN_BYTES = 100 * 1024;

    private ChanMedia() {
    }

    /**
     * 4chan reports post extensions with a leading dot ({@code ".jpg"}) while local file
     * names use bare extensions ({@code "jpg"}). Normalize both forms for comparisons.
     */
    public static String normalizeExtension(String ext) {
        if (ext == null) {
            return null;
        }
        String lower = ext.toLowerCase(Locale.US);
        return lower.startsWith(".") ? lower.substring(1) : lower;
    }

    public static boolean isVideo(String ext, long fileSize, int width, int height) {
        return isVideoExtension(ext);
    }

    public static boolean isVideoExtension(String ext) {
        String normalized = normalizeExtension(ext);
        if (normalized == null) {
            return false;
        }
        return "webm".equals(normalized) || "mp4".equals(normalized) || "m4v".equals(normalized);
    }

    public static boolean isAnimatedGif(String ext, long fileSize, int width, int height) {
        if (!"gif".equals(normalizeExtension(ext))) {
            return false;
        }
        return fileSize <= 0 || fileSize >= ANIMATED_GIF_MIN_BYTES;
    }

    public static String videoMimeType(String ext) {
        if ("webm".equals(normalizeExtension(ext))) {
            return "video/webm";
        }
        return "video/mp4";
    }

    public static void startViewer(Activity activity, Uri uri, String mimeType) {
        if (activity == null || uri == null) {
            return;
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, mimeType);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.media_no_video_app, Toast.LENGTH_SHORT).show();
        }
    }
}
