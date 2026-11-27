package com.karako.chanu.gallery;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

/**
 * Media type helpers shared by the thread and gallery viewers.
 */
public final class ChanMedia {

    private static final long ANIMATED_GIF_MIN_BYTES = 100 * 1024;

    private ChanMedia() {
    }

    public static boolean isVideo(String ext, long fileSize, int width, int height) {
        return isVideoExtension(ext);
    }

    public static boolean isVideoExtension(String ext) {
        if (ext == null) {
            return false;
        }
        String lower = ext.toLowerCase(java.util.Locale.US);
        return "webm".equals(lower) || "mp4".equals(lower) || "m4v".equals(lower);
    }

    public static boolean isAnimatedGif(String ext, long fileSize, int width, int height) {
        if (ext == null || !"gif".equalsIgnoreCase(ext)) {
            return false;
        }
        return fileSize <= 0 || fileSize >= ANIMATED_GIF_MIN_BYTES;
    }

    public static String videoMimeType(String ext) {
        if (ext != null && "webm".equalsIgnoreCase(ext)) {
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
            Toast.makeText(activity, "No application can play this video", Toast.LENGTH_SHORT).show();
        }
    }
}
