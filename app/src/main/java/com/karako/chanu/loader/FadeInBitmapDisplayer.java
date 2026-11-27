package com.karako.chanu.loader;

/**
 * Cross-fade hint kept for source compatibility with the old image loader API.
 */
public class FadeInBitmapDisplayer {

    private final int durationMillis;

    public FadeInBitmapDisplayer(int durationMillis) {
        this.durationMillis = durationMillis;
    }

    public int getDuration() {
        return durationMillis;
    }
}
