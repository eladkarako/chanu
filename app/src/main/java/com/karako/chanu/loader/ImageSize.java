package com.karako.chanu.loader;

/**
 * Simple size holder kept for source compatibility with the old image loader API.
 */
public class ImageSize {

    private final int width;
    private final int height;

    public ImageSize(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    @Override
    public String toString() {
        return width + "x" + height;
    }
}
