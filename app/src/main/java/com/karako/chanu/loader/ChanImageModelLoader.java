package com.karako.chanu.loader;

import android.content.Context;

import androidx.annotation.NonNull;

import com.bumptech.glide.load.Options;
import com.bumptech.glide.load.model.ModelLoader;
import com.bumptech.glide.load.model.ModelLoaderFactory;
import com.bumptech.glide.load.model.MultiModelLoaderFactory;
import com.bumptech.glide.signature.ObjectKey;

import java.io.InputStream;

/**
 * Glide model loader for {@link ChanImageUrl}.
 */
public class ChanImageModelLoader implements ModelLoader<ChanImageUrl, InputStream> {

    private final Context context;

    public ChanImageModelLoader(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public LoadData<InputStream> buildLoadData(@NonNull ChanImageUrl model, int width, int height,
                                               @NonNull Options options) {
        return new LoadData<>(new ObjectKey(model), new ChanImageDataFetcher(context, model));
    }

    @Override
    public boolean handles(@NonNull ChanImageUrl model) {
        return model.getUrl() != null && !model.getUrl().isEmpty();
    }

    public static class Factory implements ModelLoaderFactory<ChanImageUrl, InputStream> {

        private final Context context;

        public Factory(Context context) {
            this.context = context.getApplicationContext();
        }

        @NonNull
        @Override
        public ModelLoader<ChanImageUrl, InputStream> build(@NonNull MultiModelLoaderFactory multiFactory) {
            return new ChanImageModelLoader(context);
        }

        @Override
        public void teardown() {
            // Nothing to release.
        }
    }
}
