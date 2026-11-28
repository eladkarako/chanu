package com.karako.chanu.loader;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Priority;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.data.DataFetcher;
import com.karako.chanu.net.ChanHttpClient;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Downloads images through {@link ChanHttpClient} and stores them in {@link ChanDiskCache}.
 *
 * <p>Doing the download ourselves keeps image traffic on the same configurable HTTP stack
 * (OkHttp or Cronet/QUIC) as the API calls, and gives the rest of the app a stable file
 * path for every cached image.</p>
 */
public class ChanImageDataFetcher implements DataFetcher<InputStream> {

    private final Context context;
    private final ChanImageUrl model;
    private volatile boolean cancelled;
    private InputStream stream;

    public ChanImageDataFetcher(Context context, ChanImageUrl model) {
        this.context = context.getApplicationContext();
        this.model = model;
    }

    @Override
    public void loadData(@NonNull Priority priority, @NonNull DataCallback<? super InputStream> callback) {
        try {
            String url = model.getUrl();
            if (url != null && url.startsWith("drawable://")) {
                int resourceId = Integer.parseInt(url.substring("drawable://".length()));
                stream = context.getResources().openRawResource(resourceId);
                callback.onDataReady(stream);
                return;
            }

            File local = resolveLocalFile();
            if (local != null) {
                stream = new FileInputStream(local);
                callback.onDataReady(stream);
                return;
            }

            ChanDiskCache cache = ChanDiskCache.get(context);
            ChanHttpClient.get(context).downloadToFile(model.getUrl(), cache.get(model.getUrl()));
            cache.commit(model.getUrl());

            if (cancelled) {
                callback.onLoadFailed(new IOException("Cancelled"));
                return;
            }

            File downloaded = cache.getExisting(model.getUrl());
            if (downloaded == null) {
                callback.onLoadFailed(new IOException("Empty image for " + model.getUrl()));
                return;
            }
            stream = new FileInputStream(downloaded);
            callback.onDataReady(stream);
        } catch (Exception e) {
            callback.onLoadFailed(e);
        }
    }

    @Nullable
    private File resolveLocalFile() {
        if (model.getLocalPath() != null) {
            File local = new File(model.getLocalPath());
            if (local.isFile() && local.length() > 0) {
                return local;
            }
        }
        return ChanDiskCache.get(context).getExisting(model.getUrl());
    }

    @Override
    public void cleanup() {
        if (stream != null) {
            try {
                stream.close();
            } catch (IOException ignored) {
                // Nothing useful to do here.
            }
            stream = null;
        }
    }

    @Override
    public void cancel() {
        cancelled = true;
    }

    @NonNull
    @Override
    public Class<InputStream> getDataClass() {
        return InputStream.class;
    }

    @NonNull
    @Override
    public DataSource getDataSource() {
        return resolveLocalFile() != null ? DataSource.LOCAL : DataSource.REMOTE;
    }
}
