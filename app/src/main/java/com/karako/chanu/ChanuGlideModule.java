package com.karako.chanu;

import android.content.Context;

import androidx.annotation.NonNull;

import com.bumptech.glide.Glide;
import com.bumptech.glide.GlideBuilder;
import com.bumptech.glide.Registry;
import com.bumptech.glide.annotation.GlideModule;
import com.bumptech.glide.load.engine.cache.DiskLruCacheFactory;
import com.bumptech.glide.load.engine.cache.LruResourceCache;
import com.bumptech.glide.module.AppGlideModule;
import com.karako.chanu.loader.ChanDiskCache;
import com.karako.chanu.loader.ChanImageModelLoader;
import com.karako.chanu.loader.ChanImageUrl;
import com.karako.chanu.net.ChanNetworkSettings;

import java.io.InputStream;

/**
 * Configures Glide for the large, aggressive caches Chanu wants.
 */
@GlideModule
public class ChanuGlideModule extends AppGlideModule {

    @Override
    public void applyOptions(@NonNull Context context, @NonNull GlideBuilder builder) {
        long diskBytes = ChanNetworkSettings.getGlideDiskCacheBytes(context);
        builder.setDiskCache(new DiskLruCacheFactory(
                () -> ChanDiskCache.get(context).getDirectory(), diskBytes));

        int percent = ChanNetworkSettings.getGlideMemoryCachePercent(context);
        long maxMemory = Runtime.getRuntime().maxMemory();
        long memoryBytes = Math.max(8L * 1024 * 1024, maxMemory * percent / 100L);
        builder.setMemoryCache(new LruResourceCache(memoryBytes));
        builder.setLogLevel(android.util.Log.INFO);
    }

    @Override
    public void registerComponents(@NonNull Context context, @NonNull Glide glide,
                                   @NonNull Registry registry) {
        registry.append(ChanImageUrl.class, InputStream.class,
                new ChanImageModelLoader.Factory(context));
    }
}
