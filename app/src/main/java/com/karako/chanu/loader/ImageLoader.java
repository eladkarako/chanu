package com.karako.chanu.loader;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestBuilder;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;

/**
 * Thin Glide facade that preserves the call shape the rest of Chanu already uses.
 */
public class ImageLoader {

    private static final String TAG = ImageLoader.class.getSimpleName();

    private static volatile ImageLoader instance;

    private Context appContext;
    private boolean paused;

    private ImageLoader() {
    }

    public static ImageLoader getInstance() {
        if (instance == null) {
            synchronized (ImageLoader.class) {
                if (instance == null) {
                    instance = new ImageLoader();
                }
            }
        }
        return instance;
    }

    public void init(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public boolean isInited() {
        return appContext != null;
    }

    public ChanDiskCache getDiscCache() {
        return appContext == null ? null : ChanDiskCache.get(appContext);
    }

    public void pause() {
        if (appContext != null) {
            paused = true;
            Glide.with(appContext).pauseRequests();
        }
    }

    public void resume() {
        if (appContext != null) {
            paused = false;
            Glide.with(appContext).resumeRequests();
        }
    }

    public boolean isPaused() {
        return paused;
    }

    public void cancelDisplayTask(View view) {
        if (view instanceof ImageView && view.getContext() != null) {
            Glide.with(view.getContext()).clear((ImageView) view);
        }
    }

    public void displayImage(String uri, ImageView imageView) {
        displayImage(uri, imageView, null, null);
    }

    public void displayImage(String uri, ImageView imageView, DisplayImageOptions options) {
        displayImage(uri, imageView, options, null);
    }

    public void displayImage(String uri, ImageView imageView, DisplayImageOptions options,
                             ImageLoadingListener listener) {
        if (uri == null || uri.isEmpty() || imageView == null) {
            return;
        }
        Context context = imageView.getContext();
        if (context == null) {
            return;
        }
        if (options != null && options.resetViewBeforeLoading) {
            imageView.setImageDrawable(null);
        }

        final String imageUri = uri;
        final View view = imageView;
        try {
            RequestManager manager = Glide.with(context);
            RequestBuilder<Drawable> request = manager
                    .load(glideModel(uri, options == null ? null : options.fullSizeImageLocation))
                    .diskCacheStrategy(DiskCacheStrategy.ALL);

            if (options != null) {
                if (options.stubImage != 0) {
                    request = request.placeholder(options.stubImage);
                }
                if (options.imageScaleType == ImageScaleType.NONE) {
                    request = request.override(Target.SIZE_ORIGINAL, Target.SIZE_ORIGINAL);
                } else if (options.imageScaleType == ImageScaleType.EXACTLY_STRETCHED
                        && options.imageSize != null) {
                    request = request.override(options.imageSize.getWidth(), options.imageSize.getHeight());
                }
                if (options.displayer != null) {
                    request = request.transition(
                            DrawableTransitionOptions.withCrossFade(options.displayer.getDuration()));
                }
            }

            if (listener != null) {
                listener.onLoadingStarted(imageUri, view);
                request = request.listener(new ListenerAdapter(listener, imageUri, view));
            }

            request.into(imageView);
        } catch (Exception e) {
            Log.w(TAG, "Could not display image " + uri, e);
            if (listener != null) {
                listener.onLoadingFailed(imageUri, view,
                        new FailReason(FailReason.FailType.UNKNOWN, e));
            }
        }
    }

    /**
     * Loads an image at an explicit size. Used where a bitmap is needed without an ImageView.
     */
    public void loadImage(String uri, ImageSize size, final ImageLoadingListener listener) {
        if (appContext == null || uri == null) {
            if (listener != null) {
                listener.onLoadingFailed(uri, null,
                        new FailReason(FailReason.FailType.UNKNOWN, null));
            }
            return;
        }
        final String imageUri = uri;
        try {
            RequestBuilder<Drawable> request = Glide.with(appContext)
                    .load(glideModel(uri, null))
                    .diskCacheStrategy(DiskCacheStrategy.ALL);
            if (size != null) {
                request = request.override(size.getWidth(), size.getHeight());
            }
            if (listener != null) {
                listener.onLoadingStarted(imageUri, null);
                request = request.listener(new ListenerAdapter(listener, imageUri, null));
            }
            request.preload();
        } catch (Exception e) {
            if (listener != null) {
                listener.onLoadingFailed(imageUri, null,
                        new FailReason(FailReason.FailType.UNKNOWN, e));
            }
        }
    }

    private static Object glideModel(String uri, String localPath) {
        if (uri != null && uri.startsWith("drawable://")) {
            try {
                return Integer.parseInt(uri.substring("drawable://".length()));
            } catch (NumberFormatException ignored) {
                // Fall through to the URL model below.
            }
        }
        return new ChanImageUrl(uri, localPath);
    }

    private static class ListenerAdapter implements RequestListener<Drawable> {

        private final ImageLoadingListener listener;
        private final String imageUri;
        private final View view;

        ListenerAdapter(ImageLoadingListener listener, String imageUri, View view) {
            this.listener = listener;
            this.imageUri = imageUri;
            this.view = view;
        }

        @Override
        public boolean onLoadFailed(@Nullable GlideException e, Object model,
                                    @NonNull Target<Drawable> target, boolean isFirstResource) {
            listener.onLoadingFailed(imageUri, view,
                    new FailReason(FailReason.FailType.IO_ERROR, e));
            return false;
        }

        @Override
        public boolean onResourceReady(@NonNull Drawable resource, @NonNull Object model,
                                       @NonNull Target<Drawable> target,
                                       @NonNull DataSource dataSource, boolean isFirstResource) {
            listener.onLoadingComplete(imageUri, view, null);
            return false;
        }
    }
}
