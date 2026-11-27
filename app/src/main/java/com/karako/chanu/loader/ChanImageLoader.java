package com.karako.chanu.loader;

import android.content.Context;

/**
 * Entry point used throughout the app to obtain the shared image loader.
 */
public class ChanImageLoader {

    public static ImageLoader getInstance(Context context) {
        ImageLoader loader = ImageLoader.getInstance();
        if (!loader.isInited() && context != null) {
            loader.init(context);
        }
        return loader;
    }
}
