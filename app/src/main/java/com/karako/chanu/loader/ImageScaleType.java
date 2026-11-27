package com.karako.chanu.loader;

/**
 * Scaling hints kept for source compatibility with the old image loader API.
 */
public enum ImageScaleType {
    /** Do not resize the bitmap; draw it at its natural resolution. */
    NONE,
    /** Resize the bitmap to exactly the requested size. */
    EXACTLY_STRETCHED,
    /** Downsample by a power of two until the requested size is reached. */
    IN_SAMPLE_POWER_OF_2
}
